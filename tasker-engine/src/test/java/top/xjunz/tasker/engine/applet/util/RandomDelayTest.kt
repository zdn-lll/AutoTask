/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.applet.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * @author xjunz 2024/04/26
 */
internal class RandomDelayTest {

    @Test
    fun testDelayIsWithinRangeAndOnPrecisionGrid() {
        val random = Random(42)
        repeat(10_000) {
            val delay = RandomDelay.nextDelay(1_000, 3_000, 100, random)
            assertTrue("Delay $delay is out of range", delay in 1_000L..3_000L)
            assertEquals("Delay $delay is not on the precision grid", 0L, (delay - 1_000) % 100)
        }
    }

    @Test
    fun testReachesBothBounds() {
        val random = Random(1)
        val picked = HashSet<Long>()
        repeat(2_000) {
            picked += RandomDelay.nextDelay(1_000, 3_000, 100, random)
        }
        assertTrue("Minimum is never picked", 1_000L in picked)
        assertTrue("Maximum is never picked", 3_000L in picked)
    }

    @Test
    fun testPrecisionGridStartsAtMin() {
        val random = Random(7)
        repeat(1_000) {
            val delay = RandomDelay.nextDelay(1_050, 2_100, 100, random)
            assertTrue("Delay $delay is out of range", delay in 1_050L..2_100L)
            assertEquals("Delay $delay is not on the precision grid", 0L, (delay - 1_050) % 100)
        }
    }

    @Test
    fun testSingleValueRange() {
        val random = Random(0)
        repeat(100) {
            assertEquals(1_234L, RandomDelay.nextDelay(1_234, 1_234, 100, random))
        }
    }

    @Test
    fun testPrecisionLargerThanRange() {
        val random = Random(0)
        repeat(100) {
            assertEquals(1_000L, RandomDelay.nextDelay(1_000, 1_050, 100, random))
        }
    }

    @Test
    fun testInvalidArgumentsAreNormalized() {
        val random = Random(0)
        repeat(100) {
            assertEquals(2_000L, RandomDelay.nextDelay(2_000, 1_000, 100, random))
            val delay = RandomDelay.nextDelay(-100, 50, 0, random)
            assertTrue("Delay $delay is out of range", delay in 0L..50L)
            assertEquals(0L, delay % 1)
        }
    }

    @Test
    fun testWholeIntRangeDoesNotOverflow() {
        val random = Random(0)
        repeat(1_000) {
            val delay = RandomDelay.nextDelay(0, Int.MAX_VALUE, 1, random)
            assertTrue("Delay $delay is out of range", delay in 0L..Int.MAX_VALUE.toLong())
        }
    }
}
