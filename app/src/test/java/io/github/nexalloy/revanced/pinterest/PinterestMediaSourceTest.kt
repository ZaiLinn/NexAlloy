package io.github.nexalloy.revanced.pinterest

import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.test.*

class PinterestMediaSourceTest {
    @Test fun `video chooses highest resolution progressive MP4 and excludes playlists`() {
        val best = pinterestBestVideo(listOf(
            PinterestVideo("https://v1.pinimg.com/a.m3u8", 4096.0, 4096.0, 99999.0),
            PinterestVideo("https://v1.pinimg.com/a.mp4", 720.0, 1280.0, 500.0),
            PinterestVideo("https://v2.pinimg.com/b.mp4", 1080.0, 1920.0, 600.0),
            PinterestVideo("https://v1.pinimg.com/c.mp4", 1080.0, 1920.0, 900.0),
        ))
        assertEquals("https://v1.pinimg.com/c.mp4", best.toString())
        assertNull(pinterestBestVideo(listOf(PinterestVideo("https://v1.pinimg.com/a.m3u8", 1.0, 1.0, 1.0))))
    }

    @Test fun `original image source prefers explicit originals`() {
        val original = "https://i.pinimg.com/originals/ab/cd/ef/abcdef.jpg"
        assertEquals(original, pinterestOriginal(mapOf("orig" to original, "236x" to "https://i.pinimg.com/236x/a.jpg"), null).toString())
        assertEquals(original, pinterestOriginal(emptyMap(), original).toString())
        assertNull(pinterestOriginal(mapOf("736x" to "https://i.pinimg.com/736x/ab/cd/ef/abcdef.jpg"), null))
        assertNull(pinterestOriginal(mapOf("orig" to "https://example.org/image.jpg"), null))
    }

    @Test fun `736x downloaded sample resolves to its verified originals URL`() {
        val path = "dc/13/6c/dc136cb613239a606c0993103e6d7621.jpg"
        val expected = "https://i.pinimg.com/originals/$path"
        assertEquals(expected, pinterestOriginal(mapOf("736x" to "https://i.pinimg.com/736x/$path"), null).toString())
        assertEquals(expected, pinterestOriginal(emptyMap(), "https://i.pinimg.com/236x/$path?width=236").toString())
        assertEquals(expected, pinterestOriginal(mapOf("orig" to "https://i.pinimg.com/736x/$path"), null).toString())
        assertNull(pinterestOriginal(emptyMap(), "https://i.pinimg.com/736x/ab/13/6c/dc136cb613239a606c0993103e6d7621.jpg"))
    }

    @Test fun `CDN validation rejects credentials insecure URLs and lookalike hosts`() {
        for (url in listOf("http://v1.pinimg.com/a.mp4", "https://v1.pinimg.com.evil.org/a.mp4", "https://user@v1.pinimg.com/a.mp4", "https://v1.pinimg.com:8080/a.mp4", "https://v1.pinimg.com/a.mp4#x")) {
            assertNull(pinterestCdnUri(url), url)
        }
    }

    @Test fun `partial and empty media cannot publish successfully`() {
        val data = byteArrayOf(1, 2, 3)
        assertEquals(3L, copyPinterestMedia(ByteArrayInputStream(data), ByteArrayOutputStream(), 3))
        assertFailsWith<IOException> { copyPinterestMedia(ByteArrayInputStream(data), ByteArrayOutputStream(), 5) }
        assertFailsWith<IOException> { copyPinterestMedia(ByteArrayInputStream(byteArrayOf()), ByteArrayOutputStream(), -1) }
    }
}
