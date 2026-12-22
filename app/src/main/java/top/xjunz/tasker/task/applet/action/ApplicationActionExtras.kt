/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import android.content.Intent
import android.net.Uri
import android.os.Build
import top.xjunz.tasker.R
import top.xjunz.tasker.bridge.ActivityManagerBridge
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.bridge.PackageManagerBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.ComponentInfo
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.task.applet.flow.ref.ComponentInfoWrapper

private fun packageNameOf(arg: Any?): String? {
    return when (arg) {
        is String -> arg
        is ComponentInfoWrapper -> arg.packageName
        is ComponentInfo -> arg.packageName
        else -> null
    }
}

private fun taskIdOf(task: android.app.ActivityManager.RunningTaskInfo): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) task.taskId else task.id
}

/**
 * Launches an app. When [tryMoveToFront] is enabled and the app is present in the recent tasks,
 * the existing task is moved to the front instead of starting a new instance (AutoTask 1.4.7).
 */
class LaunchAppAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val arg = getArgument(0, runtime)
        val packageName = packageNameOf(arg) ?: return AppletResult.EMPTY_FAILURE
        val tryMoveToFront = values[1] as? Boolean ?: false
        if (tryMoveToFront) {
            val tasks = ActivityManagerBridge.getRunningTasks(Int.MAX_VALUE)
            val task = tasks.firstOrNull {
                it.topActivity?.packageName == packageName || it.baseActivity?.packageName == packageName
            }
            if (task != null && ActivityManagerBridge.moveTaskToFront(taskIdOf(task))) {
                return AppletResult.EMPTY_SUCCESS
            }
        }
        val component = PackageManagerBridge.getLaunchIntentFor(packageName)?.component
            ?: return AppletResult.EMPTY_FAILURE
        ActivityManagerBridge.startComponent(component)
        return AppletResult.EMPTY_SUCCESS
    }
}

/**
 * Brings an existing task to the front, or launches the app if it has no task.
 */
class MoveAppToFrontAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val packageName = packageNameOf(getArgument(0, runtime)) ?: return AppletResult.EMPTY_FAILURE
        val tasks = ActivityManagerBridge.getRunningTasks(Int.MAX_VALUE)
        val task = tasks.firstOrNull {
            it.topActivity?.packageName == packageName || it.baseActivity?.packageName == packageName
        }
        if (task != null && ActivityManagerBridge.moveTaskToFront(taskIdOf(task))) {
            return AppletResult.EMPTY_SUCCESS
        }
        val component = PackageManagerBridge.getLaunchIntentFor(packageName)?.component
            ?: return AppletResult.EMPTY_FAILURE
        ActivityManagerBridge.startComponent(component)
        return AppletResult.EMPTY_SUCCESS
    }
}

/**
 * Returns to a previous task. Defaults to the immediately previous task (1).
 */
class SwitchToPreviousAppAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val times = (values[0] as? Int ?: 1).coerceAtLeast(1)
        val tasks = ActivityManagerBridge.getRunningTasks(times + 1)
        val task = tasks.getOrNull(times)
            ?: return AppletResult.failed(R.string.failure_app_not_found.str)
        if (ActivityManagerBridge.moveTaskToFront(taskIdOf(task))) {
            return AppletResult.EMPTY_SUCCESS
        }
        val component = task.topActivity ?: task.baseActivity
            ?: return AppletResult.EMPTY_FAILURE
        ActivityManagerBridge.startComponent(component)
        return AppletResult.EMPTY_SUCCESS
    }
}

private fun openUri(uri: String, pkg: String?): AppletResult {
    return try {
        val intent = Intent(Intent.ACTION_VIEW)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (pkg != null) intent.setPackage(pkg)
        intent.data = Uri.parse(uri)
        ContextBridge.getContext().startActivity(intent)
        AppletResult.EMPTY_SUCCESS
    } catch (t: Throwable) {
        // 1.3.1 / 1.4.7 na.w: report the failure instead of propagating the exception
        AppletResult.failed(t.message ?: t.toString())
    }
}

/**
 * Opens a URI with the default handler.
 */
class ViewUriAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val uri = getArgument(0, runtime) as? String ?: return AppletResult.EMPTY_FAILURE
        return openUri(uri, null)
    }
}

/**
 * Opens a URI with a specific package.
 */
class ViewUriViaPackageAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val pkg = packageNameOf(getArgument(0, runtime)) ?: return AppletResult.EMPTY_FAILURE
        val uri = getArgument(1, runtime) as? String ?: return AppletResult.EMPTY_FAILURE
        return openUri(uri, pkg)
    }
}
