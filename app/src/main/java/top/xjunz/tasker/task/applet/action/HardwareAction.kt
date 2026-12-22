/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import android.annotation.SuppressLint
import android.hardware.camera2.CameraManager
import android.net.wifi.WifiManager
import top.xjunz.tasker.bridge.BluetoothBridge
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.TaskRuntime

/**
 * Turns Wi-Fi on or off. The normal state turns it on; an inverted option turns it off.
 */
class WifiSwitchAction : Applet() {

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val succeeded = runCatching {
            val wifi = ContextBridge.getContext()
                .getSystemService(WifiManager::class.java) ?: return AppletResult.EMPTY_FAILURE
            wifi.setWifiEnabled(!isInverted)
        }.getOrDefault(false)
        return AppletResult.emptyResult(succeeded)
    }
}

/**
 * Enables or disables Bluetooth. The normal state enables it; inversion disables it.
 */
class BluetoothSwitchAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        return AppletResult.emptyResult(BluetoothBridge.setEnabled(!isInverted))
    }
}

/**
 * Turns the torch on or off using the first back-facing/flash-capable camera id.
 */
class FlashLightSwitchAction : Applet() {

    @SuppressLint("MissingPermission")
    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val succeeded = runCatching {
            val cameraManager = ContextBridge.getContext()
                .getSystemService(CameraManager::class.java) ?: return AppletResult.EMPTY_FAILURE
            val cameraId = cameraManager.cameraIdList.firstOrNull()
                ?: return AppletResult.EMPTY_FAILURE
            cameraManager.setTorchMode(cameraId, !isInverted)
            true
        }.getOrDefault(false)
        return AppletResult.emptyResult(succeeded)
    }
}
