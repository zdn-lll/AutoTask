/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.flow

import android.view.accessibility.AccessibilityNodeInfo
import top.xjunz.tasker.R
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.base.ScopeFlow
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.ktx.ensureRefresh
import top.xjunz.tasker.ktx.findFirst
import top.xjunz.tasker.ktx.format
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.task.applet.flow.ref.UiObjectReferent

/**
 * @author xjunz 2022/08/25
 */
open class ContainsUiObject : ScopeFlow<UiObjectTarget>() {

    override var isInvertible: Boolean = true

    override val isRepetitive: Boolean = true

    protected var matchedNode: AccessibilityNodeInfo? = null

    /**
     * 1.4.7 `eb.r.e0()`: the localized failure used when the search root can not be obtained.
     * 0 means falling back to the generic "referenced widget does not exist" message.
     */
    protected open val missingRootFailureRes: Int = 0

    override fun initializeTarget(runtime: TaskRuntime): UiObjectTarget {
        return UiObjectTarget()
    }

    protected open fun getUiObjectSearchRoot(runtime: TaskRuntime): AccessibilityNodeInfo? {
        return runtime.getReferenceArgument(this, 0) as? AccessibilityNodeInfo
    }

    protected open suspend fun matchUiObject(
        node: AccessibilityNodeInfo,
        runtime: TaskRuntime
    ): Boolean {
        return super.applyFlow(runtime).isSuccessful
    }

    /**
     * Uses the accessibility text/id lookup APIs to get candidate nodes, then applies the
     * full rule set to them. The rule set is disjunctive or inverted, or the lookup value
     * is not trustworthy, no hint is collected and a full traversal is used instead.
     */
    private suspend fun searchByHints(
        root: AccessibilityNodeInfo,
        hints: List<UiSearchHint>,
        includeInvisible: Boolean,
        runtime: TaskRuntime
    ): AccessibilityNodeInfo? {
        val ctx = runtime.target
        for (hint in hints) {
            val candidates = runCatching {
                if (hint.isText) {
                    root.findAccessibilityNodeInfosByText(hint.value)
                } else {
                    root.findAccessibilityNodeInfosByViewId(hint.value)
                }
            }.getOrNull().orEmpty()
            for (candidate in candidates) {
                if (candidate == root) continue
                if (!includeInvisible && !candidate.isVisibleToUser) continue
                ctx.source = candidate
                if (matchUiObject(candidate, runtime)) {
                    return candidate
                }
            }
        }
        return null
    }

    /**
     * 1.4.7 `eb.r.Y`: when the search root is missing, either a subclass-provided message
     * (`e0()`) is returned, or `format_failure_ref_widget_not_found` formatted with the name
     * of the referenced widget (the reference at index 0).
     */
    private fun getMissingRootFailure(): AppletResult {
        if (missingRootFailureRes != 0) {
            return AppletResult.failed(missingRootFailureRes.str)
        }
        val name = references[0] ?: return AppletResult.EMPTY_FAILURE
        return AppletResult.failed(R.string.format_failure_ref_widget_not_found.format(name))
    }

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        val ctx = runtime.target
        val root = getUiObjectSearchRoot(runtime) ?: return getMissingRootFailure()
        root.ensureRefresh()
        val includeInvisible = hasEnabledApplet<IncludeInvisibleUiObject>()
        val optimize = hasEnabledApplet<OptimizeSearchPerformance>()
        val hints = if (optimize) collectUiSearchHints() else emptyList()
        // 1.4.4: 查找控件增加 Fallback（退路）机制 —— 优化查找（按文本/控件 id 查询）没有命中时，
        // 不能直接判定找不到，仍要退回整棵控件树的遍历，否则查询 API 自身漏报会让规则误判。
        val node = (if (hints.isNotEmpty()) {
            searchByHints(root, hints, includeInvisible, runtime)
        } else {
            null
        }) ?: root.findFirst(false, includeInvisible) {
            ctx.source = it
            matchUiObject(it, runtime)
        }
        if (isInverted) {
            return AppletResult.emptyResult(node == null)
        }
        matchedNode = node
        return if (node != null) UiObjectReferent(node).asResult() else AppletResult.EMPTY_FAILURE
    }

    override fun onPostApply(runtime: TaskRuntime) {
        super.onPostApply(runtime)
        matchedNode = null
    }
}
