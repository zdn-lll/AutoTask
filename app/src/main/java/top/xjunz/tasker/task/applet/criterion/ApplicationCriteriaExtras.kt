/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.criterion

import android.app.ActivityManager
import android.content.ComponentName
import top.xjunz.tasker.R
import top.xjunz.tasker.bridge.ActivityManagerBridge
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.criterion.Criterion
import top.xjunz.tasker.engine.runtime.ComponentInfo
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.service.currentService
import top.xjunz.tasker.service.uiAutomation
import top.xjunz.tasker.task.applet.flow.ref.ComponentInfoWrapper

private fun packageNameOf(arg: Any?): String? {
    return when (arg) {
        is String -> arg
        is ComponentInfoWrapper -> arg.packageName
        is ComponentInfo -> arg.packageName
        else -> null
    }
}

/**
 * Matches the package or activity name of the current foreground component.
 */
class TopComponentCriterion(private val matchActivity: Boolean) : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val expected = values[0] as? Collection<*> ?: return AppletResult.EMPTY_FAILURE
        val topActivity = ActivityManagerBridge.getTopActivity()
        val target = if (topActivity != null) {
            if (matchActivity) topActivity.className else topActivity.packageName
        } else {
            val current = runCatching { currentService.getCurrentComponentInfo() }.getOrNull()
            if (current == null) return AppletResult.emptyResult(isInverted)
            if (matchActivity) current.activityName else current.packageName
        }
        val matched = target != null && expected.contains(target)
        return AppletResult.emptyResult(if (isInverted) !matched else matched)
    }
}

/**
 * Checks whether the specified package currently owns a visible window.
 */
class WindowVisibleCriterion : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val packageName = packageNameOf(getArgument(0, runtime))
            ?: return AppletResult.emptyResult(isInverted)
        val matched = runCatching {
            uiAutomation.windows.any { window ->
                val root = window.root
                root != null && root.packageName?.toString() == packageName && root.isVisibleToUser
            }
        }.getOrDefault(false)
        return AppletResult.emptyResult(if (isInverted) !matched else matched)
    }
}

/**
 * Checks whether the specified package has a recent task or a running process.
 */
class RunningStateCriterion(private val matchProcess: Boolean) : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val packageName = packageNameOf(getArgument(0, runtime))
            ?: return AppletResult.emptyResult(isInverted)
        val context = ContextBridge.getContext()
        val am = context.getSystemService(ActivityManager::class.java)
        val matched = runCatching {
            if (matchProcess) {
                val uid = context.packageManager.getApplicationInfo(packageName, 0).uid
                am.runningAppProcesses?.any { it.uid == uid } == true
            } else {
                am.getRunningTasks(Int.MAX_VALUE)?.any {
                    it.topActivity?.packageName == packageName ||
                            it.baseActivity?.packageName == packageName
                } == true
            }
        }.getOrDefault(false)
        return AppletResult.emptyResult(if (isInverted) !matched else matched)
    }
}

/**
 * Compares the time spent in the current package or activity with optional lower/upper bounds.
 * Bounds are stored in milliseconds.
 */
class DurationCriterion(private val byActivity: Boolean) : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val duration = runCatching {
            if (byActivity) currentService.getCurrentActivityDuration()
            else currentService.getCurrentPackageDuration()
        }.getOrDefault(0L)
        val lower = values[0] as? Int
        val upper = values[1] as? Int
        var matched = true
        if (lower != null) matched = matched && duration >= lower
        if (upper != null) matched = matched && duration <= upper
        return AppletResult.emptyResult(if (isInverted) !matched else matched)
    }
}

/**
 * Matches whether the target application is in the specified package list (1.4.7 `na/j`).
 * When the package list is not specified, 1.4.7 returns the localized failure
 * `failure_app_list_not_defined` ("未指定应用程序名单").
 */
class AppCollectionCriterion : Criterion<ComponentInfoWrapper, List<String>>() {

    override fun matchTarget(target: ComponentInfoWrapper, value: List<String>): AppletResult {
        return AppletResult.resultOf(target.packageName) { value.contains(it) }
    }

    override fun onMatchValueNull(runtime: TaskRuntime): AppletResult {
        return AppletResult.failed(R.string.failure_app_list_not_defined.str)
    }
}

/**
 * A criterion matching a [ComponentInfoWrapper] target against a specified page.
 * The target may come from a scope or from the first reference argument.
 */
class SpecificActivityCriterion : top.xjunz.tasker.engine.applet.criterion.Criterion<ComponentInfoWrapper, String>() {

    override fun matchTarget(target: ComponentInfoWrapper, value: String): AppletResult {
        val expected = if ('/' in value) value.substringAfter('/') else value
        val actual = target.activityName
        return AppletResult.resultOf(actual) { it == expected }
    }
}

/**
 * Convenience: convert a [ComponentName] or flattened component string to its class name.
 */
fun activityNameOf(arg: Any?): String? {
    return when (arg) {
        is String -> if ('/' in arg) arg.substringAfter('/') else arg
        is ComponentName -> arg.className
        is ComponentInfoWrapper -> arg.activityName
        else -> null
    }
}
