/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.criterion

import android.content.ComponentName
import top.xjunz.tasker.engine.runtime.ComponentInfo
import top.xjunz.tasker.engine.runtime.Referent
import top.xjunz.tasker.engine.runtime.TaskRuntime

/**
 * Refers to the entered and exited page of an [top.xjunz.tasker.engine.runtime.Event].
 *
 * Result indexes follow the option descriptors:
 * 0 entered page name, 1 exited page name, 2 entered page, 3 exited page.
 */
class ActivityChangeReferent(
    private val entered: ComponentInfo,
    private val exitedPackageName: String?,
    private val exitedActivityName: String?
) : Referent {

    override fun getReferredValue(which: Int, runtime: TaskRuntime): Any? {
        return when (which) {
            0 -> entered.activityName
            1 -> exitedActivityName
            2 -> entered.activityName?.let {
                entered.packageName?.let { packageName -> ComponentName(packageName, it) }
            }

            3 -> exitedActivityName?.let {
                if (exitedPackageName != null) ComponentName(exitedPackageName, it) else null
            }

            else -> super.getReferredValue(which, runtime)
        }
    }
}
