package com.mkk.esp32camera

import java.net.URL

class WifiStatus {


    fun getRSSI(
        ip:String,
        callback:(String)->Unit
    ) {


        Thread {


            try {


                val text =
                    URL(
                        "http://$ip/wifi"
                    )
                        .readText()


                callback(text)


            }
            catch(e:Exception){


                callback(
                    "WiFi unavailable"
                )

            }


        }.start()

    }

}