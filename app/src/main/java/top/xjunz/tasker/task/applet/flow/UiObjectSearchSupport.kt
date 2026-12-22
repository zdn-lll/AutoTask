/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.flow

import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.base.Flow
import top.xjunz.tasker.engine.applet.util.forEachApplet
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.task.applet.option.AppletOptionFactory

/**
 * Search option which makes the UI object search include invisible nodes.
 */
class IncludeInvisibleUiObject : Applet() {

    override fun shouldBeSkipped(runtime: TaskRuntime): Boolean = true

    override suspend fun apply(runtime: TaskRuntime): AppletResult = AppletResult.EMPTY_SUCCESS
}

/**
 * Search option which allows the UI object search to use the text/id lookup APIs of the
 * accessibility framework instead of walking the whole tree.
 */
class OptimizeSearchPerformance : Applet() {

    override fun shouldBeSkipped(runtime: TaskRuntime): Boolean = true

    override suspend fun apply(runtime: TaskRuntime): AppletResult = AppletResult.EMPTY_SUCCESS
}

internal inline fun <reified T : Applet> Flow.hasEnabledApplet(): Boolean {
    var found = false
    forEachApplet {
        if (it is T && it.isEnabled) {
            found = true
            true
        } else {
            false
        }
    }
    return found
}

internal data class UiSearchHint(val isText: Boolean, val value: String)

/**
 * Collects search hints from the criteria of this flow.
 *
 * A hint is only collected when the criteria form a pure conjunction (AND) of enabled,
 * non-inverted criteria, so the hinted lookup is guaranteed to return a superset of the
 * matched nodes. As soon as the rule set contains nested flows or disjunctive/inverted
 * criteria, no hint is used and the search falls back to a full traversal.
 */
internal fun Flow.collectUiSearchHints(): List<UiSearchHint> {
    val registry = AppletOptionFactory.uiObjectRegistry
    val idId = registry.withId.appletId
    val textIds = intArrayOf(
        registry.textEquals.appletId,
        registry.textContains.appletId,
        registry.textStartsWith.appletId
    )
    val hints = ArrayList<UiSearchHint>()
    for (child in this) {
        if (child is Flow) return emptyList()
        if (!child.isEnabled || child.isInverted || !child.isAnd) return emptyList()
        val value = child.values[0] as? String ?: continue
        if (value.isEmpty()) continue
        when (child.appletId) {
            idId -> hints.add(UiSearchHint(false, value))
            in textIds -> hints.add(UiSearchHint(true, value))
        }
    }
    return hints
}
