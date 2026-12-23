/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.event

import android.util.ArrayMap
import top.xjunz.shared.ktx.casted
import top.xjunz.tasker.engine.task.EventDispatcher

/**
 * @author xjunz 2023/03/12
 */
class MetaEventDispatcher : EventDispatcher() {

    private val allDispatchers = ArrayMap<Class<*>, EventDispatcher>()

    fun registerEventDispatcher(eventDispatcher: EventDispatcher) {
        allDispatchers[eventDispatcher::class.java] = eventDispatcher
        eventDispatcher.onRegistered()
    }

    fun <T> getEventDispatcher(clz: Class<T>): T {
        return allDispatchers.getValue(clz).casted()
    }

    override fun addCallback(callback: Callback) {
        allDispatchers.values.forEach {
            it.addCallback(callback)
        }
    }

    override fun removeCallback(callback: Callback) {
        allDispatchers.values.forEach {
            it.removeCallback(callback)
        }
    }

    override fun destroy() {
        allDispatchers.values.forEach {
            it.destroy()
        }
    }

    override fun onRegistered() {
        // no-op
    }

    /**
     * 1.4.7 `ib.g.p()[I`: aggregate the disabled event types reported by every dispatcher.
     */
    override fun getDisabledEvents(): IntArray? {
        val disabled = LinkedHashSet<Int>()
        allDispatchers.values.forEach { dispatcher ->
            dispatcher.getDisabledEvents()?.let { disabled.addAll(it.toList()) }
        }
        return if (disabled.isEmpty()) null else disabled.toIntArray()
    }
}