#ifndef RECORDING_H
#define RECORDING_H

#include <Arduino.h>

// Mount the AI-Thinker ESP32-CAM microSD slot using SD_MMC 1-bit mode.
// This mode uses GPIO14, GPIO15 and GPIO2; the optional I2S microphone
// must therefore remain disabled while the SD card is in use.
bool initializeRecordingStorage();

// Start/stop manual AVI recording to the microSD card.
bool startRecording(String &errorMessage);
void stopRecording();

// JSON state consumed by the Android app's recording controls.
String getRecordingStatusJson();

#endif
