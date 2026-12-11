#include "CameraServer.h"
#include "Credentials.h"
#include "Recording.h"
#include "Arduino.h"

#include "esp_http_server.h"
#include "esp_camera.h"
#include <stdlib.h>
#include <string.h>

#include <WiFi.h>

// The onboard flash LED on AI-Thinker boards is already wired to GPIO4 -
// no external wiring needed to control it.
#define LED_GPIO_NUM 4


// esp_http_server serves each instance on its own thread, but handlers
// within one instance run sequentially - a long-running video stream handler
// would block quick one-shot requests
// like /control on the same instance. Each stream gets its own server/port
// so they can't block each other or the control endpoints.
httpd_handle_t camera_httpd = NULL;
httpd_handle_t stream_httpd = NULL;



// ===========================
// /identify
// ===========================

esp_err_t identify_handler(httpd_req_t *req)
{
  const char *response =
  "{"
  "\"device\":\"ESP32CAM\","
  "\"sensor\":\"OV3660\","
  "\"firmware\":\"1.1.0\""
  "}";


  httpd_resp_set_type(
    req,
    "application/json"
  );


  return httpd_resp_send(
    req,
    response,
    strlen(response)
  );
}

esp_err_t forget_handler(httpd_req_t *req)
{
    clearCredentials();

    httpd_resp_send(
        req,
        "OK",
        2
    );

    delay(1000);

    ESP.restart();

    return ESP_OK;
}

esp_err_t restart_handler(httpd_req_t *req)
{
    httpd_resp_send(
        req,
        "OK",
        2
    );

    delay(1000);

    ESP.restart();

    return ESP_OK;
}



// ===========================
// /led
// ===========================

esp_err_t led_handler(httpd_req_t *req)
{

  char query[32];

  if (
    httpd_req_get_url_query_str(
      req,
      query,
      sizeof(query)
    )
    != ESP_OK
  )
  {
    httpd_resp_send_404(req);
    return ESP_FAIL;
  }


  char value[8];

  if (
    httpd_query_key_value(
      query,
      "state",
      value,
      sizeof(value)
    )
    != ESP_OK
  )
  {
    httpd_resp_send_404(req);
    return ESP_FAIL;
  }


  digitalWrite(
    LED_GPIO_NUM,
    atoi(value) ? HIGH : LOW
  );


  httpd_resp_set_type(
    req,
    "text/plain"
  );

  return httpd_resp_send(
    req,
    "OK",
    2
  );

}



// ===========================
// /status
// ===========================

esp_err_t status_handler(httpd_req_t *req)
{
  String response = "{";

  response += "\"wifi\":";
  response += WiFi.isConnected() ? "true" : "false";

  response += ",";

  response += "\"ip\":\"";
  response += WiFi.localIP().toString();
  response += "\"";

  response += "}";


  httpd_resp_set_type(
    req,
    "application/json"
  );


  return httpd_resp_send(
    req,
    response.c_str(),
    response.length()
  );
}

// ===========================
// /wifi
// ===========================

esp_err_t wifi_handler(httpd_req_t *req)
{
  String response = "{";

  response += "\"rssi\":";
  response += String(WiFi.RSSI());

  response += "}";


  httpd_resp_set_type(
    req,
    "application/json"
  );


  return httpd_resp_send(
    req,
    response.c_str(),
    response.length()
  );
}



// ===========================
// SD-card recording controls
// ===========================

esp_err_t record_start_handler(httpd_req_t *req)
{
  String errorMessage;
  if (!startRecording(errorMessage)) {
    httpd_resp_set_status(req, "503 Service Unavailable");
    httpd_resp_set_type(req, "application/json");
    String response = getRecordingStatusJson();
    return httpd_resp_send(req, response.c_str(), response.length());
  }

  httpd_resp_set_type(req, "application/json");
  String response = getRecordingStatusJson();
  return httpd_resp_send(req, response.c_str(), response.length());
}

esp_err_t record_stop_handler(httpd_req_t *req)
{
  stopRecording();
  httpd_resp_set_type(req, "application/json");
  String response = getRecordingStatusJson();
  return httpd_resp_send(req, response.c_str(), response.length());
}

esp_err_t record_status_handler(httpd_req_t *req)
{
  httpd_resp_set_type(req, "application/json");
  String response = getRecordingStatusJson();
  return httpd_resp_send(req, response.c_str(), response.length());
}


// ===========================
// /capture
// ===========================

esp_err_t capture_handler(httpd_req_t *req)
{
  camera_fb_t *fb =
    esp_camera_fb_get();


  if (!fb)
  {
    httpd_resp_send_500(req);
    return ESP_FAIL;
  }


  httpd_resp_set_type(
    req,
    "image/jpeg"
  );


  esp_err_t result =
    httpd_resp_send(
      req,
      (const char *)fb->buf,
      fb->len
    );


  esp_camera_fb_return(fb);


  return result;
}



// ===========================
// MJPEG stream
// ===========================

#define PART_BOUNDARY "123456789000000000000987654321"


static const char *STREAM_CONTENT_TYPE =
  "multipart/x-mixed-replace;boundary=" PART_BOUNDARY;


static const char *STREAM_BOUNDARY =
  "\r\n--" PART_BOUNDARY "\r\n";


static const char *STREAM_PART =
  "Content-Type: image/jpeg\r\n"
  "Content-Length: %u\r\n\r\n";



esp_err_t stream_handler(httpd_req_t *req)
{

  camera_fb_t *fb = NULL;

  esp_err_t res = ESP_OK;


  char part_buf[64];


  res =
    httpd_resp_set_type(
      req,
      STREAM_CONTENT_TYPE
    );


  if (res != ESP_OK)
  {
    return res;
  }


  while(true)
  {
    fb = esp_camera_fb_get();


    if (!fb)
    {
      Serial.println(
        "Camera capture failed"
      );

      res = ESP_FAIL;
    }


    if(res == ESP_OK)
    {

      res =
        httpd_resp_send_chunk(
          req,
          STREAM_BOUNDARY,
          strlen(STREAM_BOUNDARY)
        );

    }


    if(res == ESP_OK)
    {

      int hlen =
        snprintf(
          part_buf,
          sizeof(part_buf),
          STREAM_PART,
          fb->len
        );


      res =
        httpd_resp_send_chunk(
          req,
          part_buf,
          hlen
        );

    }


    if(res == ESP_OK)
    {

      res =
        httpd_resp_send_chunk(
          req,
          (const char *)fb->buf,
          fb->len
        );

    }


    if(fb)
    {
      esp_camera_fb_return(fb);
      fb = NULL;
    }


    if(res != ESP_OK)
    {
      break;
    }

  }


  return res;
}

// ===========================
// /control
// ===========================

esp_err_t control_handler(httpd_req_t *req)
{

  char query[100];


  if(
    httpd_req_get_url_query_str(
      req,
      query,
      sizeof(query)
    )
    != ESP_OK
  )
  {
    httpd_resp_send_404(req);
    return ESP_FAIL;
  }



  char variable[32];
  char value[32];


  if(
    httpd_query_key_value(
      query,
      "var",
      variable,
      sizeof(variable)
    )
    != ESP_OK
  )
  {
    httpd_resp_send_404(req);
    return ESP_FAIL;
  }



  if(
    httpd_query_key_value(
      query,
      "val",
      value,
      sizeof(value)
    )
    != ESP_OK
  )
  {
    httpd_resp_send_404(req);
    return ESP_FAIL;
  }



  int val =
    atoi(value);



  sensor_t *sensor =
    esp_camera_sensor_get();



  int result = -1;



  if(strcmp(variable,"raw_gma")==0) {
    result =
    sensor->set_raw_gma(
      sensor,
      val
    );
  }

  else if(strcmp(variable,"brightness")==0) {
    result =
    sensor->set_brightness(
      sensor,
      val
    );
  }

  else if(strcmp(variable,"contrast")==0) {
    result =
    sensor->set_contrast(
      sensor,
      val
    );
  }

  else if(strcmp(variable,"saturation")==0) {
    result =
    sensor->set_saturation(
      sensor,
      val
    );
  }

  else if(strcmp(variable,"hmirror")==0) {
    result =
    sensor->set_hmirror(
      sensor,
      val
    );
  }

  else if(strcmp(variable,"vflip")==0) {
    result =
    sensor->set_vflip(
      sensor,
      val
    );
  }

  else if(strcmp(variable,"framesize")==0) {
    // val is the raw framesize_t ordinal (e.g. 0=QQVGA, 5=QVGA, 8=VGA, 9=SVGA)
    // chosen by the app - see CameraDefaults.framesizeForIndex on the app side.
    result =
    sensor->set_framesize(
        sensor,
        (framesize_t)val
    );
}



  if(result < 0) {

    Serial.println("Control failed");

    httpd_resp_send_500(req);

    return ESP_FAIL;

  }



  httpd_resp_set_type(
    req,
    "text/plain"
  );


  return httpd_resp_send(
    req,
    "OK",
    2
  );

}


// ===========================
// Start HTTP servers
// ===========================

void startCameraServer() {

  pinMode(LED_GPIO_NUM, OUTPUT);
  digitalWrite(LED_GPIO_NUM, LOW);

  httpd_config_t config =
    HTTPD_DEFAULT_CONFIG();

  // Main server registers the original control routes plus three recording routes.
  config.max_uri_handlers = 12;



  // -------------------------
  // Main server : port 80
  // -------------------------

  httpd_uri_t identify_uri =
  {
    .uri="/identify",
    .method=HTTP_GET,
    .handler=identify_handler,
    .user_ctx=NULL
  };


  httpd_uri_t status_uri =
  {
    .uri="/status",
    .method=HTTP_GET,
    .handler=status_handler,
    .user_ctx=NULL
  };

  httpd_uri_t wifi_uri =
  {
    .uri="/wifi",
    .method=HTTP_GET,
    .handler=wifi_handler,
    .user_ctx=NULL
  };

  httpd_uri_t control_uri = {
    .uri="/control",
    .method=HTTP_GET,
    .handler=control_handler,
    .user_ctx=NULL
  };


  httpd_uri_t capture_uri =
  {
    .uri="/capture",
    .method=HTTP_GET,
    .handler=capture_handler,
    .user_ctx=NULL
  };

  httpd_uri_t forget_uri =
  {
    .uri="/forget",
    .method=HTTP_POST,
    .handler=forget_handler,
    .user_ctx=NULL
  };

  httpd_uri_t led_uri =
  {
    .uri="/led",
    .method=HTTP_GET,
    .handler=led_handler,
    .user_ctx=NULL
  };

  httpd_uri_t restart_uri =
  {
    .uri="/restart",
    .method=HTTP_POST,
    .handler=restart_handler,
    .user_ctx=NULL
  };

  httpd_uri_t record_start_uri =
  {
    .uri="/record/start",
    .method=HTTP_GET,
    .handler=record_start_handler,
    .user_ctx=NULL
  };

  httpd_uri_t record_stop_uri =
  {
    .uri="/record/stop",
    .method=HTTP_GET,
    .handler=record_stop_handler,
    .user_ctx=NULL
  };

  httpd_uri_t record_status_uri =
  {
    .uri="/record/status",
    .method=HTTP_GET,
    .handler=record_status_handler,
    .user_ctx=NULL
  };


  if(
    httpd_start(
      &camera_httpd,
      &config
    )
    ==
    ESP_OK
  )
  {

    httpd_register_uri_handler(
      camera_httpd,
      &identify_uri
    );


    httpd_register_uri_handler(
      camera_httpd,
      &status_uri
    );

    httpd_register_uri_handler(
      camera_httpd,
      &wifi_uri
    );


    httpd_register_uri_handler(
      camera_httpd,
      &capture_uri
    );
    httpd_register_uri_handler(
      camera_httpd,
      &control_uri
    );

    httpd_register_uri_handler(
      camera_httpd,
      &forget_uri
    );

    httpd_register_uri_handler(
      camera_httpd,
      &led_uri
    );

    httpd_register_uri_handler(
      camera_httpd,
      &restart_uri
    );

    httpd_register_uri_handler(
      camera_httpd,
      &record_start_uri
    );

    httpd_register_uri_handler(
      camera_httpd,
      &record_stop_uri
    );

    httpd_register_uri_handler(
      camera_httpd,
      &record_status_uri
    );

  }



  // -------------------------
  // Stream server : port 81
  // -------------------------

  config.server_port += 1;
  config.ctrl_port += 1;


  httpd_uri_t stream_uri =
  {
    .uri="/stream",
    .method=HTTP_GET,
    .handler=stream_handler,
    .user_ctx=NULL
  };


  if(
    httpd_start(
      &stream_httpd,
      &config
    )
    ==
    ESP_OK
  )
  {

    httpd_register_uri_handler(
      stream_httpd,
      &stream_uri
    );

  }



  Serial.println(
    "Camera server started."
  );

}