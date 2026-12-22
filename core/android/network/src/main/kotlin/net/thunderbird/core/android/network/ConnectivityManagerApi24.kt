package net.thunderbird.core.android.network

import android.net.ConnectivityManager.NetworkCallback
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.annotation.RequiresApi
import net.thunderbird.core.logging.Logger
import android.net.ConnectivityManager as SystemConnectivityManager

@RequiresApi(Build.VERSION_CODES.N)
internal class ConnectivityManagerApi24(
    private val systemConnectivityManager: SystemConnectivityManager,
    private val logger: Logger,
) : ConnectivityManagerBase() {
    private var isRunning = false
    private var isNetworkAvailable: Boolean? = null

    private val networkCallback = object : NetworkCallback() {
        override fun onAvailable(network: Network) {
            logger.verbose { "Network available: $network" }
            synchronized(this@ConnectivityManagerApi24) {
                if (!isRunning) return

                isNetworkAvailable = true
                notifyOnConnectivityChanged()
            }
        }

        override fun onLost(network: Network) {
            logger.verbose { "Network lost: $network" }
            synchronized(this@ConnectivityManagerApi24) {
                if (!isRunning) return

                isNetworkAvailable = false
                notifyOnConnectivityLost()
            }
        }
    }

    @Synchronized
    override fun start() {
        if (!isRunning) {
            isRunning = true

            systemConnectivityManager.registerDefaultNetworkCallback(networkCallback)
        }
    }

    @Synchronized
    override fun stop() {
        if (isRunning) {
            isRunning = false

            systemConnectivityManager.unregisterNetworkCallback(networkCallback)

            // No callback keeps this up to date from here on, so isNetworkAvailable() asks the system again.
            isNetworkAvailable = null
        }
    }

    override fun isNetworkAvailable(): Boolean {
        return synchronized(this) { isNetworkAvailable } ?: isNetworkAvailableSynchronous()
    }

    // Sometimes this will return 'true' even though networkCallback has already received onLost().
    // That's why isNetworkAvailable() prefers the state derived from the callbacks over this method.
    private fun isNetworkAvailableSynchronous(): Boolean {
        val activeNetwork = systemConnectivityManager.activeNetwork ?: return false
        val networkCapabilities = systemConnectivityManager.getNetworkCapabilities(activeNetwork)
        return networkCapabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }
}
