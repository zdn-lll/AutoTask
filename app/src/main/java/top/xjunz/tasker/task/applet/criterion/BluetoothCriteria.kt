/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.criterion

import top.xjunz.tasker.bridge.BluetoothBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.TaskRuntime

/**
 * Succeeds when a Bluetooth device is connected. The connected device name is returned as
 * the result.
 */
class BluetoothConnectedCriterion : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val name = BluetoothBridge.getConnectedDeviceName()
        val connected = name != null
        if (isInverted) {
            return AppletResult.emptyResult(!connected)
        }
        return if (connected) AppletResult.succeeded(name) else AppletResult.EMPTY_FAILURE
    }
}

/**
 * Compares the name of the currently connected Bluetooth device with the specified name.
 */
class BluetoothNameCriterion : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val expected = values[0] as? String ?: return AppletResult.emptyResult(isInverted)
        val name = BluetoothBridge.getConnectedDeviceName()
        val matched = name != null && name == expected
        if (isInverted) {
            return AppletResult.emptyResult(!matched)
        }
        return if (matched) AppletResult.succeeded(name) else AppletResult.EMPTY_FAILURE
    }
}
