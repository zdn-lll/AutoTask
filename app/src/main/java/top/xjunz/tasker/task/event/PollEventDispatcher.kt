/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.event

import android.app.KeyguardManager
import android.os.Looper
import android.os.PowerManager
import androidx.core.os.HandlerCompat
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.engine.runtime.Event
import top.xjunz.tasker.engine.task.EventDispatcher

/**
 * @author xjunz 2023/09/11
 */
class PollEventDispatcher(looper: Looper) : EventDispatcher() {

    companion object {
        const val EXTRA_TICK_TIME_MILLS = 0
    }

    private var previousSec: Long = -1

    private var lastInteractive: Boolean? = null

    private var lastKeyguardLocked: Boolean? = null

    private val tickHandler by lazy {
        HandlerCompat.createAsync(looper)
    }

    override fun destroy() {
        previousSec = -1L
        lastInteractive = null
        lastKeyguardLocked = null
        tickHandler.removeCallbacksAndMessages(null)
    }

    private val tikTok: Runnable by lazy {
        Runnable {
            val uptime = System.currentTimeMillis()
            val sec = uptime / 1000
            if (sec != previousSec) {
                previousSec = sec
                val event = Event.obtain(Event.EVENT_ON_TICK)
                event.putExtra(EXTRA_TICK_TIME_MILLS, uptime)
                dispatchEvents(event)
                sampleDeviceState()
            }
            tickHandler.postDelayed(tikTok, 1000L)
        }
    }

    private fun sampleDeviceState() {
        runCatching {
            val context = ContextBridge.getContext()
            val interactive = context.getSystemService(PowerManager::class.java).isInteractive
            val keyguardLocked = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
            val previousInteractive = lastInteractive
            if (previousInteractive != null && previousInteractive != interactive) {
                dispatchEvents(
                    Event.obtain(
                        if (interactive) Event.EVENT_ON_SCREEN_ON else Event.EVENT_ON_SCREEN_OFF
                    )
                )
            }
            lastInteractive = interactive
            val previousKeyguard = lastKeyguardLocked
            if (previousKeyguard != null && previousKeyguard != keyguardLocked) {
                dispatchEvents(
                    Event.obtain(
                        if (keyguardLocked) Event.EVENT_ON_KEYGUARD_LOCKED
                        else Event.EVENT_ON_KEYGUARD_DISMISSED
                    )
                )
            }
            lastKeyguardLocked = keyguardLocked
        }
    }

    override fun onRegistered() {
        tickHandler.post(tikTok)
    }

}