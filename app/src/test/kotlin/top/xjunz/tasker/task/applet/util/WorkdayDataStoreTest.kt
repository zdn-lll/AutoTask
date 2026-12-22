package top.xjunz.tasker.task.applet.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class WorkdayDataStoreTest {

    private fun isWorkday(year: Int, month: Int, day: Int): Boolean {
        val calendar = Calendar.getInstance().apply {
            clear()
            set(year, month - 1, day, 12, 0, 0)
        }
        return WorkdayDataStore.isStatutoryWorkday(null, calendar)
    }

    @Test
    fun builtinScheduleMatchesOfficialHolidaysAndMakeups() {
        assertFalse(isWorkday(2026, 10, 1))
        assertTrue(isWorkday(2026, 10, 10))
        assertFalse(isWorkday(2026, 2, 15))
        assertTrue(isWorkday(2026, 2, 14))
        assertFalse(isWorkday(2025, 1, 28))
        assertTrue(isWorkday(2025, 1, 26))
        assertFalse(isWorkday(2024, 2, 10))
        assertTrue(isWorkday(2024, 2, 4))
        assertTrue(isWorkday(2027, 10, 9))
    }

    @Test
    fun normalWeekdaysAndWeekendsFallBackWhenNotListed() {
        assertTrue(isWorkday(2026, 12, 22)) // Tuesday
        assertTrue(isWorkday(2024, 12, 31)) // Tuesday
        assertFalse(isWorkday(2024, 12, 28)) // Saturday
        assertFalse(isWorkday(2026, 12, 20)) // Sunday
    }
}
