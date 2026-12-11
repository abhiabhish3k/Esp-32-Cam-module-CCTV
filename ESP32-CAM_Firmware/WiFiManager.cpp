#include "WiFiManager.h"
#include "Credentials.h"

#include <WiFi.h>
#include <ESPmDNS.h>


const unsigned long WIFI_TIMEOUT = 20000;


bool initializeWiFi() {
  WiFiCredentials credentials;

  if (!loadCredentials(credentials)) {
    Serial.println("No Wi-Fi credentials found.");
    return false;
  }

  Serial.println("Stored Wi-Fi credentials found.");

  Serial.print("Connecting to: ");
  Serial.println(credentials.ssid);


  WiFi.mode(WIFI_STA);

  WiFi.begin(
    credentials.ssid.c_str(),
    credentials.password.c_str()
  );

  // Wi-Fi modem sleep saves power but delays incoming packets, which hurts
  // both streaming latency and mDNS responsiveness - this server should
  // always be ready to answer immediately.
  WiFi.setSleep(false);


  unsigned long startTime = millis();


  while (WiFi.status() != WL_CONNECTED) {

    delay(500);

    Serial.print(".");


    if (millis() - startTime > WIFI_TIMEOUT) {

      Serial.println();
      Serial.println("Wi-Fi connection timeout.");

      WiFi.disconnect();

      return false;
    }
  }


  Serial.println();

  Serial.println("Wi-Fi connected!");

  Serial.print("IP Address: ");
  Serial.println(WiFi.localIP());

  if (MDNS.begin("esp32cam")) {
    Serial.println("mDNS responder started");
    Serial.println("Hostname: esp32cam.local");
    MDNS.addService("http", "tcp", 80);
    // Android can't resolve "esp32cam.local" directly (no OS-level mDNS
    // resolver), so the app browses for this service type instead.
    MDNS.addService("esp32cam", "tcp", 80);
  } else {
    Serial.println("Failed to start mDNS");
  }


  return true;
}