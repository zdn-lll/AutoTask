/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import top.xjunz.tasker.service.A11yAutomatorService
import top.xjunz.tasker.service.RemoteServiceStatusNotifier

/**
 * Debug-build only hook used by the automated emulator smoke tests. It never runs in release
 * builds and does not expose task data.
 */
class DebugTestReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SWITCH_WORKER = "top.xjunz.tasker.DEBUG.SWITCH_WORKER"
        const val ACTION_NOTIFY_SERVICE_CRASHED = "top.xjunz.tasker.DEBUG.NOTIFY_SERVICE_CRASHED"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SWITCH_WORKER -> {
                val service = A11yAutomatorService.get() ?: return
                if (service.isInspectorMode) {
                    service.switchToWorkerMode()
                }
            }

            // 1.3.3: 模拟 Shizuku 远程服务意外终止的状态栏通知（本机无 Shizuku，只能这样验通知样式）
            ACTION_NOTIFY_SERVICE_CRASHED ->
                RemoteServiceStatusNotifier.notifyCrashed("The remote service is dead!")
        }
    }
}
