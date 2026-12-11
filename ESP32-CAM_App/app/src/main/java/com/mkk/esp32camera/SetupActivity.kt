package com.mkk.esp32camera

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import okhttp3.*
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType


class SetupActivity : AppCompatActivity() {


    private lateinit var ssidEdit: EditText
    private lateinit var passwordEdit: EditText
    private lateinit var configureButton: TextView


    // The ESP32 tests the connection for up to 15s before responding, so
    // this needs a longer read timeout than OkHttp's 10s default.
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()



    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_setup)

        val setupRoot =
            findViewById<View>(R.id.setupRoot)

        val basePaddingLeft = setupRoot.paddingLeft
        val basePaddingTop = setupRoot.paddingTop
        val basePaddingRight = setupRoot.paddingRight
        val basePaddingBottom = setupRoot.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(setupRoot) { view, insets ->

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

        val setupBackButton =
            findViewById<View>(R.id.setupBackButton)

        setupBackButton.setOnClickListener {

            finish()

        }


        ssidEdit =
            findViewById(R.id.ssidEditText)


        passwordEdit =
            findViewById(R.id.passwordEditText)


        configureButton =
            findViewById(R.id.configureButton)



        configureButton.setOnClickListener {


            sendCredentials()

        }

    }



    private fun sendCredentials() {


        val ssid =
            ssidEdit.text.toString()


        val password =
            passwordEdit.text.toString()



        val json =
            JSONObject()


        json.put(
            "ssid",
            ssid
        )


        json.put(
            "password",
            password
        )



        val body =
            json.toString()
                .toRequestBody(
                    "application/json".toMediaType()
                )



        val request =
            Request.Builder()
                .url(
                    "http://192.168.4.1/configure"
                )
                .post(body)
                .build()


        // The ESP32 tests the connection before responding, so this can take
        // up to ~15 seconds - disable the button so it can't be tapped again
        // mid-attempt, and let the user know something is happening.
        configureButton.isEnabled = false
        configureButton.text = "Connecting..."


        client.newCall(request)
            .enqueue(
                object : Callback {


                    override fun onFailure(
                        call: Call,
                        e: IOException
                    ) {

                        runOnUiThread {

                            configureButton.isEnabled = true
                            configureButton.text = "Configure Camera"

                            Toast.makeText(
                                this@SetupActivity,
                                "Failed: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()

                        }

                    }



                    override fun onResponse(
                        call: Call,
                        response: Response
                    ) {

                        val responseBody =
                            response.body?.string() ?: ""

                        val success =
                            try {
                                JSONObject(responseBody).optBoolean("success", false)
                            } catch (e: Exception) {
                                false
                            }

                        val errorMessage =
                            try {
                                JSONObject(responseBody).optString("error", "Unknown error")
                            } catch (e: Exception) {
                                "Unknown error"
                            }


                        runOnUiThread {

                            configureButton.isEnabled = true
                            configureButton.text = "Configure Camera"

                            if (success) {

                                Toast.makeText(
                                    this@SetupActivity,
                                    "Camera configured!",
                                    Toast.LENGTH_LONG
                                ).show()

                            } else {

                                Toast.makeText(
                                    this@SetupActivity,
                                    errorMessage,
                                    Toast.LENGTH_LONG
                                ).show()

                            }

                        }


                    }

                }
            )

    }

}
