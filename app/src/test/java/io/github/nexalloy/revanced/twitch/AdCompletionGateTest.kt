package io.github.nexalloy.revanced.twitch

import org.junit.jupiter.api.Test
import kotlin.test.*

class AdCompletionGateTest {
    @Test fun `duplicate props do not send repeated completion events`() {
        val gate = AdCompletionGate()
        val ticket = assertNotNull(gate.offer("session1", "<VAST>ad</VAST>"))
        assertNull(gate.offer("session1", "<VAST>ad</VAST>"))
        assertTrue(gate.isCurrent(ticket))
        val next = assertNotNull(gate.offer("session2", "<VAST>ad</VAST>"))
        assertFalse(gate.isCurrent(ticket))
        assertTrue(gate.isCurrent(next))
    }
    @Test fun `clear and replacement invalidate queued callbacks`() {
        val gate = AdCompletionGate()
        val first = assertNotNull(gate.offer(null, "ad1"))
        val second = assertNotNull(gate.offer(null, "ad2"))
        assertFalse(gate.isCurrent(first))
        assertTrue(gate.isCurrent(second))
        assertNull(gate.offer(null, null))
        assertFalse(gate.isCurrent(second))
        assertNotNull(gate.offer(null, "ad2"))
    }
}
