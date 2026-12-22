/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import top.xjunz.tasker.R
import top.xjunz.tasker.app
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.ui.main.MainActivity

/**
 * AutoTask 1.3.3：Shizuku 模式下后台服务意外停止时弹出状态栏通知，提示服务已终止。
 *
 * 对齐 1.4.7 `t9/f.d`：通知 id 1652235068，标题 `remote_service_crashed`，正文是异常信息，
 * 点击后回到应用。
 */
object RemoteServiceStatusNotifier {

    private const val CHANNEL_ID = "xjunz.id.notification.channel.ServiceStatus"

    const val NOTIFICATION_ID = 1652235068

    fun notifyCrashed(message: CharSequence? = null) {
        val context = app
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            manager.getNotificationChannel(CHANNEL_ID) == null
        ) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    R.string.notification_channel_name.str,
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context, NOTIFICATION_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_baseline_bug_report_24)
                .setContentTitle(R.string.remote_service_crashed.str)
                .setContentText(message ?: R.string.remote_service_crashed.str)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        }
    }
}
