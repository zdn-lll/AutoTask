/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.inspector

import androidx.annotation.StringRes
import top.xjunz.tasker.R
import top.xjunz.tasker.ktx.str

/**
 * @author xjunz 2022/10/31
 */
enum class InspectorMode(@StringRes labelRes: Int) {

    COMPONENT(R.string.component_info), UI_OBJECT(R.string.ui_object),
    UI_OBJECT_INDEXES(R.string.ui_object_indexes),
    UI_OBJECT_RELATIVES(R.string.ui_object_relatives),
    COORDS(R.string.coords), GESTURE_RECORDER(R.string.record_gesture),
    TASK_ASSISTANT(R.string.task_assistant),
    INSTANT_RUN_ASSISTANT(R.string.task_assistant);

    val label: String = labelRes.str
}