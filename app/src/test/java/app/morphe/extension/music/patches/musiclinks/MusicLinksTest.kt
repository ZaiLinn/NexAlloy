package app.morphe.extension.music.patches.musiclinks

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MusicLinksTest {
    @Test
    fun `accepts provider links and their HTTPS short links`() {
        for (url in listOf(
            "https://open.spotify.com/track/abcd",
            "https://spotify.link/abcd",
            "https://music.apple.com/us/album/abcd/123?i=456",
            "https://www.deezer.com/en/track/123",
            "https://link.deezer.com/s/abcd",
        )) {
            assertTrue(MusicLinks.isProviderLink(url), url)
        }
    }

    @Test
    fun `only uses supported HTTPS destinations`() {
        for (url in listOf(
            "http://open.spotify.com/track/abcd",
            "https://open.spotify.com.example.com/track/abcd",
            "https://user@music.apple.com/us/song/123",
            "https://www.deezer.com:8080/track/123",
            "https://example.com/?q=https://open.spotify.com/track/abcd",
        )) {
            assertFalse(MusicLinks.isProviderLink(url), url)
        }
    }
}
