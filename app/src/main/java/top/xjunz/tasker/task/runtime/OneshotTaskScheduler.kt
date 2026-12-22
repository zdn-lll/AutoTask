/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.runtime

import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import top.xjunz.tasker.engine.runtime.Event
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.engine.runtime.TaskRuntime.Companion.obtainTaskRuntime
import top.xjunz.tasker.engine.task.EventDispatcher
import top.xjunz.tasker.engine.task.TaskScheduler
import top.xjunz.tasker.engine.task.XTask
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.CoroutineContext

/**
 * @author xjunz 2023/02/22
 */
class OneshotTaskScheduler : TaskScheduler<Unit>(), EventDispatcher.Callback {

    override val taskType: Int = XTask.TYPE_ONESHOT

    private var currentActiveTask: XTask? = null

    /**
     * Pending oneshot tasks keyed by an arbitrary id (e.g. the id of a posted notification).
     *
     * These tasks are not stored in the task storage; they are built from an inline rule set and
     * stay in memory until removed by [removePendingTask] or the hosting service is destroyed.
     */
    private val pendingTasks = ConcurrentHashMap<String, XTask>()

    fun registerPendingTask(tid: String, task: XTask) {
        check(task.metadata.taskType == taskType) {
            "Unsupported task type!"
        }
        pendingTasks[tid] = task
    }

    fun removePendingTask(tid: String) {
        pendingTasks.remove(tid)
    }

    /**
     * Execute a previously registered pending task.
     *
     * @return `true` if a task was found and scheduled.
     */
    fun executePendingTask(tid: String): Boolean {
        val task = pendingTasks[tid] ?: return false
        scheduleTasks(Collections.singletonList(task), Unit)
        return true
    }

    override fun suppressAll() {
        currentActiveTask?.halt(false)
    }

    override val coroutineContext: CoroutineContext =
        Dispatchers.Default + CoroutineName("OneshotTaskScope") + SupervisorJob()

    override fun scheduleTasks(tasks: List<XTask>, arg: Unit, listener: XTask.TaskStateListener?) {
        if (isSuppressed) return
        for (task in tasks) {
            check(task.metadata.taskType == taskType) {
                "Unsupported task type!"
            }
            launch {
                task.setStateListener(listener)
                currentActiveTask = task
                task.launch(obtainTaskRuntime(task))
                currentActiveTask = null
            }
        }
    }

    fun scheduleTask(task: XTask, onCompletion: ITaskCompletionCallback) {
        if (currentActiveTask != null) return
        scheduleTasks(
            Collections.singletonList(task), Unit,
            object : XTask.TaskStateListener {
                override fun onTaskFinished(runtime: TaskRuntime) {
                    super.onTaskFinished(runtime)
                    onCompletion.onTaskCompleted(runtime.isSuccessful)
                }
            }
        )
    }

    override fun onEvents(events: Array<Event>) {
        currentActiveTask?.getRuntime()?.onNewEvents(events)
    }

}