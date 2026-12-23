/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import android.view.accessibility.AccessibilityNodeInfo
import top.xjunz.tasker.R
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.option.AppletOption
import top.xjunz.tasker.task.applet.flow.ContainsUiObject
import top.xjunz.tasker.task.applet.flow.CurrentWindowFindUiObject
import top.xjunz.tasker.task.applet.flow.UiObjectChildAtIndexMatchesFlow
import top.xjunz.tasker.task.applet.flow.UiObjectMatches
import top.xjunz.tasker.task.applet.flow.UiObjectParentMatchesFlow
import top.xjunz.tasker.task.applet.flow.UiObjectRelativeMatchesFlow
import top.xjunz.tasker.task.applet.value.VariantArgType

/**
 * @author xjunz 2023/03/13
 */
class UiObjectFlowRegistry(id: Int) : AppletOptionRegistry(id) {

    private fun AppletOption.withMatchedUiObjectResults(): AppletOption {
        return withResult<AccessibilityNodeInfo>(R.string.matched_ui_object)
            .withResult<String>(R.string.ui_object_text)
            .withResult<Int>(R.string.ui_object_center_coordinate, VariantArgType.INT_COORDINATE)
    }

    @AppletOrdinal(0)
    val containsUiObject = invertibleAppletOption(R.string.format_contains_ui_object) {
        ContainsUiObject()
    }.withRefArgument<AccessibilityNodeInfo>(R.string.target, R.string.empty)
        .withResult<AccessibilityNodeInfo>(R.string.ui_object)
        .withResult<String>(R.string.ui_object_text)
        .withResult<Int>(R.string.ui_object_center_coordinate, VariantArgType.INT_COORDINATE)
        .withScopeRegistryId(BootstrapOptionRegistry.ID_UI_OBJECT_CRITERION_REGISTRY)
        .hasCompositeTitle()

    @AppletOrdinal(1)
    val uiObjectMatches = invertibleAppletOption(R.string.format_ui_object_matches) {
        UiObjectMatches()
    }.withRefArgument<AccessibilityNodeInfo>(R.string.ui_object)
        .withResult<AccessibilityNodeInfo>(R.string.matched_ui_object)
        .withResult<String>(R.string.ui_object_text)
        .withResult<Int>(R.string.ui_object_center_coordinate, VariantArgType.INT_COORDINATE)
        .withScopeRegistryId(BootstrapOptionRegistry.ID_UI_OBJECT_CRITERION_REGISTRY)
        .hasCompositeTitle()

    @AppletOrdinal(2)
    val currentWindowContainsUiObjectMatches =
        invertibleAppletOption(R.string.current_window_contains_ui_object_matches) {
            CurrentWindowFindUiObject()
        }.withMatchedUiObjectResults()
            .withScopeRegistryId(BootstrapOptionRegistry.ID_UI_OBJECT_CRITERION_REGISTRY)

    @AppletOrdinal(3)
    val uiObjectParentMatches =
        invertibleAppletOption(R.string.format_parent_widget_matches) {
            UiObjectParentMatchesFlow()
        }.withRefArgument<AccessibilityNodeInfo>(R.string.specified_ui_object)
            .withOptionalValueArgument<Int>(
                R.string.which_layer_of_parent,
                VariantArgType.INT_QUANTITY,
                defaultValue = 1
            )
            .withMatchedUiObjectResults()
            .withScopeRegistryId(BootstrapOptionRegistry.ID_UI_OBJECT_CRITERION_REGISTRY)
            .withHelperText(R.string.tip_which_layer_of_parent)
            .hasCompositeTitle()

    @AppletOrdinal(4)
    val uiObjectChildAtIndexMatches =
        invertibleAppletOption(R.string.format_child_widget_at_index_matches) {
            UiObjectChildAtIndexMatchesFlow()
        }.withRefArgument<AccessibilityNodeInfo>(R.string.specified_ui_object)
            .withOptionalValueArgument<Int>(
                R.string.which_ui_object,
                VariantArgType.INT_QUANTITY,
                defaultValue = 1
            )
            .withMatchedUiObjectResults()
            .withScopeRegistryId(BootstrapOptionRegistry.ID_UI_OBJECT_CRITERION_REGISTRY)
            .hasCompositeTitle()

    @AppletOrdinal(5)
    val uiObjectRelativeMatches =
        invertibleAppletOption(R.string.format_relative_widget_matches) {
            UiObjectRelativeMatchesFlow()
        }.withRefArgument<AccessibilityNodeInfo>(R.string.specified_ui_object)
            .withValueArgument<String>(R.string.relative_position)
            .withMatchedUiObjectResults()
            .withScopeRegistryId(BootstrapOptionRegistry.ID_UI_OBJECT_CRITERION_REGISTRY)
            .withHelperText(R.string.help_relative_position)
            .hasCompositeTitle()
}
