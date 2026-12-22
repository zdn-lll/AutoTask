/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import android.view.accessibility.AccessibilityNodeInfo
import top.xjunz.tasker.R
import top.xjunz.tasker.engine.applet.action.emptyArgOptimisticAction
import top.xjunz.tasker.engine.applet.action.simpleSingleArgAction
import top.xjunz.tasker.ktx.foreColored
import top.xjunz.tasker.ktx.formatSpans
import top.xjunz.tasker.service.currentService
import top.xjunz.tasker.task.applet.action.OverlayToastAction
import top.xjunz.tasker.task.applet.action.RealToastAction
import top.xjunz.tasker.task.applet.action.ShowPermissionBoardOverlayAction
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.flow.WaitForUserByBubble
import top.xjunz.tasker.task.applet.flow.ref.ComponentInfoWrapper
import top.xjunz.tasker.task.applet.value.VariantArgType

/**
 * Overlay actions introduced in AutoTask 1.4.x (registry 99): toast prompts, the bubble prompt
 * and the bounds painter. The Android toast and the bounds painter were also available in
 * earlier versions under the text/UI object registries; they are kept there for compatibility.
 */
class OverlayActionRegistry(id: Int) : AppletOptionRegistry(id) {

    private fun toastDescriber(applet: top.xjunz.tasker.engine.applet.base.Applet, t: String?): CharSequence? {
        val bolds = applet.references.values.map {
            ("\${$it}").foreColored()
        }.toTypedArray()
        return t?.formatSpans(*bolds)
    }

    @AppletOrdinal(0x0001)
    val makeToast = appletOption(R.string.make_prompt) {
        OverlayToastAction()
    }.withValueArgument<String>(R.string.msg_to_toast, VariantArgType.TEXT_FORMAT)
        .withResult<String>(R.string.displayed_text)
        .withSingleValueAppletDescriber<String> { applet, t -> toastDescriber(applet, t) }

    @AppletOrdinal(0x0002)
    val makeRealToast = appletOption(R.string.make_real_toast) {
        RealToastAction()
    }.withValueArgument<String>(R.string.msg_to_toast, VariantArgType.TEXT_FORMAT)
        .withResult<String>(R.string.displayed_text)
        .withSingleValueAppletDescriber<String> { applet, t -> toastDescriber(applet, t) }

    @AppletOrdinal(0x0003)
    val showPermissionBoardOverlay = appletOption(R.string.format_show_permission_board) {
        ShowPermissionBoardOverlayAction()
    }.withBinaryArgument<ComponentInfoWrapper, String>(
        R.string.specified_app,
        variantValueType = VariantArgType.TEXT_PACKAGE_NAME
    ).hasCompositeTitle()

    @AppletOrdinal(0x0004)
    val drawNodeBounds = appletOption(R.string.format_draw_node_bounds) {
        simpleSingleArgAction<AccessibilityNodeInfo> {
            if (it != null) {
                currentService.overlayToastBridge.drawAccessibilityBounds(it)
                true
            } else {
                false
            }
        }
    }.withRefArgument<AccessibilityNodeInfo>(R.string.ui_object)
        .hasCompositeTitle()

    @AppletOrdinal(0x0005)
    val waitForUserByBubble = appletOption(R.string.wait_for_user_by_bubble) {
        WaitForUserByBubble()
    }.withScopeRegistryId(BootstrapOptionRegistry.ID_BUBBLE_REGISTRY)

    @AppletOrdinal(0x0006)
    val clearNodeBounds = appletOption(R.string.clear_node_bounds) {
        emptyArgOptimisticAction {
            currentService.overlayToastBridge.clearAccessibilityBounds()
        }
    }
}
