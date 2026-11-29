package io.github.nexalloy.morphe

import app.morphe.extension.shared.StringTrieSearch
import app.morphe.extension.shared.patches.components.Filter
import app.morphe.extension.shared.patches.components.LithoFilterPatch
import app.morphe.extension.shared.patches.components.StringFilterGroup
import app.morphe.extension.youtube.shared.PlayerType
import java.lang.reflect.Field
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Verifies the watch page scope of the Litho filter search trees:
 * patterns of filters declared watch page only are routed to the watch page trees
 * that are not searched while the watch page is not active (see LithoFilterPatch.isFiltered),
 * and the player type keeps the framework flag in sync.
 */
class LithoFilterScopeTest {

    private class PatternFilter(
        pattern: String,
        private val watchPageOnly: Boolean,
    ) : Filter() {
        init {
            addPathCallbacks(StringFilterGroup(null, pattern))
        }

        override fun isWatchPageOnly() = watchPageOnly
    }

    private companion object {
        fun tree(name: String): StringTrieSearch {
            val field: Field = LithoFilterPatch::class.java.getDeclaredField(name)
            field.isAccessible = true
            return field.get(null) as StringTrieSearch
        }

        fun watchPageActive(): Boolean {
            val field = LithoFilterPatch::class.java.getDeclaredField("isWatchPageActive")
            field.isAccessible = true
            return field.getBoolean(null)
        }
    }

    @Test
    fun `patterns are routed to the search trees of their scope`() {
        val pathCount = tree("pathSearchTree").numberOfPatterns()
        val identifierCount = tree("identifierSearchTree").numberOfPatterns()
        val watchPathCount = tree("watchPagePathSearchTree").numberOfPatterns()
        val watchIdentifierCount = tree("watchPageIdentifierSearchTree").numberOfPatterns()

        LithoFilterPatch.addFilter(PatternFilter("scope_generic_pattern.eml", false))

        assertEquals(pathCount + 1, tree("pathSearchTree").numberOfPatterns())
        assertEquals(identifierCount, tree("identifierSearchTree").numberOfPatterns())
        assertEquals(watchPathCount, tree("watchPagePathSearchTree").numberOfPatterns())
        assertEquals(watchIdentifierCount, tree("watchPageIdentifierSearchTree").numberOfPatterns())

        LithoFilterPatch.addFilter(PatternFilter("scope_watch_pattern.eml", true))

        assertEquals(pathCount + 1, tree("pathSearchTree").numberOfPatterns())
        assertEquals(identifierCount, tree("identifierSearchTree").numberOfPatterns())
        assertEquals(watchPathCount + 1, tree("watchPagePathSearchTree").numberOfPatterns())
        assertEquals(watchIdentifierCount, tree("watchPageIdentifierSearchTree").numberOfPatterns())
    }

    @Test
    fun `player type maps only watch page types to an active watch page`() {
        assertFalse(PlayerType.NONE.isWatchPageActive())
        assertFalse(PlayerType.HIDDEN.isWatchPageActive())
        assertFalse(PlayerType.INLINE_MINIMAL.isWatchPageActive())
        assertTrue(PlayerType.WATCH_WHILE_MINIMIZED.isWatchPageActive())
        assertTrue(PlayerType.WATCH_WHILE_MAXIMIZED.isWatchPageActive())
        assertTrue(PlayerType.WATCH_WHILE_FULLSCREEN.isWatchPageActive())
        assertTrue(PlayerType.WATCH_WHILE_PICTURE_IN_PICTURE.isWatchPageActive())
    }

    @Test
    fun `player type changes keep the framework watch page flag in sync`() {
        PlayerType.setFromString("NONE")
        assertFalse(watchPageActive())

        PlayerType.setFromString("WATCH_WHILE_MAXIMIZED")
        assertTrue(watchPageActive())

        PlayerType.setFromString("INLINE_MINIMAL")
        assertFalse(watchPageActive())
    }
}
