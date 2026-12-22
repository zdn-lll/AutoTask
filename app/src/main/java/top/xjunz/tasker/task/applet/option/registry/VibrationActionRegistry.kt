/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import android.os.Build
import top.xjunz.tasker.R
import top.xjunz.tasker.ktx.foreColored
import top.xjunz.tasker.ktx.formatSpans
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.task.applet.action.BluetoothSwitchAction
import top.xjunz.tasker.task.applet.action.FlashLightSwitchAction
import top.xjunz.tasker.task.applet.action.Vibrate
import top.xjunz.tasker.task.applet.action.WifiSwitchAction
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.value.VariantArgType

/**
 * @author xjunz 2023/10/26
 */
class VibrationActionRegistry(id: Int) : AppletOptionRegistry(id) {

    @AppletOrdinal(0x0001)
    val vibrate = appletOption(R.string.perform_vibrate) {
        Vibrate()
    }.withValueArgument<Vibrate.VibrationWaveForm>(
        R.string.vibration_pattern,
        variantValueType = VariantArgType.TEXT_VIBRATION_PATTERN
    ).restrictApiLevel(Build.VERSION_CODES.O)
        .withSingleValueDescriber<Vibrate.VibrationWaveForm> {
            if (it.durations.size == 1) {
                R.string.format_simple_vibration_pattern.formatSpans(
                    it.durations.first().toString().foreColored(),
                    it.strengths.first().toString().foreColored(),
                )
            } else {
                R.string.custom_vibrate_pattern.str
            }
        }

    @AppletOrdinal(0x0002)
    val switchFlashLight = invertibleAppletOption(R.string.switch_on_flash_light) {
        FlashLightSwitchAction()
    }

    @AppletOrdinal(0x0003)
    val switchBluetooth = invertibleAppletOption(R.string.switch_on_bluetooth) {
        BluetoothSwitchAction()
    }

    @AppletOrdinal(0x0004)
    val switchWifi = invertibleAppletOption(R.string.switch_on_wifi) {
        WifiSwitchAction()
    }.shizukuOnly()
}