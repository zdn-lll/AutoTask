/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import top.xjunz.tasker.R
import top.xjunz.tasker.engine.applet.action.emptyArgOptimisticAction
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.ktx.text
import top.xjunz.tasker.task.applet.action.CrashServiceAction
import top.xjunz.tasker.task.applet.action.PauseFor
import top.xjunz.tasker.task.applet.action.PauseForCurrentActivityAction
import top.xjunz.tasker.task.applet.action.PauseForCurrentPackageAction
import top.xjunz.tasker.task.applet.action.PauseUntilTomorrow
import top.xjunz.tasker.task.applet.action.ScheduleOneshotTaskAction
import top.xjunz.tasker.task.applet.action.StopServiceAction
import top.xjunz.tasker.task.applet.action.ToggleResidentTaskAction
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.value.LongDuration
import top.xjunz.tasker.task.applet.value.VariantArgType
import top.xjunz.tasker.task.runtime.LocalTaskManager
import top.xjunz.tasker.task.storage.TaskStorage

/**
 * Task and automator-service control actions introduced in AutoTask 1.4.x.
 */
class TaskActionRegistry(id: Int) : AppletOptionRegistry(id) {

    private fun taskTitle(taskId: String?): CharSequence {
        if (taskId == null) return R.string.unknown_task.text
        val task = TaskStorage.getAllTasks().firstOrNull {
            it.metadata.identifier == taskId
        }
        return task?.title ?: R.string.unknown_task.text
    }

    @AppletOrdinal(0x0000)
    val crashService = appletOption(R.string.crash_service) {
        CrashServiceAction()
    }

    @AppletOrdinal(0x0001)
    val stopService = appletOption(R.string.stop_service) {
        StopServiceAction()
    }.withHelperText(R.string.tip_stop_service)

    @AppletOrdinal(0x0002)
    val disableTask = appletOption(R.string.disable_current_task) {
        emptyArgOptimisticAction {
            LocalTaskManager.removeTask(it.attachingTask)
            TaskStorage.toggleTaskFilename(it.attachingTask)
        }
    }.withHelperText(R.string.tip_deactivate_task)

    @AppletOrdinal(0x0003)
    val toggleResidentTask = invertibleAppletOption(R.string.enable_resident_task) {
        ToggleResidentTaskAction()
    }.withValueArgument<String>(
        R.string.resident_task,
        VariantArgType.TEXT_RESIDENT_TASK_ID
    ).withSingleValueAppletDescriber<String> { _, taskId ->
        taskTitle(taskId)
    }

    @AppletOrdinal(0x0004)
    val scheduleOneshotTask = appletOption(R.string.schedule_oneshot_task) {
        ScheduleOneshotTaskAction()
    }.withValueArgument<String>(
        R.string.oneshot_task,
        VariantArgType.TEXT_ONESHOT_TASK_ID
    ).withOptionalValueArgument<Boolean>(
        R.string.wait_for_completion,
        VariantArgType.BOOLEAN,
        defaultValue = true
    ).withValuesDescriber { _, values ->
        taskTitle(values[0] as? String)
    }.withHelperText(R.string.tip_wait_for_oneshot_task)

    @AppletOrdinal(0x0005)
    val pauseUntilTomorrow = appletOption(R.string.pause_until_tomorrow) {
        PauseUntilTomorrow()
    }

    @AppletOrdinal(0x0006)
    val pauseFor = appletOption(R.string.pause_for) {
        PauseFor()
    }.withValueArgument<Long>(R.string.specified_duration, VariantArgType.BITS_LONG_DURATION)
        .withSingleValueAppletDescriber<Long> { _, duration ->
            checkNotNull(duration)
            val parsed = LongDuration.parse(duration)
            buildString {
                if (parsed.day != 0) {
                    append(parsed.day)
                    append(R.string.day.str)
                }
                if (parsed.hour != 0) {
                    append(parsed.hour)
                    append(R.string.hour.str)
                }
                if (parsed.min != 0) {
                    append(parsed.min)
                    append(R.string.minute.str)
                }
                if (parsed.sec != 0) {
                    append(parsed.sec)
                    append(R.string.second.str)
                }
            }
        }

    @AppletOrdinal(0x0007)
    val pauseForCurrentPackage = appletOption(R.string.pause_until_next_app_enter) {
        PauseForCurrentPackageAction()
    }

    @AppletOrdinal(0x0008)
    val pauseForCurrentActivity = appletOption(R.string.pause_until_next_act_enter) {
        PauseForCurrentActivityAction()
    }
}
