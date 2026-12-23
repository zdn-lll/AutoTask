/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.applet.base

import androidx.annotation.CallSuper
import kotlinx.coroutines.CancellationException
import top.xjunz.shared.trace.logcatStackTrace
import top.xjunz.tasker.engine.runtime.AppletFailure
import top.xjunz.tasker.engine.runtime.TaskRuntime

/**
 * A flow is a set of [applets][Applet] but is also a special applet.
 *
 * @author xjunz 2022/08/04
 */
open class Flow(private val elements: MutableList<Applet> = ArrayList()) : Applet(),
    MutableList<Applet> by elements {

    open val minSize = 1

    open val maxSize = MAX_FLOW_CHILD_COUNT

    private inline val requiredSize get() = if (minSize == maxSize) minSize else -1

    /**
     * Whether the applets are repeated executed.
     */
    open val isRepetitive: Boolean = false

    protected open suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        for ((index: Int, applet: Applet) in withIndex()) {
            runtime.ensureActive()
            if (runtime.shouldStop) break
            // 1.4.4: 被禁用的规则按「从规则流中移除」处理（1.4.7 v9.w.J：!isEnabled 直接跳
            // 过，不调用 onPreApply/onSkipped）。否则被禁用的【如果】会执行 onSkipped 而重置
            // ifSuccessful，从而影响后面的【那么】/【否则】/【无论如何】。
            if (!applet.isEnabled) continue
            applet.onPreApply(runtime)
            // Always execute the first applet in a flow and skip an applet if its relation to
            // previous peer applet does not meet the previous execution result.
            if (applet.shouldBeSkipped(runtime)
                || runtime.shouldSkip()
                || (index != 0 && !applet.isAnyway && applet.isAnd != runtime.isSuccessful)
            ) {
                applet.onSkipped(runtime)
                if (!isRepetitive) {
                    runtime.observer?.onAppletSkipped(applet, runtime)
                }
                continue
            }
            applet.parent = this
            applet.index = index
            runtime.currentApplet = applet
            runtime.tracker.moveTo(index)
            applet.onPrepareApply(runtime)
            if (!isRepetitive) {
                runtime.observer?.onAppletStarted(applet, runtime)
            }
            val result = try {
                applet.apply(runtime)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                if (t is AppletFailure) {
                    // 1.4.7 aa.j: a failure that carries a user-facing message.
                    AppletResult.failed(t.message)
                } else {
                    t.logcatStackTrace()
                    if (isRepetitive) {
                        AppletResult.EMPTY_FAILURE
                    } else {
                        AppletResult.error(t)
                    }
                }
            }
            runtime.isSuccessful = result.isSuccessful
            // 1.4.0: record the result of applets executed repeatedly as well, so the run
            // history can show whether they only succeeded, only failed, or both.
            runtime.registerResult(applet, result)
            runtime.observer?.onAppletTerminated(applet, runtime)
            applet.onPostApply(runtime)
            result.recycle()
        }
        return AppletResult.emptyResult(runtime.isSuccessful)
    }

    open fun performStaticCheck(): StaticError? {
        // 1.4.7 v9.w.R(): a disabled flow is treated as removed, so do not check it.
        if (!isEnabled) return null
        val errorCode = staticCheckMyself()
        if (errorCode != StaticError.ERR_NONE) {
            return StaticError(this, errorCode)
        }
        for (child in this) {
            if (!child.isEnabled) continue
            val error = if (child is Flow) {
                child.performStaticCheck()
            } else {
                // 1.4.7 v9.w.R(): non-flow children are checked through v9.f.f() as well, so the
                // unreachable/broken checks apply to every rule.
                val code = child.staticCheckMyself()
                if (code != StaticError.ERR_NONE) StaticError(child, code) else null
            }
            if (error != null) {
                return error
            }
        }
        return null
    }

    @CallSuper
    override fun staticCheckMyself(): Int {
        // Code layer checks: find bugs
        check(size <= maxSize)
        // User layer checks: find improper operations
        if (requiredSize != 0 && isEmpty()) {
            return StaticError.ERR_FLOW_NO_ELEMENT
        }
        return super.staticCheckMyself()
    }

    final override suspend fun apply(runtime: TaskRuntime): AppletResult {
        runtime.currentFlow = this
        runtime.tracker.jumpIn()
        // Backup the target, because sub-flows may change the target,
        // we don't want the changed target to fall through.
        val backup = runtime.getRawTarget()
        val ifSuccessful = runtime.ifSuccessful
        val loop = runtime.currentLoop
        try {
            return applyFlow(runtime)
        } finally {
            // Restore the target
            runtime.setTarget(backup)
            runtime.ifSuccessful = ifSuccessful
            runtime.currentLoop = loop
            runtime.tracker.jumpOut()
        }
    }
}