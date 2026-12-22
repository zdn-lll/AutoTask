/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.action

import top.xjunz.tasker.engine.applet.base.AppletResult
import top.xjunz.tasker.engine.applet.base.Loop
import top.xjunz.tasker.engine.runtime.Referent
import top.xjunz.tasker.engine.runtime.TaskRuntime
import java.io.File

/**
 * Iterates over the entries below a directory and executes its child applets for every entry.
 *
 * The root directory itself is not delivered to the child rule set, matching the 1.4.x
 * `FileTreeWalk` based implementation.
 */
class IterateDirectoryAction : Loop(), Referent {

    override val isRepetitive: Boolean = true

    private var currentFilePath: String? = null

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        val path = values[0] as? String ?: return AppletResult.EMPTY_FAILURE
        val directory = File(path)
        if (!directory.exists()) {
            throw IllegalStateException("File does not exist: $path")
        }
        if (!directory.isDirectory) {
            throw IllegalStateException("Not a directory: $path")
        }
        val depth = (values[1] as? Int) ?: Int.MAX_VALUE
        if (depth <= 0) {
            throw IllegalArgumentException("Depth must be positive: $depth")
        }
        for (file in directory.walkTopDown().maxDepth(depth)) {
            if (file == directory) continue
            if (runtime.shouldStop) break
            currentFilePath = file.path
            currentCount++
            super.applyFlow(runtime)
            if (shouldBreak) break
        }
        currentFilePath = null
        return AppletResult.EMPTY_SUCCESS
    }

    override fun onPrepareApply(runtime: TaskRuntime) {
        super.onPrepareApply(runtime)
        runtime.registerReferent(this)
    }

    override fun onPostApply(runtime: TaskRuntime) {
        super.onPostApply(runtime)
        currentFilePath = null
    }

    override fun getReferredValue(which: Int, runtime: TaskRuntime): Any? {
        return when (which) {
            0 -> this
            1 -> currentFilePath
            else -> super.getReferredValue(which, runtime)
        }
    }
}

/**
 * Reads a text file line by line and executes its child applets for every line.
 */
class FileReadLinesAction : Loop(), Referent {

    override val isRepetitive: Boolean = true

    private var currentLine: String? = null

    override suspend fun applyFlow(runtime: TaskRuntime): AppletResult {
        val path = values[0] as? String ?: return AppletResult.EMPTY_FAILURE
        val file = File(path)
        if (!file.exists()) {
            throw IllegalStateException("File does not exist: $path")
        }
        if (file.isDirectory) {
            throw IllegalStateException("Not a file: $path")
        }
        file.bufferedReader().use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                if (runtime.shouldStop) break
                currentLine = line
                currentCount++
                super.applyFlow(runtime)
                if (shouldBreak) break
            }
        }
        currentLine = null
        return AppletResult.EMPTY_SUCCESS
    }

    override fun onPrepareApply(runtime: TaskRuntime) {
        super.onPrepareApply(runtime)
        runtime.registerReferent(this)
    }

    override fun onPostApply(runtime: TaskRuntime) {
        super.onPostApply(runtime)
        currentLine = null
    }

    override fun getReferredValue(which: Int, runtime: TaskRuntime): Any? {
        return when (which) {
            0 -> this
            1 -> currentLine
            else -> super.getReferredValue(which, runtime)
        }
    }
}
