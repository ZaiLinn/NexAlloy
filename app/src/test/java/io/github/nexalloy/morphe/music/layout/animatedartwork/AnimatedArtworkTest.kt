package io.github.nexalloy.morphe.music.layout.animatedartwork

import app.morphe.extension.music.patches.animatedartwork.AnimatedArtworkPatch.ArtworkSource
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class AnimatedArtworkTest {
    @Test
    fun `animated artwork sources match priority array values`() {
        assertEquals(
            listOf("SPOTIFY_CANVAS", "APPLE_MUSIC", "YANDEX_MUSIC"),
            ArtworkSource.entries.map { it.name },
        )
        assertNotNull(animatedArtworkPatch.name)
    }
}
