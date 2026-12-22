/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.applet.action

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.base.Loop
import top.xjunz.tasker.engine.runtime.Referent
import top.xjunz.tasker.engine.runtime.TaskRuntime

/**
 * Executes the nested rule set indefinitely until "break current loop" is hit, the task is
 * stopped, or an extremely fast tight loop is detected.
 *
 * Ported from AutoTask 1.4.x's "doWhileTrue" (无限循环执行) action.
 */
class RepeatForever : Loop(), Referent {

    override val isRepetitive: Boolean = true

    private var startTime = 0L

    override fun getReferredValue(which: Int, runtime: TaskRuntime): Any? {
        return when (which) {
            0 -> this
            1 -> currentCount
            2 -> currentCount.toString()
            else -> super.getReferredValue(which, runtime)
        }
    }

    override fun onPrepareApply(runtime: TaskRuntime) {
        super.onPrepareApply(runtime)
        runtime.registerReferent(this)
    }

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        startTime = SystemClock.uptimeMillis()
        while (!shouldBreak) {
            runtime.ensureActive()
            if (runtime.shouldStop) break
            if (currentCount > 1000 && SystemClock.uptimeMillis() - startTime < 5000) {
                throw CancellationException("Too fast loop iterations")
            }
            currentCount++
            super.applyFlow(runtime)
            shouldContinue = false
        }
        return AppletResult.EMPTY_SUCCESS
    }
}
