/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.ui.task.inspector

import org.junit.Assert.assertEquals
import org.junit.Test

internal class A11yServicesTest {

    private val self =
        "top.xjunz.tasker/top.xjunz.tasker.service.A11yAutomatorService"

    @Test
    fun appendKeepsOtherServices() {
        assertEquals(
            "com.foo/com.foo.Service:$self",
            appendA11yService(listOf("com.foo/com.foo.Service"), self)
        )
    }

    @Test
    fun appendDoesNotDuplicateSelf() {
        assertEquals(self, appendA11yService(listOf(self), self))
    }

    @Test
    fun appendToEmptyList() {
        assertEquals(self, appendA11yService(emptyList(), self))
    }
}
