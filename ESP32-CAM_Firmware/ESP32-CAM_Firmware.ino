#include "CameraConfig.h"
#include "WiFiManager.h"
#include "Provisioning.h"
#include "CameraServer.h"
#include "Credentials.h"
#include "Recording.h"

bool provisioningMode = false;

void setup() {
  Serial.begin(115200);

  delay(1000);

  Serial.println();
  Serial.println("--------------------------------");
  Serial.println("ESP32 Camera Starting");
  Serial.println("--------------------------------");


  // The camera is the core of this project, so a failed init halts here
  // rather than running a device with no working camera.
  if (!initializeCamera()) {
    Serial.println("Camera initialization failed.");

    while (true) {
      delay(1000);
    }
  }


  // The ESP32-CAM microSD slot uses GPIO14 and GPIO15 in 1-bit mode.
  // The optional I2S microphone is intentionally disabled in this build.
  initializeRecordingStorage();


  if (!initializeWiFi()) {

    provisioningMode = true;

    Serial.println("Entering setup mode...");

    startProvisioning();

  } else {

    provisioningMode = false;

    Serial.println("Entering normal mode...");

    startCameraServer();

  }

  Serial.println("Setup complete.");
}


void loop() {

  if (provisioningMode) {

    handleProvisioning();

  } else {

    // Nothing needed here.
    // esp_http_server runs independently.

    delay(1000);

  }

}