/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.bridge

import android.animation.ObjectAnimator
import android.graphics.PixelFormat
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.transition.Transition
import android.transition.TransitionManager
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.WindowInsets.Side
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import androidx.core.os.postDelayed
import androidx.core.transition.doOnEnd
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.core.content.edit
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.google.android.material.transition.platform.MaterialSharedAxis
import top.xjunz.shared.ktx.casted
import top.xjunz.shared.trace.logcatStackTrace
import top.xjunz.tasker.R
import top.xjunz.tasker.app
import top.xjunz.tasker.databinding.OverlayBubbleBridgeBinding
import top.xjunz.tasker.databinding.OverlayPermissionBoardBinding
import top.xjunz.tasker.databinding.OverlayToastBinding
import top.xjunz.tasker.isAppProcess
import top.xjunz.tasker.isPrivilegedProcess
import top.xjunz.tasker.ktx.italic
import top.xjunz.tasker.service.A11yAutomatorService
import top.xjunz.tasker.task.applet.flow.BubbleResultCode
import top.xjunz.tasker.task.applet.option.registry.AppOpsActionRegistry
import top.xjunz.tasker.ui.widget.DrawBoundsFrameLayout
import top.xjunz.tasker.ui.widget.FloatingDraggableLayout
import java.util.*
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * @author xjunz 2023/02/01
 */
class OverlayToastBridge(looper: Looper) {

    companion object {
        private const val QUEUE_MAX_MESSAGE_COUNT = 40
        private const val TOAST_DURATION_MILLS = 1500
        private const val CLEAR_BOUNDS_DELAY = 5_000L
        private const val PREF_PERMISSION_BOARD = "permission_board_modes"
        private const val PREF_REMEMBER_PERMISSION_CONFIG = "remember_permission_config"

        /** Index of the "ignore" mode in [AppOpsActionRegistry.APP_OPS_MODE_VALUES]. */
        private const val APP_OP_MODE_IGNORE = 4
    }

    private val handler: Handler by lazy {
        Handler(looper)
    }

    private val context by lazy {
        if (isAppProcess) {
            ContextThemeWrapper(A11yAutomatorService.require(), R.style.AppTheme)
        } else {
            ThemedWindowContext(ContextBridge.getAppResourceContext(), Binder())
        }
    }

    private val windowManager by lazy {
        context.getSystemService(WindowManager::class.java)
    }

    private lateinit var textView: TextView

    private val container: DrawBoundsFrameLayout by lazy {
        if (isPrivilegedProcess) {
            val field = context.baseContext.javaClass.getDeclaredField("mClassLoader")
            field.isAccessible = true
            field.set(context.baseContext, javaClass.classLoader)
        }
        val binding = OverlayToastBinding.inflate(LayoutInflater.from(context))
        textView = binding.tvToast
        binding.root.casted()
    }

    private val baseLayoutParams
        get() = WindowManager.LayoutParams().apply {
            type = if (isAppProcess) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            else (WindowManager.LayoutParams::class.java.getField("TYPE_SECURE_SYSTEM_OVERLAY")[null] as Int).toInt()
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            format = PixelFormat.TRANSLUCENT
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsSides = Side.all()
                fitInsetsTypes = WindowInsetsCompat.Type.systemBars() or
                        WindowInsetsCompat.Type.displayCutout()
            }
        }

    private val queue: Queue<CharSequence?> = ConcurrentLinkedQueue<CharSequence?>()

    private fun transitToastToShow(msg: CharSequence?, onEnd: (Transition) -> Unit) {
        val transition = MaterialSharedAxis(MaterialSharedAxis.Z, true)
            .setInterpolator(FastOutSlowInInterpolator())
        transition.doOnEnd(onEnd)
        if (!::textView.isInitialized) {
            // 1.4.3: an addView failure (e.g. the a11y overlay is not permitted) used to crash
            // the whole process; 1.4.7 r9.l.g() catches it and only logs it.
            try {
                windowManager.addView(container, baseLayoutParams)
            } catch (t: Throwable) {
                t.logcatStackTrace()
                return
            }
            container.doOnPreDraw {
                TransitionManager.beginDelayedTransition(container, transition)
                textView.isVisible = true
            }
        } else {
            TransitionManager.beginDelayedTransition(container, transition)
            textView.isVisible = true
        }
        textView.text = msg ?: "null".italic()
    }

    private inline fun transitToastToDismiss(crossinline onEnd: () -> Unit) {
        if (textView.isVisible) {
            val transition = MaterialSharedAxis(MaterialSharedAxis.Z, false)
            transition.doOnEnd {
                onEnd()
            }
            TransitionManager.beginDelayedTransition(container, transition)
            textView.isVisible = false
        } else {
            onEnd()
        }
    }

    private fun showQueued() {
        handler.post {
            transitToastToShow(queue.peek()) {
                handler.postDelayed(TOAST_DURATION_MILLS - it.duration) {
                    transitToastToDismiss {
                        queue.poll()
                        if (queue.isNotEmpty()) showQueued()
                    }
                }
            }
        }
    }

    private fun enqueueMessage(msg: CharSequence?) {
        if (queue.size < QUEUE_MAX_MESSAGE_COUNT) {
            queue.offer(msg)
        }
    }

    @Synchronized
    fun showOverlayToast(msg: CharSequence?) {
        if (queue.isEmpty()) {
            enqueueMessage(msg)
            showQueued()
        } else {
            enqueueMessage(msg)
        }
    }

    private val clearBoundsTask = Runnable {
        container.clearBounds()
    }

    fun drawAccessibilityBounds(node: AccessibilityNodeInfo) {
        if (!::textView.isInitialized) {
            handler.post {
                try {
                    windowManager.addView(container, baseLayoutParams)
                } catch (t: Throwable) {
                    t.logcatStackTrace()
                    return@post
                }
                postDrawAccessibilityBounds(node)
            }
        } else {
            postDrawAccessibilityBounds(node)
        }
    }

    private fun postDrawAccessibilityBounds(node: AccessibilityNodeInfo) {
        handler.removeCallbacks(clearBoundsTask)
        container.drawAccessibilityNode(node)
        handler.postDelayed(clearBoundsTask, CLEAR_BOUNDS_DELAY)
    }

    fun clearAccessibilityBounds() {
        clearBoundsTask.run()
    }

    // ---- Bubble prompt ----

    private var bubbleBinding: OverlayBubbleBridgeBinding? = null

    private var bubbleLayoutParams: WindowManager.LayoutParams? = null

    private var bubbleCallback: ((Int) -> Unit)? = null

    private var bubbleAnimator: ObjectAnimator? = null

    private val bubbleTimeoutTask = Runnable {
        finishBubblePrompt(BubbleResultCode.TIMED_OUT)
    }

    private fun newBubbleLayoutParams(): WindowManager.LayoutParams {
        val density = context.resources.displayMetrics.density
        return WindowManager.LayoutParams().apply {
            type = if (isAppProcess) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            else (WindowManager.LayoutParams::class.java.getField("TYPE_SECURE_SYSTEM_OVERLAY")[null] as Int).toInt()
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            format = PixelFormat.TRANSLUCENT
            width = WindowManager.LayoutParams.WRAP_CONTENT
            height = WindowManager.LayoutParams.WRAP_CONTENT
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (88 * density + .5f).toInt()
        }
    }

    /**
     * Pops up a confirmation bubble with the given [title] and [durationMillis].
     *
     * The [onResult] callback is invoked on the handler's thread with one of
     * [BubbleResultCode]. Only one bubble may be shown at a time; showing another one while it is
     * still displayed completes immediately with [BubbleResultCode.BUSY].
     */
    fun showBubblePrompt(title: CharSequence, durationMillis: Int, onResult: (Int) -> Unit) {
        handler.post { showBubblePromptOnMain(title, durationMillis, onResult) }
    }

    private fun showBubblePromptOnMain(
        title: CharSequence, durationMillis: Int, onResult: (Int) -> Unit
    ) {
        if (bubbleCallback != null) {
            onResult(BubbleResultCode.BUSY)
            return
        }
        try {
            val binding = OverlayBubbleBridgeBinding.inflate(LayoutInflater.from(context))
            binding.tvBubbleTitle.text = title
            val lp = newBubbleLayoutParams()
            binding.bubbleContainer.setOnDragListener { state, offsetX, offsetY ->
                if (state == FloatingDraggableLayout.STATE_DRAGGING) {
                    lp.x = (lp.x + offsetX).toInt()
                    lp.y = (lp.y + offsetY).toInt()
                    runCatching { windowManager.updateViewLayout(binding.root, lp) }
                }
            }
            binding.btnBubbleOk.setOnClickListener { finishBubblePrompt(BubbleResultCode.CONFIRMED) }
            binding.btnBubbleCancel.setOnClickListener { finishBubblePrompt(BubbleResultCode.CANCELLED) }
            windowManager.addView(binding.root, lp)
            bubbleBinding = binding
            bubbleLayoutParams = lp
            bubbleCallback = onResult
            binding.btnBubbleOk.isIndeterminate = false
            binding.btnBubbleOk.max = 100
            binding.btnBubbleOk.progress = 100
            val animator = ObjectAnimator.ofInt(binding.btnBubbleOk, "progress", 100, 0)
            animator.duration = durationMillis.toLong().coerceAtLeast(1L)
            animator.start()
            bubbleAnimator = animator
            handler.postDelayed(bubbleTimeoutTask, durationMillis.toLong())
        } catch (t: Throwable) {
            t.logcatStackTrace()
            onResult(BubbleResultCode.FAILED)
        }
    }

    /**
     * Dismisses the displayed bubble and reports [code] to its result callback.
     */
    fun dismissBubblePrompt(code: Int) {
        handler.post { finishBubblePrompt(code) }
    }

    private fun finishBubblePrompt(code: Int) {
        val callback = bubbleCallback ?: return
        bubbleCallback = null
        handler.removeCallbacks(bubbleTimeoutTask)
        bubbleAnimator?.cancel()
        bubbleAnimator = null
        val binding = bubbleBinding
        bubbleBinding = null
        bubbleLayoutParams = null
        if (binding != null) {
            runCatching { windowManager.removeView(binding.root) }
        }
        callback(code)
    }

    // ---- Permission board ----

    private var boardBinding: OverlayPermissionBoardBinding? = null

    private var boardCallback: ((Array<String?>?) -> Unit)? = null

    private var boardModes = IntArray(0)

    /**
     * Shows a floating permission board which lets the user choose the AppOps mode for each
     * tracked permission. [onResult] receives the mode values (see
     * [top.xjunz.tasker.task.applet.option.registry.AppOpsActionRegistry.APP_OPS_MODE_VALUES]) or
     * null when the board was cancelled or closed.
     */
    fun showPermissionBoard(title: CharSequence, onResult: (Array<String?>?) -> Unit) {
        handler.post { showPermissionBoardOnMain(title, onResult) }
    }

    private fun showPermissionBoardOnMain(
        title: CharSequence, onResult: (Array<String?>?) -> Unit
    ) {
        if (boardCallback != null) {
            onResult(null)
            return
        }
        try {
            val binding = OverlayPermissionBoardBinding.inflate(LayoutInflater.from(context))
            binding.tvBoardTitle.text = title
            val labels = context.resources.getStringArray(R.array.app_ops)
            val modeLabels = context.resources.getStringArray(R.array.app_ops_modes)
            val modes = loadBoardModes(labels.size)
            boardModes = modes
            val textColor = binding.tvBoardTitle.currentTextColor
            val density = context.resources.displayMetrics.density
            val rowPadding = (10 * density + .5f).toInt()
            val rowLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            val nameLp = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            )
            val modeViews = ArrayList<TextView>(labels.size)
            labels.forEachIndexed { index, label ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = rowLp
                    setPadding(0, rowPadding, 0, rowPadding)
                }
                val name = TextView(context).apply {
                    text = label
                    setTextColor(textColor)
                    textSize = 14f
                    layoutParams = nameLp
                }
                val mode = TextView(context).apply {
                    text = modeLabels.getOrElse(modes[index]) { modeLabels[0] }
                    setTextColor(textColor)
                    textSize = 14f
                }
                row.addView(name)
                row.addView(mode)
                row.setOnClickListener {
                    modes[index] = (modes[index] + 1) % modeLabels.size
                    mode.text = modeLabels[modes[index]]
                }
                modeViews.add(mode)
                binding.llBoard.addView(row)
            }
            val lp = newBubbleLayoutParams().apply {
                gravity = Gravity.CENTER
                x = 0
                y = 0
            }
            binding.draggableRoot.setOnDragListener { state, offsetX, offsetY ->
                if (state == FloatingDraggableLayout.STATE_DRAGGING) {
                    updateBoardLayout(offsetX, offsetY)
                }
            }
            binding.btnBoardOk.setOnClickListener { finishPermissionBoard(true) }
            binding.btnBoardCancel.setOnClickListener { finishPermissionBoard(false) }
            // 1.4.6: the board supports a "more" menu (reset / ignore all / remember this config).
            binding.btnBoardMore.setOnClickListener { anchor ->
                val popup = PopupMenu(context, anchor)
                popup.menuInflater.inflate(R.menu.menu_permission_board, popup.menu)
                popup.menu.findItem(R.id.item_remember_config)?.isChecked =
                    shouldRememberPermissionConfig()
                popup.setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        R.id.item_reset -> {
                            boardModes = IntArray(boardModes.size)
                            refreshBoardModeTexts(modeViews, modeLabels)
                            true
                        }

                        R.id.item_ignore_all -> {
                            boardModes = IntArray(boardModes.size) { APP_OP_MODE_IGNORE }
                            refreshBoardModeTexts(modeViews, modeLabels)
                            true
                        }

                        R.id.item_remember_config -> {
                            setShouldRememberPermissionConfig(!shouldRememberPermissionConfig())
                            item.isChecked = shouldRememberPermissionConfig()
                            true
                        }

                        else -> false
                    }
                }
                popup.show()
            }
            windowManager.addView(binding.root, lp)
            boardBinding = binding
            boardLayoutParams = lp
            boardCallback = onResult
        } catch (t: Throwable) {
            t.logcatStackTrace()
            onResult(null)
        }
    }

    private var boardLayoutParams: WindowManager.LayoutParams? = null

    private fun updateBoardLayout(offsetX: Float, offsetY: Float) {
        val lp = boardLayoutParams ?: return
        val binding = boardBinding ?: return
        lp.x = (lp.x + offsetX).toInt()
        lp.y = (lp.y + offsetY).toInt()
        runCatching { windowManager.updateViewLayout(binding.root, lp) }
    }

    private fun finishPermissionBoard(ok: Boolean) {
        val callback = boardCallback ?: return
        boardCallback = null
        val binding = boardBinding
        boardBinding = null
        boardLayoutParams = null
        if (binding != null) {
            runCatching { windowManager.removeView(binding.root) }
        }
        if (ok) {
            if (shouldRememberPermissionConfig()) {
                if (boardModes.all { it == 0 }) {
                    app.sharedPrefsOf("global").edit { remove(PREF_PERMISSION_BOARD) }
                } else {
                    saveBoardModes(boardModes)
                }
            }
            val modes = Array<String?>(boardModes.size) { index ->
                AppOpsActionRegistry.APP_OPS_MODE_VALUES.getOrNull(boardModes[index])
            }
            callback(modes)
        } else {
            callback(null)
        }
    }

    fun dismissPermissionBoard() {
        handler.post { finishPermissionBoard(false) }
    }

    private fun loadBoardModes(size: Int): IntArray {
        val result = IntArray(size)
        val raw = app.sharedPrefsOf("global").getString(PREF_PERMISSION_BOARD, null) ?: return result
        raw.split(',').forEachIndexed { index, value ->
            if (index < size) {
                result[index] = value.toIntOrNull()?.coerceIn(0, 5) ?: 0
            }
        }
        return result
    }

    private fun saveBoardModes(modes: IntArray) {
        app.sharedPrefsOf("global").edit {
            putString(PREF_PERMISSION_BOARD, modes.joinToString(","))
        }
    }

    private fun shouldRememberPermissionConfig(): Boolean {
        return app.sharedPrefsOf("global")
            .getBoolean(PREF_REMEMBER_PERMISSION_CONFIG, true)
    }

    private fun setShouldRememberPermissionConfig(remember: Boolean) {
        app.sharedPrefsOf("global").edit {
            putBoolean(PREF_REMEMBER_PERMISSION_CONFIG, remember)
        }
    }

    private fun refreshBoardModeTexts(modeViews: List<TextView>, modeLabels: Array<String>) {
        modeViews.forEachIndexed { index, view ->
            val mode = boardModes.getOrElse(index) { 0 }
            view.text = modeLabels.getOrElse(mode) { modeLabels[0] }
        }
    }

    fun destroy() {
        finishBubblePrompt(BubbleResultCode.FAILED)
        finishPermissionBoard(false)
        if (container.isAttachedToWindow) {
            windowManager.removeView(container)
            queue.clear()
            handler.removeCallbacksAndMessages(null)
        }
    }
}