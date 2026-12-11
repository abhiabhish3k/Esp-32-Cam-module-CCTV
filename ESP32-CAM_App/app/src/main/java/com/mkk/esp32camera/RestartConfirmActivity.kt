package com.mkk.esp32camera

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException


class RestartConfirmActivity : AppCompatActivity() {

    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_restart_confirm)

        val restartConfirmRoot =
            findViewById<View>(R.id.restartConfirmRoot)

        val basePaddingLeft = restartConfirmRoot.paddingLeft
        val basePaddingTop = restartConfirmRoot.paddingTop
        val basePaddingRight = restartConfirmRoot.paddingRight
        val basePaddingBottom = restartConfirmRoot.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(restartConfirmRoot) { view, insets ->

            val systemBars =
                insets.getInsets(WindowInsetsCompat.Type.systemBars())

            view.updatePadding(
                left = basePaddingLeft + systemBars.left,
                top = basePaddingTop + systemBars.top,
                right = basePaddingRight + systemBars.right,
                bottom = basePaddingBottom + systemBars.bottom
            )

            insets
        }

        val backButton =
            findViewById<View>(R.id.cancelRestartBackButton)

        val cancelButton =
            findViewById<View>(R.id.cancelRestartButton)

        val confirmButton =
            findViewById<View>(R.id.confirmRestartButton)

        backButton.setOnClickListener { finish() }
        cancelButton.setOnClickListener { finish() }

        val prefs =
            getSharedPreferences("camera", Context.MODE_PRIVATE)

        val cameraIp =
            prefs.getString("ip", "") ?: ""

        confirmButton.setOnClickListener {

            val request = Request.Builder()
                .url("http://$cameraIp/restart")
                .post("".toRequestBody())
                .build()

            client.newCall(request)
                .enqueue(object : okhttp3.Callback {

                    override fun onFailure(call: okhttp3.Call, e: IOException) {

                        // The ESP32 sends its response, waits briefly, then reboots -
                        // a full reboot kills the connection abruptly without a clean
                        // close, which surfaces here as a reset/truncated-stream error
                        // rather than a clean response. That's actually the expected
                        // signature of a successful restart, not a real failure, so
                        // it shouldn't be reported as one.
                        val message = e.message ?: ""

                        val looksLikeSuccessfulRestart =
                            message.contains("reset", ignoreCase = true) ||
                            message.contains("end of stream", ignoreCase = true)

                        runOnUiThread {

                            if (looksLikeSuccessfulRestart) {

                                Toast.makeText(
                                    this@RestartConfirmActivity,
                                    "Camera restarting",
                                    Toast.LENGTH_LONG
                                ).show()

                            } else {

                                Toast.makeText(
                                    this@RestartConfirmActivity,
                                    "Could not reach camera: ${e.message}",
                                    Toast.LENGTH_LONG
                                ).show()

                            }

                            finish()

                        }

                    }

                    override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {

                        runOnUiThread {

                            Toast.makeText(
                                this@RestartConfirmActivity,
                                "Camera restarting",
                                Toast.LENGTH_LONG
                            ).show()

                            finish()

                        }

                    }

                })

        }

    }

}
