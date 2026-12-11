package com.mkk.esp32camera

import java.net.HttpURLConnection
import java.net.URL


class CameraApi {


    fun setRawGma(
        ip: String,
        enabled: Boolean
    ) {


        Thread {


            try {


                val value =
                    if (enabled) 1 else 0


                val url =
                    URL(
                        "http://$ip/control?var=raw_gma&val=$value"
                    )


                val connection =
                    url.openConnection()
                            as HttpURLConnection


                connection.requestMethod = "GET"

                connection.connectTimeout = 3000
                connection.readTimeout = 3000


                connection.connect()


                connection.responseCode


                connection.disconnect()


            }
            catch(e: Exception) {


                e.printStackTrace()


            }


        }.start()


    }

}