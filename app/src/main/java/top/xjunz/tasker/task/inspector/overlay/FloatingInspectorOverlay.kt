/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.inspector.overlay

import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.View.AccessibilityDelegate
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.math.MathUtils
import androidx.core.view.isVisible
import androidx.databinding.ViewDataBinding
import top.xjunz.shared.ktx.casted
import top.xjunz.tasker.task.inspector.FloatingInspector
import top.xjunz.tasker.ui.widget.FloatingDraggableLayout
import top.xjunz.tasker.util.Motions
import top.xjunz.tasker.util.ReflectionUtil.superClassFirstParameterizedType

/**
 * @author xjunz 2022/10/16
 */
abstract class FloatingInspectorOverlay<B : ViewDataBinding>(val inspector: FloatingInspector) :
    AccessibilityDelegate() {

    protected val context get() = inspector.context

    protected val vm get() = inspector.viewModel

    protected fun updateViewLayout() {
        windowManager.updateViewLayout(rootView, layoutParams)
    }

    /**
     * The visible display frame of this overlay (1.4.7 `FloatingAssistantOverlay.windowRect`).
     * It excludes the navigation bar and other system insets, so drag clamping keeps the
     * floating assistant inside the usable area instead of the raw display bounds.
     */
    private val windowRect = Rect()

    private fun updateWindowRect() {
        rootView.getWindowVisibleDisplayFrame(windowRect)
    }

    protected fun offsetViewInWindow(offsetX: Int, offsetY: Int) {
        check(layoutParams.gravity == Gravity.CENTER)
        updateWindowRect()
        layoutParams.x = MathUtils.clamp(
            layoutParams.x + offsetX,
            rootView.width / 2 - windowRect.width() / 2,
            windowRect.width() / 2 - rootView.width / 2
        )
        layoutParams.y = MathUtils.clamp(
            layoutParams.y + offsetY,
            rootView.height / 2 - windowRect.height() / 2,
            windowRect.height() / 2 - rootView.height / 2
        )
        updateViewLayout()
    }

    protected fun animateShow(view: View = rootView) {
        if (view.isVisible) return
        view.isVisible = true
        view.scaleX = .98F
        view.scaleY = .98F
        view.alpha = 0F
        view.animate().alpha(1F).scaleX(1F).setDuration(150)
            .setInterpolator(Motions.EASING_EMPHASIZED)
            .scaleY(1F)
    }

    protected fun animateHide(view: View = rootView) {
        if (!view.isVisible) return
        view.animate().alpha(0F).scaleX(.98F).setDuration(150)
            .setInterpolator(Motions.EASING_EMPHASIZED)
            .scaleY(.98F).withEndAction {
                view.isVisible = false
            }
    }

    protected val windowManager get() = inspector.windowManager

    private val layoutInflater = LayoutInflater.from(context)

    private val baseLayoutParams
        get() = WindowManager.LayoutParams().apply {
            type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            format = PixelFormat.TRANSLUCENT
            width = WindowManager.LayoutParams.WRAP_CONTENT
            height = WindowManager.LayoutParams.WRAP_CONTENT
            gravity = Gravity.CENTER
        }

    private fun createOverlayView() {
        binding = javaClass.superClassFirstParameterizedType().getDeclaredMethod(
            "inflate", LayoutInflater::class.java
        ).invoke(null, layoutInflater)!!.casted()
    }

    protected lateinit var binding: B

    val rootView get() = binding.root

    val layoutParams: WindowManager.LayoutParams = baseLayoutParams

    override fun onInitializeAccessibilityEvent(host: View, event: AccessibilityEvent) {
        super.onInitializeAccessibilityEvent(host, event)
        event.className = inspector.exemptionEventClassName
    }

    open fun onOverlayInflated() {
        updateWindowRect()
        rootView.accessibilityDelegate = this
        // 1.4.7 FloatingAssistantOverlay: the base class wires the draggable layout to
        // [onDragStateChanged] so subclasses only override the state handling they need.
        getDraggableLayout()?.setOnDragListener { state, dx, dy ->
            onDragStateChanged(state, dx, dy)
        }
    }

    /**
     * 1.4.7 `FloatingAssistantOverlay.getDraggableLayout()`: the draggable layout whose drag
     * events are dispatched to [onDragStateChanged]. Null means this overlay is not draggable.
     */
    open fun getDraggableLayout(): FloatingDraggableLayout? = null

    /**
     * 1.4.7 `FloatingAssistantOverlay.onDragStateChanged(state, dx, dy)`.
     * The window rect is refreshed when a drag starts; only dragging moves the window.
     */
    open fun onDragStateChanged(state: Int, dx: Float, dy: Float) {
        when (state) {
            FloatingDraggableLayout.STATE_DRAG_STARTED -> updateWindowRect()
            FloatingDraggableLayout.STATE_DRAGGING -> offsetViewInWindow(dx.toInt(), dy.toInt())
        }
    }

    open fun modifyLayoutParams(base: WindowManager.LayoutParams) {
        /* no-op */
    }

    protected open fun onDismiss() {
        /* no-op */
    }

    fun init() {
        modifyLayoutParams(layoutParams)
        createOverlayView()
        // 1.4.7: onOverlayInflated() refreshes windowRect first.
        onOverlayInflated()
    }

    fun removeFromWindowManager() {
        windowManager.removeView(rootView)
        onDismiss()
    }

    fun addToWindowManager() {
        windowManager.addView(rootView, layoutParams)
    }

}