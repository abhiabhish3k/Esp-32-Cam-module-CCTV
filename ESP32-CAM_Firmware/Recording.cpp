#include "Recording.h"

#include <Arduino.h>
#include <FS.h>
#include <SD_MMC.h>
#include <esp_camera.h>
#include <esp_heap_caps.h>
#include <freertos/FreeRTOS.h>
#include <freertos/task.h>
#include <stdio.h>
#include <string.h>

// The original ESP32 has a small amount of internal RAM. Keep the AVI index
// in PSRAM when available and split recordings into manageable AVI segments.
static constexpr uint32_t RECORD_FPS = 5;
static constexpr uint32_t RECORD_INTERVAL_MS = 1000 / RECORD_FPS;
static constexpr uint32_t MAX_INDEX_ENTRIES = 6000;  // 20 minutes at 5 FPS
static constexpr uint32_t MAX_SEGMENT_BYTES = 1800UL * 1024UL * 1024UL;

struct AviIndexEntry {
  char chunkId[4];
  uint32_t flags;
  uint32_t offset;
  uint32_t size;
};

static_assert(sizeof(AviIndexEntry) == 16, "AVI index entries must be 16 bytes");

enum RecordingState : uint8_t {
  REC_UNAVAILABLE,
  REC_IDLE,
  REC_STARTING,
  REC_RECORDING,
  REC_STOPPING,
  REC_ERROR
};

static volatile RecordingState recordingState = REC_UNAVAILABLE;
static volatile bool stopRequested = false;
static volatile uint32_t recordedFrames = 0;
static bool sdReady = false;
static char currentFilePath[64] = "";
static char lastRecordingError[128] = "";
static uint16_t nextFileNumber = 1;
static portMUX_TYPE recordingMux = portMUX_INITIALIZER_UNLOCKED;

static bool writeFourCC(File &file, const char *value) {
  return file.write(reinterpret_cast<const uint8_t *>(value), 4) == 4;
}

static bool writeU16(File &file, uint16_t value) {
  uint8_t bytes[2] = {
    static_cast<uint8_t>(value & 0xFF),
    static_cast<uint8_t>((value >> 8) & 0xFF)
  };
  return file.write(bytes, sizeof(bytes)) == sizeof(bytes);
}

static bool writeU32(File &file, uint32_t value) {
  uint8_t bytes[4] = {
    static_cast<uint8_t>(value & 0xFF),
    static_cast<uint8_t>((value >> 8) & 0xFF),
    static_cast<uint8_t>((value >> 16) & 0xFF),
    static_cast<uint8_t>((value >> 24) & 0xFF)
  };
  return file.write(bytes, sizeof(bytes)) == sizeof(bytes);
}

static bool patchU32(File &file, uint32_t position, uint32_t value) {
  const uint32_t endPosition = file.position();
  if (!file.seek(position)) return false;
  const bool written = writeU32(file, value);
  const bool restored = file.seek(endPosition);
  return written && restored;
}

static void setRecordingState(RecordingState state) {
  portENTER_CRITICAL(&recordingMux);
  recordingState = state;
  portEXIT_CRITICAL(&recordingMux);
}

static void setRecordingError(const char *message) {
  portENTER_CRITICAL(&recordingMux);
  strncpy(lastRecordingError, message, sizeof(lastRecordingError) - 1);
  lastRecordingError[sizeof(lastRecordingError) - 1] = '\0';
  recordingState = REC_ERROR;
  portEXIT_CRITICAL(&recordingMux);
}

static bool shouldStopRecording() {
  bool stop;
  portENTER_CRITICAL(&recordingMux);
  stop = stopRequested;
  portEXIT_CRITICAL(&recordingMux);
  return stop;
}

static void setCurrentFilePath(const char *path) {
  portENTER_CRITICAL(&recordingMux);
  strncpy(currentFilePath, path, sizeof(currentFilePath) - 1);
  currentFilePath[sizeof(currentFilePath) - 1] = '\0';
  portEXIT_CRITICAL(&recordingMux);
}

static void incrementRecordedFrameCount() {
  portENTER_CRITICAL(&recordingMux);
  recordedFrames = recordedFrames + 1;
  portEXIT_CRITICAL(&recordingMux);
}

static bool getNextRecordingPath(char *path, size_t pathSize) {
  // FAT-compatible short file names also keep the directory manageable.
  for (uint16_t attempts = 0; attempts < 9999; ++attempts) {
    const uint16_t number = nextFileNumber;
    nextFileNumber = (nextFileNumber >= 9999) ? 1 : nextFileNumber + 1;
    snprintf(path, pathSize, "/REC/REC%04u.AVI", number);
    if (!SD_MMC.exists(path)) return true;
  }
  return false;
}

struct AviFile {
  File file;
  char path[64] = "";
  uint32_t width = 0;
  uint32_t height = 0;
  uint32_t frames = 0;
  uint32_t maxFrameBytes = 0;
  uint32_t riffSizePosition = 4;
  uint32_t avihFramesPosition = 0;
  uint32_t strhLengthPosition = 0;
  uint32_t moviSizePosition = 0;
  uint32_t moviDataStart = 0;
  uint32_t moviStart = 0;
  AviIndexEntry *index = nullptr;
  uint32_t indexCapacity = 0;
};

static bool allocateIndex(AviFile &avi) {
  const size_t preferredBytes = sizeof(AviIndexEntry) * MAX_INDEX_ENTRIES;
  avi.index = static_cast<AviIndexEntry *>(
    heap_caps_malloc(preferredBytes, MALLOC_CAP_SPIRAM | MALLOC_CAP_8BIT)
  );

  if (avi.index != nullptr) {
    avi.indexCapacity = MAX_INDEX_ENTRIES;
    return true;
  }

  // Fallback for boards without usable PSRAM. This creates shorter segments
  // rather than consuming too much internal heap needed by camera/networking.
  const uint32_t fallbackEntries = 1200;
  avi.index = static_cast<AviIndexEntry *>(
    heap_caps_malloc(sizeof(AviIndexEntry) * fallbackEntries, MALLOC_CAP_8BIT)
  );
  if (avi.index == nullptr) return false;
  avi.indexCapacity = fallbackEntries;
  return true;
}

static void releaseIndex(AviFile &avi) {
  if (avi.index != nullptr) {
    heap_caps_free(avi.index);
    avi.index = nullptr;
  }
  avi.indexCapacity = 0;
}

static bool startAviFile(AviFile &avi, uint32_t width, uint32_t height) {
  char path[64];
  if (!getNextRecordingPath(path, sizeof(path))) return false;

  File file = SD_MMC.open(path, FILE_WRITE);
  if (!file) return false;

  avi.file = file;
  strncpy(avi.path, path, sizeof(avi.path) - 1);
  avi.path[sizeof(avi.path) - 1] = '\0';
  avi.width = width;
  avi.height = height;
  avi.frames = 0;
  avi.maxFrameBytes = 0;

  bool ok = true;

  // RIFF AVI header.
  ok = ok && writeFourCC(avi.file, "RIFF");
  avi.riffSizePosition = avi.file.position();
  ok = ok && writeU32(avi.file, 0);
  ok = ok && writeFourCC(avi.file, "AVI ");

  // LIST hdrl.
  ok = ok && writeFourCC(avi.file, "LIST");
  const uint32_t hdrlSizePosition = avi.file.position();
  ok = ok && writeU32(avi.file, 0);
  ok = ok && writeFourCC(avi.file, "hdrl");

  // Main AVI header (56 bytes).
  ok = ok && writeFourCC(avi.file, "avih");
  ok = ok && writeU32(avi.file, 56);
  ok = ok && writeU32(avi.file, 1000000UL / RECORD_FPS); // microseconds/frame
  ok = ok && writeU32(avi.file, 0);                     // max bytes/second
  ok = ok && writeU32(avi.file, 0);                     // padding granularity
  ok = ok && writeU32(avi.file, 0x10);                  // AVIF_HASINDEX
  avi.avihFramesPosition = avi.file.position();
  ok = ok && writeU32(avi.file, 0);                     // total frames
  ok = ok && writeU32(avi.file, 0);                     // initial frames
  ok = ok && writeU32(avi.file, 1);                     // streams
  ok = ok && writeU32(avi.file, width * height);        // suggested buffer size
  ok = ok && writeU32(avi.file, width);
  ok = ok && writeU32(avi.file, height);
  for (int i = 0; i < 4; ++i) ok = ok && writeU32(avi.file, 0);

  // LIST strl.
  ok = ok && writeFourCC(avi.file, "LIST");
  const uint32_t strlSizePosition = avi.file.position();
  ok = ok && writeU32(avi.file, 0);
  ok = ok && writeFourCC(avi.file, "strl");

  // Video stream header (56 bytes).
  ok = ok && writeFourCC(avi.file, "strh");
  ok = ok && writeU32(avi.file, 56);
  ok = ok && writeFourCC(avi.file, "vids");
  ok = ok && writeFourCC(avi.file, "MJPG");
  ok = ok && writeU32(avi.file, 0);          // flags
  ok = ok && writeU16(avi.file, 0);          // priority
  ok = ok && writeU16(avi.file, 0);          // language
  ok = ok && writeU32(avi.file, 0);          // initial frames
  ok = ok && writeU32(avi.file, 1);          // scale
  ok = ok && writeU32(avi.file, RECORD_FPS);// rate
  ok = ok && writeU32(avi.file, 0);          // start
  avi.strhLengthPosition = avi.file.position();
  ok = ok && writeU32(avi.file, 0);          // length
  ok = ok && writeU32(avi.file, width * height);
  ok = ok && writeU32(avi.file, 0xFFFFFFFF);
  ok = ok && writeU32(avi.file, 0);
  ok = ok && writeU16(avi.file, 0);
  ok = ok && writeU16(avi.file, 0);
  ok = ok && writeU16(avi.file, static_cast<uint16_t>(width));
  ok = ok && writeU16(avi.file, static_cast<uint16_t>(height));

  // Bitmap information header: Motion JPEG.
  ok = ok && writeFourCC(avi.file, "strf");
  ok = ok && writeU32(avi.file, 40);
  ok = ok && writeU32(avi.file, 40);
  ok = ok && writeU32(avi.file, width);
  ok = ok && writeU32(avi.file, height);
  ok = ok && writeU16(avi.file, 1);
  ok = ok && writeU16(avi.file, 24);
  ok = ok && writeFourCC(avi.file, "MJPG");
  ok = ok && writeU32(avi.file, width * height * 3);
  ok = ok && writeU32(avi.file, 0);
  ok = ok && writeU32(avi.file, 0);
  ok = ok && writeU32(avi.file, 0);
  ok = ok && writeU32(avi.file, 0);

  const uint32_t strlEnd = avi.file.position();
  ok = ok && patchU32(avi.file, strlSizePosition, strlEnd - (strlSizePosition + 4));

  const uint32_t hdrlEnd = avi.file.position();
  ok = ok && patchU32(avi.file, hdrlSizePosition, hdrlEnd - (hdrlSizePosition + 4));

  // LIST movi starts here. Index offsets are relative to the first byte after
  // the 'movi' FOURCC, as required by the AVI idx1 chunk.
  ok = ok && writeFourCC(avi.file, "LIST");
  avi.moviSizePosition = avi.file.position();
  ok = ok && writeU32(avi.file, 0);
  ok = ok && writeFourCC(avi.file, "movi");
  avi.moviStart = avi.moviSizePosition - 4;
  avi.moviDataStart = avi.file.position();

  if (!ok) {
    avi.file.close();
    SD_MMC.remove(path);
    return false;
  }

  setCurrentFilePath(path);
  return true;
}

static bool writeAviFrame(AviFile &avi, const camera_fb_t *frame) {
  if (frame == nullptr || frame->format != PIXFORMAT_JPEG || frame->len == 0) return false;
  if (avi.frames >= avi.indexCapacity) return false;

  const uint32_t frameOffset = avi.file.position() - avi.moviDataStart;
  if (!writeFourCC(avi.file, "00dc")) return false;
  if (!writeU32(avi.file, frame->len)) return false;
  if (avi.file.write(frame->buf, frame->len) != frame->len) return false;
  if ((frame->len & 1U) != 0U && !avi.file.write(static_cast<uint8_t>(0))) return false;

  AviIndexEntry &entry = avi.index[avi.frames];
  memcpy(entry.chunkId, "00dc", 4);
  entry.flags = 0x10; // AVIIF_KEYFRAME: each JPEG frame is independently decodable.
  entry.offset = frameOffset;
  entry.size = frame->len;

  ++avi.frames;
  if (frame->len > avi.maxFrameBytes) avi.maxFrameBytes = frame->len;
  if ((avi.frames % 25U) == 0U) avi.file.flush();
  incrementRecordedFrameCount();
  return true;
}

static bool finishAviFile(AviFile &avi) {
  if (!avi.file) return false;

  const uint32_t moviEnd = avi.file.position();
  bool ok = true;

  // idx1 index follows the movi list.
  ok = ok && writeFourCC(avi.file, "idx1");
  ok = ok && writeU32(avi.file, avi.frames * sizeof(AviIndexEntry));
  for (uint32_t i = 0; ok && i < avi.frames; ++i) {
    ok = writeFourCC(avi.file, avi.index[i].chunkId);
    ok = ok && writeU32(avi.file, avi.index[i].flags);
    ok = ok && writeU32(avi.file, avi.index[i].offset);
    ok = ok && writeU32(avi.file, avi.index[i].size);
  }

  const uint32_t fileEnd = avi.file.position();
  ok = ok && patchU32(avi.file, avi.moviSizePosition, moviEnd - (avi.moviSizePosition + 4));
  ok = ok && patchU32(avi.file, avi.avihFramesPosition, avi.frames);
  ok = ok && patchU32(avi.file, avi.strhLengthPosition, avi.frames);
  ok = ok && patchU32(avi.file, avi.riffSizePosition, fileEnd - 8);

  avi.file.flush();
  avi.file.close();
  return ok;
}

static void recordingTask(void *parameter) {
  (void)parameter;

  AviFile avi;
  if (!allocateIndex(avi)) {
    setRecordingError("Not enough memory for AVI index. Check PSRAM.");
    vTaskDelete(nullptr);
    return;
  }

  setRecordingState(REC_STARTING);
  TickType_t lastFrameTick = xTaskGetTickCount();
  bool fileOpen = false;
  bool failed = false;

  while (!shouldStopRecording()) {
    vTaskDelayUntil(&lastFrameTick, pdMS_TO_TICKS(RECORD_INTERVAL_MS));
    if (shouldStopRecording()) break;

    camera_fb_t *frame = esp_camera_fb_get();
    if (frame == nullptr) {
      Serial.println("Recording: camera frame capture failed");
      continue;
    }

    if (frame->format != PIXFORMAT_JPEG || frame->len == 0) {
      esp_camera_fb_return(frame);
      continue;
    }

    // If the app changes resolution while recording, close the current AVI
    // cleanly and begin a new one with the new frame dimensions.
    if (fileOpen && (avi.width != frame->width || avi.height != frame->height)) {
      if (!finishAviFile(avi)) {
        esp_camera_fb_return(frame);
        failed = true;
        setRecordingError("Could not finalize AVI after resolution change.");
        break;
      }
      fileOpen = false;
    }

    if (!fileOpen) {
      if (!startAviFile(avi, frame->width, frame->height)) {
        esp_camera_fb_return(frame);
        failed = true;
        setRecordingError("Could not create AVI file. Check SD card space and format.");
        break;
      }
      fileOpen = true;
      setRecordingState(REC_RECORDING);
    }

    const bool frameWritten = writeAviFrame(avi, frame);
    esp_camera_fb_return(frame);

    if (!frameWritten) {
      // A full segment index or a nearly full AVI file starts a fresh segment.
      if (avi.frames >= avi.indexCapacity || avi.file.size() >= MAX_SEGMENT_BYTES) {
        if (!finishAviFile(avi)) {
          failed = true;
          setRecordingError("Could not finalize recording segment.");
          break;
        }
        fileOpen = false;
      } else {
        failed = true;
        setRecordingError("SD card write failed. Check the card and power supply.");
        break;
      }
    }

    if (fileOpen && avi.frames >= avi.indexCapacity) {
      if (!finishAviFile(avi)) {
        failed = true;
        setRecordingError("Could not finalize recording segment.");
        break;
      }
      fileOpen = false;
    }

    if (fileOpen && avi.file.size() >= MAX_SEGMENT_BYTES) {
      if (!finishAviFile(avi)) {
        failed = true;
        setRecordingError("Could not finalize recording segment.");
        break;
      }
      fileOpen = false;
    }
  }

  if (fileOpen) {
    if (!finishAviFile(avi) && !failed) {
      failed = true;
      setRecordingError("Recording stopped, but AVI finalization failed.");
    }
  }

  releaseIndex(avi);

  portENTER_CRITICAL(&recordingMux);
  stopRequested = false;
  if (!failed) recordingState = REC_IDLE;
  portEXIT_CRITICAL(&recordingMux);

  Serial.println(failed ? "Recording ended with an error." : "Recording stopped and AVI saved.");
  vTaskDelete(nullptr);
}

bool initializeRecordingStorage() {
  Serial.println("Initializing microSD card in 1-bit SD_MMC mode...");

  // Do not auto-format a customer's card if mounting fails.
  if (!SD_MMC.begin("/sdcard", true, false)) {
    Serial.println("microSD mount failed. Live viewing will remain available.");
    sdReady = false;
    setRecordingState(REC_UNAVAILABLE);
    return false;
  }

  if (SD_MMC.cardType() == CARD_NONE) {
    Serial.println("No microSD card detected.");
    SD_MMC.end();
    sdReady = false;
    setRecordingState(REC_UNAVAILABLE);
    return false;
  }

  if (!SD_MMC.exists("/REC") && !SD_MMC.mkdir("/REC")) {
    Serial.println("Could not create /REC folder on microSD card.");
    SD_MMC.end();
    sdReady = false;
    setRecordingState(REC_UNAVAILABLE);
    return false;
  }

  sdReady = true;
  setRecordingState(REC_IDLE);
  lastRecordingError[0] = '\0';

  Serial.printf("microSD ready. Card size: %llu MB\n", SD_MMC.cardSize() / (1024ULL * 1024ULL));
  return true;
}

bool startRecording(String &errorMessage) {
  if (!sdReady) {
    errorMessage = "No microSD card is ready.";
    return false;
  }

  portENTER_CRITICAL(&recordingMux);
  const RecordingState currentState = recordingState;
  if (currentState == REC_STARTING || currentState == REC_RECORDING || currentState == REC_STOPPING) {
    portEXIT_CRITICAL(&recordingMux);
    errorMessage = "Recording is already active.";
    return false;
  }
  stopRequested = false;
  recordedFrames = 0;
  lastRecordingError[0] = '\0';
  recordingState = REC_STARTING;
  portEXIT_CRITICAL(&recordingMux);

  BaseType_t result = xTaskCreatePinnedToCore(
    recordingTask,
    "sd_video_record",
    8192,
    nullptr,
    1,
    nullptr,
    1
  );

  if (result != pdPASS) {
    setRecordingError("Could not start recording task. Free memory is too low.");
    errorMessage = "Could not start recording task.";
    return false;
  }

  errorMessage = "Recording is starting.";
  return true;
}

void stopRecording() {
  portENTER_CRITICAL(&recordingMux);
  if (recordingState == REC_STARTING || recordingState == REC_RECORDING) {
    stopRequested = true;
    recordingState = REC_STOPPING;
  }
  portEXIT_CRITICAL(&recordingMux);
}

String getRecordingStatusJson() {
  RecordingState state;
  bool stop;
  uint32_t frames;
  char path[sizeof(currentFilePath)];
  char error[sizeof(lastRecordingError)];

  portENTER_CRITICAL(&recordingMux);
  state = recordingState;
  stop = stopRequested;
  frames = recordedFrames;
  strncpy(path, currentFilePath, sizeof(path) - 1);
  path[sizeof(path) - 1] = '\0';
  strncpy(error, lastRecordingError, sizeof(error) - 1);
  error[sizeof(error) - 1] = '\0';
  portEXIT_CRITICAL(&recordingMux);

  const char *stateText = "unavailable";
  switch (state) {
    case REC_IDLE: stateText = "idle"; break;
    case REC_STARTING: stateText = "starting"; break;
    case REC_RECORDING: stateText = "recording"; break;
    case REC_STOPPING: stateText = "stopping"; break;
    case REC_ERROR: stateText = "error"; break;
    default: stateText = "unavailable"; break;
  }

  const bool active = state == REC_STARTING || state == REC_RECORDING || state == REC_STOPPING || stop;
  String json = "{";
  json += "\"sdReady\":";
  json += sdReady ? "true" : "false";
  json += ",\"recording\":";
  json += active ? "true" : "false";
  json += ",\"state\":\"";
  json += stateText;
  json += "\",\"frames\":";
  json += String(frames);
  json += ",\"fps\":";
  json += String(RECORD_FPS);
  json += ",\"file\":\"";
  json += path;
  json += "\",\"error\":\"";
  json += error;
  json += "\"}";
  return json;
}
