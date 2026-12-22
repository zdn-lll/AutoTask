/*
 * Copyright (c) 2026 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import top.xjunz.tasker.bridge.ClipboardManagerBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.TaskRuntime

/**
 * Copies the text to the clipboard.
 *
 * The text may be a composite text whose variable references are substituted with their
 * current values before copying (AutoTask 1.3.0). A plain reference bound to the argument
 * (the pre-1.3 style) is still supported.
 */
class CopyTextAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val text = if (values[0] is String) {
            formatFirstArgument(runtime) ?: return AppletResult.EMPTY_FAILURE
        } else {
            runtime.getReferenceArgument(this, 0)?.toString()
                ?: return AppletResult.EMPTY_FAILURE
        }
        ClipboardManagerBridge.copyToClipboard(text)
        return AppletResult.EMPTY_SUCCESS
    }
}
