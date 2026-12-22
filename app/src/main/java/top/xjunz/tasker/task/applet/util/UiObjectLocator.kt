/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.applet.util

import android.view.accessibility.AccessibilityNodeInfo
import top.xjunz.tasker.service.uiAutomation

/**
 * Helpers to locate UI objects by index paths and relative positions.
 *
 * Index paths are 1-based: `1-3-1` means the first child of the root, then the third child of
 * that node, then the first child of it. Relative positions are colon-separated: a positive
 * number climbs that many parents and a negative number descends to the child with index
 * `-n - 1` (so -1 is the first child).
 */
object UiObjectLocator {

    fun parseIndexes(spec: String?): IntArray? {
        if (spec.isNullOrBlank()) return null
        val parts = spec.split('-').filter { it.isNotBlank() }
        if (parts.isEmpty()) return null
        val ret = IntArray(parts.size)
        for ((i, p) in parts.withIndex()) {
            val v = p.trim().toIntOrNull() ?: return null
            if (v <= 0) return null
            ret[i] = v
        }
        return ret
    }

    fun parseRelativePath(spec: String?): IntArray? {
        if (spec.isNullOrBlank()) return null
        val parts = spec.split(':').filter { it.isNotBlank() }
        if (parts.isEmpty()) return null
        val ret = IntArray(parts.size)
        for ((i, p) in parts.withIndex()) {
            ret[i] = p.trim().toIntOrNull() ?: return null
        }
        return ret
    }

    /**
     * Walks down from the active window root by the given 1-based index path.
     */
    fun findByIndexes(indexes: IntArray?): AccessibilityNodeInfo? {
        if (indexes == null || indexes.isEmpty()) return null
        var node = uiAutomation.rootInActiveWindow ?: return null
        for (index in indexes) {
            if (index <= 0) return null
            node = node.getChild(index - 1) ?: return null
        }
        return node
    }

    /**
     * Climbs [layers] parents; returns null when the chain ends before reaching the count.
     */
    fun parentOf(node: AccessibilityNodeInfo, layers: Int): AccessibilityNodeInfo? {
        if (layers <= 0) return null
        var current: AccessibilityNodeInfo? = node
        repeat(layers) { current = current?.parent }
        return current
    }

    fun childAt(node: AccessibilityNodeInfo, index: Int): AccessibilityNodeInfo? {
        if (index <= 0) return null
        return node.getChild(index - 1)
    }

    fun relativeOf(node: AccessibilityNodeInfo, path: IntArray?): AccessibilityNodeInfo? {
        if (path == null || path.isEmpty()) return null
        var current: AccessibilityNodeInfo? = node
        for (step in path) {
            when {
                step > 0 -> repeat(step) { current = current?.parent }
                step < 0 -> current = current?.getChild(-step - 1)
                else -> return null
            }
            if (current == null) return null
        }
        return current
    }

    /**
     * Returns the 1-based index of [node] among its parent's children, or -1 if unknown.
     */
    fun indexInParentOf(node: AccessibilityNodeInfo): Int {
        val parent = node.parent ?: return -1
        for (i in 0 until parent.childCount) {
            if (parent.getChild(i) == node) return i + 1
        }
        return -1
    }

    /**
     * Returns the depth of [node] from its window root, or -1 if unknown.
     */
    fun depthInRoot(node: AccessibilityNodeInfo): Int {
        val root = node.window?.root ?: return -1
        var current = node
        var depth = 0
        while (current != root) {
            current = current.parent ?: return -1
            depth++
            if (depth > 512) return -1
        }
        return depth
    }

    /**
     * Builds the 1-based child index path from the window root to [node] by walking up the
     * parent chain. Walking up is more reliable than walking down: the node returned by
     * AccessibilityWindowInfo.getRoot() may not expose its children to a UiAutomation client.
     */
    fun pathOf(node: AccessibilityNodeInfo): IntArray? {
        val root = node.window?.root ?: return null
        val rev = ArrayList<Int>()
        var current: AccessibilityNodeInfo = node
        while (current != root) {
            val parent = current.parent ?: return null
            var idx = -1
            for (i in 0 until parent.childCount) {
                if (parent.getChild(i) == current) {
                    idx = i
                    break
                }
            }
            if (idx < 0) return null
            rev.add(idx + 1)
            current = parent
        }
        rev.reverse()
        return rev.toIntArray()
    }
}
