/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import top.xjunz.tasker.api.RemoteTaskClient
import top.xjunz.tasker.task.inspector.InspectorMode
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
        const val ACTION_SHOW_FLOATING_INSPECTOR = "top.xjunz.tasker.DEBUG.SHOW_FLOATING_INSPECTOR"
        const val ACTION_HIDE_FLOATING_INSPECTOR = "top.xjunz.tasker.DEBUG.HIDE_FLOATING_INSPECTOR"
        const val ACTION_SET_REMOTE_TASK_HOST = "top.xjunz.tasker.DEBUG.SET_REMOTE_TASK_HOST"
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

            // 悬浮助手（评审/冒烟用）：等价于从界面里打开任务助手悬浮窗
            ACTION_SHOW_FLOATING_INSPECTOR -> {
                val service = A11yAutomatorService.get() ?: return
                service.showFloatingInspector(InspectorMode.TASK_ASSISTANT)
            }

            ACTION_HIDE_FLOATING_INSPECTOR -> {
                val service = A11yAutomatorService.get() ?: return
                service.destroyFloatingInspector()
            }

            // 在线任务（评审/冒烟用）：把任务仓库指向本地 mock 服务端；空 host 恢复默认
            ACTION_SET_REMOTE_TASK_HOST -> {
                val host = intent.getStringExtra("host")
                RemoteTaskClient.host = if (host.isNullOrEmpty()) RemoteTaskClient.HOST else host
            }
        }
    }
}
