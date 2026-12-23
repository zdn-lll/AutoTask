/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.criterion

import top.xjunz.tasker.bridge.BatteryManagerBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.TaskRuntime

/**
 * 1.4.7 `ra.c`: the battery capacity change criterion.
 *
 * Unlike the broadcast-based [EventFilter], this criterion polls the current capacity from
 * [BatteryManagerBridge] on every evaluation and compares it with the previously observed
 * value. 1.4.7 does the same (`ra.c`, backed by `q9.j.a()` / `BatteryManager.getIntProperty(4)`)
 * so that the trigger also works in the Shizuku remote process, where the system refuses
 * `Context.registerReceiver` because the process is not a registered app process.
 *
 * Arguments (same as 1.4.7):
 * - 0: expected previous capacity (optional, in percent)
 * - 1: expected change direction (optional, 0 = increasing, 1 = decreasing)
 *
 * The result is the current capacity as a string.
 */
class BatteryCapacityChangedCriterion : Applet() {

    /**
     * The capacity observed by the previous evaluation (or the initial snapshot). -1 means the
     * value has not been sampled yet.
     */
    private var lastCapacity = -1

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val previous = lastCapacity
        val current = BatteryManagerBridge.capacity
        lastCapacity = current
        var result = AppletResult.EMPTY_FAILURE
        if (previous != -1 && previous != current) {
            val direction = if (current > previous) 0 else 1
            val expectedCapacity = values[0] as? Int
            val expectedDirection = values[1] as? Int
            val matched = (expectedDirection == null || expectedDirection == direction) &&
                    (expectedCapacity == null || expectedCapacity == previous)
            if (matched) {
                result = AppletResult.succeeded(current.toString())
            }
        }
        return if (isInverted) AppletResult.emptyResult(!result.isSuccessful) else result
    }
}
