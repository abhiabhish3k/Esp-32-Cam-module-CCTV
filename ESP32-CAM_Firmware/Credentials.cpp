#include "Credentials.h"

#include <Preferences.h>

Preferences preferences;

bool saveCredentials(const String &ssid, const String &password) {
  preferences.begin("wifi", false);

  preferences.putString("ssid", ssid);
  preferences.putString("password", password);

  preferences.end();

  return true;
}

bool loadCredentials(WiFiCredentials &credentials) {
  preferences.begin("wifi", true);

  credentials.ssid = preferences.getString("ssid", "");
  credentials.password = preferences.getString("password", "");

  preferences.end();

  return credentials.ssid.length() > 0;
}

bool clearCredentials() {
  preferences.begin("wifi", false);

  preferences.clear();

  preferences.end();

  return true;
}

bool hasCredentials() {
  preferences.begin("wifi", true);

  String ssid = preferences.getString("ssid", "");

  preferences.end();

  return ssid.length() > 0;
}