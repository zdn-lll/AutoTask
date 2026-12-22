/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.xjunz.tasker.R
import top.xjunz.tasker.engine.applet.action.Action
import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.runtime.Referent
import top.xjunz.tasker.engine.runtime.TaskRuntime
import top.xjunz.tasker.ktx.str
import java.io.File

/**
 * @author xjunz 2023/10/15
 */
class FileAction(val action: Int) : Action(), Referent {

    companion object {
        const val ACTION_DELETE = 0
        const val ACTION_COPY = 1
        const val ACTION_RENAME = 2
        const val ACTION_WRITE = 3
    }

    private lateinit var firstFilePath: String

    private lateinit var secondFilePath: String

    override fun onPreApply(runtime: TaskRuntime) {
        super.onPreApply(runtime)
        firstFilePath = getArgument(0, runtime) as String
        if (action == ACTION_COPY || action == ACTION_RENAME) {
            secondFilePath = getArgument(1, runtime) as String
        }
    }

    override fun onPrepareApply(runtime: TaskRuntime) {
        super.onPrepareApply(runtime)
        // Register here rather than in onPreApply: runtime.currentApplet is only set after
        // onPreApply, so registering earlier would attach this applet's referents to the parent.
        runtime.registerReferent(this)
    }

    override suspend fun apply(runtime: TaskRuntime): AppletResult {
        when (action) {
            ACTION_DELETE -> {
                val file = File(firstFilePath)
                if (!file.exists()) {
                    return AppletResult.failed(R.string.failure_file_not_exists.str)
                }
                return withContext(Dispatchers.IO) {
                    AppletResult.emptyResult(file.deleteRecursively())
                }
            }

            ACTION_COPY -> {
                val file = File(firstFilePath)
                if (!file.exists()) {
                    return AppletResult.failed(R.string.failure_file_not_exists.str)
                }
                return withContext(Dispatchers.IO) {
                    AppletResult.emptyResult(
                        runCatching { file.copyRecursively(File(secondFilePath)) }
                            .getOrDefault(false)
                    )
                }
            }

            ACTION_RENAME -> {
                val file = File(firstFilePath)
                if (!file.exists()) {
                    return AppletResult.failed(R.string.failure_file_not_exists.str)
                }
                return withContext(Dispatchers.IO) {
                    val destFile = File(secondFilePath)
                    var dest = destFile
                    if (destFile.exists() && destFile.isDirectory) {
                        dest = File(destFile, file.name)
                    }
                    AppletResult.emptyResult(file.renameTo(dest))
                }
            }

            ACTION_WRITE -> {
                val mode = values[1] as? Int ?: 0
                val format = values[2] as? String ?: return AppletResult.EMPTY_SUCCESS
                if (format.isEmpty()) {
                    return AppletResult.EMPTY_SUCCESS
                }
                val refs = references.keys.sorted().map {
                    runtime.getReferenceArgument(this, it)
                }.toTypedArray()
                val text = if (refs.isEmpty()) format else format.format(*refs)
                return withContext(Dispatchers.IO) {
                    runCatching {
                        val file = File(firstFilePath)
                        if (file.exists() && file.isDirectory) {
                            return@runCatching false
                        }
                        if (!file.exists() && !file.createNewFile()) {
                            return@runCatching false
                        }
                        if (mode == 0) {
                            file.appendText("$text\n")
                        } else {
                            file.writeText("$text\n")
                        }
                        true
                    }.getOrDefault(false).let { AppletResult.emptyResult(it) }
                }
            }
        }
        return AppletResult.EMPTY_SUCCESS
    }


    override fun getReferredValue(which: Int, runtime: TaskRuntime) {
        when (which) {
            0 -> firstFilePath
            1 -> secondFilePath
        }
    }

}