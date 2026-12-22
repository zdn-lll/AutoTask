/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.value

import top.xjunz.tasker.engine.applet.base.Applet

/**
 * @author xjunz 2023/01/13
 */
object VariantArgType {

    /**
     * A bit mask indicating that a variant type is not responsible for type matching.
     */
    private const val MASK_IGNORE_VARIANT_TYPE_WHEN_MATCHING = 1 shl 24

    const val NONE = -1

    const val BITS_SWIPE = 1 shl 16 or Applet.ARG_TYPE_LONG

    const val BITS_SCROLL = 2 shl 16 or Applet.ARG_TYPE_LONG

    const val BITS_LONG_DURATION = 3 shl 16 or Applet.ARG_TYPE_LONG

    const val LONG_TIME = 4 shl 16 or Applet.ARG_TYPE_LONG

    const val BITS_BOUNDS = 5 shl 16 or Applet.ARG_TYPE_LONG

    const val INT_COORDINATE = 1 shl 16 or Applet.ARG_TYPE_INT

    const val INT_INTERVAL = 2 shl 16 or Applet.ARG_TYPE_INT

    const val INT_INTERVAL_XY = 3 shl 16 or Applet.ARG_TYPE_INT

    const val INT_QUANTITY = 4 shl 16 or Applet.ARG_TYPE_INT

    const val INT_ROTATION = 5 shl 16 or Applet.ARG_TYPE_INT

    const val INT_TIME_OF_DAY = 6 shl 16 or Applet.ARG_TYPE_INT

    const val INT_MONTH = 7 shl 16 or Applet.ARG_TYPE_INT

    const val INT_DAY_OF_MONTH = 8 shl 16 or Applet.ARG_TYPE_INT

    const val INT_DAY_OF_WEEK = 9 shl 16 or Applet.ARG_TYPE_INT

    const val INT_HOUR_OF_DAY = 10 shl 16 or Applet.ARG_TYPE_INT

    const val INT_MIN_OR_SEC = 11 shl 16 or Applet.ARG_TYPE_INT

    const val INT_PERCENT = 12 shl 16 or Applet.ARG_TYPE_INT

    const val TEXT_PACKAGE_NAME = 1 shl 16 or Applet.ARG_TYPE_TEXT

    const val TEXT_ACTIVITY = 2 shl 16 or Applet.ARG_TYPE_TEXT

    const val TEXT_PANE_TITLE = 3 shl 16 or Applet.ARG_TYPE_TEXT

    const val TEXT_GESTURES = 4 shl 16 or Applet.ARG_TYPE_TEXT

    const val TEXT_FILE_PATH = 5 shl 16 or Applet.ARG_TYPE_TEXT

    const val TEXT_FORMAT =
        6 shl 16 or Applet.ARG_TYPE_TEXT or MASK_IGNORE_VARIANT_TYPE_WHEN_MATCHING

    const val TEXT_VIBRATION_PATTERN = 7 shl 16 or Applet.ARG_TYPE_TEXT

    const val TEXT_WIFI_SSID = 8 shl 16 or Applet.ARG_TYPE_TEXT

    /** Indexes into `R.array.battery_capacity_change_directions`: 0 increase, 1 decrease. */
    const val INT_BATTERY_CHANGE_DIRECTION = 13 shl 16 or Applet.ARG_TYPE_INT

    /** Indexes into `R.array.battery_power_types`: AC/USB/wireless/dock. */
    const val INT_BATTERY_POWER_TYPE = 14 shl 16 or Applet.ARG_TYPE_INT

    /** Indexes into `R.array.package_add_types`: 0 new install, 1 replacement. */
    const val INT_PACKAGE_ADD_TYPE = 15 shl 16 or Applet.ARG_TYPE_INT

    /** Indexes into `R.array.time_change_granularity`: second/minute/hour. */
    const val INT_TIME_GRANULARITY = 16 shl 16 or Applet.ARG_TYPE_INT

    /** Indexes into `R.array.file_write_modes`: 0 append, 1 clear before writing. */
    const val INT_FILE_WRITE_MODE = 17 shl 16 or Applet.ARG_TYPE_INT

    /** Indexes into `R.array.audio_stream_types`, mapped to AudioManager stream constants. */
    const val INT_AUDIO_STREAM_TYPE = 18 shl 16 or Applet.ARG_TYPE_INT

    /** Indexes into `R.array.audio_adjust_directions`, mapped to AudioManager adjust constants. */
    const val INT_AUDIO_ADJUST_DIRECTION = 19 shl 16 or Applet.ARG_TYPE_INT

    /** A boolean value supplied as either `true` or `false`. */
    const val BOOLEAN = 20 shl 16 or Applet.ARG_TYPE_BOOLEAN

    /** A ringtone Uri picked with the system ringtone picker. */
    const val TEXT_RINGTONE = 9 shl 16 or Applet.ARG_TYPE_TEXT

    /** Notification collision strategy: override, new, or skip. */
    const val INT_NOTIFICATION_OVERRIDE_STRATEGY = 21 shl 16 or Applet.ARG_TYPE_INT

    /** AppOps mode string, selected from the six entries of R.array.app_ops_modes. */
    const val TEXT_APP_OPS_MODE = 12 shl 16 or Applet.ARG_TYPE_TEXT

    /** Task identifier selected from the list of resident tasks. */
    const val TEXT_RESIDENT_TASK_ID = 13 shl 16 or Applet.ARG_TYPE_TEXT

    /** Task identifier selected from the list of oneshot tasks. */
    const val TEXT_ONESHOT_TASK_ID = 14 shl 16 or Applet.ARG_TYPE_TEXT

    /** Root index path of a UI object, picked with the floating inspector. */
    const val TEXT_UI_INDEXES = 15 shl 16 or Applet.ARG_TYPE_TEXT

    /** Relative position of a UI object, picked with the floating inspector. */
    const val TEXT_UI_RELATIVE = 16 shl 16 or Applet.ARG_TYPE_TEXT

    fun shouldIgnoreVariantTypeWhenMatching(type: Int): Boolean {
        return type == NONE || type and MASK_IGNORE_VARIANT_TYPE_WHEN_MATCHING != 0
    }

    fun getRawType(variantType: Int): Int {
        return variantType and 0xFFFF
    }
}