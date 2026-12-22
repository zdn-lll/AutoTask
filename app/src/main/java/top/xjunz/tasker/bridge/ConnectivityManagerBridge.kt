/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.bridge

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.SupplicantState
import android.net.wifi.WifiManager
import top.xjunz.shared.trace.logcatStackTrace

/**
 * @author xjunz 2023/10/13
 */
object ConnectivityManagerBridge {

    private val cm by lazy {
        ContextBridge.getContext().getSystemService(ConnectivityManager::class.java)
    }

    private val wm: WifiManager by lazy {
        ContextBridge.getContext().getSystemService(WifiManager::class.java)
    }

    /**
     * 1.4.7 (q9.m.b): only treat the SSID as connected when the supplicant state is COMPLETED,
     * and strip the surrounding double quotes that WifiInfo.getSSID() usually carries.
     */
    @Suppress("DEPRECATION")
    fun getCurrentConnectedWifiSSID(): String? {
        val ssid = runCatching {
            val info = wm.connectionInfo
            if (info != null && info.supplicantState == SupplicantState.COMPLETED) {
                info.ssid
            } else {
                null
            }
        }.onFailure {
            it.logcatStackTrace()
        }.getOrNull() ?: return null
        return trimSsidQuotes(ssid)
    }

    /**
     * Strips the surrounding double quotes that [android.net.wifi.WifiInfo.getSSID] usually adds.
     * The value is kept as-is when it is not quoted (e.g. "<unknown ssid>").
     */
    internal fun trimSsidQuotes(ssid: String?): String? {
        if (ssid == null) return null
        return if (ssid.length >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
            ssid.substring(1, ssid.length - 1)
        } else {
            ssid
        }
    }

    val isNetworkAvailable: Boolean get() = cm.activeNetwork != null

    private fun getActiveNetworkCapabilities(): NetworkCapabilities? {
        val network = cm.activeNetwork ?: return null
        return cm.getNetworkCapabilities(network)
    }

    val isWifi: Boolean
        get() {
            return getActiveNetworkCapabilities()?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                ?: false
        }

    val isCellular: Boolean
        get() {
            return getActiveNetworkCapabilities()?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                ?: false
        }

}