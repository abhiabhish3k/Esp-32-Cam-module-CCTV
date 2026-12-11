package com.mkk.esp32camera

import android.graphics.Bitmap


class CameraController {


    private var stream: MjpegStream? = null

    private var currentIp: String? = null



    fun connect(
        ip: String,
        onFrame: (Bitmap) -> Unit,
        onError: () -> Unit,
        onFps: (Int) -> Unit
    ) {


        currentIp = ip


        stream?.stop()


        stream = MjpegStream(
            ip = ip,
            onFrame = { bitmap ->

                onFrame(bitmap)

            },
            onError = onError,
            onFps = onFps
        )


        stream?.start()

    }



    fun disconnect(){

        stream?.stop()

        stream = null

    }



    fun sendCommand(
        variable:String,
        value:Int
    ){

        val ip = currentIp ?: return


        Thread {

            try {


                val url =
                    java.net.URL(
                        "http://$ip/control?var=$variable&val=$value"
                    )


                val connection =
                    url.openConnection()
                            as java.net.HttpURLConnection


                connection.requestMethod="GET"

                connection.connectTimeout=3000


                connection.connect()


                connection.inputStream.close()

                connection.disconnect()


            }
            catch(e:Exception){

                e.printStackTrace()

            }


        }.start()

    }

}