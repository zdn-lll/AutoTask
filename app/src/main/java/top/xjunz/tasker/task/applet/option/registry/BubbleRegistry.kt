/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import top.xjunz.tasker.R
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.flow.BubbleAutoDismissEventsFlow
import top.xjunz.tasker.task.applet.flow.BubbleDurationApplet
import top.xjunz.tasker.task.applet.flow.BubbleRuleSetFlow
import top.xjunz.tasker.task.applet.flow.BubbleTimeoutAsSuccessApplet
import top.xjunz.tasker.task.applet.flow.BubbleTitleApplet
import top.xjunz.tasker.task.applet.value.VariantArgType

/**
 * The configuration options of a bubble prompt (registry 98). These options are nested inside
 * [top.xjunz.tasker.task.applet.flow.WaitForUserByBubble].
 */
class BubbleRegistry(id: Int) : AppletOptionRegistry(id) {

    @AppletOrdinal(0x0000)
    val title = appletOption(R.string.bubble_text) {
        BubbleTitleApplet()
    }.withValueArgument<String>(R.string.bubble_text, VariantArgType.TEXT_FORMAT)

    @AppletOrdinal(0x0001)
    val duration = appletOption(R.string.display_duration) {
        BubbleDurationApplet()
    }.withValueArgument<Float>(R.string.display_duration)
        .withValidator { applet ->
            val seconds = applet.values[0] as? Float
            if (seconds != null && (seconds < 1f || seconds > 10f)) {
                0 to R.string.error_input_not_in_range
            } else {
                null
            }
        }

    @AppletOrdinal(0x0002)
    val timeOutAsSuccess = appletOption(R.string.timeout_as_success) {
        BubbleTimeoutAsSuccessApplet()
    }.withHelperText(R.string.tip_timeout_as_success)

    @AppletOrdinal(0x0003)
    val setAutoDismissEvents = appletOption(R.string.auto_dismiss_when) {
        BubbleAutoDismissEventsFlow()
    }.withScopeRegistryId(BootstrapOptionRegistry.ID_EVENT_FILTER_REGISTRY)

    @AppletOrdinal(0x0005)
    val doOnBubbleConfirmed = appletOption(R.string.do_on_bubble_confirmed) {
        BubbleRuleSetFlow(true)
    }

    @AppletOrdinal(0x0007)
    val doOnBubbleCancelled = appletOption(R.string.do_on_bubble_cancelled) {
        BubbleRuleSetFlow(false)
    }
}
