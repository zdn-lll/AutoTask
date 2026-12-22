/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import top.xjunz.tasker.R
import top.xjunz.tasker.engine.applet.action.simpleSingleNonNullArgAction
import top.xjunz.tasker.ktx.foreColored
import top.xjunz.tasker.ktx.format
import top.xjunz.tasker.ktx.formatSpans
import top.xjunz.tasker.service.uiDevice
import top.xjunz.tasker.task.applet.action.GestureAction
import top.xjunz.tasker.task.applet.action.UnlockGestureAction
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.util.IntValueUtil
import top.xjunz.tasker.task.applet.value.VariantArgType
import top.xjunz.tasker.task.gesture.SerializableInputEvent

/**
 * @author xjunz 2023/01/07
 */
class GestureActionRegistry(id: Int) : AppletOptionRegistry(id) {

    @AppletOrdinal(0x00_00)
    val click = appletOption(R.string.format_click) {
        simpleSingleNonNullArgAction<Int> {
            val point = IntValueUtil.parseXY(it)
            uiDevice.click(point.x, point.y)
        }
    }.withUnaryArgument<Int>(
        R.string.specified_coordinate,
        variantValueType = VariantArgType.INT_COORDINATE
    ).withSingleValueDescriber<Int> {
        val point = IntValueUtil.parseXY(it)
        R.string.format_coordinate.format(point.x, point.y)
    }.hasCompositeTitle()

    @AppletOrdinal(0x00_01)
    val longClick = appletOption(R.string.format_long_click) {
        simpleSingleNonNullArgAction<Int> {
            val point = IntValueUtil.parseXY(it)
            uiDevice.longClick(point.x, point.y)
        }
    }.withUnaryArgument<Int>(
        R.string.specified_coordinate,
        variantValueType = VariantArgType.INT_COORDINATE
    ).hasCompositeTitle()

    @AppletOrdinal(0x00_02)
    val performCustomGestures = appletOption(R.string.perform_custom_gestures) {
        GestureAction()
    }.withUnaryArgument<SerializableInputEvent>(
        R.string.gesture, variantValueType = VariantArgType.TEXT_GESTURES
    ).withResult<SerializableInputEvent>(R.string.gesture, VariantArgType.TEXT_GESTURES)
        .withSingleValueDescriber<List<SerializableInputEvent>> {
            R.string.format_gestures_desc.formatSpans(it.size.toString().foreColored())
        }

    @AppletOrdinal(0x00_03)
    val performUnlockGesture = appletOption(R.string.perform_unlock_device_gestures) {
        UnlockGestureAction()
    }.withUnaryArgument<SerializableInputEvent>(
        R.string.gesture, variantValueType = VariantArgType.TEXT_GESTURES
    ).withOptionalValueArgument<Boolean>(
        R.string.auto_awaken_screen,
        VariantArgType.BOOLEAN,
        defaultValue = true
    ).withOptionalValueArgument<Int>(
        R.string.delay_before_gestures,
        VariantArgType.INT_INTERVAL,
        defaultValue = 500
    ).withValuesDescriber { _, values ->
        val gestures = values[0] as? List<*>
        if (gestures == null) {
            null
        } else {
            R.string.format_gestures_desc.formatSpans(gestures.size.toString().foreColored())
        }
    }.withHelperText(R.string.tip_unlock_gesture)

}