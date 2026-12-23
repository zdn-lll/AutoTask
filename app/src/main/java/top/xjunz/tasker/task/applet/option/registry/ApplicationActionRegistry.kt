/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import android.content.ComponentName
import top.xjunz.tasker.R
import top.xjunz.tasker.bridge.ActivityManagerBridge
import top.xjunz.tasker.bridge.PackageManagerBridge
import top.xjunz.tasker.engine.applet.action.simpleSingleArgAction
import top.xjunz.tasker.engine.applet.action.simpleSingleNonNullArgAction
import top.xjunz.tasker.isPrivilegedProcess
import top.xjunz.tasker.service.ensurePremium
import top.xjunz.tasker.task.applet.action.LaunchAppAction
import top.xjunz.tasker.task.applet.action.MoveAppToFrontAction
import top.xjunz.tasker.task.applet.action.SwitchToPreviousAppAction
import top.xjunz.tasker.task.applet.action.ViewUriAction
import top.xjunz.tasker.task.applet.action.ViewUriViaPackageAction
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.flow.ref.ComponentInfoWrapper
import top.xjunz.tasker.task.applet.value.VariantArgType

/**
 * @author xjunz 2023/01/06
 */
class ApplicationActionRegistry(id: Int) : AppletOptionRegistry(id) {

    @AppletOrdinal(0x0000)
    val forceStopApp = appletOption(R.string.format_force_stop) {
        simpleSingleArgAction<Any> {
            // 1.4.7 `na.u`: the app argument may be either a ComponentInfoWrapper (reference)
            // or a plain package name string (value); accept both.
            val pkg = if (it is ComponentInfoWrapper) it.packageName else it?.toString()
            checkNotNull(pkg)
            if (isPrivilegedProcess) {
                ActivityManagerBridge.forceStopPackage(pkg)
                true
            } else {
                false
            }
        }
    }.withBinaryArgument<ComponentInfoWrapper, String>(
        R.string.specified_app, variantValueType = VariantArgType.TEXT_PACKAGE_NAME
    ).withSingleValueDescriber<String> {
        PackageManagerBridge.loadLabelOfPackage(it)
    }.hasCompositeTitle().shizukuOnly()

    @AppletOrdinal(0x0001)
    val launchApp = appletOption(R.string.format_launch) {
        LaunchAppAction()
    }.hasCompositeTitle()
        .withBinaryArgument<ComponentInfoWrapper, String>(
            R.string.specified_app, variantValueType = VariantArgType.TEXT_PACKAGE_NAME
        )
        .withOptionalValueArgument<Boolean>(
            R.string.try_move_to_front,
            VariantArgType.BOOLEAN,
            defaultValue = false
        )
        .withSingleValueDescriber<String> {
            PackageManagerBridge.loadLabelOfPackage(it)
        }.withHelperText(R.string.help_move_to_front)

    @AppletOrdinal(0x0002)
    val launchActivity = appletOption(R.string.launch_activity) {
        simpleSingleNonNullArgAction<String> {
            ensurePremium()
            ActivityManagerBridge.startComponent(it)
            true
        }
    }.withValueArgument<String>(R.string.activity, VariantArgType.TEXT_ACTIVITY)
        .withSingleValueDescriber<String> {
            ensurePremium()
            val comp = ComponentName.unflattenFromString(it)!!
            PackageManagerBridge.loadLabelOfPackage(comp.packageName)
                .toString() + "/" + it.substringAfterLast("/")
        }.premiumOnly()

    @AppletOrdinal(0x0003)
    val viewUri = appletOption(R.string.view_uri) {
        ViewUriAction()
    }.withValueArgument<String>(R.string.uri)

    @AppletOrdinal(0x0004)
    val viewUriViaPackage = appletOption(R.string.view_uri_via_package) {
        ViewUriViaPackageAction()
    }.withBinaryArgument<ComponentInfoWrapper, String>(
        R.string.specified_app, variantValueType = VariantArgType.TEXT_PACKAGE_NAME
    ).withValueArgument<String>(R.string.uri)

    @AppletOrdinal(0x0005)
    val disablePackage = appletOption(R.string.format_disable_package) {
        simpleSingleNonNullArgAction<Any> {
            val pkg = if (it is ComponentInfoWrapper) it.packageName else it.toString()
            PackageManagerBridge.disablePackage(pkg)
            true
        }
    }.withBinaryArgument<ComponentInfoWrapper, String>(
        R.string.app,
        R.string.specified_app,
        VariantArgType.TEXT_PACKAGE_NAME
    ).hasCompositeTitle()
        .withSingleValueDescriber<Any> {
            val pkg = if (it is ComponentInfoWrapper) it.packageName else it.toString()
            PackageManagerBridge.loadLabelOfPackage(pkg)
        }
        .shizukuOnly()

    @AppletOrdinal(0x0006)
    val enablePackage = appletOption(R.string.format_enable_package) {
        simpleSingleNonNullArgAction<Any> {
            val pkg = if (it is ComponentInfoWrapper) it.packageName else it.toString()
            PackageManagerBridge.enablePackage(pkg)
            true
        }
    }.withBinaryArgument<ComponentInfoWrapper, String>(
        R.string.app,
        R.string.specified_app,
        VariantArgType.TEXT_PACKAGE_NAME
    ).withSingleValueDescriber<Any> {
        val pkg = if (it is ComponentInfoWrapper) it.packageName else it.toString()
        PackageManagerBridge.loadLabelOfPackage(pkg)
    }.hasCompositeTitle()
        .shizukuOnly()

    // ---- Added in 1.4.x ----

    @AppletOrdinal(0x0007)
    val moveAppToFront = appletOption(R.string.format_move_app_to_front) {
        MoveAppToFrontAction()
    }.withBinaryArgument<ComponentInfoWrapper, String>(
        R.string.specified_app,
        variantValueType = VariantArgType.TEXT_PACKAGE_NAME
    ).hasCompositeTitle()
        .shizukuOnly()

    @AppletOrdinal(0x0008)
    val switchToPreviousApp = appletOption(R.string.switch_to_previous_app) {
        SwitchToPreviousAppAction()
    }.withOptionalValueArgument<Int>(
        R.string.return_times,
        VariantArgType.INT_QUANTITY,
        defaultValue = 1
    ).shizukuOnly()
}