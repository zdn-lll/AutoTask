/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.applet.base

import android.os.SystemClock
import kotlinx.coroutines.delay
import top.xjunz.shared.ktx.casted
import top.xjunz.tasker.engine.runtime.TaskRuntime

/**
 * Wait until something happens...
 *
 * @author xjunz 2023/02/10
 */
class WaitUntil : If() {

    companion object {
        const val POLL_INTERVAL = 100L
    }

    override val isRepetitive: Boolean = true

    override val defaultValue: Int = 5_000

    private val timeout by lazy {
        values[0]?.casted<Int>() ?: defaultValue
    }

    /**
     * How long to wait between two checks. AutoTask 1.4.x added this as the second argument
     * ("每次检查的时间间隔"); missing or non-positive values fall back to [POLL_INTERVAL].
     */
    private val checkInterval by lazy {
        (values[1] as? Int)?.takeIf { it > 0 } ?: POLL_INTERVAL.toInt()
    }

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        val start = SystemClock.uptimeMillis()
        var successful = false
        while (SystemClock.uptimeMillis() - start < timeout) {
            if (super.applyFlow(runtime).isSuccessful) {
                successful = true
                break
            }
            delay(checkInterval.toLong())
        }
        return AppletResult.emptyResult(successful)
    }
}