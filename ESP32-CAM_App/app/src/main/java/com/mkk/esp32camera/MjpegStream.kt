package com.mkk.esp32camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL


class MjpegStream(
    private val ip: String,
    private val onFrame: (Bitmap) -> Unit,
    private val onError: () -> Unit,
    private val onFps: (Int) -> Unit
) {


    @Volatile
    private var running = false


    private var thread: Thread? = null


    private var lastDisplayTime = 0L


    private var frameCount = 0
    private var fpsStart = System.currentTimeMillis()



    fun start() {


        if (running)
            return


        running = true


        // Called whenever the connection drops or stalls out while we're
        // still supposed to be connected, so the UI can show that a
        // reconnect is happening instead of a silently frozen frame.
        fun notifyDisconnected() {

            onError()

            try {
                Thread.sleep(1000)
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
            }

        }


        thread = Thread {


            while (running) {


                try {


                    val url =
                        URL("http://$ip:81/stream")


                    val connection =
                        url.openConnection() as HttpURLConnection


                    connection.connectTimeout = 5000
                    connection.readTimeout = 5000


                    connection.connect()


                    Log.d(
                        "ESP32",
                        "Connected"
                    )


                    val input =
                        BufferedInputStream(
                            connection.inputStream
                        )


                    val buffer =
                        ByteArray(4096)


                    // Reused across reads instead of reallocating on every one - a
                    // frame arrives across several reads, and re-copying the whole
                    // accumulated buffer (plus rescanning it from byte 0) on each
                    // read is enough allocation/GC churn to stall the audio thread
                    // mid-playback, which is what actually caused the audio clicks.
                    var accumulator =
                        ByteArray(65536)

                    var accumulatedLength = 0
                    var scanFrom = 0
                    var frameStart = -1



                    while (running) {


                        val count =
                            input.read(buffer)


                        if (count <= 0)
                            break


                        if (accumulatedLength + count > accumulator.size) {

                            val grown =
                                ByteArray((accumulator.size + count) * 2)

                            System.arraycopy(
                                accumulator,
                                0,
                                grown,
                                0,
                                accumulatedLength
                            )

                            accumulator = grown

                        }


                        System.arraycopy(
                            buffer,
                            0,
                            accumulator,
                            accumulatedLength,
                            count
                        )

                        accumulatedLength += count



                        var end = -1

                        // Start one byte before where the last scan left off, in
                        // case a marker straddled the previous chunk boundary.
                        val scanStart =
                            maxOf(0, scanFrom - 1)


                        for (i in scanStart until accumulatedLength - 1) {


                            if (
                                accumulator[i] == 0xFF.toByte() &&
                                accumulator[i + 1] == 0xD8.toByte()
                            ) {

                                frameStart = i

                            }



                            if (
                                accumulator[i] == 0xFF.toByte() &&
                                accumulator[i + 1] == 0xD9.toByte()
                            ) {

                                end = i + 2
                                break

                            }


                        }

                        scanFrom = accumulatedLength



                        if (frameStart >= 0 && end > frameStart) {


                            val frame =
                                accumulator.copyOfRange(
                                    frameStart,
                                    end
                                )



                            val bitmap =
                                BitmapFactory.decodeByteArray(
                                    frame,
                                    0,
                                    frame.size
                                )



                            if (bitmap != null) {


                                frameCount++


                                val now =
                                    System.currentTimeMillis()



                                if (
                                    now - fpsStart >= 1000
                                ) {


                                    Log.d(
                                        "ESP32",
                                        "FPS received: $frameCount"
                                    )

                                    onFps(frameCount)


                                    frameCount = 0
                                    fpsStart = now

                                }



                                if (
                                    now - lastDisplayTime > 100
                                ) {


                                    onFrame(bitmap)


                                    lastDisplayTime = now

                                }


                            }



                            // Shift any leftover bytes after this frame to the
                            // front, once per completed frame rather than
                            // reallocating on every single read.
                            val leftover =
                                accumulatedLength - end

                            System.arraycopy(
                                accumulator,
                                end,
                                accumulator,
                                0,
                                leftover
                            )

                            accumulatedLength = leftover
                            scanFrom = 0
                            frameStart = -1

                        }


                    }


                    input.close()

                    connection.disconnect()


                    if (running) {

                        // The connection closed (or read timed out) while we
                        // were still supposed to be streaming.
                        Log.e(
                            "ESP32",
                            "Stream ended unexpectedly"
                        )

                        notifyDisconnected()

                    }


                }
                catch (e: Exception) {


                    if (running) {


                        Log.e(
                            "ESP32",
                            "Connection failed",
                            e
                        )

                        notifyDisconnected()

                    }


                }


            }


        }


        thread?.start()


    }



    fun stop() {


        running = false


        thread?.interrupt()


        thread = null


    }

}