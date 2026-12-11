package com.mkk.esp32camera

import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread


class CameraControl(
    private val ip:String
) {


    fun set(
        variable:String,
        value:Int
    ){

        thread {


            try {


                val url =
                    URL(
                        "http://$ip/control?var=$variable&val=$value"
                    )


                val connection =
                    url.openConnection()
                            as HttpURLConnection


                connection.connectTimeout = 3000

                connection.requestMethod = "GET"


                connection.connect()


                connection.inputStream.close()

                connection.disconnect()


            }
            catch(e:Exception){

                e.printStackTrace()

            }


        }

    }


    fun setLed(
        on:Boolean
    ){

        thread {


            try {


                val url =
                    URL(
                        "http://$ip/led?state=${if (on) 1 else 0}"
                    )


                val connection =
                    url.openConnection()
                            as HttpURLConnection


                connection.connectTimeout = 3000

                connection.requestMethod = "GET"


                connection.connect()


                connection.inputStream.close()

                connection.disconnect()


            }
            catch(e:Exception){

                e.printStackTrace()

            }


        }

    }


}