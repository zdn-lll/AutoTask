/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.flow

import android.view.accessibility.AccessibilityNodeInfo
import top.xjunz.tasker.R
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.base.ScopeFlow
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.ktx.findFirst
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.task.applet.util.UiObjectLocator

/**
 * Base criterion flow which matches its nested UI object criteria against another node
 * related to the current target node (e.g. its parent, its child or a node at a relative
 * position).
 *
 * The nested criteria are evaluated against a temporary [UiObjectTarget] pointing to the
 * related node; the outer target is restored afterwards.
 */
abstract class UiObjectRelatedMatchesFlow : ScopeFlow<UiObjectTarget>() {

    override fun initializeTarget(runtime: TaskRuntime): UiObjectTarget = UiObjectTarget()

    override fun onPrepareApply(runtime: TaskRuntime) {
        // Keep the current target so that applyFlow() can derive the related node from it.
    }

    protected abstract fun locateRelatedNode(base: AccessibilityNodeInfo): AccessibilityNodeInfo?

    /** 1.4.3: localized failure message when the related node is missing (0 = none). */
    protected open val failureMessageRes: Int = 0

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        val base = (runtime.getRawTarget() as? UiObjectTarget)?.source
        val derived = base?.let { runCatching { locateRelatedNode(it) }.getOrNull() }
        if (derived == null) {
            if (isInverted) return AppletResult.EMPTY_SUCCESS
            return if (failureMessageRes != 0) {
                AppletResult.failed(failureMessageRes.str)
            } else {
                AppletResult.EMPTY_FAILURE
            }
        }
        var success = false
        val related = UiObjectTarget().also { it.source = derived }
        val backup = runtime.getRawTarget()
        runtime.setTarget(related)
        success = try {
            super.applyFlow(runtime).isSuccessful
        } finally {
            runtime.setTarget(backup)
        }
        return AppletResult.emptyResult(if (isInverted) !success else success)
    }
}

/**
 * Matches the nested criteria against the n-th parent of the current target node.
 * Value 0: which layer of parent (1 = immediate parent), defaults to 1.
 */
class UiObjectParentMatches : UiObjectRelatedMatchesFlow() {

    override val failureMessageRes: Int = R.string.failure_null_parent_widget

    override fun locateRelatedNode(base: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val layers = values[0] as? Int ?: 1
        return UiObjectLocator.parentOf(base, layers)
    }
}

/**
 * Matches the nested criteria against the child at the given (1-based) index.
 * Value 0: child index, defaults to 1.
 */
class UiObjectChildAtIndexMatches : UiObjectRelatedMatchesFlow() {

    override val failureMessageRes: Int = R.string.failure_null_child_widget

    override fun locateRelatedNode(base: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val index = values[0] as? Int ?: 1
        return UiObjectLocator.childAt(base, index)
    }
}

/**
 * Matches the nested criteria against a node at a relative position.
 *
 * The value is a colon-separated path where a positive number climbs that many parents,
 * a negative number descends to the child with index `-n - 1` (so -1 is the first child),
 * e.g. "1:-2" means the second child of the parent.
 */
class UiObjectRelativeMatches : UiObjectRelatedMatchesFlow() {

    override val failureMessageRes: Int = R.string.failure_null_relative_widget

    override fun locateRelatedNode(base: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val spec = values[0] as? String
        return UiObjectLocator.relativeOf(base, UiObjectLocator.parseRelativePath(spec))
    }
}

/**
 * Matches the nested criteria against any descendant of the current target node.
 */
class UiObjectAnyChildMatches : ScopeFlow<UiObjectTarget>() {

    override fun initializeTarget(runtime: TaskRuntime): UiObjectTarget = UiObjectTarget()

    override fun onPrepareApply(runtime: TaskRuntime) {
        // Keep the current target; the children of the target are searched in applyFlow().
    }

    private suspend fun matchNode(
        node: AccessibilityNodeInfo,
        runtime: TaskRuntime,
        backup: Any?
    ): Boolean {
        val target = UiObjectTarget().also { it.source = node }
        runtime.setTarget(target)
        return try {
            super.applyFlow(runtime).isSuccessful
        } finally {
            runtime.setTarget(backup)
        }
    }

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        val base = (runtime.getRawTarget() as? UiObjectTarget)?.source
        var success = false
        if (base != null) {
            val includeInvisible = hasEnabledApplet<IncludeInvisibleUiObject>()
            val backup = runtime.getRawTarget()
            val found = base.findFirst(false, includeInvisible) {
                matchNode(it, runtime, backup)
            }
            success = found != null
        }
        return AppletResult.emptyResult(if (isInverted) !success else success)
    }
}
