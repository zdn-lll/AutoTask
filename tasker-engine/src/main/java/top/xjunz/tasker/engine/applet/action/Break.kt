/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.applet.action

import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.base.Loop
import top.xjunz.tasker.engine.runtime.TaskRuntime

/**
 * Breaks the current loop, or the loop referenced by argument 0 if present (AutoTask 1.4.0).
 *
 * @author xjunz 2023/01/15
 */
class Break : ArgumentAction() {

    override suspend fun doAction(args: Array<Any?>, runtime: TaskRuntime): AppletResult {
        val target = args.getOrNull(0)
        if (target is Loop) {
            target.shouldBreak = true
        } else {
            runtime.currentLoop?.shouldBreak = true
        }
        return AppletResult.EMPTY_SUCCESS
    }
}