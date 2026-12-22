/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.ui.task.inspector

/**
 * Builds the value of the secure setting `enabled_accessibility_services`.
 *
 * The accessibility services enabled by other apps must be preserved. AutoTask 1.4.3 fixed the
 * issue that enabling the floating inspector stopped the accessibility services of other apps:
 * the original implementation overwrote the whole setting with this app's service only.
 */
internal fun appendA11yService(existing: Collection<String>, service: String): String {
    return (existing + service).distinct().joinToString(":")
}
