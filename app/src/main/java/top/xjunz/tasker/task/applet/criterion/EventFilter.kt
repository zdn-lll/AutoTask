/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.criterion

import android.content.ComponentName
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.ComponentInfo
import top.xjunz.tasker.engine.runtime.Event
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.task.applet.flow.ref.ComponentInfoWrapper
import top.xjunz.tasker.task.applet.flow.ref.NotificationReferent
import top.xjunz.tasker.task.event.ClipboardEventDispatcher
import top.xjunz.tasker.task.event.DeviceEventDispatcher
import top.xjunz.tasker.task.event.NetworkEventDispatcher
import top.xjunz.tasker.task.event.PollEventDispatcher
import java.util.Calendar

/**
 * @author xjunz 2022/08/25
 */
class EventFilter(private val eventType: Int) : Applet() {

    @Deprecated("Only for compatibility use.")
    override val isValueInnate: Boolean = true

    override var relation: Int = REL_OR

    /**
     * Reads an optional argument supplied either by value or by reference.
     */
    private fun argumentOrNull(runtime: TaskRuntime, which: Int): Any? {
        return when {
            values.containsKey(which) -> values[which]
            references.containsKey(which) -> runtime.getReferenceArgument(this, which)
            else -> null
        }
    }

    private fun packageNameOf(arg: Any?): String? {
        return when (arg) {
            is String -> arg
            is ComponentInfoWrapper -> arg.packageName
            is ComponentInfo -> arg.packageName
            else -> null
        }
    }

    private fun activityNameOf(arg: Any?): String? {
        return when (arg) {
            is String -> if ('/' in arg) arg.substringAfter('/') else arg
            is ComponentName -> arg.className
            is ComponentInfoWrapper -> arg.activityName
            else -> null
        }
    }

    private fun matchesEvent(event: Event, runtime: TaskRuntime): Boolean {
        return when (event.type) {
            Event.EVENT_ON_PACKAGE_ENTERED,
            Event.EVENT_ON_PACKAGE_EXITED,
            Event.EVENT_ON_CONTENT_CHANGED -> {
                val expected = packageNameOf(argumentOrNull(runtime, 0)) ?: return true
                event.componentInfo.packageName == expected
            }

            Event.EVENT_ON_NEW_WINDOW -> {
                val expected = activityNameOf(argumentOrNull(runtime, 0)) ?: return true
                event.componentInfo.activityName == expected
            }

            Event.EVENT_ON_TICK -> {
                val specified = argumentOrNull(runtime, 0) as? Int
                val granularity = argumentOrNull(runtime, 1) as? Int
                val time = event.getExtra<Long>(PollEventDispatcher.EXTRA_TICK_TIME_MILLS)
                    ?: return true
                val calendar = Calendar.getInstance()
                calendar.timeInMillis = time
                val hour = calendar.get(Calendar.HOUR_OF_DAY)
                val minute = calendar.get(Calendar.MINUTE)
                val second = calendar.get(Calendar.SECOND)
                if (specified != null) {
                    val expectedHour = (specified shr 16) and 0xFF
                    val expectedMinute = (specified shr 8) and 0xFF
                    val expectedSecond = specified and 0xFF
                    when (granularity) {
                        1 -> second == 0 && hour == expectedHour && minute == expectedMinute
                        2 -> minute == 0 && second == 0 && hour == expectedHour
                        else -> hour == expectedHour && minute == expectedMinute &&
                                second == expectedSecond
                    }
                } else {
                    when (granularity) {
                        1 -> second == 0
                        2 -> minute == 0 && second == 0
                        else -> true
                    }
                }
            }

            Event.EVENT_ON_BATTERY_CAPACITY_CHANGED -> {
                val expectedCapacity = argumentOrNull(runtime, 0) as? Int
                if (expectedCapacity != null) {
                    val capacity = event.getExtra<Int>(DeviceEventDispatcher.EXTRA_BATTERY_CAPACITY)
                    if (capacity != expectedCapacity) return false
                }
                val expectedDirection = argumentOrNull(runtime, 1) as? Int
                if (expectedDirection != null) {
                    val direction = event.getExtra<Int>(DeviceEventDispatcher.EXTRA_BATTERY_DIRECTION)
                    if (direction != expectedDirection) return false
                }
                true
            }

            Event.EVENT_ON_POWER_CONNECTED -> {
                val expectedIndex = argumentOrNull(runtime, 0) as? Int ?: return true
                val expectedType = 1 shl expectedIndex
                event.getExtra<Int>(DeviceEventDispatcher.EXTRA_BATTERY_POWER_TYPE) == expectedType
            }

            Event.EVENT_ON_PACKAGE_ADDED -> {
                val packageName = packageNameOf(argumentOrNull(runtime, 0))
                if (packageName != null && event.componentInfo.packageName != packageName) return false
                val expectedType = argumentOrNull(runtime, 1) as? Int
                if (expectedType != null) {
                    val replacing = event.getExtra<Boolean>(Event.EXTRA_PACKAGE_REPLACING)
                    // 0 means newly installed, 1 means replacing an existing package.
                    if ((expectedType == 1) != replacing) return false
                }
                true
            }

            Event.EVENT_ON_PACKAGE_REMOVED -> {
                val packageName = packageNameOf(argumentOrNull(runtime, 0)) ?: return true
                event.componentInfo.packageName == packageName
            }

            Event.EVENT_ON_BLUETOOTH_CONNECTED,
            Event.EVENT_ON_BLUETOOTH_DISCONNECTED -> {
                val expected = argumentOrNull(runtime, 0) as? String ?: return true
                event.getExtra<String>(DeviceEventDispatcher.EXTRA_BLUETOOTH_DEVICE_NAME) == expected
            }

            Event.EVENT_ON_WIFI_CONNECTED,
            Event.EVENT_ON_WIFI_DISCONNECTED -> {
                val expected = argumentOrNull(runtime, 0) as? String ?: return true
                event.getExtra<String>(NetworkEventDispatcher.EXTRA_WIFI_SSID) == expected
            }

            else -> true
        }
    }

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val hit = runtime.events?.firstOrNull {
            it.type == eventType && matchesEvent(it, runtime)
        } ?: return AppletResult.EMPTY_FAILURE
        return when (hit.type) {
            Event.EVENT_ON_NOTIFICATION_RECEIVED, Event.EVENT_ON_TOAST_RECEIVED -> {
                NotificationReferent(ComponentInfoWrapper.wrap(hit.componentInfo)).asResult()
            }

            Event.EVENT_ON_PRIMARY_CLIP_CHANGED -> {
                AppletResult.succeeded(hit.getExtra(ClipboardEventDispatcher.EXTRA_PRIMARY_CLIP_TEXT))
            }

            Event.EVENT_ON_TICK,
            Event.EVENT_ON_SCREEN_ON,
            Event.EVENT_ON_SCREEN_OFF,
            Event.EVENT_ON_KEYGUARD_LOCKED,
            Event.EVENT_ON_KEYGUARD_DISMISSED,
            Event.EVENT_ON_POWER_CONNECTED,
            Event.EVENT_ON_POWER_DISCONNECTED,
            Event.EVENT_ON_NETWORK_AVAILABLE,
            Event.EVENT_ON_NETWORK_UNAVAILABLE -> AppletResult.EMPTY_SUCCESS

            Event.EVENT_ON_BATTERY_CAPACITY_CHANGED -> {
                val capacity = hit.getExtra<Int>(DeviceEventDispatcher.EXTRA_BATTERY_CAPACITY)
                AppletResult.succeeded(capacity.toString())
            }

            Event.EVENT_ON_BLUETOOTH_CONNECTED, Event.EVENT_ON_BLUETOOTH_DISCONNECTED -> {
                AppletResult.succeeded(
                    hit.getExtra<String?>(DeviceEventDispatcher.EXTRA_BLUETOOTH_DEVICE_NAME)
                )
            }

            Event.EVENT_ON_PACKAGE_ADDED, Event.EVENT_ON_PACKAGE_REMOVED -> {
                ComponentInfoWrapper.wrap(hit.componentInfo).asResult()
            }

            Event.EVENT_ON_NEW_WINDOW -> {
                ActivityChangeReferent(
                    hit.componentInfo,
                    hit.getExtra<String?>(Event.EXTRA_PREVIOUS_PACKAGE_NAME),
                    hit.getExtra<String?>(Event.EXTRA_PREVIOUS_ACTIVITY_NAME)
                ).asResult()
            }

            Event.EVENT_ON_WIFI_CONNECTED, Event.EVENT_ON_WIFI_DISCONNECTED -> {
                AppletResult.succeeded(hit.getExtra(NetworkEventDispatcher.EXTRA_WIFI_SSID))
            }

            else -> ComponentInfoWrapper.wrap(hit.componentInfo).asResult()
        }
    }

}
