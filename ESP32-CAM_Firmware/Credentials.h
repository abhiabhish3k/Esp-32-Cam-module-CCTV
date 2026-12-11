#ifndef CREDENTIALS_H
#define CREDENTIALS_H

#include <Arduino.h>

struct WiFiCredentials {
  String ssid;
  String password;
};

bool saveCredentials(const String &ssid, const String &password);
bool loadCredentials(WiFiCredentials &credentials);
bool clearCredentials();
bool hasCredentials();

#endif