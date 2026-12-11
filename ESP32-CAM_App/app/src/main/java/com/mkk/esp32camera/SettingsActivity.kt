package com.mkk.esp32camera

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import android.content.Intent


class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val settingsRoot =
            findViewById<View>(R.id.settingsRoot)

        val basePaddingLeft = settingsRoot.paddingLeft
        val basePaddingTop = settingsRoot.paddingTop
        val basePaddingRight = settingsRoot.paddingRight
        val basePaddingBottom = settingsRoot.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(settingsRoot) { view, insets ->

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
            findViewById<View>(R.id.backButton)

        backButton.setOnClickListener {

            finish()

        }

        val setupButton =
            findViewById<View>(R.id.setupButton)

        val forgetButton =
            findViewById<View>(R.id.forgetWifiButton)

        val defaultSettingsButton =
            findViewById<View>(R.id.defaultSettingsButton)

        val restartButton =
            findViewById<View>(R.id.restartButton)

        setupButton.setOnClickListener {

            startActivity(
                Intent(
                    this,
                    SetupActivity::class.java
                )
            )

        }

        forgetButton.setOnClickListener {

            startActivity(
                Intent(
                    this,
                    ForgetWifiConfirmActivity::class.java
                )
            )

        }

        defaultSettingsButton.setOnClickListener {

            startActivity(
                Intent(
                    this,
                    DefaultSettingsActivity::class.java
                )
            )

        }

        restartButton.setOnClickListener {

            startActivity(
                Intent(
                    this,
                    RestartConfirmActivity::class.java
                )
            )

        }

    }

}
