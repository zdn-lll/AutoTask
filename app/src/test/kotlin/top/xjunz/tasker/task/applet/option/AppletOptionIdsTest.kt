package top.xjunz.tasker.task.applet.option

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import top.xjunz.tasker.task.applet.option.registry.BootstrapOptionRegistry

/**
 * Verifies that the applet ids of the options ported from AutoTask 1.4.x stay compatible with
 * the ids stored in the 1.4.x task files. The ids below were extracted from the 1.4.7r56 APK
 * (registryId shl 16 or (option field name hashCode() and 0xFFFF)).
 */
class AppletOptionIdsTest {

    @Before
    fun setUp() {
        AppletOptionFactory.preloadIfNeeded()
    }

    private fun assertOption(registryId: Int, appletId: Int, name: String) {
        val option = AppletOptionFactory.requireRegistryById(registryId)
            .findAppletOptionById(appletId)
        assertNotNull("Option $name ($registryId/$appletId) not found", option)
        assertEquals(name, option!!.name)
    }

    @Test
    fun bubbleRegistryOptionIds() {
        val registry = BootstrapOptionRegistry.ID_BUBBLE_REGISTRY
        assertOption(registry, 8792, "title")
        assertOption(registry, 19860, "duration")
        assertOption(registry, 45872, "timeOutAsSuccess")
        assertOption(registry, 51858, "setAutoDismissEvents")
        assertOption(registry, 55049, "doOnBubbleConfirmed")
        assertOption(registry, 48379, "doOnBubbleCancelled")
    }

    @Test
    fun overlayRegistryOptionIds() {
        val registry = BootstrapOptionRegistry.ID_OVERLAY_ACTION_REGISTRY
        assertOption(registry, 9433, "makeToast")
        assertOption(registry, 34011, "makeRealToast")
        assertOption(registry, 54614, "showPermissionBoardOverlay")
        assertOption(registry, 52155, "drawNodeBounds")
        assertOption(registry, 36322, "waitForUserByBubble")
        assertOption(registry, 23940, "clearNodeBounds")
    }

    @Test
    fun controlActionOptionIds() {
        val registry = BootstrapOptionRegistry.ID_CONTROL_ACTION_REGISTRY
        assertOption(registry, 46100, "doWhileTrue")
    }

    @Test
    fun renamed14xOptionIdsMapToCurrentOptions() {
        val control = BootstrapOptionRegistry.ID_CONTROL_ACTION_REGISTRY
        val waitUntil = AppletOptionFactory.createAppletById(
            control shl 16 or ("waitUntil".hashCode() and 0xFFFF), true
        )
        assertEquals("waitUntilAction", waitUntil.name)
        val waitFor = AppletOptionFactory.createAppletById(
            control shl 16 or ("waitFor".hashCode() and 0xFFFF), true
        )
        assertEquals("waitForFlow", waitFor.name)
        val top = AppletOptionFactory.createAppletById(
            BootstrapOptionRegistry.ID_UI_OBJECT_CRITERION_REGISTRY shl 16 or
                    ("f8014top".hashCode() and 0xFFFF), true
        )
        assertEquals("top", top.name)
    }

    @Test
    fun uiObjectRegistryOptionIds() {
        val registry = BootstrapOptionRegistry.ID_UI_OBJECT_ACTION_REGISTRY
        assertOption(registry, 11168, "getParent")
        assertOption(registry, 14402, "getRelative")
        assertOption(registry, 61388, "findUiObject")
        assertOption(registry, 58424, "findUiObjectInCurrentWindow")
        assertOption(registry, 11711, "clickUiObjectWithIndexes")
        assertOption(registry, 17713, "getUiObjectWithIndexes")
    }
}
