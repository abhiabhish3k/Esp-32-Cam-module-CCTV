#ifndef CAMERA_CONFIG_H
#define CAMERA_CONFIG_H

#include "esp_camera.h"

bool initializeCamera();

camera_fb_t *captureImage();

void releaseImage(camera_fb_t *frameBuffer);

#endif