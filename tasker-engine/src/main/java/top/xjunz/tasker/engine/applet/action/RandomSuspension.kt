/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.applet.action

import android.util.ArrayMap
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.util.RandomDelay
import top.xjunz.tasker.engine.runtime.TaskRuntime
import java.lang.ref.WeakReference

/**
 * Suspends the execution for a random duration.
 *
 * The duration is configured by three value arguments:
 * 1. the minimum delay in milliseconds;
 * 2. the maximum delay in milliseconds;
 * 3. the precision (step) in milliseconds.
 *
 * @see RandomDelay.nextDelay
 * @author xjunz 2024/04/26
 */
class RandomSuspension : Action() {

    private val scopes = ArrayMap<Long, WeakReference<Job>>()

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val arg = { which: Int -> (values[which] as? Number)?.toInt() }
        val delayMillis = RandomDelay.nextDelay(
            minMillis = arg(0) ?: RandomDelay.DEFAULT_MIN_MILLIS,
            maxMillis = arg(1) ?: RandomDelay.DEFAULT_MAX_MILLIS,
            precisionMillis = arg(2) ?: RandomDelay.DEFAULT_PRECISION_MILLIS
        )
        val fingerprint = runtime.fingerprint
        // Remove and cancel existent scope if there is one with an identical fingerprint
        scopes.remove(fingerprint)?.get()?.cancel("Random suspension interrupted by peer!")
        coroutineScope {
            val job = launch(start = CoroutineStart.LAZY) {
                runtime.isSuspending = true
                delay(delayMillis)
                runtime.isSuspending = false
                scopes.remove(fingerprint)
            }
            scopes[fingerprint] = WeakReference(job)
            job.join()
        }
        return AppletResult.EMPTY_SUCCESS
    }
}
