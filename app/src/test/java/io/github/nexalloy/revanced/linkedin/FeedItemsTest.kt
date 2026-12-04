package io.github.nexalloy.revanced.linkedin

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class FeedItemsTest {
    @Test
    fun `a page without blocked rows keeps the same list`() {
        val items = listOf("organic", null, "unknown")
        assertSame(items, removeFeedItems(items) { it == "ad" })
    }

    @Test
    fun `a filtered page keeps the remaining rows in their original order`() {
        val items = listOf("ad", "first", null, "ad", "second")
        assertEquals(listOf("first", null, "second"), removeFeedItems(items) { it == "ad" })
        assertEquals(5, items.size)
        assertEquals(emptyList(), removeFeedItems(listOf("ad")) { it == "ad" })
    }
}
