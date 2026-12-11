# ESP32-CAM Monitor

A local-network camera monitor built on an ESP32-CAM: live video streaming and microSD recording controlled from a companion Android app, with no internet connection or cloud service involved. Everything runs over your own Wi-Fi.

## Features

- **Live video** — MJPEG stream from the onboard camera, viewable full-screen in landscape
- **microSD video recording** — Start/Stop controls in the Android app save AVI files directly to the camera's microSD card
- **Auto-discovery** — the app finds the camera on your network via mDNS (no manual IP entry)
- **Camera controls** — brightness, contrast, saturation, gamma, mirror/flip, and resolution, adjustable live from the app
- **LED control** — momentary push-button in the app for the onboard flash LED
- **Guided Wi-Fi setup** — first boot creates a temporary Wi-Fi hotspot; the app walks you through connecting the camera to your home network, no serial cable required after that
- **Auto-reconnect** — the app recovers automatically if the stream drops

## Hardware

- ESP32-CAM (AI-Thinker board, OV3660 sensor)
- microSD card, FAT32 formatted (32GB High Endurance recommended)
- ESP32-CAM-MB programmer shield (recommended — adds USB and auto-reset, no manual boot-mode jumper needed)

The camera itself uses the AI-Thinker board's standard pin mapping and needs no extra wiring. The onboard flash LED (GPIO4) is already wired on the board — no external wiring needed for LED control.

### microSD and microphone pin use

The firmware mounts the card with `SD_MMC` in 1-bit mode. On the original ESP32 this uses GPIO14 (CLK), GPIO15 (CMD) and GPIO2 (D0). The optional I2S microphone from the original project also used GPIO14 and GPIO15, so microphone initialization and the audio stream are disabled in this recording build. Do not connect the microphone while using SD recording.

Use a genuine microSDHC card formatted as FAT32. The firmware does not automatically format cards. Recordings are stored in `/REC` as MJPEG-in-AVI files at a target 5 frames per second. QVGA is the default resolution for stable simultaneous streaming and recording on the OV3660/original ESP32; higher resolutions remain selectable but should be tested for dropped frames. Long recordings are split into sequential AVI files so each file remains manageable.

## Enclosure

Use an enclosure that leaves ventilation around the ESP32-CAM module and does not obstruct the microSD slot. The OV3660 module can run hot; avoid enclosing it tightly without a heat-dissipation path.

## Firmware

Located in [`ESP32-CAM_Firmware`](ESP32-CAM_Firmware).

1. Install the [ESP32 board package](https://github.com/espressif/arduino-esp32) in the Arduino IDE (Boards Manager → search "esp32" → install). No additional libraries are required — camera, SD_MMC, mDNS, and Wi-Fi support ship with the ESP32 board package.
2. Select board **AI Thinker ESP32-CAM** and enable PSRAM.
3. Remove the microSD card while flashing (GPIO2 is used by SD_MMC and is also an ESP32 boot-strapping pin).
4. Open `ESP32-CAM_Firmware.ino` and flash it over USB (via the ESP32-CAM-MB shield, or manually wiring GPIO0 to GND during flashing if using a bare board).
5. Power off, insert a FAT32-formatted microSD card, then power on. Open the Serial Monitor at 115200 baud; the log should say `microSD ready`.
6. Open the Android app, connect to the camera, then use **Start Recording** and **Stop Recording**. Files are saved to `/REC` on the card. Stop recording before removing power so the AVI index and file headers can be finalized.

## Android App

Located in [`ESP32-CAM_App`](ESP32-CAM_App). Open the folder in Android Studio and run it, or grab the latest APK from the [Releases](../../releases) page.

### First-time setup

1. Power on the ESP32-CAM. On first boot (or after a "Forget Wi-Fi"), it starts its own Wi-Fi hotspot named `ESP32CAM_SETUP` (password `esp32setup`).
2. Open the app and tap **Setup ESP32 Camera** — it walks you through connecting your phone to that hotspot and entering your home Wi-Fi credentials.
3. The camera reboots, joins your home network, and the app auto-discovers it from then on.

## License

MIT — see [LICENSE](LICENSE).
