package io.github.nexalloy.morphe.youtube.interaction.swipecontrols

import app.morphe.extension.youtube.swipecontrols.SwipeControlsConfigurationProvider.SwipeZoneAction
import app.morphe.extension.youtube.swipecontrols.SwipeControlsConfigurationProvider.SwipeZoneAction.OFF
import org.junit.jupiter.api.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SwipeControlsInstallationTest {
    @Test
    fun `all controls off skips the host but seek and replay alone still retain it`() {
        assertFalse(needsSwipeControlsHost(OFF, OFF, OFF, false, false, false))
        assertTrue(needsSwipeControlsHost(OFF, OFF, OFF, true, false, false))
        // Replay's swipe sub-option is live: preserve the host for the parent button.
        assertTrue(needsSwipeControlsHost(OFF, OFF, OFF, false, true, false))
        assertTrue(needsSwipeControlsHost(OFF, OFF, OFF, false, false, true))
    }

    @Test
    fun `each action in any zone retains touch handling`() {
        for (action in SwipeZoneAction.values().filter { it != OFF }) {
            assertTrue(needsSwipeControlsHost(action, OFF, OFF, false, false, false))
            assertTrue(needsSwipeControlsHost(OFF, action, OFF, false, false, false))
            assertTrue(needsSwipeControlsHost(OFF, OFF, action, false, false, false))
        }
    }
}
