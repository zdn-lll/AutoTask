/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.service.currentService

/**
 * Formats the first argument of an applet, replacing the variable references with their current
 * values.
 */
internal fun Applet.formatFirstArgument(runtime: TaskRuntime): String? {
    val format = values[0] as? String ?: return null
    val refs = references.keys.sorted().map {
        runtime.getReferenceArgument(this, it)
    }.toTypedArray()
    return if (refs.isEmpty()) format else runCatching { format.format(*refs) }.getOrNull()
}

/**
 * Shows the text in the app's own toast window (works on top of secure windows via the
 * accessibility overlay) and returns the displayed text.
 */
class OverlayToastAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val text = formatFirstArgument(runtime) ?: return AppletResult.EMPTY_FAILURE
        currentService.overlayToastBridge.showOverlayToast(text)
        return AppletResult.succeeded(text)
    }
}

/**
 * Shows the text as a real Android toast and returns the displayed text.
 */
class RealToastAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val text = formatFirstArgument(runtime) ?: return AppletResult.EMPTY_FAILURE
        val context = ContextBridge.getContext()
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
        return AppletResult.succeeded(text)
    }
}
