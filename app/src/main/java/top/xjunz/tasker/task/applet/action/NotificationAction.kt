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
import top.xjunz.tasker.BuildConfig
import top.xjunz.tasker.R
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.engine.applet.base.Applet
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.base.Flow
import top.xjunz.tasker.engine.applet.base.RootFlow
import top.xjunz.tasker.engine.applet.base.StaticError
import top.xjunz.tasker.engine.applet.util.buildHierarchy
import top.xjunz.tasker.engine.applet.util.clone
import top.xjunz.tasker.engine.dto.AppletChecksum
import top.xjunz.tasker.engine.dto.AppletDTO.Serializer.toDTO
import top.xjunz.tasker.engine.runtime.Referent
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.engine.task.XTask
import top.xjunz.tasker.service.PendingTaskReceiver
import top.xjunz.tasker.service.currentService
import top.xjunz.tasker.task.applet.option.AppletOptionFactory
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

    /**
     * The notification id used by the most recent [apply]. Other applets (e.g. the click rule
     * set action) refer to it.
     */
    var lastPostedId: Int = -1
        private set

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

        lastPostedId = notificationId
        // Clicking the notification runs the pending task registered for this notification id;
        // dismissing it drops the pending task. The receiver falls back to the main activity when
        // no click rule set has been registered for this notification.
        val pendingIntent = PendingIntent.getBroadcast(
            context, notificationId,
            PendingTaskReceiver.createIntent(
                context, PendingTaskReceiver.ACTION_EXECUTE_PENDING_TASK,
                notificationId.toString()
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val deleteIntent = PendingIntent.getBroadcast(
            context, notificationId,
            PendingTaskReceiver.createIntent(
                context, PendingTaskReceiver.ACTION_REMOVE_PENDING_TASK,
                notificationId.toString()
            ),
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
            // Do not auto-cancel on click: dismissing the notification also removes the pending
            // click rule set, which may otherwise race with the click broadcast. The notification
            // stays around so the click rule set can be executed more than once; it is removed
            // when the user dismisses it.
            .setAutoCancel(false)
            .setContentIntent(pendingIntent)
            .setDeleteIntent(deleteIntent)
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

/**
 * Sets what to execute after the referenced status bar notification is clicked.
 *
 * The nested rule set is compiled into an in-memory oneshot task and registered under the
 * notification id, so [PendingTaskReceiver] can execute it later without visiting the task
 * storage.
 */
class NotificationContentIntentAction : Flow() {

    override val minSize: Int = 0

    override val maxSize: Int = Applet.MAX_FLOW_CHILD_COUNT

    override fun staticCheckMyself(): Int {
        // An empty rule set simply does nothing when the notification is clicked.
        if (isEmpty()) return StaticError.ERR_NONE
        return super.staticCheckMyself()
    }

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        if (!references.containsKey(0)) return AppletResult.EMPTY_FAILURE
        val notification = runCatching {
            runtime.getReferenceArgument(this, 0)
        }.getOrNull() as? PostNotificationAction ?: return AppletResult.EMPTY_FAILURE
        val notificationId = notification.lastPostedId
        if (notificationId <= 0) return AppletResult.EMPTY_FAILURE
        return runCatching {
            val factory = AppletOptionFactory
            val root = factory.flowRegistry.rootFlow.yield() as RootFlow
            root.add(factory.flowRegistry.preloadFlow.yield())
            forEach { root.add(it.clone(factory, false)) }
            root.buildHierarchy()
            val now = System.currentTimeMillis()
            val metadata = XTask.Metadata(
                title = "AnonymousTask#$notificationId",
                taskType = XTask.TYPE_ONESHOT,
                description = "From applet SetNotificationContentIntent in task(" +
                    "${runtime.attachingTask.title})",
                creationTimestamp = now,
                modificationTimestamp = now,
                checksum = -1,
                version = BuildConfig.VERSION_CODE
            )
            metadata.checksum = AppletChecksum.calculateChecksum(root.toDTO(), metadata)
            val task = XTask()
            task.metadata = metadata
            task.flow = root
            currentService.registerPendingTask(notificationId.toString(), task)
            AppletResult.EMPTY_SUCCESS
        }.getOrDefault(AppletResult.EMPTY_FAILURE)
    }
}
