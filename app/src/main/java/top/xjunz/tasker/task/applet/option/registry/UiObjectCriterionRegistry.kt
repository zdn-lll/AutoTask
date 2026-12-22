/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import android.graphics.Rect
import android.view.Gravity
import android.view.accessibility.AccessibilityNodeInfo
import androidx.annotation.GravityInt
import top.xjunz.shared.utils.illegalArgument
import top.xjunz.tasker.R
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.criterion.Criterion
import top.xjunz.tasker.engine.applet.criterion.createCriterion
import top.xjunz.tasker.engine.applet.criterion.equalCriterion
import top.xjunz.tasker.engine.applet.criterion.propertyCriterion
import top.xjunz.tasker.ktx.format
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.criterion.BoundsCriterion
import top.xjunz.tasker.task.applet.criterion.NumberRangeCriterion.Companion.numberRangeCriterion
import top.xjunz.tasker.task.applet.flow.IncludeInvisibleUiObject
import top.xjunz.tasker.task.applet.flow.OptimizeSearchPerformance
import top.xjunz.tasker.task.applet.flow.UiObjectAnyChildMatches
import top.xjunz.tasker.task.applet.flow.UiObjectChildAtIndexMatches
import top.xjunz.tasker.task.applet.flow.UiObjectParentMatches
import top.xjunz.tasker.task.applet.flow.UiObjectRelativeMatches
import top.xjunz.tasker.task.applet.flow.UiObjectTarget
import top.xjunz.tasker.task.applet.value.Distance
import top.xjunz.tasker.task.applet.value.VariantArgType

/**
 * @author xjunz 2022/09/27
 */
class UiObjectCriterionRegistry(id: Int) : AppletOptionRegistry(id) {


    private inline fun <reified V : Any> nodeEqualCriterion(
        crossinline mapper: (AccessibilityNodeInfo) -> V?
    ): Criterion<UiObjectTarget, V> {
        return equalCriterion {
            mapper(it.source)
        }
    }

    private inline fun nodeTextCriterion(crossinline matcher: (String?, String) -> Boolean?)
            : Criterion<UiObjectTarget, String> {
        return createCriterion { t, v ->
            AppletResult.resultOf(t.source.text?.toString()) {
                matcher(it, v) == true
            }
        }
    }

    private inline fun nodePropertyCriterion(crossinline matcher: (AccessibilityNodeInfo) -> Boolean)
            : Applet {
        return propertyCriterion<UiObjectTarget> {
            matcher(it.source)
        }
    }

    private fun uiObjectBoundsCriterion(@GravityInt direction: Int): BoundsCriterion<UiObjectTarget> {
        return BoundsCriterion(direction) { ctx, scope, unit ->
            val childRect = Rect()
            var parentRect: Rect? = null
            val node = ctx.source
            node.getBoundsInScreen(childRect)
            val delta = when (scope) {
                Distance.SCOPE_NONE -> {
                    when (direction) {
                        // Width
                        Gravity.FILL_HORIZONTAL -> childRect.width()
                        // Height
                        Gravity.FILL_VERTICAL -> childRect.height()
                        else -> illegalArgument("direction", direction)
                    }
                }

                Distance.SCOPE_PARENT -> {
                    parentRect = Rect()
                    node.parent.getBoundsInScreen(parentRect)
                    when (direction) {
                        Gravity.START -> childRect.left - parentRect.left
                        Gravity.END -> childRect.right - parentRect.right
                        Gravity.TOP -> childRect.top - parentRect.top
                        Gravity.BOTTOM -> childRect.bottom - parentRect.bottom
                        else -> illegalArgument("direction", direction)
                    }
                }

                Distance.SCOPE_SCREEN -> when (direction) {
                    Gravity.START -> childRect.left
                    Gravity.END -> childRect.right
                    Gravity.TOP -> childRect.top
                    Gravity.BOTTOM -> childRect.bottom
                    else -> illegalArgument("direction", direction)
                }

                else -> illegalArgument("scope", scope)
            }.toFloat()
            when (unit) {
                Distance.UNIT_DP -> delta / ctx.density
                Distance.UNIT_PX -> delta
                Distance.UNIT_SCREEN_WIDTH -> delta / ctx.screenWidthPixels
                Distance.UNIT_SCREEN_HEIGHT -> delta / ctx.screenHeightPixels
                Distance.UNIT_PARENT_WIDTH -> delta / parentRect!!.width()
                Distance.UNIT_PARENT_HEIGHT -> delta / parentRect!!.height()
                else -> illegalArgument("unit", unit)
            }
        }
    }

    private fun indexInParent(node: AccessibilityNodeInfo): Int {
        val parent = node.parent ?: return -1
        for (i in 0 until parent.childCount) {
            if (parent.getChild(i) == node) return i + 1
        }
        return -1
    }

    private fun depthInRoot(node: AccessibilityNodeInfo): Int {
        val root = node.window?.root ?: return -1
        var current = node
        var depth = 0
        while (current != root) {
            current = current.parent ?: return -1
            depth++
            if (depth > 512) return -1
        }
        return depth
    }

    /**
     * Builds the 1-based child index path from the window root to [node] by walking up the
     * parent chain. Walking up is more reliable than walking down: the node returned by
     * AccessibilityWindowInfo.getRoot() may not expose its children to a UiAutomation client.
     */
    private fun indexesInRootOf(node: AccessibilityNodeInfo): IntArray? {
        val root = node.window?.root ?: return null
        val rev = ArrayList<Int>()
        var current: AccessibilityNodeInfo = node
        while (current != root) {
            val parent = current.parent ?: return null
            var idx = -1
            for (i in 0 until parent.childCount) {
                if (parent.getChild(i) == current) {
                    idx = i
                    break
                }
            }
            if (idx < 0) return null
            rev.add(idx + 1)
            current = parent
        }
        rev.reverse()
        return rev.toIntArray()
    }

    private fun matchesIndexesInRoot(node: AccessibilityNodeInfo, spec: String): Boolean {
        val indexes = spec.split('-').filter { it.isNotBlank() }
        if (indexes.isEmpty()) return false
        val expected = indexes.map { it.trim().toIntOrNull() ?: return false }
        if (expected.any { it <= 0 }) return false
        val actual = indexesInRootOf(node) ?: return false
        return actual.contentEquals(expected.toIntArray())
    }

    private fun Float.toIntOrKeep(): Number {
        if (this % 1 == 0F) {
            return toInt()
        }
        return this
    }

    private val distanceDescriber = { d: Distance ->
        val start = d.rangeStart
        val stop = d.rangeEnd
        if (start == null && stop == null) {
            R.string.no_limit.str
        } else {
            val value = when {
                start == null && stop != null ->
                    R.string.format_less_than.format(stop.toIntOrKeep())

                stop == null && start != null ->
                    R.string.format_larger_than.format(start.toIntOrKeep())

                start == stop -> R.string.format_equals_to.format(start!!.toIntOrKeep())
                else -> R.string.format_range.format(start!!.toIntOrKeep(), stop!!.toIntOrKeep())
            }
            val unit = when (d.unit) {
                Distance.UNIT_PX -> R.string.px.str
                Distance.UNIT_DP -> R.string.dip.str
                Distance.UNIT_SCREEN_WIDTH -> R.string.screen_width.str
                Distance.UNIT_SCREEN_HEIGHT -> R.string.screen_height.str
                Distance.UNIT_PARENT_WIDTH -> R.string.parent_width.str
                Distance.UNIT_PARENT_HEIGHT -> R.string.parent_height.str
                else -> illegalArgument()
            }
            if (d.scope == Distance.SCOPE_NONE) {
                "%s%s".format(value, unit)
            } else {
                val scope = when (d.scope) {
                    Distance.SCOPE_SCREEN -> R.string.screen.str
                    Distance.SCOPE_PARENT -> R.string.parent_node.str
                    else -> illegalArgument()
                }
                "%s%s(%s)".format(value, unit, R.string.relative_to.str + scope)
            }
        }
    }

    // Search options
    @AppletOrdinal(0x04_00)
    val optSearchPerformance = appletOption(R.string.opt_search_performance) {
        OptimizeSearchPerformance()
    }.withHelperText(R.string.tip_opt_search_performance)

    @AppletOrdinal(0x04_01)
    val includeInvisible = appletOption(R.string.include_invisible_ui_object) {
        IncludeInvisibleUiObject()
    }

    // Type
    @AppletOrdinal(0x00_00)
    val isType = appletOption(R.string.with_ui_object_type) {
        nodeEqualCriterion {
            it.className?.toString()
        }
    }.withPresetArray(R.array.a11y_class_names, R.array.a11y_class_full_names)
        .withAnonymousSingleValueArgument<String>()

    // ID
    @AppletOrdinal(0x00_01)
    val withId = appletOption(R.string.with_ui_object_id) {
        nodeEqualCriterion {
            it.viewIdResourceName
        }
    }.withAnonymousSingleValueArgument<String>()

    // Text
    @AppletOrdinal(0x01_00)
    val textEquals = invertibleAppletOption(R.string.with_text) {
        nodeEqualCriterion {
            it.text?.toString()
        }
    }.withAnonymousSingleValueArgument<String>()

    @AppletOrdinal(0x01_01)
    val textStartsWith = invertibleAppletOption(R.string.text_starts_with) {
        nodeTextCriterion { t, v ->
            t?.startsWith(v)
        }
    }.withAnonymousSingleValueArgument<String>()

    @AppletOrdinal(0x01_02)
    val textEndsWith = invertibleAppletOption(R.string.text_ends_with) {
        nodeTextCriterion { t, v ->
            t?.endsWith(v)
        }
    }.withAnonymousSingleValueArgument<String>()

    @AppletOrdinal(0x01_03)
    val textLengthRange = appletOption(R.string.in_length_range) {
        numberRangeCriterion<UiObjectTarget, Int> {
            it.source.text?.length ?: -1
        }
    }.withValueArgument<Int>(R.string.in_length_range, VariantArgType.INT_QUANTITY, true)
        .withDefaultRangeDescriber()

    @AppletOrdinal(0x01_04)
    val textContains = appletOption(R.string.contains_text) {
        nodeTextCriterion { t, v ->
            t?.contains(v)
        }
    }.withAnonymousSingleValueArgument<String>()

    @AppletOrdinal(0x01_05)
    val textPattern = invertibleAppletOption(R.string.text_matches_pattern) {
        nodeTextCriterion { t, v ->
            t?.matches(Regex(v))
        }
    }.withAnonymousSingleValueArgument<String>()

    @AppletOrdinal(0x01_06)
    val contentDesc = appletOption(R.string.content_desc) {
        nodeEqualCriterion {
            it.contentDescription?.toString()
        }
    }.withTitleModifier("Content Description")
        .withAnonymousSingleValueArgument<String>()

    @AppletOrdinal(0x01_07)
    val textPartlyMatches = invertibleAppletOption(R.string.text_partly_matches) {
        nodeTextCriterion { t, v ->
            t?.let { Regex(v).containsMatchIn(it) }
        }
    }.withAnonymousSingleValueArgument<String>()

    // Properties
    @AppletOrdinal(0x02_00)
    val isClickable = invertibleAppletOption(R.string.is_clickable) {
        nodePropertyCriterion {
            it.isClickable
        }
    }

    @AppletOrdinal(0x02_01)
    val isLongClickable = invertibleAppletOption(R.string.is_long_clickable) {
        nodePropertyCriterion {
            it.isLongClickable
        }
    }

    @AppletOrdinal(0x02_02)
    val isEditable = invertibleAppletOption(R.string.is_editable) {
        nodePropertyCriterion {
            it.isEditable
        }
    }.withTitleModifier("Editable")

    @AppletOrdinal(0x02_03)
    val isEnabled = invertibleAppletOption(R.string.is_enabled) {
        nodePropertyCriterion {
            it.isEnabled
        }
    }.withTitleModifier("Enabled")

    @AppletOrdinal(0x02_04)
    val isCheckable = invertibleAppletOption(R.string.is_checkable) {
        nodePropertyCriterion {
            it.isCheckable
        }
    }.withTitleModifier("Checkable")

    @AppletOrdinal(0x02_05)
    val isChecked = invertibleAppletOption(R.string.is_checked) {
        nodePropertyCriterion {
            it.isChecked
        }
    }.withTitleModifier("Checked")

    @AppletOrdinal(0x02_06)
    val isSelected = invertibleAppletOption(R.string.is_selected) {
        nodePropertyCriterion {
            it.isSelected
        }
    }.withTitleModifier("Selected")

    @AppletOrdinal(0x0207)
    val isScrollable = invertibleAppletOption(R.string.is_scrollable) {
        nodePropertyCriterion {
            it.isScrollable
        }
    }.withTitleModifier("Scrollable")

    @AppletOrdinal(0x0208)
    val childCount = invertibleAppletOption(R.string.child_node_count_in_range) {
        numberRangeCriterion<UiObjectTarget, Int> {
            it.source.childCount
        }
    }.withValueArgument<Int>(
        R.string.not_child_node_count_in_range,
        VariantArgType.INT_QUANTITY,
        true
    ).withDefaultRangeDescriber()

    @AppletOrdinal(0x0209)
    val hasId = invertibleAppletOption(R.string.has_id) {
        nodePropertyCriterion {
            !it.viewIdResourceName.isNullOrEmpty()
        }
    }

    // Position
    @AppletOrdinal(0x0300)
    val left = appletOption(R.string.left_margin) {
        uiObjectBoundsCriterion(Gravity.START)
    }.withValueArgument<Long>(R.string.left_margin, VariantArgType.BITS_BOUNDS)
        .withSingleValueDescriber(distanceDescriber)

    @AppletOrdinal(0x0301)
    val right = appletOption(R.string.right_margin) {
        uiObjectBoundsCriterion(Gravity.END)
    }.withValueArgument<Long>(R.string.right_margin, VariantArgType.BITS_BOUNDS)
        .withSingleValueDescriber(distanceDescriber)

    @AppletOrdinal(0x0302)
    val top = appletOption(R.string.top_margin) {
        uiObjectBoundsCriterion(Gravity.TOP)
    }.withValueArgument<Long>(R.string.top_margin, VariantArgType.BITS_BOUNDS)
        .withSingleValueDescriber(distanceDescriber)

    @AppletOrdinal(0x0303)
    val bottom = appletOption(R.string.bottom_margin) {
        uiObjectBoundsCriterion(Gravity.BOTTOM)
    }
        .withValueArgument<Long>(R.string.bottom_margin, VariantArgType.BITS_BOUNDS)
        .withSingleValueDescriber(distanceDescriber)

    @AppletOrdinal(0x0304)
    val width = appletOption(R.string.width) {
        uiObjectBoundsCriterion(Gravity.FILL_HORIZONTAL)
    }
        .withValueArgument<Long>(R.string.width, VariantArgType.BITS_BOUNDS)
        .withSingleValueDescriber(distanceDescriber)

    @AppletOrdinal(0x0305)
    val height = appletOption(R.string.height) {
        uiObjectBoundsCriterion(Gravity.FILL_VERTICAL)
    }
        .withValueArgument<Long>(R.string.height, VariantArgType.BITS_BOUNDS)
        .withSingleValueDescriber(distanceDescriber)
    // Hierarchy
    @AppletOrdinal(0x05_00)
    val indexInParent = appletOption(R.string.ui_object_index_in_parent) {
        createCriterion<UiObjectTarget, Int> { t, v ->
            AppletResult.emptyResult(indexInParent(t.source) == v)
        }
    }.withValueArgument<Int>(R.string.which_ui_object, VariantArgType.INT_QUANTITY)

    @AppletOrdinal(0x05_01)
    val depthInRoot = appletOption(R.string.ui_object_depth_in_root) {
        createCriterion<UiObjectTarget, Int> { t, v ->
            AppletResult.emptyResult(depthInRoot(t.source) == v)
        }
    }.withValueArgument<Int>(R.string.depth, VariantArgType.INT_QUANTITY)

    @AppletOrdinal(0x05_02)
    val indexesInRoot = appletOption(R.string.indexes_in_root) {
        createCriterion<UiObjectTarget, String> { t, v ->
            AppletResult.emptyResult(matchesIndexesInRoot(t.source, v))
        }
    }.withValueArgument<String>(R.string.indexes)
        .withHelperText(R.string.help_widget_index)

    @AppletOrdinal(0x05_03)
    val parentMatches = invertibleAppletOption(R.string.ui_object_parent_matches) {
        UiObjectParentMatches()
    }.withOptionalValueArgument<Int>(
        R.string.which_layer_of_parent,
        VariantArgType.INT_QUANTITY,
        defaultValue = 1
    ).withScopeRegistryId(BootstrapOptionRegistry.ID_UI_OBJECT_CRITERION_REGISTRY)
        .withHelperText(R.string.tip_which_layer_of_parent)

    @AppletOrdinal(0x05_04)
    val childAtIndexMatches = invertibleAppletOption(R.string.ui_object_child_at_index_matches) {
        UiObjectChildAtIndexMatches()
    }.withOptionalValueArgument<Int>(
        R.string.which_ui_object,
        VariantArgType.INT_QUANTITY,
        defaultValue = 1
    ).withScopeRegistryId(BootstrapOptionRegistry.ID_UI_OBJECT_CRITERION_REGISTRY)

    @AppletOrdinal(0x05_05)
    val relativeMatches = invertibleAppletOption(R.string.its_relative_widget_matches) {
        UiObjectRelativeMatches()
    }.withValueArgument<String>(R.string.relative_position)
        .withScopeRegistryId(BootstrapOptionRegistry.ID_UI_OBJECT_CRITERION_REGISTRY)
        .withHelperText(R.string.help_relative_position)

    @AppletOrdinal(0x05_06)
    val anyChildMatches = invertibleAppletOption(R.string.ui_object_child_matches) {
        UiObjectAnyChildMatches()
    }.withScopeRegistryId(BootstrapOptionRegistry.ID_UI_OBJECT_CRITERION_REGISTRY)

    override val categoryNames: IntArray =
        intArrayOf(
            R.string.type,
            R.string.text,
            R.string.property,
            R.string.position,
            R.string.options,
            R.string.hierarchy
        )
}