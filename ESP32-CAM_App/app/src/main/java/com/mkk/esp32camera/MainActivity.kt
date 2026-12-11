package com.mkk.esp32camera

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ImageButton
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import android.widget.SeekBar
import android.widget.TextView
import android.view.MotionEvent
import android.content.Context
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.AdapterView
import android.view.View
import android.widget.LinearLayout
import android.content.Intent
import android.widget.Switch
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding


class MainActivity : AppCompatActivity() {


    private lateinit var cameraView: ImageView

    private lateinit var cameraController: CameraController

    private lateinit var cameraControl: CameraControl
    private lateinit var statusText: TextView
    private lateinit var wifiText: TextView
    private lateinit var fpsText: TextView

    private val wifiStatus =
        WifiStatus()

    private lateinit var discovery: CameraDiscovery

    private var currentIp: String? = null

    private var isFullscreen = false
    private var latestSystemBarsTop = 0
    private var latestSystemBarsBottom = 0

    private var hasConnectedOnce = false
    private var cameraApiReachable = false
    private var sdCardReady = false
    private var isRecording = false
    private var recordingApi: RecordingApi? = null

    private lateinit var recordStartButton: TextView
    private lateinit var recordStopButton: TextView
    private lateinit var recordingStatusText: TextView

    private val recordingStatusHandler = Handler(Looper.getMainLooper())
    private val recordingStatusPoll = object : Runnable {
        override fun run() {
            refreshRecordingStatus()
            recordingStatusHandler.postDelayed(this, 2500)
        }
    }

    private lateinit var gmaSwitch: Switch
    private lateinit var hmirrorSwitch: Switch
    private lateinit var vflipSwitch: Switch
    private lateinit var brightnessSlider: SeekBar
    private lateinit var contrastSlider: SeekBar
    private lateinit var saturationSlider: SeekBar
    private lateinit var resolutionSpinner: Spinner



    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_main)


        cameraController = CameraController()

        discovery = CameraDiscovery(this)


        val rootLayout =
            findViewById<View>(R.id.rootLayout)

        val controlsScroll =
            findViewById<View>(R.id.controlsScroll)

        val topBar =
            findViewById<View>(R.id.topBar)

        val basePaddingLeft = rootLayout.paddingLeft
        val basePaddingTop = rootLayout.paddingTop
        val basePaddingRight = rootLayout.paddingRight
        val basePaddingBottom = rootLayout.paddingBottom

        val extraBottomSpacingPx =
            (16 * resources.displayMetrics.density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { view, insets ->

            val systemBars =
                insets.getInsets(WindowInsetsCompat.Type.systemBars())

            latestSystemBarsTop = systemBars.top
            latestSystemBarsBottom = systemBars.bottom

            if (!isFullscreen) {

                view.updatePadding(
                    top = basePaddingTop + latestSystemBarsTop,
                    bottom = basePaddingBottom + latestSystemBarsBottom + extraBottomSpacingPx
                )

            }

            insets
        }

        val windowInsetsController =
            WindowCompat.getInsetsController(window, rootLayout)


        val prefs =
            getSharedPreferences(
                "camera",
                Context.MODE_PRIVATE
            )

        currentIp =
            prefs.getString(
                "ip",
                ""
            )?.takeIf { it.isNotBlank() }


        val connectButton =
            findViewById<TextView>(R.id.connectButton)

        recordStartButton = findViewById(R.id.recordStartButton)
        recordStopButton = findViewById(R.id.recordStopButton)
        recordingStatusText = findViewById(R.id.recordingStatusText)
        recordStartButton.setOnClickListener { startSdRecording() }
        recordStopButton.setOnClickListener { stopSdRecording() }


        val settingsButton =
            findViewById<ImageButton>(R.id.settingsButton)

        val ledButton =
            findViewById<ImageButton>(R.id.ledButton)

        gmaSwitch =
            findViewById(R.id.gmaSwitch)

        hmirrorSwitch =
            findViewById(R.id.hmirrorSwitch)

        vflipSwitch =
            findViewById(R.id.vflipSwitch)



        brightnessSlider =
            findViewById(R.id.brightnessSlider)


        contrastSlider =
            findViewById(R.id.contrastSlider)


        saturationSlider =
            findViewById(R.id.saturationSlider)

        resolutionSpinner =
            findViewById(R.id.resolutionSpinner)

        val cameraSettingsHeader =
            findViewById<TextView>(R.id.cameraSettingsHeader)

        val cameraSettingsContainer =
            findViewById<View>(R.id.cameraSettingsContainer)

        cameraSettingsHeader.setOnClickListener {

            val expanded =
                cameraSettingsContainer.visibility == View.VISIBLE

            cameraSettingsContainer.visibility =
                if (expanded) View.GONE else View.VISIBLE

            cameraSettingsHeader.text =
                if (expanded) "Camera Settings ▸" else "Camera Settings ▾"

        }


        cameraView =
            findViewById(R.id.cameraView)

        val cameraViewContainer =
            findViewById<View>(R.id.cameraViewContainer)

        val cameraViewOriginalTopMargin =
            (cameraViewContainer.layoutParams as LinearLayout.LayoutParams).topMargin

        cameraView.setOnClickListener {

            isFullscreen = !isFullscreen

            controlsScroll.visibility =
                if (isFullscreen) View.GONE else View.VISIBLE

            topBar.visibility =
                if (isFullscreen) View.GONE else View.VISIBLE

            val params =
                cameraViewContainer.layoutParams as LinearLayout.LayoutParams

            params.topMargin =
                if (isFullscreen) 0 else cameraViewOriginalTopMargin

            if (isFullscreen) {
                params.height = 0
                params.weight = 1f
            } else {
                params.height = LinearLayout.LayoutParams.WRAP_CONTENT
                params.weight = 0f
            }

            cameraViewContainer.layoutParams = params

            if (isFullscreen) {

                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

                rootLayout.setPadding(0, 0, 0, 0)

                windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())

                windowInsetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

            } else {

                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

                rootLayout.setPadding(
                    basePaddingLeft,
                    basePaddingTop + latestSystemBarsTop,
                    basePaddingRight,
                    basePaddingBottom + latestSystemBarsBottom + extraBottomSpacingPx
                )

                windowInsetsController.show(WindowInsetsCompat.Type.systemBars())

            }

        }

        statusText =
            findViewById(R.id.statusText)


        wifiText =
            findViewById(R.id.wifiText)

        fpsText =
            findViewById(R.id.fpsText)

        statusText.text = "Searching..."

        discovery.discover(

            onFound = { ip ->

                runOnUiThread {

                    currentIp = ip

                    prefs.edit()
                        .putString("ip", ip)
                        .apply()

                    statusText.text =
                        "Camera Found"

                }

            },

            onFailed = {

                runOnUiThread {

                    statusText.text =
                        "Camera Not Found"

                }

            }

        )

        resolutionSpinner.adapter =
            ArrayAdapter(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                CameraDefaults.RESOLUTIONS
            )



        fun startConnection() {

            val ip = currentIp

            if (ip == null) {

                statusText.text = "Camera Not Found"

                return@startConnection
            }

            statusText.text = "Connecting..."
            recordingApi = RecordingApi(ip)
            cameraApiReachable = false
            updateRecordingButtons()
            recordingStatusHandler.removeCallbacks(recordingStatusPoll)
            recordingStatusHandler.post(recordingStatusPoll)
            refreshRecordingStatus()


            cameraControl =
                CameraControl(ip)

            // The ESP32 always boots with its own hardcoded defaults, so push
            // the user's chosen defaults on every connect to override them.
            cameraControl.set("raw_gma", if (CameraDefaults.getGma(this)) 1 else 0)
            cameraControl.set("hmirror", if (CameraDefaults.getHmirror(this)) 1 else 0)
            cameraControl.set("vflip", if (CameraDefaults.getVflip(this)) 1 else 0)
            cameraControl.set("brightness", CameraDefaults.getBrightness(this) - 2)
            cameraControl.set("contrast", CameraDefaults.getContrast(this) - 2)
            cameraControl.set("saturation", CameraDefaults.getSaturation(this) - 2)
            cameraControl.set("framesize", CameraDefaults.framesizeForIndex(CameraDefaults.getResolutionIndex(this)))

            wifiStatus.getRSSI(ip) { result ->


                runOnUiThread {


                    wifiText.text =
                        "WiFi: $result"


                }


            }



            cameraController.connect(

                ip,

                onFrame = { bitmap ->


                    runOnUiThread {


                        cameraView.setImageBitmap(bitmap)

                        statusText.text = "Connected"
                        updateRecordingButtons()

                        if (!hasConnectedOnce) {

                            hasConnectedOnce = true

                            connectButton.text = "Reconnect"

                        }


                    }


                },


                onError = {


                    runOnUiThread {

                        statusText.text = "Reconnecting..."
                                    updateRecordingButtons()

                    }


                },

                onFps = { fps ->


                    runOnUiThread {

                        fpsText.text = "FPS: $fps"

                    }


                }

            )


        }

        connectButton.setOnClickListener {
            startConnection()
        }


        gmaSwitch.setOnCheckedChangeListener { _, checked ->

            if (::cameraControl.isInitialized) {

                cameraControl.set(
                    "raw_gma",
                    if (checked) 1 else 0
                )

            }

        }

        hmirrorSwitch.setOnCheckedChangeListener { _, checked ->

            if (::cameraControl.isInitialized) {

                cameraControl.set(
                    "hmirror",
                    if (checked) 1 else 0
                )

            }

        }

        vflipSwitch.setOnCheckedChangeListener { _, checked ->

            if (::cameraControl.isInitialized) {

                cameraControl.set(
                    "vflip",
                    if (checked) 1 else 0
                )

            }

        }



        brightnessSlider.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {

                override fun onProgressChanged(
                    seekBar: SeekBar?,
                    progress: Int,
                    fromUser: Boolean
                ) {

                    if(fromUser && ::cameraControl.isInitialized) {

                        cameraControl.set(
                            "brightness",
                            progress - 2
                        )

                    }

                }


                override fun onStartTrackingTouch(
                    seekBar: SeekBar?
                ) {}


                override fun onStopTrackingTouch(
                    seekBar: SeekBar?
                ) {}

            }
        )

        contrastSlider.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {

                override fun onProgressChanged(
                    seekBar: SeekBar?,
                    progress: Int,
                    fromUser: Boolean
                ) {

                    if(fromUser && ::cameraControl.isInitialized) {

                        cameraControl.set(
                            "contrast",
                            progress - 2
                        )

                    }

                }


                override fun onStartTrackingTouch(
                    seekBar: SeekBar?
                ) {}


                override fun onStopTrackingTouch(
                    seekBar: SeekBar?
                ) {}

            }
        )

        saturationSlider.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {

                override fun onProgressChanged(
                    seekBar: SeekBar?,
                    progress: Int,
                    fromUser: Boolean
                ) {

                    if(fromUser && ::cameraControl.isInitialized) {

                        cameraControl.set(
                            "saturation",
                            progress - 2
                        )

                    }

                }


                override fun onStartTrackingTouch(
                    seekBar: SeekBar?
                ) {}


                override fun onStopTrackingTouch(
                    seekBar: SeekBar?
                ) {}

            }
        )

        resolutionSpinner.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {

                    if (::cameraControl.isInitialized) {

                        val value = CameraDefaults.framesizeForIndex(position)

                        cameraControl.set(
                            "framesize",
                            value
                        )
                    }

                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}

            }

        ledButton.setOnTouchListener { view, event ->

            when (event.action) {

                MotionEvent.ACTION_DOWN -> {

                    view.isPressed = true

                    if (::cameraControl.isInitialized) {
                        cameraControl.setLed(true)
                    }

                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {

                    view.isPressed = false

                    if (::cameraControl.isInitialized) {
                        cameraControl.setLed(false)
                    }

                }

            }

            true

        }

        settingsButton.setOnClickListener {

            startActivity(

                Intent(
                    this,
                    SettingsActivity::class.java
                )

            )

        }




    }



    private fun startSdRecording() {
        val api = recordingApi ?: return
        recordStartButton.isEnabled = false
        recordingStatusText.text = "Starting recording..."

        api.start { success, message ->
            runOnUiThread {
                recordingStatusText.text = message
                refreshRecordingStatus()
                if (!success) updateRecordingButtons()
            }
        }
    }

    private fun stopSdRecording() {
        val api = recordingApi ?: return
        recordStopButton.isEnabled = false
        recordingStatusText.text = "Finalizing video file..."

        api.stop { success, message ->
            runOnUiThread {
                recordingStatusText.text = if (success) "Saving recording..." else message
                refreshRecordingStatus()
            }
        }
    }

    private fun refreshRecordingStatus() {
        val api = recordingApi ?: return
        api.status { result ->
            runOnUiThread {
                if (result == null) {
                    cameraApiReachable = false
                    recordingStatusText.text = "Recording status unavailable"
                    updateRecordingButtons()
                    return@runOnUiThread
                }

                cameraApiReachable = true
                sdCardReady = result.sdReady
                isRecording = result.recording

                val elapsedSeconds = if (result.fps > 0) result.frames / result.fps else 0
                val elapsed = String.format(
                    java.util.Locale.US,
                    "%02d:%02d",
                    elapsedSeconds / 60,
                    elapsedSeconds % 60
                )

                recordingStatusText.text = when {
                    !result.sdReady -> "No SD card detected. Insert a FAT32 microSD card."
                    result.state == "starting" -> "Preparing SD-card recording..."
                    result.state == "recording" -> "RECORDING  $elapsed  •  ${result.file.substringAfterLast('/')}"
                    result.state == "stopping" -> "Finalizing ${result.file.substringAfterLast('/')}..."
                    result.state == "error" -> result.error.ifBlank { "Recording error" }
                    result.state == "idle" && result.file.isNotBlank() -> "Saved on SD card: ${result.file.substringAfterLast('/')}"
                    else -> "SD card ready. Recordings save to the camera's microSD card."
                }

                updateRecordingButtons()
            }
        }
    }

    private fun updateRecordingButtons() {
        // Recording control uses the short HTTP API, so it can still stop an
        // active SD recording even if the MJPEG preview temporarily drops.
        val canControl = cameraApiReachable && recordingApi != null
        recordStartButton.isEnabled = canControl && sdCardReady && !isRecording
        recordStopButton.isEnabled = canControl && isRecording
        recordStartButton.alpha = if (recordStartButton.isEnabled) 1.0f else 0.45f
        recordStopButton.alpha = if (recordStopButton.isEnabled) 1.0f else 0.45f
    }

    override fun onPause() {
        recordingStatusHandler.removeCallbacks(recordingStatusPoll)
        super.onPause()
    }

    override fun onResume() {

        super.onResume()

        if (recordingApi != null) {
            recordingStatusHandler.removeCallbacks(recordingStatusPoll)
            recordingStatusHandler.post(recordingStatusPoll)
        }

        // Picks up any changes made in Settings -> Default Settings while
        // this activity was in the background. If already connected, this
        // also pushes the updated values to the camera live via the
        // switches'/sliders' own change listeners.
        gmaSwitch.isChecked = CameraDefaults.getGma(this)
        hmirrorSwitch.isChecked = CameraDefaults.getHmirror(this)
        vflipSwitch.isChecked = CameraDefaults.getVflip(this)
        brightnessSlider.progress = CameraDefaults.getBrightness(this)
        contrastSlider.progress = CameraDefaults.getContrast(this)
        saturationSlider.progress = CameraDefaults.getSaturation(this)
        resolutionSpinner.setSelection(CameraDefaults.getResolutionIndex(this))

        findViewById<View>(R.id.ledButton).visibility =
            if (CameraDefaults.getShowLedButton(this)) View.VISIBLE else View.GONE


    }



    override fun onDestroy() {


        cameraController.disconnect()

        recordingStatusHandler.removeCallbacks(recordingStatusPoll)

        discovery.stop()


        super.onDestroy()


    }

}