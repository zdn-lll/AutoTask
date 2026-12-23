/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.event

import android.net.ConnectivityManager
import android.net.ConnectivityManager.NetworkCallback
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import top.xjunz.tasker.bridge.ConnectivityManagerBridge
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.engine.runtime.Event
import top.xjunz.tasker.engine.task.EventDispatcher

/**
 * @author xjunz 2023/10/13
 */
class NetworkEventDispatcher : EventDispatcher() {

    companion object {
        const val EXTRA_WIFI_SSID = 0
    }

    private var currentWifiSSID: String? = null

    private var isNetworkAvailable = false

    private val cm by lazy {
        ContextBridge.getContext().getSystemService(ConnectivityManager::class.java)
    }

    private val handler = Handler(Looper.getMainLooper())

    private val delayedRefresh = Runnable { refresh() }

    private fun currentNetworkAvailable(): Boolean {
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun refresh() {
        val available = currentNetworkAvailable()
        if (available != isNetworkAvailable) {
            isNetworkAvailable = available
            dispatchEvents(
                Event.obtain(
                    if (available) Event.EVENT_ON_NETWORK_AVAILABLE
                    else Event.EVENT_ON_NETWORK_UNAVAILABLE
                )
            )
        }
        val prevSsid = currentWifiSSID
        val ssid = ConnectivityManagerBridge.getCurrentConnectedWifiSSID()
        currentWifiSSID = ssid
        if (ssid == prevSsid) return
        val event = if (ssid != null) {
            Event.obtain(Event.EVENT_ON_WIFI_CONNECTED).apply {
                putExtra(EXTRA_WIFI_SSID, ssid)
            }
        } else {
            Event.obtain(Event.EVENT_ON_WIFI_DISCONNECTED).apply {
                putExtra(EXTRA_WIFI_SSID, prevSsid)
            }
        }
        dispatchEvents(event)
    }

    /**
     * The active network reported by ConnectivityManager may not be settled yet when a callback
     * is invoked, so schedule a re-check shortly after.
     */
    private fun refreshAfterCallback() {
        refresh()
        handler.removeCallbacks(delayedRefresh)
        handler.postDelayed(delayedRefresh, 500)
    }

    private val networkCallback = object : NetworkCallback() {
        override fun onAvailable(network: Network) {
            super.onAvailable(network)
            refreshAfterCallback()
        }

        override fun onUnavailable() {
            super.onUnavailable()
            refreshAfterCallback()
        }

        override fun onLost(network: Network) {
            super.onLost(network)
            refreshAfterCallback()
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            refreshAfterCallback()
        }
    }

    override fun destroy() {
        handler.removeCallbacks(delayedRefresh)
        if (!registrationFailed) {
            cm.unregisterNetworkCallback(networkCallback)
        }
    }

    private var registrationFailed = false

    override fun onRegistered() {
        isNetworkAvailable = currentNetworkAvailable()
        currentWifiSSID = ConnectivityManagerBridge.getCurrentConnectedWifiSSID()
        try {
            cm.registerDefaultNetworkCallback(networkCallback)
            registrationFailed = false
        } catch (t: Throwable) {
            // 1.4.7 ib.i.p(): if the network callback cannot be registered, the network events
            // will never fire on this device.
            registrationFailed = true
        }
    }

    override fun getDisabledEvents(): IntArray? {
        return if (registrationFailed) {
            intArrayOf(
                Event.EVENT_ON_NETWORK_AVAILABLE,
                Event.EVENT_ON_NETWORK_UNAVAILABLE
            )
        } else null
    }
}
