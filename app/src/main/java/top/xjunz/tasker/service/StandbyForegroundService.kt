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
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import top.xjunz.tasker.R
import top.xjunz.tasker.ktx.str

/**
 * 开机自启的待命前台服务（AutoTask 1.4.3 / 1.4.7 `StandbyForegroundService`）。
 *
 * 显示「准备启动服务」通知，等自动任务服务连上后自动退出；若连上时是悬浮助手（inspector）模式，
 * 会切到 worker 模式，保证「开机自启」真的在跑任务。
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
                if (!observing) {
                    observing = true
                    A11yAutomatorService.RUNNING_STATE.observeForever(runningObserver)
                }
                if (A11yAutomatorService.get() != null) {
                    ensureWorkerMode()
                    stopPreparation()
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
