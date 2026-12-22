/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kotlinx.coroutines.suspendCancellableCoroutine
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.bridge.PackageManagerBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.service.currentService
import top.xjunz.tasker.task.applet.flow.ref.ComponentInfoWrapper
import top.xjunz.tasker.task.applet.option.registry.AppOpsActionRegistry
import kotlin.coroutines.resume

/**
 * Formats the first argument of an applet, replacing the variable references with their current
 * values.
 */
internal fun Applet.formatFirstArgument(runtime: TaskRuntime): String? {
    val format = values[0] as? String ?: return null
    // 1.4.x stores all variable references of a composite text as one "\u0000"-separated string
    // at the argument index; 1.1.3 stores them one name per consecutive index. Support both.
    val refs = references.keys.sorted().flatMap { key ->
        val raw = references[key] ?: return@flatMap emptyList()
        raw.split('\u0000').map { name -> runtime.getReferentByName(name) }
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

/**
 * Pops up the permission board of the specified app.
 *
 * The board lets the user choose the AppOps mode for each tracked permission. When the user
 * confirms, the chosen (non-"do not modify") modes are applied to the app.
 */
class ShowPermissionBoardOverlayAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val arg = getArgument(0, runtime)
        val packageName = when (arg) {
            is String -> arg
            is ComponentInfoWrapper -> arg.packageName
            else -> return AppletResult.EMPTY_FAILURE
        }
        val label = runCatching {
            PackageManagerBridge.loadLabelOfPackage(packageName)
        }.getOrNull() ?: packageName
        val bridge = currentService.overlayToastBridge
        val modes = suspendCancellableCoroutine<Array<String?>?> { cont ->
            bridge.showPermissionBoard(label.toString()) { result ->
                if (cont.isActive) cont.resume(result)
            }
            cont.invokeOnCancellation { bridge.dismissPermissionBoard() }
        }
        if (modes != null) {
            modes.forEachIndexed { index, mode ->
                if (mode != null) {
                    AppOpsAction.setMode(
                        packageName,
                        AppOpsActionRegistry.APP_OPS_CODES[index],
                        mode
                    )
                }
            }
        }
        return AppletResult.EMPTY_SUCCESS
    }
}
