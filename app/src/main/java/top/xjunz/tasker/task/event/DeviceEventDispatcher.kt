/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.event

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import top.xjunz.shared.trace.logcat
import top.xjunz.shared.trace.logcatStackTrace
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.engine.runtime.Event
import top.xjunz.tasker.engine.task.EventDispatcher

/**
 * Dispatches device events which are not available through [android.accessibilityservice.AccessibilityService]
 * or [NetworkEventDispatcher].
 *
 * Screen and keyguard transitions are sampled by [PollEventDispatcher]; this dispatcher owns
 * battery, charging, package installation and Bluetooth ACL events.
 */
class DeviceEventDispatcher : EventDispatcher() {

    companion object {
        const val EXTRA_BATTERY_CAPACITY = 0
        const val EXTRA_BATTERY_DIRECTION = 1
        const val EXTRA_BATTERY_POWER_TYPE = 2
        const val EXTRA_BLUETOOTH_DEVICE_NAME = 3
    }

    private val context: Context by lazy { ContextBridge.getContext() }

    private var registered = false

    private var lastBatteryCapacity = -1

    private val receiver = object : BroadcastReceiver() {

        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                    if (level < 0 || scale <= 0) return
                    val capacity = level * 100 / scale
                    val previous = lastBatteryCapacity
                    lastBatteryCapacity = capacity
                    if (previous != -1 && previous != capacity) {
                        val event = Event.obtain(Event.EVENT_ON_BATTERY_CAPACITY_CHANGED)
                        event.putExtra(EXTRA_BATTERY_CAPACITY, capacity)
                        event.putExtra(EXTRA_BATTERY_DIRECTION, if (capacity > previous) 0 else 1)
                        dispatchEvents(event)
                    }
                }

                Intent.ACTION_POWER_CONNECTED -> {
                    val event = Event.obtain(Event.EVENT_ON_POWER_CONNECTED)
                    event.putExtra(EXTRA_BATTERY_POWER_TYPE, currentPluggedType())
                    dispatchEvents(event)
                }

                Intent.ACTION_POWER_DISCONNECTED -> {
                    dispatchEvents(Event.obtain(Event.EVENT_ON_POWER_DISCONNECTED))
                }

                Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_REMOVED -> {
                    val packageName = packageNameOf(intent) ?: return
                    val type = if (intent.action == Intent.ACTION_PACKAGE_ADDED) {
                        Event.EVENT_ON_PACKAGE_ADDED
                    } else {
                        Event.EVENT_ON_PACKAGE_REMOVED
                    }
                    val event = Event.obtain(type, packageName)
                    event.putExtra(Event.EXTRA_PACKAGE_REPLACING, intent.getBooleanExtra(Intent.EXTRA_REPLACING, false))
                    dispatchEvents(event)
                }

                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val type = if (intent.action == BluetoothDevice.ACTION_ACL_CONNECTED) {
                        Event.EVENT_ON_BLUETOOTH_CONNECTED
                    } else {
                        Event.EVENT_ON_BLUETOOTH_DISCONNECTED
                    }
                    val event = Event.obtain(type)
                    event.putExtra(EXTRA_BLUETOOTH_DEVICE_NAME, bluetoothDeviceName(intent))
                    dispatchEvents(event)
                }
            }
        }
    }

    private fun packageNameOf(intent: Intent): String? {
        return intent.data?.schemeSpecificPart
            ?: intent.getStringExtra("android.intent.extra.PACKAGE_NAME")
    }

    private fun currentPluggedType(): Int {
        val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
    }

    private fun bluetoothDeviceName(intent: Intent): String? {
        intent.getStringExtra(BluetoothDevice.EXTRA_NAME)?.let { return it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            return runCatching { device?.name }.getOrNull()
        }
        val device = @Suppress("DEPRECATION") intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
        return runCatching { device?.name }.getOrNull()
    }

    override fun onRegistered() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
            registered = true
        }.onFailure {
            logcat("DeviceEventDispatcher: registerReceiver failed: $it")
            it.logcatStackTrace()
        }
        logcat("DeviceEventDispatcher: registered=$registered, context=${context.javaClass.name}")
        // Seed the previous capacity so the first sticky broadcast does not look like a change.
        runCatching {
            val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) {
                lastBatteryCapacity = level * 100 / scale
            }
        }
    }

    override fun destroy() {
        if (registered) {
            runCatching { context.unregisterReceiver(receiver) }
            registered = false
        }
        lastBatteryCapacity = -1
    }
}
