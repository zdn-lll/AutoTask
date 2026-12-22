/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.applet.util

import kotlin.random.Random

/**
 * Computes the concrete delay of a random suspension.
 *
 * A random delay is configured with a range `[minMillis, maxMillis]` and a precision
 * (step) `precisionMillis`. The possible values are evenly distributed from the minimum:
 *
 * ```
 * minMillis, minMillis + precisionMillis, minMillis + 2 * precisionMillis, ...
 * ```
 *
 * and never exceed `maxMillis`. Therefore the maximum reachable value may be smaller than
 * `maxMillis` if the range is not an integral multiple of the precision.
 *
 * @author xjunz 2024/04/26
 */
object RandomDelay {

    const val DEFAULT_MIN_MILLIS = 1_000

    const val DEFAULT_MAX_MILLIS = 3_000

    const val DEFAULT_PRECISION_MILLIS = 100

    /**
     * Picks a delay from `[minMillis, maxMillis]` with the given [precisionMillis].
     *
     * Invalid arguments are normalized instead of throwing: negative minimums are clamped to 0,
     * a maximum smaller than the minimum is raised to the minimum, and a non-positive precision
     * falls back to 1.
     */
    fun nextDelay(
        minMillis: Int,
        maxMillis: Int,
        precisionMillis: Int,
        random: Random = Random.Default
    ): Long {
        val min = minMillis.coerceAtLeast(0)
        val max = maxMillis.coerceAtLeast(min)
        val precision = precisionMillis.coerceAtLeast(1)
        // Use Long arithmetic so that the whole Int range can be covered without overflow.
        val stepCount = (max.toLong() - min.toLong()) / precision + 1
        return min + random.nextLong(stepCount) * precision
    }
}
