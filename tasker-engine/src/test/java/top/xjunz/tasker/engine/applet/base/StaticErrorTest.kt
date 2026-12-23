/*
 * Copyright (c) 2023 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.applet.base

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import top.xjunz.tasker.engine.applet.util.DSLApplet
import top.xjunz.tasker.engine.applet.util.buildHierarchy
import top.xjunz.tasker.engine.runtime.TaskRuntime

/**
 * 1.4.7 `v9.f.f()`: prompt_not_reachable / prompt_broken.
 */
internal class StaticErrorTest {

    private class AnythingApplet : Applet() {
        override val supportsAnywayRelation: Boolean = true
        override suspend fun apply(runtime: TaskRuntime): AppletResult = AppletResult.EMPTY_SUCCESS
    }

    private fun rootWithWhen(): Pair<RootFlow, When> {
        val root = RootFlow()
        val whenFlow = When()
        whenFlow.add(DSLApplet())
        root.add(whenFlow)
        return root to whenFlow
    }

    @Test
    fun elseRuleAfterWhenIsNotReachable() {
        val (root, _) = rootWithWhen()
        val elseRule = AnythingApplet().apply { relation = Applet.REL_OR }
        root.add(elseRule)
        root.buildHierarchy()
        val error = root.performStaticCheck()
        assertSame(elseRule, error?.victim)
        assertEquals(StaticError.ERR_NOT_REACHABLE, error?.code)
    }

    @Test
    fun elseRuleWithoutAnywayRelationIsAllowed() {
        val (root, _) = rootWithWhen()
        // DSLApplet does not support the "anyway" relation, so 1.4.7 does not flag it.
        root.add(DSLApplet().apply { relation = Applet.REL_OR })
        root.buildHierarchy()
        assertNull(root.performStaticCheck())
    }

    @Test
    fun andRuleAfterWhenIsReachable() {
        val (root, _) = rootWithWhen()
        root.add(AnythingApplet())
        root.buildHierarchy()
        assertNull(root.performStaticCheck())
    }

    @Test
    fun disabledRuleIsNotChecked() {
        val (root, _) = rootWithWhen()
        val elseRule = AnythingApplet().apply {
            relation = Applet.REL_OR
            isEnabled = false
        }
        root.add(elseRule)
        root.buildHierarchy()
        assertNull(root.performStaticCheck())
    }

    @Test
    fun appletRequiringHigherApiLevelIsBroken() {
        val root = RootFlow()
        val leaf = DSLApplet().apply { minApiLevel = 100 }
        root.add(leaf)
        root.buildHierarchy()
        val error = root.performStaticCheck()
        assertSame(leaf, error?.victim)
        assertEquals(StaticError.ERR_BROKEN, error?.code)
    }

    @Test
    fun markedBrokenAppletIsBroken() {
        val root = RootFlow()
        val leaf = DSLApplet().apply { isBroken = true }
        root.add(leaf)
        root.buildHierarchy()
        val error = root.performStaticCheck()
        assertSame(leaf, error?.victim)
        assertEquals(StaticError.ERR_BROKEN, error?.code)
    }
}

