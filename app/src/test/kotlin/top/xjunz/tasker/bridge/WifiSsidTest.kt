package top.xjunz.tasker.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 1.3.2: [ConnectivityManagerBridge.getCurrentConnectedWifiSSID] must strip the surrounding
 * double quotes of WifiInfo.ssid (1.4.7 q9.m.b), otherwise "当前所连接的WIFI的名称是" never matches
 * a user-typed SSID.
 */
class WifiSsidTest {

    @Test
    fun stripsSurroundingQuotes() {
        assertEquals("AndroidWifi", ConnectivityManagerBridge.trimSsidQuotes("\"AndroidWifi\""))
        assertEquals("My Wifi", ConnectivityManagerBridge.trimSsidQuotes("\"My Wifi\""))
    }

    @Test
    fun keepsUnquotedValues() {
        assertEquals("AndroidWifi", ConnectivityManagerBridge.trimSsidQuotes("AndroidWifi"))
        assertEquals("<unknown ssid>", ConnectivityManagerBridge.trimSsidQuotes("<unknown ssid>"))
        assertEquals("\"", ConnectivityManagerBridge.trimSsidQuotes("\""))
        assertEquals("\"abc", ConnectivityManagerBridge.trimSsidQuotes("\"abc"))
    }

    @Test
    fun handlesNull() {
        assertNull(ConnectivityManagerBridge.trimSsidQuotes(null))
    }
}
