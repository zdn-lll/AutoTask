/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import top.xjunz.tasker.ui.main.MainActivity

/**
 * Handles the content/delete intents of notifications posted by this app.
 *
 * Clicking a notification executes the pending task registered with the matching notification id.
 * If no pending task is found, the app is opened instead (the pre-1.4 behavior).
 */
class PendingTaskReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val tid = intent.getStringExtra(EXTRA_PENDING_TASK_TID) ?: return
        val service = serviceController.service
        when (intent.action) {
            ACTION_REMOVE_PENDING_TASK -> {
                service?.removePendingTask(tid)
            }

            ACTION_EXECUTE_PENDING_TASK -> {
                val executed = service?.executePendingTask(tid) ?: false
                if (!executed) {
                    runCatching {
                        context.startActivity(
                            Intent(context, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                        )
                    }
                }
            }
        }
    }

    companion object {

        const val ACTION_EXECUTE_PENDING_TASK = "xjunz.intent.action.EXECUTE_PENDING_TASK"

        const val ACTION_REMOVE_PENDING_TASK = "xjunz.intent.action.REMOVE_PENDING_TASK"

        const val EXTRA_PENDING_TASK_TID = "xjunz.intent.extra.PENDING_TASK_TID"

        fun createIntent(context: Context, action: String, tid: String): Intent {
            return Intent(context, PendingTaskReceiver::class.java)
                .setAction(action)
                .putExtra(EXTRA_PENDING_TASK_TID, tid)
        }
    }
}
