/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import android.os.Handler
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.service.currentService
import top.xjunz.tasker.task.runtime.ITaskCompletionCallback
import top.xjunz.tasker.task.runtime.LocalTaskManager
import top.xjunz.tasker.task.runtime.LocalTaskManager.isEnabled
import top.xjunz.tasker.task.storage.TaskStorage
import kotlin.coroutines.resume

/** Toggles a resident task between enabled and disabled. */
class ToggleResidentTaskAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val taskId = values[0] as? String ?: return AppletResult.EMPTY_FAILURE
        val task = TaskStorage.getAllTasks().firstOrNull {
            it.metadata.identifier == taskId
        } ?: return AppletResult.EMPTY_FAILURE
        if (!task.isResident) return AppletResult.EMPTY_FAILURE
        val shouldEnable = !isInverted
        if (shouldEnable == task.isEnabled) return AppletResult.EMPTY_SUCCESS
        val result = runCatching {
            if (shouldEnable) {
                LocalTaskManager.enableResidentTask(task)
            } else {
                LocalTaskManager.removeTask(task)
            }
            TaskStorage.toggleTaskFilename(task)
        }.getOrDefault(false)
        return AppletResult.emptyResult(result)
    }
}

/** Launches a oneshot task, optionally waiting for its completion. */
class ScheduleOneshotTaskAction : Applet() {

    private fun callback(onCompletion: (Boolean) -> Unit): ITaskCompletionCallback {
        return object : ITaskCompletionCallback.Stub() {
            override fun onTaskCompleted(isSuccessful: Boolean) {
                onCompletion(isSuccessful)
            }
        }
    }

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val taskId = values[0] as? String ?: return AppletResult.EMPTY_FAILURE
        val task = TaskStorage.getAllTasks().firstOrNull {
            it.metadata.identifier == taskId
        } ?: return AppletResult.EMPTY_FAILURE
        if (!task.isOneshot) return AppletResult.EMPTY_FAILURE
        val waitForCompletion = values[1] as? Boolean ?: true
        val service = currentService
        if (!waitForCompletion) {
            val launched = runCatching {
                service.scheduleOneshotTask(task, callback {})
                true
            }.getOrDefault(false)
            return AppletResult.emptyResult(launched)
        }
        return suspendCancellableCoroutine<AppletResult> { cont ->
            val cb = callback { succeeded ->
                if (cont.isActive) cont.resume(AppletResult.emptyResult(succeeded))
            }
            runCatching { service.scheduleOneshotTask(task, cb) }
                .onFailure { if (cont.isActive) cont.resume(AppletResult.EMPTY_FAILURE) }
        }
    }
}

/** Pauses the current task until the user leaves and re-enters the current app. */
class PauseForCurrentPackageAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val initialPackage = currentService.getCurrentComponentInfo().packageName
        if (initialPackage.isEmpty()) return AppletResult.EMPTY_FAILURE
        runtime.isSuspending = true
        try {
            var left = false
            while (true) {
                delay(200)
                val current = currentService.getCurrentComponentInfo().packageName
                if (!left) {
                    if (current != initialPackage) left = true
                } else if (current == initialPackage) {
                    return AppletResult.EMPTY_SUCCESS
                }
            }
        } finally {
            runtime.isSuspending = false
        }
    }
}

/** Pauses the current task until the user leaves and re-enters the current page. */
class PauseForCurrentActivityAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val initial = currentService.getCurrentComponentInfo()
        if (initial.packageName.isEmpty() || initial.activityName == null) {
            return AppletResult.EMPTY_FAILURE
        }
        runtime.isSuspending = true
        try {
            var left = false
            while (true) {
                delay(200)
                val current = currentService.getCurrentComponentInfo()
                val samePage = current.packageName == initial.packageName &&
                    current.activityName == initial.activityName
                if (!left) {
                    if (!samePage) left = true
                } else if (samePage) {
                    return AppletResult.EMPTY_SUCCESS
                }
            }
        } finally {
            runtime.isSuspending = false
        }
    }
}

/** Deliberately crashes the automator service for testing crash handling. */
class CrashServiceAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val looper = currentService.looper
        Handler(looper).post {
            throw IllegalStateException("Don't panic, this is part of the plan :)")
        }
        return AppletResult.EMPTY_SUCCESS
    }
}

/** Stops the automator service. */
class StopServiceAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        runCatching { currentService.destroy() }
        return AppletResult.EMPTY_SUCCESS
    }
}
