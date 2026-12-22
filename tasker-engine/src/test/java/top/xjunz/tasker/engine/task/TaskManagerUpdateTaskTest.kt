/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.task

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.4.6: 修改已启用的常驻任务后，应立即停掉旧运行时并清空旧快照（1.4.7 `ba.c.g`）。
 *
 * The task is edited in place, so by the time [TaskManager.updateTask] is called its checksum
 * has already changed and the manager cannot find it by the previous checksum anymore.
 */
class TaskManagerUpdateTaskTest {

    private class FakeTaskManager : TaskManager<Long, XTask>() {

        override fun asTask(carrier: XTask): XTask = carrier

        override val XTask.identifier: Long get() = checksum

        override fun List<XTask>.indexOfTask(identifier: Long): Int {
            return indexOfFirst { it.checksum == identifier }
        }
    }

    private fun newTask(checksum: Long) = XTask().apply {
        metadata = XTask.Metadata(title = "task-$checksum", checksum = checksum)
    }

    @Test
    fun updateTask_inPlaceEditedEnabledTaskIsHaltedAndCleared() {
        val manager = FakeTaskManager()
        val task = newTask(100L)
        manager.enableResidentTask(task)
        task.snapshots.offer(TaskSnapshot("snapshot-1", 100L, 0L))

        // Same object as the one held by the manager: simulate FlowEditorViewModel.complete().
        task.metadata = task.metadata.copy(checksum = 200L)
        manager.updateTask(100L, task)

        assertTrue("old snapshots should be cleared", task.snapshots.isEmpty())
        assertTrue("task should stay enabled", manager.getEnabledResidentTasks().contains(task))
    }

    @Test
    fun updateTask_updatedCarrierWithNewChecksumReplacesOldTask() {
        val manager = FakeTaskManager()
        val old = newTask(100L)
        manager.enableResidentTask(old)
        old.snapshots.offer(TaskSnapshot("snapshot-1", 100L, 0L))

        // Separate carrier (e.g. the remote Shizuku task manager): find by previous checksum.
        val updated = newTask(300L)
        manager.updateTask(100L, updated)

        assertTrue("old snapshots should be cleared", old.snapshots.isEmpty())
        assertTrue("updated task should be registered", manager.getEnabledResidentTasks().contains(updated))
    }
}
