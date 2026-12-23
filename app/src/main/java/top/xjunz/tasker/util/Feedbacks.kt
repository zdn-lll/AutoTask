/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.util

import android.net.Uri
import android.os.Build
import rikka.shizuku.Shizuku
import top.xjunz.tasker.BuildConfig

/**
 * @author xjunz 2023/03/06
 *
 * NOTE: the original author no longer maintains the app. The feedback channels (email and the
 * QQ group) are kept as empty placeholders only: they no longer open any external link.
 */
object Feedbacks {

    fun dumpEnvInfo() = buildString {
        appendLine("Basic:")
        appendLine("--version code = ${BuildConfig.VERSION_CODE}")
        appendLine("--version name = ${BuildConfig.VERSION_NAME}")
        appendLine("--android version = ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT})")
        appendLine("--brand & model = ${Build.BRAND} ${Build.MODEL}")
        appendLine("--supported abi = ${Build.SUPPORTED_ABIS.joinToString()}")

        appendLine("Shizuku:")
        val shizukuBinderReceived = Shizuku.pingBinder()
        appendLine("--ping binder = $shizukuBinderReceived")
        if (shizukuBinderReceived) {
            appendLine("--shizuku version = ${Shizuku.getVersion()}")
            appendLine("--uid = ${Shizuku.getUid()}")
        }
    }

    /** Placeholder: the feedback QQ group link is no longer opened. */
    fun addGroup() = Unit

    /** Placeholder: the feedback email is no longer opened. */
    fun feedbackByEmail(file: Uri?) = Unit

    /** Placeholder: the feedback email is no longer opened. */
    fun feedbackErrorByEmail(error: String) = Unit
}
