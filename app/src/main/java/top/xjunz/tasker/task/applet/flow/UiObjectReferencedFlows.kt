/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.flow

import android.view.accessibility.AccessibilityNodeInfo
import top.xjunz.tasker.R
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.base.ScopeFlow
import top.xjunz.tasker.engine.runtime.AppletFailure
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.ktx.ensureRefresh
import top.xjunz.tasker.service.uiAutomation
import top.xjunz.tasker.task.applet.flow.ref.UiObjectReferent
import top.xjunz.tasker.task.applet.util.UiObjectLocator

/**
 * Finds a UI object satisfying the nested criteria in the active window.
 */
class CurrentWindowFindUiObject : ContainsUiObject() {

    override val missingRootFailureRes: Int = R.string.failure_window_not_found

    override fun getUiObjectSearchRoot(runtime: TaskRuntime): AccessibilityNodeInfo? {
        return uiAutomation.rootInActiveWindow
    }
}

/**
 * Base flow which matches its nested UI criteria against a node related to a specified UI
 * object (the reference argument at index 0). The extra argument (index 1) selects the
 * related node, e.g. the layer of parent, the child index or the relative position.
 *
 * On success the related node is exposed as the matched UI object referent.
 */
abstract class UiObjectReferencedMatchesFlow : ScopeFlow<UiObjectTarget>() {

    override fun initializeTarget(runtime: TaskRuntime): UiObjectTarget = UiObjectTarget()

    override fun onPrepareApply(runtime: TaskRuntime) {
        // Keep the current target; the specified UI object is resolved in applyFlow().
    }

    protected abstract fun locateRelatedNode(base: AccessibilityNodeInfo): AccessibilityNodeInfo?

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        val base = (try {
            runtime.getReferenceArgument(this, 0)
        } catch (t: AppletFailure) {
            // 1.4.7: an unregistered reference is a localized failure, not a silent miss.
            throw t
        } catch (t: Throwable) {
            null
        }) as? AccessibilityNodeInfo
        var node: AccessibilityNodeInfo? = null
        var success = false
        if (base != null) {
            runCatching { base.ensureRefresh() }
            node = runCatching { locateRelatedNode(base) }.getOrNull()
            if (node != null) {
                val related = UiObjectTarget().also { it.source = node }
                val backup = runtime.getRawTarget()
                runtime.setTarget(related)
                success = try {
                    super.applyFlow(runtime).isSuccessful
                } finally {
                    runtime.setTarget(backup)
                }
            }
        }
        if (isInverted) return AppletResult.emptyResult(!success)
        return if (success && node != null) {
            UiObjectReferent(node).asResult()
        } else {
            AppletResult.EMPTY_FAILURE
        }
    }
}

/**
 * Matches the nested criteria against the n-th parent of the specified UI object.
 * Value at index 1: which layer of parent, defaults to 1.
 */
class UiObjectParentMatchesFlow : UiObjectReferencedMatchesFlow() {

    override fun locateRelatedNode(base: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        return UiObjectLocator.parentOf(base, values[1] as? Int ?: 1)
    }
}

/**
 * Matches the nested criteria against the child at the given (1-based) index of the
 * specified UI object. Value at index 1: child index, defaults to 1.
 */
class UiObjectChildAtIndexMatchesFlow : UiObjectReferencedMatchesFlow() {

    override fun locateRelatedNode(base: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        return UiObjectLocator.childAt(base, values[1] as? Int ?: 1)
    }
}

/**
 * Matches the nested criteria against a node at the given relative position of the
 * specified UI object. Value at index 1: relative position.
 */
class UiObjectRelativeMatchesFlow : UiObjectReferencedMatchesFlow() {

    override fun locateRelatedNode(base: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val spec = values[1] as? String
        return UiObjectLocator.relativeOf(base, UiObjectLocator.parseRelativePath(spec))
    }
}
