/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option.registry

import top.xjunz.tasker.R
import top.xjunz.tasker.ktx.foreColored
import top.xjunz.tasker.ktx.formatSpans
import top.xjunz.tasker.ktx.text
import top.xjunz.tasker.task.applet.action.ClearAllNotificationsAction
import top.xjunz.tasker.task.applet.action.NotificationContentIntentAction
import top.xjunz.tasker.task.applet.action.PostNotificationAction
import top.xjunz.tasker.task.applet.anno.AppletOrdinal
import top.xjunz.tasker.task.applet.value.VariantArgType

/**
 * Notification actions introduced in AutoTask 1.4.x.
 */
class NotificationActionRegistry(id: Int) : AppletOptionRegistry(id) {

    @AppletOrdinal(0x0001)
    val postNotification = appletOption(R.string.post_notification) {
        PostNotificationAction()
    }.withUnaryArgument<String>(
        R.string.notification_title,
        R.string.notification_title
    ).withUnaryArgument<String>(
        R.string.notification_content,
        R.string.notification_content
    ).withValueArgument<Int>(
        R.string.when_notification_exists,
        VariantArgType.INT_NOTIFICATION_OVERRIDE_STRATEGY
    ).withResult<PostNotificationAction>(R.string.current_notification)
        .withResult<String>(R.string.notification_title)
        .withResult<String>(R.string.notification_content)
        .withValuesDescriber { applet, values ->
            val title = values[0] as? String
            val content = values[1] as? String
            if (title == null || content == null) {
                null
            } else {
                R.string.format_notification.formatSpans(
                    title.foreColored().clickToEdit(applet),
                    content.foreColored().clickToEdit(applet)
                )
            }
        }

    @AppletOrdinal(0x0002)
    val setNotificationContentIntent = appletOption(R.string.format_setup_do_after_click) {
        NotificationContentIntentAction()
    }.withRefArgument<PostNotificationAction>(
        R.string.status_bar_notification,
        R.string.status_bar_notification
    ).withValuesDescriber { _, _ ->
        R.string.execute_rule_set.text
    }

    @AppletOrdinal(0x0004)
    val clearAllNotifications = appletOption(R.string.clear_all_notifications) {
        ClearAllNotificationsAction()
    }
}
