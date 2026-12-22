/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import rikka.shizuku.Shizuku
import top.xjunz.tasker.R
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.service.controller.ShizukuAutomatorServiceController
import top.xjunz.tasker.util.ShizukuUtil

/**
 * 开机自启的待命前台服务（AutoTask 1.4.3 / 1.4.7 `StandbyForegroundService`）。
 *
 * 显示「准备启动服务」通知，等自动任务服务连上后自动退出；若连上时是悬浮助手（inspector）模式，
 * 会切到 worker 模式，保证「开机自启」真的在跑任务。
 *
 * 辅助功能模式：通知「等待辅助功能服务启动…」+「手动启动」开无障碍设置。
 * Shizuku 模式（1.4.7）：通知「正在等待Shizuku或Sui服务可用…」+「取消启动」，
 * 等 Shizuku 可用后自动绑定远程服务，连上后自动退出。
 */
class StandbyForegroundService : Service() {

    companion object {
        const val ACTION_PREPARE_FOR_AUTO_STARTING = "xjunz.intent.action.PREPARE_FOR_AUTO_STARTING"
        const val ACTION_START_SERVICE_NOW = "xjunz.intent.action.START_SERVICE_NOW"
        const val ACTION_CANCEL_AUTO_START = "xjunz.intent.action.CANCEL_AUTO_START"

        private const val CHANNEL_ID = "xjunz.id.notification.channel.StandbyForegroundService"
        private const val NOTIFICATION_ID = 1685564468

        @Volatile
        var currentAction: String? = null
            private set

        fun start(context: Context) {
            val intent = Intent(context, StandbyForegroundService::class.java)
                .setAction(ACTION_PREPARE_FOR_AUTO_STARTING)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private var observing = false

    private var stopped = false

    private val runningObserver = Observer<Boolean> {
        if (it) {
            ensureWorkerMode()
            stopPreparation()
        }
    }

    private var watchingPrivilege = false

    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * 1.4.7：Shizuku 模式下等 Shizuku/Sui 可用，可用后尝试绑定远程服务。
     */
    private val privilegeWaitListener = Shizuku.OnBinderReceivedListener {
        if (ShizukuUtil.isShizukuAvailable) {
            ShizukuAutomatorServiceController.bindServiceOnBoot()
        }
    }

    private val privilegeStopPoll = object : Runnable {
        override fun run() {
            if (ShizukuAutomatorServiceController.isServiceRunning) {
                stopPreparation()
            } else {
                mainHandler.postDelayed(this, 1000)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (currentAction == null) currentAction = action
        when (action) {
            ACTION_PREPARE_FOR_AUTO_STARTING -> {
                startForeground(NOTIFICATION_ID, buildNotification())
                if (OperatingMode.CURRENT == OperatingMode.Accessibility) {
                    if (!observing) {
                        observing = true
                        A11yAutomatorService.RUNNING_STATE.observeForever(runningObserver)
                    }
                    if (A11yAutomatorService.get() != null) {
                        ensureWorkerMode()
                        stopPreparation()
                    }
                } else if (!watchingPrivilege) {
                    // 1.4.7：Shizuku 模式等 Shizuku/Sui 可用后绑定远程服务
                    watchingPrivilege = true
                    Shizuku.addBinderReceivedListenerSticky(privilegeWaitListener)
                    mainHandler.postDelayed(privilegeStopPoll, 1000)
                }
            }

            ACTION_CANCEL_AUTO_START, ACTION_START_SERVICE_NOW -> stopPreparation()
        }
        return START_NOT_STICKY
    }

    private fun ensureWorkerMode() {
        val service = A11yAutomatorService.get() ?: return
        if (service.isInspectorMode) {
            service.switchToWorkerMode()
        }
    }

    private fun stopPreparation() {
        if (stopped) return
        stopped = true
        if (observing) {
            A11yAutomatorService.RUNNING_STATE.removeObserver(runningObserver)
            observing = false
        }
        if (watchingPrivilege) {
            watchingPrivilege = false
            runCatching { Shizuku.removeBinderReceivedListener(privilegeWaitListener) }
            mainHandler.removeCallbacks(privilegeStopPoll)
        }
        stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        if (observing) {
            A11yAutomatorService.RUNNING_STATE.removeObserver(runningObserver)
            observing = false
        }
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID, R.string.auto_start_after_boot.str, NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        if (OperatingMode.CURRENT != OperatingMode.Accessibility) {
            // 1.4.7：Shizuku 模式下待命通知为「正在等待Shizuku或Sui服务可用…」+「取消启动」
            val cancelIntent = PendingIntent.getService(
                this, -1,
                Intent(this, StandbyForegroundService::class.java)
                    .setAction(ACTION_CANCEL_AUTO_START),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_touch_app_24px)
                .setContentTitle(R.string.ready_to_auto_start.str)
                .setContentText(R.string.wait_for_shizuku.str)
                .setOngoing(true)
                .setContentIntent(cancelIntent)
                .addAction(
                    R.drawable.ic_baseline_close_24,
                    R.string.cancel_auto_starting.str,
                    cancelIntent
                )
                .build()
        }
        val manualIntent = PendingIntent.getActivity(
            this, -2, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_touch_app_24px)
            .setContentTitle(R.string.ready_to_auto_start.str)
            .setContentText(R.string.wait_for_a11y_service.str)
            .setOngoing(true)
            .setContentIntent(manualIntent)
            .addAction(R.drawable.ic_touch_app_24px, R.string.start_manually.str, manualIntent)
            .build()
    }
}
