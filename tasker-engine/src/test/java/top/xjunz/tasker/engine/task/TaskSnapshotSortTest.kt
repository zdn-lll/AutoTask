/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.task

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests the "furthest run first" ordering of run history snapshots (1.3.2 / 1.4.7 `ba/j`).
 */
internal class TaskSnapshotSortTest {

    private fun snapshot(id: String, successes: Int, hierarchy: Long, start: Long): TaskSnapshot {
        return TaskSnapshot(id, 0L, start, start + 10).apply {
            repeat(successes) { this.successes.add(it.toLong()) }
            lastStartedHierarchy = hierarchy
        }
    }

    @Test
    fun ordersByFurthestRun() {
        val a = snapshot("a", 1, 2L, 100)     // path [1]
        val b = snapshot("b", 2, 1L, 50)      // path [0], more successes
        val c = snapshot("c", 1, 2L, 200)     // path [1], later start
        val d = snapshot("d", 1, 257L, 300)   // path [0, 1]
        val sorted = listOf(d, a, c, b)
            .sortedWith(TaskSnapshot.BY_FURTHEST_RUN)
            .map { it.id }
        assertEquals(listOf("b", "c", "a", "d"), sorted)
    }

    @Test
    fun treatsEqualSnapshotsAsEqual() {
        val a = snapshot("a", 3, 257L, 100)
        val b = snapshot("b", 3, 257L, 100)
        assertEquals(0, TaskSnapshot.BY_FURTHEST_RUN.compare(a, b))
    }

    @Test
    fun deeperHierarchyOnlyWinsWhenEqualOnPrefix() {
        val shallow = snapshot("shallow", 2, 1L, 10)       // [0]
        val deep = snapshot("deep", 2, 129L, 10)           // [0, 0]
        val sorted = listOf(shallow, deep)
            .sortedWith(TaskSnapshot.BY_FURTHEST_RUN)
            .map { it.id }
        // Same prefix up to the shortest path -> considered equal by path, then by start time.
        assertEquals(listOf("shallow", "deep"), sorted)
    }
}
