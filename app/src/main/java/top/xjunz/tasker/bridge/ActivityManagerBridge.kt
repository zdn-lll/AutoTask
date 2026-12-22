/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.bridge

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import rikka.shizuku.SystemServiceHelper
import top.xjunz.tasker.app
import top.xjunz.tasker.isAppProcess
import top.xjunz.tasker.bridge.ContextBridge
import top.xjunz.tasker.ktx.execShellCmd
import top.xjunz.tasker.premium.PremiumMixin

/**
 * @author xjunz 2022/11/15
 */
object ActivityManagerBridge {

    fun forceStopPackage(pkgName: String) {
        SystemServiceHelper.getSystemService(Context.ACTIVITY_SERVICE)
            .execShellCmd("force-stop", pkgName)
    }

    fun startComponent(componentName: ComponentName) {
        if (isAppProcess) {
            app.startActivity(
                Intent().setComponent(componentName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } else {
            SystemServiceHelper.getSystemService(Context.ACTIVITY_SERVICE)
                .execShellCmd("start", "-n", componentName.flattenToString())
        }
    }

    fun startComponent(componentName: String) {
        PremiumMixin.ensurePremium()
        if (isAppProcess) {
            app.startActivity(
                Intent().setComponent(ComponentName.unflattenFromString(componentName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } else {
            SystemServiceHelper.getSystemService(Context.ACTIVITY_SERVICE)
                .execShellCmd("start", "-n", componentName)
        }
    }

    /**
     * Returns recent tasks in the same order as ActivityManager. The returned list may be
     * restricted to this app in unprivileged mode.
     */
    fun getRunningTasks(maxNum: Int = Int.MAX_VALUE): List<ActivityManager.RunningTaskInfo> {
        return runCatching {
            ContextBridge.getContext().getSystemService(ActivityManager::class.java)
                .getRunningTasks(maxNum)
        }.getOrDefault(emptyList())
    }

    fun getRunningAppProcesses(): List<ActivityManager.RunningAppProcessInfo> {
        return runCatching {
            ContextBridge.getContext().getSystemService(ActivityManager::class.java)
                .getRunningAppProcesses()
        }.getOrDefault(emptyList())
    }

    /**
     * Returns the top activity of the first recent task, if the caller can observe it.
     */
    fun getTopActivity(): ComponentName? {
        return getRunningTasks(1).firstOrNull()?.topActivity
    }

    /**
     * Brings an existing task to the front. This uses a hidden framework method and is therefore
     * only expected to succeed in the privileged (Shizuku) process.
     */
    fun moveTaskToFront(taskId: Int): Boolean {
        return runCatching {
            val am = ContextBridge.getContext().getSystemService(ActivityManager::class.java)
            val method = ActivityManager::class.java.getDeclaredMethod(
                "moveTaskToFront",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            )
            method.isAccessible = true
            method.invoke(am, taskId, 0)
            true
        }.getOrElse {
            runCatching {
                val am = ContextBridge.getContext().getSystemService(ActivityManager::class.java)
                val method = ActivityManager::class.java.getDeclaredMethod(
                    "moveTaskToFront",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    android.os.Bundle::class.java
                )
                method.isAccessible = true
                method.invoke(am, taskId, 0, null)
                true
            }.getOrDefault(false)
        }
    }
}