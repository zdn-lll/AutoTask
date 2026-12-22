/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.runtime

/**
 * Something waiting for new events on a running task. [TaskRuntime.onNewEvents] notifies the
 * current waiter so that it can re-check its criteria against the newly arrived events.
 */
fun interface EventWaiter {

    fun remind()
}
