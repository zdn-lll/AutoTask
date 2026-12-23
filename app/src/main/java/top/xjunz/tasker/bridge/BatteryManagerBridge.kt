/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.bridge

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

/**
 * @author xjunz 2022/11/10
 */
object BatteryManagerBridge {

    private val batteryManager: BatteryManager by lazy {
        ContextBridge.getContext().getSystemService(BatteryManager::class.java)
    }

    /**
     * Whether the device is charging.
     *
     * Reads the sticky [Intent.ACTION_BATTERY_CHANGED] broadcast as [BatteryManager.isCharging]
     * could report false even when the battery is charging (fixed in AutoTask 1.4.7).
     */
    val isCharging: Boolean
        get() {
            val context = ContextBridge.getContext()
            // The Shizuku remote process is not a registered app process, so AMS refuses
            // registerReceiver with a SecurityException. Fall back to BatteryManager there.
            val sticky = runCatching {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            if (sticky != null) {
                val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                if (status != -1) {
                    return status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                }
            }
            return batteryManager.isCharging
        }

    val capacity: Int
        get() {
            return batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        }
}
