/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.TaskRuntime

/**
 * Executes a shell command (or a shell script file, when [isFile] is true).
 *
 * 1.3.0/1.4.7: the command is a composite text (variable references are substituted into the
 * format string before execution), and the standard output of a successful execution is
 * returned as the applet's referent value.
 */
class ShellCmdAction(private val isFile: Boolean) : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val command = formatFirstArgument(runtime) ?: return AppletResult.EMPTY_FAILURE
        val cmd = if (isFile) "sh $command" else command
        return runCatching {
            val process = Runtime.getRuntime().exec(cmd)
            try {
                val stdout = process.inputStream.bufferedReader().use { it.readText() }
                val stderr = process.errorStream.bufferedReader().use { it.readText() }
                process.waitFor()
                if (stderr.isEmpty()) {
                    AppletResult.succeeded(stdout)
                } else {
                    AppletResult.failed(stderr)
                }
            } finally {
                process.destroy()
            }
        }.getOrElse {
            AppletResult.error(it)
        }
    }
}
