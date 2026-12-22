/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import top.xjunz.tasker.service.A11yAutomatorService

/**
 * Debug-build only hook used by the automated emulator smoke tests. It never runs in release
 * builds and does not expose task data.
 */
class DebugTestReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SWITCH_WORKER = "top.xjunz.tasker.DEBUG.SWITCH_WORKER"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SWITCH_WORKER) return
        val service = A11yAutomatorService.get() ?: return
        if (service.isInspectorMode) {
            service.switchToWorkerMode()
        }
    }
}
