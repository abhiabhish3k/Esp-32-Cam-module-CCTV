#include "CameraConfig.h"

#include <Arduino.h>
#include "sensor.h"

//
// AI Thinker ESP32-CAM pin definitions
//

#define PWDN_GPIO_NUM     32
#define RESET_GPIO_NUM    -1
#define XCLK_GPIO_NUM      0

#define SIOD_GPIO_NUM     26
#define SIOC_GPIO_NUM     27

#define Y9_GPIO_NUM       35
#define Y8_GPIO_NUM       34
#define Y7_GPIO_NUM       39
#define Y6_GPIO_NUM       36
#define Y5_GPIO_NUM       21
#define Y4_GPIO_NUM       19
#define Y3_GPIO_NUM       18
#define Y2_GPIO_NUM        5

#define VSYNC_GPIO_NUM    25
#define HREF_GPIO_NUM     23
#define PCLK_GPIO_NUM     22


bool initializeCamera() {
  Serial.println("Initializing camera...");

  camera_config_t config = {};

  config.ledc_channel = LEDC_CHANNEL_0;
  config.ledc_timer   = LEDC_TIMER_0;

  config.pin_d0 = Y2_GPIO_NUM;
  config.pin_d1 = Y3_GPIO_NUM;
  config.pin_d2 = Y4_GPIO_NUM;
  config.pin_d3 = Y5_GPIO_NUM;
  config.pin_d4 = Y6_GPIO_NUM;
  config.pin_d5 = Y7_GPIO_NUM;
  config.pin_d6 = Y8_GPIO_NUM;
  config.pin_d7 = Y9_GPIO_NUM;

  config.pin_xclk = XCLK_GPIO_NUM;

  config.pin_pclk = PCLK_GPIO_NUM;
  config.pin_vsync = VSYNC_GPIO_NUM;
  config.pin_href = HREF_GPIO_NUM;

  config.pin_sscb_sda = SIOD_GPIO_NUM;
  config.pin_sscb_scl = SIOC_GPIO_NUM;

  config.pin_pwdn = PWDN_GPIO_NUM;
  config.pin_reset = RESET_GPIO_NUM;

  config.xclk_freq_hz = 20000000;

  config.pixel_format = PIXFORMAT_JPEG;

  if (psramFound()) {

    Serial.println("PSRAM found.");

    // PSRAM has room for a second frame buffer, so the camera can capture
    // the next frame while the previous one is still being sent - this is
    // what lets grab_mode always return the newest frame instead of one
    // already queued behind a slow network client.
    // QVGA is the stable starting point for this OV3660 on the original
    // ESP32, especially with simultaneous Wi-Fi streaming and SD recording.
    config.frame_size = FRAMESIZE_QVGA;
    config.jpeg_quality = 12;
    config.fb_count = 2;
    config.grab_mode = CAMERA_GRAB_LATEST;
    config.fb_location = CAMERA_FB_IN_PSRAM;

  }
  else {

    Serial.println("No PSRAM found.");

    // Without PSRAM the frame buffer has to fit in the ESP32's small internal
    // DRAM, so this falls back to a smaller resolution with only one buffer.
    config.frame_size = FRAMESIZE_QVGA;
    config.jpeg_quality = 15;
    config.fb_count = 1;
    config.grab_mode = CAMERA_GRAB_WHEN_EMPTY;
    config.fb_location = CAMERA_FB_IN_DRAM;

  }

  esp_err_t err = esp_camera_init(&config);

  if (err != ESP_OK) {
    Serial.printf("Camera init failed! Error = 0x%x\n", err);
    return false;
  }

  sensor_t *sensor = esp_camera_sensor_get();

  // Power-on defaults, matching how this board is physically mounted. The
  // app pushes its own saved defaults (Settings -> Default Settings) as
  // soon as it connects, which override all of these.
  sensor->set_vflip(sensor, 1);

  Serial.print("Camera sensor detected: ");

  switch(sensor->id.PID) {
    case OV2640_PID:
      Serial.println("OV2640");
      break;

    case OV3660_PID:
      Serial.println("OV3660");
      break;

    case OV5640_PID:
      Serial.println("OV5640");
      break;

    default:
      Serial.printf("Unknown (PID = 0x%02X)\n", sensor->id.PID);
      break;
  }

  sensor->set_brightness(sensor, 0);
  sensor->set_contrast(sensor, 0);
  sensor->set_saturation(sensor, 0);
  

  Serial.println("Camera initialized successfully.");

  return true;
}

camera_fb_t *captureImage() {
  return esp_camera_fb_get();
}

void releaseImage(camera_fb_t *frameBuffer) {
  if (frameBuffer != nullptr) {
    esp_camera_fb_return(frameBuffer);
  }
}