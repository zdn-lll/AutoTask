/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import top.xjunz.tasker.R
import top.xjunz.tasker.bridge.PackageManagerBridge
import top.xjunz.tasker.ktx.array
import top.xjunz.tasker.task.applet.action.AppOpsAction
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.flow.ref.ComponentInfoWrapper
import top.xjunz.tasker.task.applet.value.VariantArgType

/**
 * AppOps permission controls introduced in AutoTask 1.4.x.
 */
class AppOpsActionRegistry(id: Int) : AppletOptionRegistry(id) {

    companion object {

        /** The mode argument uses the same value order as R.array.app_ops_modes. */
        val APP_OPS_MODE_VALUES: Array<String?> = arrayOf(
            null, "default", "allow", "deny", "ignore", "foreground"
        )

        /**
         * The AppOps codes of the permission board rows, in the same order as R.array.app_ops.
         */
        val APP_OPS_CODES: IntArray = intArrayOf(
            1, 0, 59, 60, 29, 30, 51, 4, 91, 23, 26, 27, 24, 28, 56, 63
        )
    }

    private fun appOpsOption(title: Int, opCode: Int) = appletOption(title) {
        AppOpsAction(opCode)
    }.withBinaryArgument<ComponentInfoWrapper, String>(
        R.string.for_specified_app,
        variantValueType = VariantArgType.TEXT_PACKAGE_NAME
    ).withOptionalValueArgument<String>(
        R.string.appops_mode,
        VariantArgType.TEXT_APP_OPS_MODE
    ).withHelperText(R.string.tip_app_ops_mode)
        .withValuesDescriber { _, values ->
            val app = values[0]
            val packageName = when (app) {
                is String -> app
                is ComponentInfoWrapper -> app.packageName
                else -> null
            }
            val label = if (packageName == null) {
                "?"
            } else {
                PackageManagerBridge.loadLabelOfPackage(packageName).toString()
            }
            val mode = values[1] as? String
            val modeIndex = APP_OPS_MODE_VALUES.indexOfFirst { it == mode }
            val modeLabel = if (modeIndex >= 0) {
                R.array.app_ops_modes.array[modeIndex].toString()
            } else {
                mode ?: ""
            }
            "$label > $modeLabel"
        }.shizukuOnly()

    @AppletOrdinal(0x0001)
    val opFineLocation = appOpsOption(R.string.op_fine_location, 1)

    @AppletOrdinal(0x0002)
    val opCoarseLocation = appOpsOption(R.string.op_coarse_location, 0)

    @AppletOrdinal(0x0003)
    val opReadStorage = appOpsOption(R.string.op_read_storage, 59)

    @AppletOrdinal(0x0004)
    val opWriteStorage = appOpsOption(R.string.op_write_storage, 60)

    @AppletOrdinal(0x0005)
    val opReadClipboard = appOpsOption(R.string.op_read_clipboard, 29)

    @AppletOrdinal(0x0006)
    val opWriteClipboard = appOpsOption(R.string.op_write_clipboard, 30)

    @AppletOrdinal(0x0007)
    val opReadPhoneState = appOpsOption(R.string.op_read_phone_state, 51)

    @AppletOrdinal(0x0008)
    val opReadContacts = appOpsOption(R.string.op_read_contacts, 4)

    @AppletOrdinal(0x0009)
    val opQueryApps = appOpsOption(R.string.op_query_pkgs, 91)

    @AppletOrdinal(0x000A)
    val opSettings = appOpsOption(R.string.op_settings, 23)

    @AppletOrdinal(0x000B)
    val opCamera = appOpsOption(R.string.op_camera, 26)

    @AppletOrdinal(0x000C)
    val opRecordVoice = appOpsOption(R.string.op_record_voice, 27)

    @AppletOrdinal(0x000D)
    val opAlertWindow = appOpsOption(R.string.op_alert_window, 24)

    @AppletOrdinal(0x000E)
    val opPlayAudio = appOpsOption(R.string.op_play_audio, 28)

    @AppletOrdinal(0x000F)
    val opBodySensor = appOpsOption(R.string.op_body_sensor, 56)

    @AppletOrdinal(0x0010)
    val opRunInBack = appOpsOption(R.string.op_run_in_back, 63)
}
