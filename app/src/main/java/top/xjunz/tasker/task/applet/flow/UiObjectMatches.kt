/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.flow

import android.view.accessibility.AccessibilityNodeInfo
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.base.ScopeFlow
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.ktx.ensureRefresh
import top.xjunz.tasker.task.applet.flow.ref.UiObjectReferent

/**
 * @author xjunz 2023/03/13
 */
class UiObjectMatches : ScopeFlow<UiObjectTarget>() {

    override fun initializeTarget(runtime: TaskRuntime): UiObjectTarget {
        return UiObjectTarget()
    }

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        val referentNode = runtime.getReferenceArgument(this, 0) as AccessibilityNodeInfo
        referentNode.ensureRefresh()
        runtime.target.source = referentNode
        val result = super.applyFlow(runtime)
        // 1.4.6: honour the inversion flag like the other UI-object flows (1.4.7 eb/f1.e).
        if (isInverted) {
            return AppletResult.emptyResult(!result.isSuccessful)
        }
        // 1.4.7 eb/f1.e: on success expose the matched node as the result referent.
        return if (result.isSuccessful) {
            UiObjectReferent(referentNode).asResult()
        } else {
            AppletResult.EMPTY_FAILURE
        }
    }
}
