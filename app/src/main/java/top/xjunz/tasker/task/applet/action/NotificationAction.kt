/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import top.xjunz.tasker.R
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.Referent
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.ui.main.MainActivity
import java.util.concurrent.atomic.AtomicInteger

/**
 * Posts a status bar notification owned by this app.
 *
 * The collision strategy is stored as the 1.4.x values:
 * 0 = always create a new notification, 1 = override the existing one, 2 = do not post if the
 * notification with the same stable id is still active.
 */
class PostNotificationAction : Applet(), Referent {

    companion object {

        const val CHANNEL_ID = "xjunz.id.notification.channel.NotificationManagerBridge"

        const val STRATEGY_NEW = 0
        const val STRATEGY_OVERRIDE = 1
        const val STRATEGY_SKIP_IF_EXISTS = 2

        val STRATEGIES = intArrayOf(STRATEGY_OVERRIDE, STRATEGY_NEW, STRATEGY_SKIP_IF_EXISTS)

        private val nextNotificationId = AtomicInteger(1)

        private fun ensureChannel(context: Context, manager: NotificationManager) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(channel)
        }
    }

    private var postedTitle: String? = null

    private var postedContent: String? = null

    private fun stableId(runtime: TaskRuntime): Int {
        val checksum = runtime.attachingTask.checksum
        // The tracker hierarchy uniquely identifies this applet node inside the task, so two
        // notification actions in the same task do not overwrite each other.
        val hierarchy = runtime.tracker.getCurrentHierarchy()
        val mixed = checksum xor id.toLong() xor (hierarchy * -7046029254386353131L)
        val folded = (mixed ushr 32).toInt() xor mixed.toInt()
        val id = folded and 0x7fffffff
        return if (id == 0) 1 else id
    }

    override fun onPrepareApply(runtime: TaskRuntime) {
        super.onPrepareApply(runtime)
        runtime.registerReferent(this)
    }

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val title = values[0] as? String ?: return AppletResult.EMPTY_FAILURE
        val content = values[1] as? String ?: return AppletResult.EMPTY_FAILURE
        val strategy = values[2] as? Int ?: STRATEGY_OVERRIDE
        postedTitle = title
        postedContent = content

        val context = ContextBridge.getContext()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return AppletResult.EMPTY_FAILURE
        }
        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return AppletResult.EMPTY_FAILURE
        ensureChannel(context, manager)
        val baseId = stableId(runtime)
        val notificationId = when (strategy) {
            STRATEGY_NEW -> nextNotificationId.incrementAndGet() and 0x7fffffff
            STRATEGY_SKIP_IF_EXISTS -> {
                if (manager.activeNotifications.any { it.id == baseId }) {
                    return AppletResult.EMPTY_SUCCESS
                }
                baseId
            }

            else -> baseId
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            context, notificationId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        builder.setSmallIcon(R.drawable.baseline_info_24)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(Notification.BigTextStyle().bigText(content))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            builder.setPriority(Notification.PRIORITY_HIGH)
        }
        return runCatching {
            manager.notify(notificationId, builder.build())
            AppletResult.EMPTY_SUCCESS
        }.getOrDefault(AppletResult.EMPTY_FAILURE)
    }

    override fun getReferredValue(which: Int, runtime: TaskRuntime): Any? {
        return when (which) {
            0 -> this
            1 -> postedTitle
            2 -> postedContent
            else -> super.getReferredValue(which, runtime)
        }
    }
}

/** Removes all notifications posted by this app. */
class ClearAllNotificationsAction : Applet() {

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        val context = ContextBridge.getContext()
        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return AppletResult.EMPTY_FAILURE
        return runCatching {
            manager.cancelAll()
            AppletResult.EMPTY_SUCCESS
        }.getOrDefault(AppletResult.EMPTY_FAILURE)
    }
}
