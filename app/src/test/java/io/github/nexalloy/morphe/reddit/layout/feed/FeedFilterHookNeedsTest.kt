package io.github.nexalloy.morphe.reddit.layout.feed

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeedFilterHookNeedsTest {
    @Test
    fun `empty or whitespace rules and disabled collection need no filter hooks`() {
        assertEquals(FeedFilterHookNeeds(false, false, false, false), feedFilterHookNeeds(" \n", "\t", "", false))
    }

    @Test
    fun `community-only filtering keeps common hooks without keyword text capture`() {
        assertEquals(FeedFilterHookNeeds(false, true, false, false), feedFilterHookNeeds("", "example", "", false))
        assertEquals(FeedFilterHookNeeds(true, true, false, false), feedFilterHookNeeds("spoiler", "", "", false))
    }

    @Test
    fun `remember seen flairs collects without installing list filters`() {
        assertEquals(FeedFilterHookNeeds(false, false, true, false), feedFilterHookNeeds("", "", "", true))
        assertEquals(FeedFilterHookNeeds(false, false, true, true), feedFilterHookNeeds("", "", "gaming::Discussion", false))
    }

    @Test
    fun `secondary fetch stays for home flair display even without any filter rules`() {
        assertFalse(needsFlairSecondaryFetch(false, "\n"))
        assertTrue(needsFlairSecondaryFetch(true, ""))
        assertTrue(needsFlairSecondaryFetch(false, "gaming::Discussion"))
    }
}
