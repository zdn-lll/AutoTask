/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import kotlinx.coroutines.delay
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import top.xjunz.tasker.bridge.PowerManagerBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.task.gesture.SerializableInputEvent

/**
 * Wakes the screen (unless disabled) and replays a recorded unlock gesture after a delay.
 */
class UnlockGestureAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val gestures = getArgument(0, runtime) as? List<*> ?: return AppletResult.EMPTY_FAILURE
        if (values[1] as? Boolean != false) {
            runCatching { PowerManagerBridge.wakeUpScreen() }
        }
        delay(((values[2] as? Int) ?: 500).toLong())
        for (event in gestures) {
            if (event !is SerializableInputEvent || !event.execute()) {
                return AppletResult.EMPTY_FAILURE
            }
        }
        return AppletResult.EMPTY_SUCCESS
    }

    override fun serializeArgumentToString(which: Int, rawType: Int, arg: Any): String {
        if (which == 0) {
            @Suppress("UNCHECKED_CAST")
            return Json.encodeToString(arg as List<SerializableInputEvent>)
        }
        return super.serializeArgumentToString(which, rawType, arg)
    }

    override fun deserializeArgumentFromString(which: Int, rawType: Int, src: String): Any {
        if (which == 0) {
            return Json.decodeFromString<List<SerializableInputEvent>>(src)
        }
        return super.deserializeArgumentFromString(which, rawType, src)
    }
}
