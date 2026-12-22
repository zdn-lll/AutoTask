/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.autostart

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import top.xjunz.tasker.service.A11yAutomatorService
import top.xjunz.tasker.service.OperatingMode
import top.xjunz.tasker.service.StandbyForegroundService

/**
 * @author xjunz 2021/8/16
 */
class AutoStarter : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED
            || intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            if (OperatingMode.CURRENT == OperatingMode.Accessibility) {
                A11yAutomatorService.FLAG_REQUEST_INSPECTOR_MODE = false
            }
            // 1.4.7：两种工作模式都进入待命前台服务——
            // 辅助功能模式等辅助功能服务连上，Shizuku 模式等 Shizuku/Sui 可用（可取消）。
            StandbyForegroundService.start(context)
        }
    }
}
