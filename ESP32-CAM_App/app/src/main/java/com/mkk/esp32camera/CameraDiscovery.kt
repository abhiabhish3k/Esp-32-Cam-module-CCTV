package com.mkk.esp32camera

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.util.Log

private const val TAG = "CameraDiscovery"
private const val SERVICE_TYPE = "_esp32cam._tcp."
private const val DISCOVERY_TIMEOUT_MS = 8000L

// Android has no OS-level ".local" resolver, so InetAddress.getByName()
// can never resolve "esp32cam.local". NsdManager talks real mDNS-SD and
// is the only way to discover the camera automatically.
class CameraDiscovery(context: Context) {

    private val nsdManager =
        context.applicationContext
            .getSystemService(Context.NSD_SERVICE) as NsdManager

    private val wifiManager =
        context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as WifiManager

    // Wi-Fi power-save mode drops incoming multicast packets (which is how
    // mDNS responses arrive) unless this lock is held, so discovery can
    // work intermittently without it.
    private val multicastLock =
        wifiManager.createMulticastLock("esp32cam-mdns").apply {
            setReferenceCounted(false)
        }

    private val handler = Handler(Looper.getMainLooper())

    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var timeoutRunnable: Runnable? = null
    private var resolved = false

    fun discover(
        onFound: (String) -> Unit,
        onFailed: () -> Unit
    ) {

        stop()

        resolved = false

        multicastLock.acquire()

        val listener = object : NsdManager.DiscoveryListener {

            override fun onDiscoveryStarted(serviceType: String) {
                Log.d(TAG, "Discovery started for $serviceType")
            }

            override fun onServiceFound(service: NsdServiceInfo) {

                if (resolved) return

                Log.d(TAG, "Service found: ${service.serviceName}")

                @Suppress("DEPRECATION")
                nsdManager.resolveService(
                    service,
                    object : NsdManager.ResolveListener {

                        override fun onResolveFailed(
                            serviceInfo: NsdServiceInfo,
                            errorCode: Int
                        ) {
                            Log.e(TAG, "Resolve failed: $errorCode")
                        }

                        override fun onServiceResolved(
                            serviceInfo: NsdServiceInfo
                        ) {

                            if (resolved) return

                            val address =
                                serviceInfo.host?.hostAddress
                                    ?: return

                            resolved = true

                            stop()

                            onFound(address)
                        }
                    }
                )
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                Log.d(TAG, "Service lost: ${service.serviceName}")
            }

            override fun onDiscoveryStopped(serviceType: String) {
                Log.d(TAG, "Discovery stopped")
            }

            override fun onStartDiscoveryFailed(
                serviceType: String,
                errorCode: Int
            ) {
                Log.e(TAG, "Start discovery failed: $errorCode")
                stop()
                onFailed()
            }

            override fun onStopDiscoveryFailed(
                serviceType: String,
                errorCode: Int
            ) {
                discoveryListener = null
            }
        }

        discoveryListener = listener

        nsdManager.discoverServices(
            SERVICE_TYPE,
            NsdManager.PROTOCOL_DNS_SD,
            listener
        )

        val timeout = Runnable {

            if (!resolved) {
                stop()
                onFailed()
            }
        }

        timeoutRunnable = timeout

        handler.postDelayed(timeout, DISCOVERY_TIMEOUT_MS)
    }

    fun stop() {

        timeoutRunnable?.let { handler.removeCallbacks(it) }
        timeoutRunnable = null

        discoveryListener?.let {

            try {
                nsdManager.stopServiceDiscovery(it)
            } catch (e: Exception) {
                Log.e(TAG, "Stop discovery error", e)
            }
        }

        discoveryListener = null

        if (multicastLock.isHeld) {
            multicastLock.release()
        }
    }
}
