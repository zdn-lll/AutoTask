/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import android.app.KeyguardManager
import android.os.PowerManager
import top.xjunz.tasker.R
import top.xjunz.tasker.bridge.BatteryManagerBridge
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.bridge.DisplayManagerBridge
import top.xjunz.tasker.engine.applet.criterion.booleanCriterion
import top.xjunz.tasker.ktx.format
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.criterion.NumberRangeCriterion.Companion.simpleNumberRangeCriterion
import top.xjunz.tasker.task.applet.value.VariantArgType

/**
 * @author xjunz 2022/11/10
 */
class GlobalCriterionRegistry(id: Int) : AppletOptionRegistry(id) {

    @AppletOrdinal(0x0000)
    val isScreenPortrait = invertibleAppletOption(R.string.screen_orientation_portrait) {
        booleanCriterion {
            val realSize = DisplayManagerBridge.size
            realSize.x < realSize.y
        }
    }

    @AppletOrdinal(0x0010)
    val isBatteryCharging = invertibleAppletOption(R.string.is_charging) {
        booleanCriterion {
            BatteryManagerBridge.isCharging
        }
    }

    @AppletOrdinal(0x0011)
    val batteryCapacityRange = invertibleAppletOption(R.string.in_battery_capacity_range) {
        simpleNumberRangeCriterion {
            BatteryManagerBridge.capacity
        }
    }.withValueArgument<Int>(
        R.string.in_battery_capacity_range, VariantArgType.INT_PERCENT, true
    ).withSingleValueDescriber<Collection<Int?>> {
        val first = it.firstOrNull()
        val last = it.lastOrNull()
        if (first == null && last != null) {
            R.string.format_percent_less_than.format(last)
        } else if (last == null && first != null) {
            R.string.format_percent_larger_than.format(first)
        } else if (last == first) {
            "$first%"
        } else {
            R.string.format_percent_range.format(first, last)
        }
    }

    @AppletOrdinal(0x0012)
    val isKeyguardLocked = invertibleAppletOption(R.string.is_keyguard_locked) {
        booleanCriterion {
            ContextBridge.getContext().getSystemService(KeyguardManager::class.java)
                .isKeyguardLocked
        }
    }

    @AppletOrdinal(0x0013)
    val isInteractive = invertibleAppletOption(R.string.is_screen_on) {
        booleanCriterion {
            ContextBridge.getContext().getSystemService(PowerManager::class.java)
                .isInteractive
        }
    }

}