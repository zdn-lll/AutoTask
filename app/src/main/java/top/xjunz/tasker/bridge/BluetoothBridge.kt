/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.bridge

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import top.xjunz.tasker.annotation.Anywhere

/**
 * Bluetooth state and toggle helpers.
 *
 * Bluetooth permission is required on Android 12+; failures (including missing permission)
 * are surfaced as null/false instead of crashing the task.
 */
@Anywhere
object BluetoothBridge {

    @SuppressLint("MissingPermission")
    fun getConnectedDeviceName(): String? {
        return runCatching {
            val manager = ContextBridge.getContext()
                .getSystemService(BluetoothManager::class.java) ?: return null
            val adapter = manager.adapter ?: return null
            adapter.bondedDevices?.firstOrNull { isDeviceConnected(it) }?.name
        }.getOrNull()
    }

    /**
     * BluetoothDevice.isConnected() is a hidden framework method. This app already installs
     * HiddenApiBypass, so reflective access works on modern releases.
     */
    private fun isDeviceConnected(device: android.bluetooth.BluetoothDevice): Boolean {
        return runCatching {
            val method = android.bluetooth.BluetoothDevice::class.java
                .getDeclaredMethod("isConnected")
            method.isAccessible = true
            method.invoke(device) as? Boolean == true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun setEnabled(enabled: Boolean): Boolean {
        return runCatching {
            val manager = ContextBridge.getContext()
                .getSystemService(BluetoothManager::class.java) ?: return false
            val adapter = manager.adapter ?: return false
            if (enabled) adapter.enable() else adapter.disable()
        }.getOrDefault(false)
    }
}
