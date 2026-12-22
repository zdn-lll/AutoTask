/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.flow

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.base.Flow
import top.xjunz.tasker.engine.applet.base.ScopeFlow
import top.xjunz.tasker.engine.applet.base.StaticError
import top.xjunz.tasker.engine.runtime.EventWaiter
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.service.currentService

/**
 * Result codes sent by the overlay bubble UI. They match the codes used by AutoTask 1.4.x.
 */
object BubbleResultCode {
    const val CONFIRMED = 1
    const val CANCELLED = 2
    const val TIMED_OUT = 4
    const val BUSY = 8
    const val SELF_CANCELLED = 16
    const val FAILED = -1
}

/**
 * The configuration of one bubble, filled by the bubble option applets attached to
 * [WaitForUserByBubble] before the bubble is displayed.
 */
class BubbleConfig {
    var title: CharSequence = "<Undefined>"
    var durationMillis: Int = 3000
    var timeoutAsSuccess: Boolean = false
    var autoDismissEvents: BubbleAutoDismissEventsFlow? = null
    var onConfirmed: BubbleRuleSetFlow? = null
    var onCancelled: BubbleRuleSetFlow? = null
}

/**
 * Sets the text shown in the enclosing bubble. Supports variable references in the text.
 */
class BubbleTitleApplet : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val config = runtime.getRawTarget() as? BubbleConfig ?: return AppletResult.EMPTY_FAILURE
        val raw = values[0] as? String ?: return AppletResult.EMPTY_FAILURE
        val refs = references.keys.sorted().map {
            runCatching { runtime.getReferenceArgument(this, it) }.getOrNull()
        }.toTypedArray()
        val text = if (refs.isEmpty()) raw else runCatching { raw.format(*refs) }.getOrNull()
            ?: return AppletResult.EMPTY_FAILURE
        config.title = text
        return AppletResult.EMPTY_SUCCESS
    }
}

/**
 * Sets how many milliseconds the enclosing bubble stays on screen. The argument is in seconds.
 */
class BubbleDurationApplet : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val config = runtime.getRawTarget() as? BubbleConfig ?: return AppletResult.EMPTY_FAILURE
        val seconds = (values[0] as? Number)?.toFloat() ?: return AppletResult.EMPTY_FAILURE
        config.durationMillis = (seconds * 1000).toInt()
        return AppletResult.EMPTY_SUCCESS
    }
}

/**
 * Marks that timing out of the enclosing bubble counts as a confirmation.
 */
class BubbleTimeoutAsSuccessApplet : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val config = runtime.getRawTarget() as? BubbleConfig ?: return AppletResult.EMPTY_FAILURE
        config.timeoutAsSuccess = true
        return AppletResult.EMPTY_SUCCESS
    }
}

/**
 * The rule set executed after the bubble is confirmed (or cancelled).
 *
 * When executed as a child of [WaitForUserByBubble] it just registers itself into the bubble
 * configuration; the children are run later when the bubble produces a matching result.
 */
class BubbleRuleSetFlow(private val confirmed: Boolean) : Flow() {

    override val minSize: Int = 0

    private var runningChildren = false

    override fun staticCheckMyself(): Int {
        if (isEmpty()) return StaticError.ERR_NONE
        return super.staticCheckMyself()
    }

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        if (runningChildren) return super.applyFlow(runtime)
        val config = runtime.getRawTarget() as? BubbleConfig ?: return AppletResult.EMPTY_FAILURE
        if (confirmed) config.onConfirmed = this else config.onCancelled = this
        return AppletResult.EMPTY_SUCCESS
    }

    suspend fun runNested(runtime: TaskRuntime): AppletResult {
        runningChildren = true
        try {
            return apply(runtime)
        } finally {
            runningChildren = false
        }
    }
}

/**
 * The event criteria flow which dismisses the bubble when a matching event arrives.
 *
 * Its children are event criteria (registry 15). When executed as a child of the bubble flow it
 * just registers itself; [match] later evaluates the criteria against the newest events.
 */
class BubbleAutoDismissEventsFlow : ScopeFlow<Any>() {

    override val minSize: Int = 0

    private var runningChildren = false

    override fun initializeTarget(runtime: TaskRuntime): Any = Unit

    override fun onPrepareApply(runtime: TaskRuntime) {
        // Keep the bubble config as the current target.
    }

    override fun staticCheckMyself(): Int {
        if (isEmpty()) return StaticError.ERR_NONE
        return super.staticCheckMyself()
    }

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        if (runningChildren) return super.applyFlow(runtime)
        val config = runtime.getRawTarget() as? BubbleConfig ?: return AppletResult.EMPTY_FAILURE
        config.autoDismissEvents = this
        return AppletResult.EMPTY_SUCCESS
    }

    suspend fun match(runtime: TaskRuntime): Boolean {
        runningChildren = true
        try {
            return apply(runtime).isSuccessful
        } finally {
            runningChildren = false
        }
    }
}

/**
 * Pops up a bubble waiting for user confirmation.
 *
 * The nested applets are bubble configuration options (registry 98). They run first and fill
 * the [BubbleConfig]; then the bubble is displayed until the user clicks OK/Cancel, the display
 * duration elapses, or one of the auto-dismiss events matches.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WaitForUserByBubble : ScopeFlow<BubbleConfig>(), EventWaiter {

    override val minSize: Int = 0

    override fun initializeTarget(runtime: TaskRuntime): BubbleConfig = BubbleConfig()

    override fun onPrepareApply(runtime: TaskRuntime) {
        // A fresh config is created in applyFlow() for every run, so repeated executions of
        // the same bubble applet never inherit the previous run's configuration.
    }

    override fun staticCheckMyself(): Int {
        if (isEmpty()) return StaticError.ERR_NONE
        return super.staticCheckMyself()
    }

    private var eventSignal: CompletableDeferred<Unit>? = null

    override fun remind() {
        eventSignal?.complete(Unit)
    }

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        val config = BubbleConfig()
        val backup = runtime.getRawTarget()
        runtime.setTarget(config)
        try {
            val configResult = super.applyFlow(runtime)
            if (!configResult.isSuccessful) return configResult
            return showBubbleAndWait(runtime, config)
        } finally {
            runtime.setTarget(backup)
        }
    }

    private suspend fun showBubbleAndWait(runtime: TaskRuntime, config: BubbleConfig): AppletResult {
        val bridge = currentService.overlayToastBridge
        val outcome = CompletableDeferred<Int>()
        bridge.showBubblePrompt(config.title, config.durationMillis) { code ->
            outcome.complete(code)
        }
        var code = BubbleResultCode.FAILED
        val autoFlow = config.autoDismissEvents
        try {
            if (autoFlow == null) {
                code = outcome.await()
            } else {
                runtime.waitingFor = this
                while (true) {
                    if (outcome.isCompleted) {
                        code = outcome.await()
                        break
                    }
                    val signal = CompletableDeferred<Unit>()
                    eventSignal = signal
                    val selected: Int? = coroutineScope {
                        val ui = async { outcome.await() }
                        select<Int?> {
                            ui.onAwait { it }
                            signal.onAwait { null }
                        }.also { ui.cancel() }
                    }
                    if (selected != null) {
                        code = selected
                        break
                    }
                    if (runCatching { autoFlow.match(runtime) }.getOrDefault(false)) {
                        bridge.dismissBubblePrompt(BubbleResultCode.SELF_CANCELLED)
                        code = BubbleResultCode.SELF_CANCELLED
                        break
                    }
                }
            }
        } finally {
            if (autoFlow != null) runtime.waitingFor = null
            eventSignal = null
            if (!outcome.isCompleted) {
                bridge.dismissBubblePrompt(BubbleResultCode.FAILED)
            }
        }
        return when (code) {
            BubbleResultCode.CONFIRMED -> {
                config.onConfirmed?.let { runCatching { it.runNested(runtime) } }
                AppletResult.EMPTY_SUCCESS
            }

            BubbleResultCode.TIMED_OUT -> {
                if (config.timeoutAsSuccess) {
                    config.onConfirmed?.let { runCatching { it.runNested(runtime) } }
                }
                AppletResult.EMPTY_SUCCESS
            }

            BubbleResultCode.CANCELLED -> {
                config.onCancelled?.let { runCatching { it.runNested(runtime) } }
                AppletResult.EMPTY_SUCCESS
            }

            BubbleResultCode.SELF_CANCELLED -> AppletResult.EMPTY_SUCCESS
            else -> AppletResult.EMPTY_FAILURE
        }
    }
}
