# Build and test the SD-recording version

This version is tailored to the AI-Thinker ESP32-CAM with the OV3660 sensor. It keeps the local MJPEG stream and adds manual AVI recording to the microSD card.

## Hardware requirements

- AI-Thinker ESP32-CAM with OV3660 and working PSRAM
- Genuine microSDHC card, 32GB recommended, FAT32 formatted
- Stable 5V supply capable of handling camera and Wi-Fi current peaks
- ESP32-CAM-MB USB programmer or USB-to-serial adapter

The optional I2S microphone has been removed from this build. SD_MMC 1-bit mode uses GPIO14, GPIO15 and GPIO2; do not connect the microphone to those pins while using SD recording.

## Flash the firmware

1. Install the Espressif ESP32 Arduino board package (3.x recommended) in Arduino IDE.
2. Select **AI Thinker ESP32-CAM** and enable PSRAM in the board options, where available.
3. Remove the microSD card before uploading. GPIO2 is shared with the SD interface and is an ESP32 boot-strapping pin.
4. Open `ESP32-CAM_Firmware/ESP32-CAM_Firmware.ino` and upload it.
5. Power the board off, insert the FAT32 card, then power it on again.
6. Open Serial Monitor at 115200 baud. Look for `microSD ready`. If mounting fails, the live camera can still start, but the app will report that no SD card is available.

No external Arduino library is needed for SD_MMC or the camera when using the Espressif Arduino board package.

## Build the Android app

1. Open the `ESP32-CAM_App` folder in Android Studio.
2. Allow Gradle to sync and download the Android Gradle Plugin and Android dependencies.
3. Choose **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. Install the generated debug APK on the Android phone.

The Android source has been updated, but an APK is not included in this archive.

## Test recording

1. Put the phone and camera on the same 2.4GHz Wi-Fi network.
2. Open the app and connect to the camera.
3. Start with **QVGA 320x240** in Camera Settings. This is the default for this OV3660/original ESP32 combination.
4. Confirm the app reports that the SD card is ready.
5. Tap **Start Recording**, leave it for 10–20 seconds, then tap **Stop Recording**.
6. Wait until the app reports the saved AVI filename. Do not remove power before the stop/finalization step completes.
7. Power off the camera, remove the card and open the `/REC` folder on a computer. Play the `.AVI` file in VLC.

Recordings are Motion-JPEG AVI files at a target 5 frames per second. The firmware rotates to a new numbered AVI file when a segment reaches its frame-index or file-size limit. The phone app only controls recording; it does not receive or store the video. The files remain on the camera's microSD card.

## Troubleshooting

- **No SD card detected:** confirm FAT32 formatting, reseat the card, and check the serial log. The firmware does not format cards automatically.
- **Stream stutters or recording drops frames:** keep QVGA selected first. Test VGA only after QVGA recording is stable.
- **Camera reports FB-OVF:** use the default QVGA setting and a stable 5V supply. Avoid running the OV3660 at high resolution while recording and streaming concurrently.
- **Firmware upload fails:** remove the microSD card before entering download mode and uploading.
- **File will not play:** use the app's Stop Recording button and wait for the saved-file status before powering down. An abrupt power cut can leave the AVI header/index unfinished.
