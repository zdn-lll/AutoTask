/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.option

import top.xjunz.tasker.task.applet.option.registry.BootstrapOptionRegistry

/**
 * Maps applet ids that were renamed between AutoTask versions when loading task files.
 *
 * AutoTask 1.4.x renamed some options (and thus changed their hash-based applet ids); these
 * mappings let tasks saved by 1.4.x load into this source tree, which keeps the 1.1.3 names.
 *
 * @author xjunz 2023/09/15
 */
object AppletFactoryUpdateHelper {

    private fun idOf(name: String): Int = name.hashCode() and 0xFFFF

    private val CONTROL_RENAMES: Map<Int, Int> = mapOf(
        idOf("waitUntil") to idOf("waitUntilAction"),
        idOf("waitFor") to idOf("waitForFlow")
    )

    private val UI_OBJECT_CRITERION_RENAMES: Map<Int, Int> = mapOf(
        // 1.4.x's field for "top_margin" had to be renamed by the obfuscator (f8014top).
        idOf("f8014top") to idOf("top")
    )

    fun checkUpdate(registryId: Int, appletId: Int): Int {
        return when (registryId) {
            BootstrapOptionRegistry.ID_CONTROL_ACTION_REGISTRY ->
                CONTROL_RENAMES[appletId] ?: appletId

            BootstrapOptionRegistry.ID_UI_OBJECT_CRITERION_REGISTRY ->
                UI_OBJECT_CRITERION_RENAMES[appletId] ?: appletId

            else -> appletId
        }
    }
}
