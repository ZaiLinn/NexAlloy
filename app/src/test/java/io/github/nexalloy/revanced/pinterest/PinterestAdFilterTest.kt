package io.github.nexalloy.revanced.pinterest

import org.junit.jupiter.api.Test
import kotlin.test.*

class PinterestAdFilterTest {
    private data class Pin(val promoted: Boolean)
    private val isAd: (Any?) -> Boolean = { it is Pin && it.promoted }

    @Test fun `mixed rows and their IDs stay aligned without changing source lists`() {
        val organic = Pin(false)
        val rows = listOf(organic, Pin(true), "board", null, Pin(true), organic)
        val ids = listOf("a", "ad1", "b", null, "ad2", "a")
        val (kept, keptIds) = filterPinterestRows(rows, ids, isAd)
        assertEquals(listOf(organic, "board", null, organic), kept)
        assertEquals(listOf("a", "b", null, "a"), keptIds)
        assertEquals(6, rows.size)
        assertEquals(6, ids.size)
    }

    @Test fun `all-ad page becomes empty and no-ad page retains identity`() {
        val rows = listOf(Pin(true), Pin(true))
        assertEquals(emptyList<Any>(), filterPinterestRows(rows, listOf("a", "b"), isAd).first)
        assertEquals(emptyList<Any>(), filterPinterestPins(rows, isAd))
        val organic = listOf(Pin(false), "user")
        val ids = listOf("a", "b")
        val kept = filterPinterestRows(organic, ids, isAd)
        assertSame(organic, kept.first)
        assertSame(ids, kept.second)
        assertSame(organic, filterPinterestPins(organic, isAd))
    }

    @Test fun `mismatched IDs keep original data`() {
        val rows = listOf(Pin(true))
        val ids = emptyList<String>()
        val kept = filterPinterestRows(rows, ids, isAd)
        assertSame(rows, kept.first)
        assertSame(ids, kept.second)
    }
}
