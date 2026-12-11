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


class ForgetWifiConfirmActivity : AppCompatActivity() {

    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_forget_wifi_confirm)

        val forgetConfirmRoot =
            findViewById<View>(R.id.forgetConfirmRoot)

        val basePaddingLeft = forgetConfirmRoot.paddingLeft
        val basePaddingTop = forgetConfirmRoot.paddingTop
        val basePaddingRight = forgetConfirmRoot.paddingRight
        val basePaddingBottom = forgetConfirmRoot.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(forgetConfirmRoot) { view, insets ->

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
            findViewById<View>(R.id.cancelForgetBackButton)

        val cancelButton =
            findViewById<View>(R.id.cancelForgetButton)

        val confirmButton =
            findViewById<View>(R.id.confirmForgetButton)

        backButton.setOnClickListener { finish() }
        cancelButton.setOnClickListener { finish() }

        val prefs =
            getSharedPreferences("camera", Context.MODE_PRIVATE)

        val cameraIp =
            prefs.getString("ip", "") ?: ""

        confirmButton.setOnClickListener {

            val request = Request.Builder()
                .url("http://$cameraIp/forget")
                .post("".toRequestBody())
                .build()

            client.newCall(request)
                .enqueue(object : okhttp3.Callback {

                    override fun onFailure(call: okhttp3.Call, e: IOException) {

                        runOnUiThread {

                            Toast.makeText(
                                this@ForgetWifiConfirmActivity,
                                "Could not reach camera: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()

                            finish()

                        }

                    }

                    override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {

                        runOnUiThread {

                            Toast.makeText(
                                this@ForgetWifiConfirmActivity,
                                "Camera Wi-Fi forgotten",
                                Toast.LENGTH_LONG
                            ).show()

                            finish()

                        }

                    }

                })

        }

    }

}
