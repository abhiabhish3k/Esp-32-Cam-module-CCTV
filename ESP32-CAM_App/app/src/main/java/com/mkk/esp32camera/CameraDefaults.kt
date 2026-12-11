package com.mkk.esp32camera

import android.content.Context

// Shared between MainActivity (which applies these on connect) and
// DefaultSettingsActivity (which lets the user edit them), so both stay
// in sync on keys, fallback values, and the resolution index -> framesize mapping.
object CameraDefaults {

    private const val PREFS_NAME = "camera_defaults"

    val RESOLUTIONS = arrayOf(
        "QQVGA 160x120",
        "QVGA 320x240",
        "VGA 640x480",
        "SVGA 800x600"
    )

    fun framesizeForIndex(index: Int): Int = when (index) {
        0 -> 0   // QQVGA
        1 -> 5   // QVGA
        2 -> 8   // VGA
        else -> 9 // SVGA
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getGma(context: Context) =
        prefs(context).getBoolean("gma", true)

    fun getHmirror(context: Context) =
        prefs(context).getBoolean("hmirror", false)

    fun getVflip(context: Context) =
        prefs(context).getBoolean("vflip", true)

    fun getBrightness(context: Context) =
        prefs(context).getInt("brightness", 2)

    fun getContrast(context: Context) =
        prefs(context).getInt("contrast", 2)

    fun getSaturation(context: Context) =
        prefs(context).getInt("saturation", 2)

    // Default to QVGA on the OV3660 ESP32-CAM to keep live streaming and
    // concurrent SD-card recording stable. VGA/SVGA remain selectable.
    fun getResolutionIndex(context: Context) =
        prefs(context).getInt("resolution", 1)

    fun getShowLedButton(context: Context) =
        prefs(context).getBoolean("show_led_button", true)

    fun setGma(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("gma", value).apply()

    fun setHmirror(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("hmirror", value).apply()

    fun setVflip(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("vflip", value).apply()

    fun setBrightness(context: Context, value: Int) =
        prefs(context).edit().putInt("brightness", value).apply()

    fun setContrast(context: Context, value: Int) =
        prefs(context).edit().putInt("contrast", value).apply()

    fun setSaturation(context: Context, value: Int) =
        prefs(context).edit().putInt("saturation", value).apply()

    fun setResolutionIndex(context: Context, value: Int) =
        prefs(context).edit().putInt("resolution", value).apply()

    fun setShowLedButton(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean("show_led_button", value).apply()

}
