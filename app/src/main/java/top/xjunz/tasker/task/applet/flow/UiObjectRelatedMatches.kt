/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.flow

import android.view.accessibility.AccessibilityNodeInfo
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.base.ScopeFlow
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.ktx.findFirst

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

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        val base = (runtime.getRawTarget() as? UiObjectTarget)?.source
        val derived = base?.let { runCatching { locateRelatedNode(it) }.getOrNull() }
        var success = false
        if (derived != null) {
            val related = UiObjectTarget().also { it.source = derived }
            val backup = runtime.getRawTarget()
            runtime.setTarget(related)
            success = try {
                super.applyFlow(runtime).isSuccessful
            } finally {
                runtime.setTarget(backup)
            }
        }
        return AppletResult.emptyResult(if (isInverted) !success else success)
    }
}

/**
 * Matches the nested criteria against the n-th parent of the current target node.
 * Value 0: which layer of parent (1 = immediate parent), defaults to 1.
 */
class UiObjectParentMatches : UiObjectRelatedMatchesFlow() {

    override fun locateRelatedNode(base: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val layers = values[0] as? Int ?: 1
        if (layers <= 0) return null
        var node: AccessibilityNodeInfo? = base
        repeat(layers) { node = node?.parent }
        return node
    }
}

/**
 * Matches the nested criteria against the child at the given (1-based) index.
 * Value 0: child index, defaults to 1.
 */
class UiObjectChildAtIndexMatches : UiObjectRelatedMatchesFlow() {

    override fun locateRelatedNode(base: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val index = values[0] as? Int ?: 1
        if (index <= 0) return null
        return base.getChild(index - 1)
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

    override fun locateRelatedNode(base: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val spec = values[0] as? String ?: return null
        val steps = spec.split(':').filter { it.isNotBlank() }
        if (steps.isEmpty()) return null
        var node: AccessibilityNodeInfo? = base
        for (stepText in steps) {
            val step = stepText.trim().toIntOrNull() ?: return null
            when {
                step > 0 -> repeat(step) { node = node?.parent }
                step < 0 -> node = node?.getChild(-step - 1)
                else -> return null
            }
            if (node == null) return null
        }
        return node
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
