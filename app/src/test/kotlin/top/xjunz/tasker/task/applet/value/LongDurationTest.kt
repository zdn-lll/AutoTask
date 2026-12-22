/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.value

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.3.2: 修复【暂停执行指定时长】指定【天】时会导致崩溃的问题。
 *
 * With the old Int multiplication, `day * 86_400_000` overflowed to a negative value once the
 * day part reached 25, and `XTask.pause` then failed its `duration > 0` check.
 */
class LongDurationTest {

    @Test
    fun toMilliseconds_largeDaysDoNotOverflow() {
        assertEquals(25L * 86_400_000L, LongDuration(25, 0, 0, 0).toMilliseconds())
        assertEquals(
            31L * 86_400_000L + 59L * 3_600_000L + 59L * 60_000L + 59L * 1000L,
            LongDuration(31, 59, 59, 59).toMilliseconds()
        )
        assertTrue(LongDuration(31, 0, 0, 0).toMilliseconds() > 0)
    }

    @Test
    fun parsedComposedValueKeepsDayPart() {
        val composed = LongDuration.COMPOSER.compose(25, 1, 2, 3)
        val parsed = LongDuration.parse(composed)
        assertEquals(25, parsed.day)
        assertEquals(1, parsed.hour)
        assertEquals(2, parsed.min)
        assertEquals(3, parsed.sec)
        assertEquals(
            25L * 86_400_000L + 3_600_000L + 120_000L + 3_000L,
            parsed.toMilliseconds()
        )
    }
}
