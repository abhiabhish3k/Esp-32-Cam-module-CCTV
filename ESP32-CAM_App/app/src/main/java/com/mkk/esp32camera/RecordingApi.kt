package com.mkk.esp32camera

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

data class RecordingStatus(
    val sdReady: Boolean,
    val recording: Boolean,
    val state: String,
    val frames: Int,
    val fps: Int,
    val file: String,
    val error: String
)

class RecordingApi(private val ip: String) {

    fun start(onResult: (Boolean, String) -> Unit) = request("/record/start", onResult)

    fun stop(onResult: (Boolean, String) -> Unit) = request("/record/stop", onResult)

    fun status(onResult: (RecordingStatus?) -> Unit) {
        thread(name = "record-status-request") {
            var result: RecordingStatus? = null
            var connection: HttpURLConnection? = null

            try {
                connection = (URL("http://$ip/record/status").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3000
                    readTimeout = 3000
                    useCaches = false
                }

                if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    result = RecordingStatus(
                        sdReady = json.optBoolean("sdReady", false),
                        recording = json.optBoolean("recording", false),
                        state = json.optString("state", "unknown"),
                        frames = json.optInt("frames", 0),
                        fps = json.optInt("fps", 5),
                        file = json.optString("file", ""),
                        error = json.optString("error", "")
                    )
                }
            } catch (_: Exception) {
                result = null
            } finally {
                connection?.disconnect()
            }

            onResult(result)
        }
    }

    private fun request(path: String, onResult: (Boolean, String) -> Unit) {
        thread(name = "record-command") {
            var connection: HttpURLConnection? = null
            var success = false
            var message = "Could not contact camera."

            try {
                connection = (URL("http://$ip$path").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 4000
                    readTimeout = 4000
                    useCaches = false
                }

                val responseCode = connection.responseCode
                val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                success = responseCode in 200..299
                message = try {
                    val error = JSONObject(body).optString("error", "")
                    error.takeIf { it.isNotBlank() }
                        ?: if (success) "Command accepted." else "Camera rejected the command."
                } catch (_: Exception) {
                    if (success) "Command accepted." else "Camera returned HTTP $responseCode."
                }
            } catch (_: Exception) {
                message = "Could not contact camera. Check the Wi-Fi connection."
            } finally {
                connection?.disconnect()
            }

            onResult(success, message)
        }
    }
}
