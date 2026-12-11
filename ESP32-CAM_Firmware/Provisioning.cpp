#include "Provisioning.h"
#include "Credentials.h"

#include <ArduinoJson.h>
#include <WebServer.h>
#include <WiFi.h>

// Shown to the user on the app's Setup screen - keep these two in sync with
// the instructions there if either one ever changes.
const char *AP_SSID = "ESP32CAM_SETUP";
const char *AP_PASSWORD = "esp32setup";

// How long to test-connect to the submitted network before giving up and
// reporting failure back to the app.
#define CREDENTIAL_TEST_TIMEOUT 15000

WebServer server(80);

void handleForget();

void handleRoot() {
  server.send(
    200,
    "application/json",
    R"({
      "device":"ESP32CAM",
      "status":"setup",
      "version":"1.0"
    })");
}

void handleConfigure() {
  if (!server.hasArg("plain")) {
    server.send(
      400,
      "application/json",
      R"({"success":false,"error":"Missing JSON body"})"
    );
    return;
  }

  JsonDocument doc;

  DeserializationError error =
    deserializeJson(doc, server.arg("plain"));

  if (error) {
    server.send(
      400,
      "application/json",
      R"({"success":false,"error":"Invalid JSON"})"
    );
    return;
  }

  String ssid = doc["ssid"] | "";
  String password = doc["password"] | "";

  Serial.print("Testing Wi-Fi credentials for SSID: ");
  Serial.println(ssid);

  // Test-connect while still running our own setup AP (WIFI_AP_STA), so the
  // phone - still connected to that AP right now - can get a real answer
  // over this same request instead of us just trusting that the credentials
  // work and finding out only after committing to a restart.
  WiFi.mode(WIFI_AP_STA);
  WiFi.begin(ssid.c_str(), password.c_str());

  unsigned long startTime = millis();
  bool connected = false;

  while (millis() - startTime < CREDENTIAL_TEST_TIMEOUT) {

    if (WiFi.status() == WL_CONNECTED) {
      connected = true;
      break;
    }

    delay(200);

  }

  if (!connected) {

    Serial.println("Could not connect with those credentials.");

    WiFi.disconnect();
    WiFi.mode(WIFI_AP);

    server.send(
      200,
      "application/json",
      R"({"success":false,"error":"Could not connect to that network. Check the password and try again."})"
    );

    return;
  }

  Serial.println("Connected! Saving credentials.");

  if (!saveCredentials(ssid, password)) {
    server.send(
      500,
      "application/json",
      R"({"success":false,"error":"Failed to save credentials"})"
    );
    return;
  }

  server.send(
    200,
    "application/json",
    R"({"success":true,"message":"Connected! Restarting"})"
  );


  delay(1000);

  ESP.restart();
}

void startProvisioning() {
  Serial.println("Starting Access Point...");

  WiFi.mode(WIFI_AP);

  if (!WiFi.softAP(AP_SSID, AP_PASSWORD)) {
    Serial.println("Failed to start Access Point.");
    return;
  }

  Serial.println("Access Point started.");

  Serial.print("SSID: ");
  Serial.println(AP_SSID);

  Serial.print("Password: ");
  Serial.println(AP_PASSWORD);

  Serial.print("IP Address: ");
  Serial.println(WiFi.softAPIP());

  server.on("/", HTTP_GET, handleRoot);
  server.on("/configure", HTTP_POST, handleConfigure);

  server.on(
    "/forget",
    HTTP_POST,
    handleForget
  );

  server.begin();

  Serial.println("Provisioning server started.");
}

void handleProvisioning() {
  server.handleClient();
}

void handleForget()
{
  clearCredentials();

  server.send(
    200,
    "application/json",
    R"({"success":true})"
  );


  delay(1000);

  ESP.restart();
}
