package com.mkk.esp32camera

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding


class DefaultSettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_default_settings)

        val defaultSettingsRoot =
            findViewById<View>(R.id.defaultSettingsRoot)

        val basePaddingLeft = defaultSettingsRoot.paddingLeft
        val basePaddingTop = defaultSettingsRoot.paddingTop
        val basePaddingRight = defaultSettingsRoot.paddingRight
        val basePaddingBottom = defaultSettingsRoot.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(defaultSettingsRoot) { view, insets ->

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

        findViewById<View>(R.id.backButton).setOnClickListener { finish() }

        val gmaSwitch = findViewById<Switch>(R.id.gmaSwitch)
        val hmirrorSwitch = findViewById<Switch>(R.id.hmirrorSwitch)
        val vflipSwitch = findViewById<Switch>(R.id.vflipSwitch)
        val brightnessSlider = findViewById<SeekBar>(R.id.brightnessSlider)
        val contrastSlider = findViewById<SeekBar>(R.id.contrastSlider)
        val saturationSlider = findViewById<SeekBar>(R.id.saturationSlider)
        val resolutionSpinner = findViewById<Spinner>(R.id.resolutionSpinner)
        val showLedButtonSwitch = findViewById<Switch>(R.id.showLedButtonSwitch)

        gmaSwitch.isChecked = CameraDefaults.getGma(this)
        hmirrorSwitch.isChecked = CameraDefaults.getHmirror(this)
        vflipSwitch.isChecked = CameraDefaults.getVflip(this)
        brightnessSlider.progress = CameraDefaults.getBrightness(this)
        contrastSlider.progress = CameraDefaults.getContrast(this)
        saturationSlider.progress = CameraDefaults.getSaturation(this)
        showLedButtonSwitch.isChecked = CameraDefaults.getShowLedButton(this)

        resolutionSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            CameraDefaults.RESOLUTIONS
        )

        resolutionSpinner.setSelection(CameraDefaults.getResolutionIndex(this))

        gmaSwitch.setOnCheckedChangeListener { _, checked ->
            CameraDefaults.setGma(this, checked)
        }

        hmirrorSwitch.setOnCheckedChangeListener { _, checked ->
            CameraDefaults.setHmirror(this, checked)
        }

        vflipSwitch.setOnCheckedChangeListener { _, checked ->
            CameraDefaults.setVflip(this, checked)
        }

        brightnessSlider.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {

                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) CameraDefaults.setBrightness(this@DefaultSettingsActivity, progress)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            }
        )

        contrastSlider.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {

                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) CameraDefaults.setContrast(this@DefaultSettingsActivity, progress)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            }
        )

        saturationSlider.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {

                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) CameraDefaults.setSaturation(this@DefaultSettingsActivity, progress)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            }
        )

        resolutionSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {

            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                CameraDefaults.setResolutionIndex(this@DefaultSettingsActivity, position)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        showLedButtonSwitch.setOnCheckedChangeListener { _, checked ->
            CameraDefaults.setShowLedButton(this, checked)
        }


    }

}
