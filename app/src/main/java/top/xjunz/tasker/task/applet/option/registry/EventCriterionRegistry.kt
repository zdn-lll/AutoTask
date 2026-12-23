/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry


import android.content.ComponentName
import top.xjunz.tasker.R
import top.xjunz.tasker.engine.runtime.Event
import top.xjunz.tasker.ktx.array
import top.xjunz.tasker.ktx.format
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.criterion.BatteryCapacityChangedCriterion
import top.xjunz.tasker.task.applet.criterion.BluetoothEventFilter
import top.xjunz.tasker.task.applet.criterion.EventFilter
import top.xjunz.tasker.task.applet.criterion.FileEventCriterion
import top.xjunz.tasker.task.applet.flow.ref.ComponentInfoWrapper
import top.xjunz.tasker.task.applet.flow.ref.NotificationReferent
import top.xjunz.tasker.task.applet.value.VariantArgType

/**
 * @author xjunz 2022/08/12
 */
class EventCriterionRegistry(id: Int) : AppletOptionRegistry(id) {

    private fun eventFilterOption(event: Int, label: Int) = appletOption(label) {
        EventFilter(event)
    }.also { it.eventId = event }

    /**
     * 1.4.7 `ma.q.markEventsAsBroken`: mark the event options whose events cannot be observed
     * on this device, so applets created from them are statically flagged as broken.
     */
    fun markEventsAsBroken(events: IntArray) {
        getAllOptions().forEach { option ->
            if (option.eventId != -1 && option.eventId in events) {
                option.isBroken = true
            }
        }
    }

    @AppletOrdinal(0x0000)
    val pkgEntered = eventFilterOption(Event.EVENT_ON_PACKAGE_ENTERED, R.string.on_package_entered)
        .withOptionalBinaryArgument<ComponentInfoWrapper, String>(
            R.string.specified_app,
            R.string.empty,
            VariantArgType.TEXT_PACKAGE_NAME
        )
        .withResult<ComponentInfoWrapper>(R.string.app_entered)
        .withResult<String>(R.string.pkg_name_of_app_entered)
        .withResult<String>(R.string.name_of_app_entered)

    @AppletOrdinal(0x0001)
    val pkgExited = eventFilterOption(Event.EVENT_ON_PACKAGE_EXITED, R.string.on_package_left)
        .withOptionalBinaryArgument<ComponentInfoWrapper, String>(
            R.string.specified_app,
            R.string.empty,
            VariantArgType.TEXT_PACKAGE_NAME
        )
        .withResult<ComponentInfoWrapper>(R.string.app_left)
        .withResult<String>(R.string.pkg_name_of_app_exited)
        .withResult<String>(R.string.name_of_app_exited)

    @AppletOrdinal(0x0002)
    val contentChanged =
        eventFilterOption(Event.EVENT_ON_CONTENT_CHANGED, R.string.on_content_changed)
            .withOptionalBinaryArgument<ComponentInfoWrapper, String>(
                R.string.specified_app,
                R.string.empty,
                VariantArgType.TEXT_PACKAGE_NAME
            )
            .withResult<ComponentInfoWrapper>(R.string.current_app)

    @AppletOrdinal(0x0003)
    val notificationReceived =
        eventFilterOption(
            Event.EVENT_ON_NOTIFICATION_RECEIVED,
            R.string.on_status_bar_notification_received
        ).withResult<NotificationReferent>(R.string.notification_received)
            .withResult<String>(R.string.notification_content)
            .withResult<ComponentInfoWrapper>(R.string.notification_owner_app)
            .withResult<String>(R.string.notification_owner_app_name)

    @AppletOrdinal(0x0004)
    val toastReceived =
        eventFilterOption(Event.EVENT_ON_TOAST_RECEIVED, R.string.on_toast_notification_received)
            .withResult<NotificationReferent>(R.string.notification_received)
            .withResult<String>(R.string.notification_content)
            .withResult<ComponentInfoWrapper>(R.string.notification_owner_app)
            .withResult<String>(R.string.notification_owner_app_name)

    @AppletOrdinal(0x0005)
    val newWindow = eventFilterOption(Event.EVENT_ON_NEW_WINDOW, R.string.on_new_window)
        .withTitleModifier(R.string.tip_new_window)

    @AppletOrdinal(0x0006)
    val timeChanged = eventFilterOption(Event.EVENT_ON_TICK, R.string.on_tik_tok)
        .withOptionalValueArgument<Int>(R.string.to_specified_time, VariantArgType.INT_TIME_OF_DAY)
        .withOptionalValueArgument<Int>(R.string.granularity, VariantArgType.INT_TIME_GRANULARITY)
        .withHelperText(R.string.tip_time_change_granularity)
        .withValuesDescriber { _, values ->
            val specified = values[0] as? Int
            val granularity = values[1] as? Int
            val granularityTexts = R.array.time_change_granularity.array
            if (specified == null) {
                val index = when (granularity) {
                    1 -> 1
                    2 -> 2
                    else -> 0
                }
                R.string.format_on_tik_tok.format("(${granularityTexts[index]})")
            } else {
                val hour = (specified shr 16) and 0xFF
                val minute = (specified shr 8) and 0xFF
                val second = specified and 0xFF
                val formatted = when (granularity) {
                    1 -> "%02d:%02d:00".format(hour, minute)
                    2 -> "%02d:00:00".format(hour)
                    else -> "%02d:%02d:%02d".format(hour, minute, second)
                }
                R.string.format_time_changed_to.format(formatted)
            }
        }

    @AppletOrdinal(0x0007)
    val fileCreated = appletOption(R.string.on_file_created) {
        FileEventCriterion(Event.EVENT_ON_FILE_CREATED)
    }.withValueArgument<String>(R.string.file_path, VariantArgType.TEXT_FILE_PATH)
        .withResult<String>(R.string.file_path, VariantArgType.TEXT_FILE_PATH)
        .shizukuOnly()

    @AppletOrdinal(0x0008)
    val fileDeleted = appletOption(R.string.on_file_deleted) {
        FileEventCriterion(Event.EVENT_ON_FILE_DELETED)
    }.withValueArgument<String>(R.string.file_path, VariantArgType.TEXT_FILE_PATH)
        .withResult<String>(R.string.file_path, VariantArgType.TEXT_FILE_PATH)
        .shizukuOnly()

    @AppletOrdinal(0x0009)
    val wifiConnected =
        eventFilterOption(Event.EVENT_ON_WIFI_CONNECTED, R.string.on_wifi_connected)
            .withOptionalValueArgument<String>(R.string.wifi_ssid, VariantArgType.TEXT_WIFI_SSID)
            .withResult<String>(R.string.connected_wifi_ssid)

    @AppletOrdinal(0x0010)
    val wifiDisconnected =
        eventFilterOption(Event.EVENT_ON_WIFI_DISCONNECTED, R.string.on_wifi_disconnected)
            .withOptionalValueArgument<String>(R.string.wifi_ssid, VariantArgType.TEXT_WIFI_SSID)
            .withResult<String>(R.string.disconnected_wifi_ssid)

    @AppletOrdinal(0X0011)
    val networkAvailable =
        eventFilterOption(Event.EVENT_ON_NETWORK_AVAILABLE, R.string.on_network_available)

    @AppletOrdinal(0X0012)
    val networkUnavailable =
        eventFilterOption(Event.EVENT_ON_NETWORK_UNAVAILABLE, R.string.on_network_unavailable)
    /* @AppletOrdinal(0x0005)
     val primaryClipChanged =
         eventFilterOption(Event.EVENT_ON_PRIMARY_CLIP_CHANGED, R.string.on_primary_clip_changed)
             .withResult<String>(R.string.current_primary_clip_text)*/

    // ---- Added in 1.4.x ----

    @AppletOrdinal(0x0013)
    val newActivity = eventFilterOption(Event.EVENT_ON_NEW_WINDOW, R.string.on_new_window)
        .withOptionalValueArgument<String>(R.string.specified_activity, VariantArgType.TEXT_ACTIVITY)
        .withResult<String>(R.string.entered_activity_name)
        .withResult<String>(R.string.exited_activity_name)
        .withResult<ComponentName>(R.string.entered_activity)
        .withResult<ComponentName>(R.string.exited_activity)

    @AppletOrdinal(0x0014)
    val screenOn = eventFilterOption(Event.EVENT_ON_SCREEN_ON, R.string.on_screen_on)

    @AppletOrdinal(0x0015)
    val screenOff = eventFilterOption(Event.EVENT_ON_SCREEN_OFF, R.string.on_screen_off)

    @AppletOrdinal(0x0016)
    val keyguardLocked =
        eventFilterOption(Event.EVENT_ON_KEYGUARD_LOCKED, R.string.on_keyguard_locked)

    @AppletOrdinal(0x0017)
    val keyguardDismissed =
        eventFilterOption(Event.EVENT_ON_KEYGUARD_DISMISSED, R.string.on_keyguard_dismissed)

    @AppletOrdinal(0x0018)
    val batteryCapacityChanged =
        appletOption(R.string.on_battery_capacity_changed) { BatteryCapacityChangedCriterion() }
            .withOptionalValueArgument<Int>(R.string.batter_capacity, VariantArgType.INT_PERCENT)
            .withOptionalValueArgument<Int>(
                R.string.change_direction,
                VariantArgType.INT_BATTERY_CHANGE_DIRECTION
            )
            .withValuesDescriber { _, values ->
                val parts = mutableListOf<String>()
                (values[0] as? Int)?.let { parts.add("$it%") }
                (values[1] as? Int)?.let { index ->
                    parts.add(R.array.battery_capacity_change_directions.array.getOrNull(index)?.toString()
                        ?: index.toString())
                }
                if (parts.isEmpty()) null else parts.joinToString(" · ")
            }
            .withResult<String>(R.string.current_capacity)

    @AppletOrdinal(0x0019)
    val powerConnected =
        eventFilterOption(Event.EVENT_ON_POWER_CONNECTED, R.string.on_power_connected)
            .withOptionalValueArgument<Int>(
                R.string.battery_power_type,
                VariantArgType.INT_BATTERY_POWER_TYPE
            ).withValuesDescriber { _, values ->
                val index = values[0] as? Int
                if (index == null) null else {
                    R.array.battery_power_types.array.getOrNull(index)?.toString()
                        ?: index.toString()
                }
            }

    @AppletOrdinal(0x001A)
    val powerDisconnected =
        eventFilterOption(Event.EVENT_ON_POWER_DISCONNECTED, R.string.on_power_disconnected)

    @AppletOrdinal(0x001B)
    val packageAdded =
        eventFilterOption(Event.EVENT_ON_PACKAGE_ADDED, R.string.package_added)
            .withOptionalBinaryArgument<ComponentInfoWrapper, String>(
                R.string.specified_app,
                R.string.empty,
                VariantArgType.TEXT_PACKAGE_NAME
            )
            .withOptionalValueArgument<Int>(R.string.package_add_type, VariantArgType.INT_PACKAGE_ADD_TYPE)
            .withValuesDescriber { _, values ->
                val parts = mutableListOf<String>()
                (values[0] as? String)?.let { parts.add(it) }
                (values[1] as? Int)?.let { index ->
                    parts.add(R.array.package_add_types.array.getOrNull(index)?.toString()
                        ?: index.toString())
                }
                if (parts.isEmpty()) null else parts.joinToString(" · ")
            }
            .withResult<ComponentInfoWrapper>(R.string.added_app)
            .withResult<String>(R.string.package_name)
            .withResult<String>(R.string.app_label)

    @AppletOrdinal(0x001C)
    val packageRemoved =
        eventFilterOption(Event.EVENT_ON_PACKAGE_REMOVED, R.string.package_removed)
            .withOptionalBinaryArgument<ComponentInfoWrapper, String>(
                R.string.specified_app,
                R.string.empty,
                VariantArgType.TEXT_PACKAGE_NAME
            )
            .withResult<ComponentInfoWrapper>(R.string.removed_package)
            .withResult<String>(R.string.package_name)
            .withResult<String>(R.string.app_label)

    @AppletOrdinal(0x001D)
    val bluetoothEvent = invertibleAppletOption(R.string.on_bluetooth_turned_on) {
        BluetoothEventFilter()
    }.withOptionalValueArgument<String>(R.string.bluetooth_device_name)
        .withResult<String>(R.string.bluetooth_device_name)
}
