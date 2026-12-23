/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.criterion

import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.Event
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.task.event.DeviceEventDispatcher

/**
 * An invertible event filter: in its normal state it matches a Bluetooth connection,
 * and in its inverted state it matches a Bluetooth disconnection.
 */
class BluetoothEventFilter : Applet() {

    @Deprecated("Only for compatibility use.")
    override val isValueInnate: Boolean = true

    override var relation: Int = REL_OR

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val type = if (isInverted) {
            Event.EVENT_ON_BLUETOOTH_DISCONNECTED
        } else {
            Event.EVENT_ON_BLUETOOTH_CONNECTED
        }
        val expected = values[0] as? String
        val hit = runtime.events?.firstOrNull { it.type == type } ?: return AppletResult.EMPTY_FAILURE
        val actual = hit.getExtra<String?>(DeviceEventDispatcher.EXTRA_BLUETOOTH_DEVICE_NAME)
        // 1.4.7 ra/g.N: a non-matching device yields a failure carrying the actual device name
        // (null name collapses to the empty failure).
        return if (expected == null || expected == actual) {
            AppletResult.succeeded(actual)
        } else if (actual == null) {
            AppletResult.EMPTY_FAILURE
        } else {
            AppletResult.failed(actual)
        }
    }
}
