/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import android.app.AppOpsManager
import rikka.shizuku.SystemServiceHelper
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.ktx.execShellCmd
import top.xjunz.tasker.task.applet.flow.ref.ComponentInfoWrapper

/**
 * Sets an AppOps operation mode for one package. Needs the privileged Shizuku process.
 */
class AppOpsAction(private val opCode: Int) : Applet() {

    companion object {

        private val opToName by lazy {
            AppOpsManager::class.java.getDeclaredMethod(
                "opToName", Int::class.javaPrimitiveType
            ).also { it.isAccessible = true }
        }

        fun setMode(packageName: String, opCode: Int, mode: String): Boolean {
            return runCatching {
                val opName = opToName.invoke(null, opCode) as? String ?: return false
                val binder = SystemServiceHelper.getSystemService("appops") ?: return false
                binder.execShellCmd("set", packageName, opName, mode)
                binder.execShellCmd("set", "--uid", packageName, opName, mode)
                true
            }.getOrDefault(false)
        }
    }

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val app = getArgument(0, runtime)
        val packageName = when (app) {
            is String -> app
            is ComponentInfoWrapper -> app.packageName
            else -> return AppletResult.EMPTY_FAILURE
        }
        val mode = values[1] as? String ?: return AppletResult.EMPTY_SUCCESS
        return AppletResult.emptyResult(setMode(packageName, opCode, mode))
    }
}
