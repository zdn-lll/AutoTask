/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import android.content.ComponentName
import android.content.pm.ApplicationInfo
import androidx.annotation.StringRes
import top.xjunz.tasker.R
import top.xjunz.tasker.bridge.PackageManagerBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.criterion.collectionCriterion
import top.xjunz.tasker.engine.applet.criterion.equalCriterion
import top.xjunz.tasker.engine.applet.criterion.propertyCriterion
import top.xjunz.tasker.engine.applet.criterion.referenceValueCriterion
import top.xjunz.tasker.ktx.bold
import top.xjunz.tasker.ktx.foreColored
import top.xjunz.tasker.ktx.formatSpans
import top.xjunz.tasker.service.uiAutomatorBridge
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.criterion.AppCollectionCriterion
import top.xjunz.tasker.task.applet.criterion.DurationCriterion
import top.xjunz.tasker.task.applet.criterion.RunningStateCriterion
import top.xjunz.tasker.task.applet.criterion.SpecificActivityCriterion
import top.xjunz.tasker.task.applet.criterion.TopComponentCriterion
import top.xjunz.tasker.task.applet.criterion.WindowVisibleCriterion
import top.xjunz.tasker.task.applet.flow.ref.ComponentInfoWrapper
import top.xjunz.tasker.task.applet.option.AppletOption
import top.xjunz.tasker.task.applet.value.VariantArgType
import top.xjunz.tasker.ui.model.PackageInfoWrapper.Companion.wrapped

/**
 * @author xjunz 2022/09/22
 */
class ApplicationCriterionRegistry(id: Int) : AppletOptionRegistry(id) {

    private fun invertibleApplicationOption(
        @StringRes name: Int, creator: () -> Applet
    ): AppletOption {
        return invertibleAppletOption(name, creator)
            .withRefArgument<ComponentInfoWrapper>(R.string.app, substitution = R.string.empty)
            .hasCompositeTitle()
    }

    @AppletOrdinal(0x00_00)
    val isCertainApp = invertibleApplicationOption(R.string.is_certain_app) {
        referenceValueCriterion<ComponentInfoWrapper, Any?> { target, value ->
            val pkg = when (value) {
                is String -> value
                is ComponentInfoWrapper -> value.packageName
                else -> null
            }
            AppletResult.resultOf(target.packageName) {
                it == pkg
            }
        }
    }.withBinaryArgument<ComponentInfoWrapper, String>(
        name = R.string.is_which_app,
        substitution = R.string.a_certain_app,
        VariantArgType.TEXT_PACKAGE_NAME,
    ).withSingleValueDescriber<String> {
        PackageManagerBridge.loadLabelOfPackage(it)
    }

    @AppletOrdinal(0x00_01)
    val appCollection = invertibleApplicationOption(R.string.in_app_collection) {
        AppCollectionCriterion()
    }.withValueArgument<String>(R.string.app_collection, VariantArgType.TEXT_PACKAGE_NAME, true)
        .withSingleValueDescriber<Collection<String>> { value ->
            if (value.size == 1) {
                PackageManagerBridge.loadLabelOfPackage(value.first())
            } else {
                R.string.format_pkg_collection_desc.formatSpans(
                    value.asSequence().filterIndexed { index, _ -> index <= 2 }.map { name ->
                        PackageManagerBridge.loadLabelOfPackage(name)
                    }.joinToString("、"), value.size.toString().bold()
                )
            }
        }

    @AppletOrdinal(0x00_02)
    val activityCollection = invertibleApplicationOption(R.string.in_activity_collection) {
        collectionCriterion<ComponentInfoWrapper, String> {
            it.getComponentName()?.flattenToShortString()
        }
    }.withValueArgument<String>(R.string.activity_collection, VariantArgType.TEXT_ACTIVITY, true)
        .withSingleValueDescriber<Collection<String>> {
            if (it.size == 1) {
                val comp = ComponentName.unflattenFromString(it.single())!!
                (PackageManagerBridge.loadPackageInfo(comp.packageName)
                    ?.wrapped()?.label?.toString()
                    ?: comp.packageName) + "/" + it.single().substringAfterLast('/')
            } else {
                R.string.format_act_collection_desc.formatSpans(it.size.toString().foreColored())
            }
        }.withTitleModifier("Activity")

    @AppletOrdinal(0x00_03)
    val paneTitle = appletOption(R.string.with_pane_title) {
        equalCriterion<ComponentInfoWrapper, String> {
            it.paneTitle
        }
    }.withRefArgument<ComponentInfoWrapper>(R.string.app, substitution = R.string.empty)
        .hasCompositeTitle()
        .withValueArgument<String>(R.string.pane_title, VariantArgType.TEXT_PANE_TITLE)

    // ---- Added in 1.4.x ----

    @AppletOrdinal(0x00_04)
    val topAppMatches = invertibleAppletOption(R.string.top_app_matches) {
        TopComponentCriterion(false)
    }.withValueArgument<String>(
        R.string.specified_apps,
        VariantArgType.TEXT_PACKAGE_NAME,
        isCollection = true
    )

    @AppletOrdinal(0x00_05)
    val topActivityMatches = invertibleAppletOption(R.string.top_act_matches) {
        TopComponentCriterion(true)
    }.withValueArgument<String>(
        R.string.specified_activities,
        VariantArgType.TEXT_ACTIVITY,
        isCollection = true
    )

    @AppletOrdinal(0x00_06)
    val isSpecificActivity = invertibleAppletOption(R.string.is_certain_activity) {
        SpecificActivityCriterion()
    }.hasCompositeTitle()
        .withRefArgument<ComponentInfoWrapper>(R.string.specified_activity, R.string.empty)
        .withValueArgument<String>(R.string.is_which_activity, VariantArgType.TEXT_ACTIVITY)

    @AppletOrdinal(0x01_02)
    val isVisible = invertibleAppletOption(R.string.format_is_window_visible) {
        WindowVisibleCriterion()
    }.hasCompositeTitle()
        .withBinaryArgument<String, String>(
            R.string.specified_app,
            R.string.empty,
            VariantArgType.TEXT_PACKAGE_NAME
        )

    @AppletOrdinal(0x01_03)
    val inRunningTasks = invertibleAppletOption(R.string.format_is_in_running_tasks) {
        RunningStateCriterion(false)
    }.hasCompositeTitle()
        .withBinaryArgument<String, String>(
            R.string.specified_app,
            R.string.empty,
            VariantArgType.TEXT_PACKAGE_NAME
        )
        .shizukuOnly()

    @AppletOrdinal(0x01_04)
    val inRunningProcesses = invertibleAppletOption(R.string.format_is_in_running_processes) {
        RunningStateCriterion(true)
    }.hasCompositeTitle()
        .withBinaryArgument<String, String>(
            R.string.specified_app,
            R.string.empty,
            VariantArgType.TEXT_PACKAGE_NAME
        )
        .shizukuOnly()

    @AppletOrdinal(0x01_05)
    val durationInThisApp = appletOption(R.string.duration_in_current_app) {
        DurationCriterion(false)
    }.withOptionalValueArgument<Int>(R.string.not_less_than, VariantArgType.INT_INTERVAL)
        .withOptionalValueArgument<Int>(R.string.not_greater_than, VariantArgType.INT_INTERVAL)

    @AppletOrdinal(0x01_06)
    val durationInThisAct = appletOption(R.string.duration_in_current_act) {
        DurationCriterion(true)
    }.withOptionalValueArgument<Int>(R.string.not_less_than, VariantArgType.INT_INTERVAL)
        .withOptionalValueArgument<Int>(R.string.not_greater_than, VariantArgType.INT_INTERVAL)

    @AppletOrdinal(0x01_00)
    private val isSystem = invertibleApplicationOption(R.string.is_system_app) {
        propertyCriterion<ComponentInfoWrapper> {
            it.packageInfo.applicationInfo.flags and
                    (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        }
    }

    @AppletOrdinal(0x01_01)
    private val isLauncher = invertibleApplicationOption(R.string.is_launcher) {
        propertyCriterion<ComponentInfoWrapper> {
            it.packageName == uiAutomatorBridge.launcherPackageName
        }
    }

    override val categoryNames: IntArray =
        intArrayOf(R.string.component_info, R.string.property)

}