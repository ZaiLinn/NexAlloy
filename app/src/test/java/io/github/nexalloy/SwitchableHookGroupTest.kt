package io.github.nexalloy

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SwitchableHookGroupTest {
    @Test
    fun `disabled startup installs nothing and repeated toggles do not duplicate hooks`() {
        var installed = 0
        var removed = 0
        var cleared = 0
        val group = SwitchableHookGroup(onDisabled = { cleared++ }) {
            installed++
            add { removed++ }
        }
        group.setEnabled(false)
        assertEquals(0, installed)
        assertEquals(0, cleared)
        repeat(2) { group.setEnabled(true) }
        assertEquals(1, installed)
        repeat(2) { group.setEnabled(false) }
        assertEquals(1, removed)
        assertEquals(1, cleared)
        group.setEnabled(true)
        assertEquals(2, installed)
    }

    @Test
    fun `partial installation is rolled back in reverse order and can be retried`() {
        val events = mutableListOf<Int>()
        var fail = true
        val group = SwitchableHookGroup {
            add { events += 1 }
            add { events += 2 }
            if (fail) error("hook not available")
        }
        assertFailsWith<IllegalStateException> { group.setEnabled(true) }
        assertEquals(listOf(2, 1), events)
        fail = false
        group.setEnabled(true)
        group.setEnabled(false)
        assertEquals(listOf(2, 1, 2, 1), events)
    }

    @Test
    fun `one failed removal does not prevent other removals or gesture cleanup`() {
        val events = mutableListOf<String>()
        val group = SwitchableHookGroup(onDisabled = { events += "clear gesture" }) {
            add { events += "first" }
            add { error("unhook failed") }
            add { events += "last" }
        }
        group.setEnabled(true)
        assertFailsWith<IllegalStateException> { group.setEnabled(false) }
        assertEquals(listOf("last", "first", "clear gesture"), events)
    }
}
