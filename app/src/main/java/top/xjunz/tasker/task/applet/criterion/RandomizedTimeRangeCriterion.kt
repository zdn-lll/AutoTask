/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.criterion

import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.task.applet.util.IntValueUtil
import java.util.Calendar
import kotlin.random.Random

/**
 * The "within a time range of a day" criterion.
 *
 * When the optional `random_in_range` flag (value index 1) is set to true, the range is narrowed
 * to a random sub range on every evaluation, matching AutoTask 1.4.6 behaviour.
 */
class RandomizedTimeRangeCriterion : NumberRangeCriterion<Calendar, Int>({ calendar ->
    IntValueUtil.composeTime(
        calendar.get(Calendar.HOUR_OF_DAY),
        calendar.get(Calendar.MINUTE),
        calendar.get(Calendar.SECOND)
    )
}) {

    private fun timeToMillis(time: Int): Int {
        val (hour, min, sec) = IntValueUtil.parseTime(time)
        return ((hour * 60 + min) * 60 + sec) * 1000
    }

    private fun millisToTime(millis: Int): Int {
        val totalSec = millis / 1000
        return IntValueUtil.composeTime(totalSec / 3600, totalSec % 3600 / 60, totalSec % 60)
    }

    override fun onPrepareApply(runtime: TaskRuntime) {
        super.onPrepareApply(runtime)
        if (values[1] as? Boolean != true) return
        val range = values[0] as? List<*> ?: return
        val start = (range.getOrNull(0) as? Number)?.toInt() ?: return
        val end = (range.getOrNull(1) as? Number)?.toInt() ?: return
        if (end < start) return
        val startMs = timeToMillis(start)
        val endMs = timeToMillis(end) + 1000
        if (endMs <= startMs) return
        val a = Random.nextInt(startMs, endMs)
        val b = Random.nextInt(startMs, endMs)
        val lo = millisToTime(minOf(a, b))
        val hi = millisToTime(maxOf(a, b))
        values = values.toMutableMap().apply { put(0, listOf(lo, hi)) }
    }
}
