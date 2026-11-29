package io.github.nexalloy.revanced.meta.download

import org.junit.jupiter.api.Test
import kotlin.test.*

class OriginalPhotoSourceTest {
    private fun photo(id: String, candidates: String) = """{"pk":"$id","image_versions2":{"candidates":[$candidates]}}"""
    private fun candidate(width: Int, height: Int, url: String = "https://scontent.example.cdninstagram.com/photo.jpg?stp=dst-jpg_e35&oh=signed%2Bvalue") =
        """{"width":$width,"height":$height,"url":"$url"}"""
    private fun response(vararg items: String) = """{"items":[${items.joinToString(",")}]}"""

    @Test fun `highest signed candidate replaces feed preview without modifying its URL`() {
        val result = originalPhotoFromResponse(response(photo("4032565482865865839", candidate(1080,624) + "," + candidate(2048,1184))), "4032565482865865839", 1080L*624)
        assertNotNull(result)
        assertEquals(2048, result.width)
        assertEquals(1184, result.height)
        assertEquals("stp=dst-jpg_e35&oh=signed%2Bvalue", result.uri.rawQuery)
    }

    @Test fun `carousel selection matches active media id rather than first or largest sibling`() {
        val children = listOf(photo("1", candidate(4096,4096)), photo("2", candidate(2048,1184)))
        val root = """{"pk":"root","carousel_media":[${children.joinToString(",")}]}"""
        assertEquals(2048, originalPhotoFromResponse(response(root), "2", 0)?.width)
        assertNull(originalPhotoFromResponse(response(root), "3", 0))
    }

    @Test fun `lower or equal quality never replaces current source`() {
        assertNull(originalPhotoFromResponse(response(photo("1",candidate(1080,624))), "1",1080L*624))
        assertNull(originalPhotoFromResponse(response(photo("1",candidate(640,360))), "1",1080L*624))
    }

    @Test fun `invalid dimensions and unexpected origins are ignored`() {
        val invalid = listOf(candidate(-1,2048), candidate(2048,0), candidate(2048,1184,"http://scontent.example.cdninstagram.com/photo.jpg"), candidate(2048,1184,"https://cdninstagram.com.evil.example/photo.jpg"), candidate(2048,1184,"https://user@scontent.example.cdninstagram.com/photo.jpg"), candidate(2048,1184,"https://scontent.example.cdninstagram.com:444/photo.jpg"))
        assertNull(originalPhotoFromResponse(response(photo("1", invalid.joinToString(","))),"1",0))
    }

    @Test fun `full media id suffix is recognized and incomplete responses do not guess`() {
        assertNotNull(originalPhotoFromResponse("""{"items":[{"id":"1_123","image_versions2":{"candidates":[${candidate(2048,1184)}]}}]}""", "1",0))
        assertNull(originalPhotoFromResponse("""{"status":"ok"}""","1",0))
        assertNull(originalPhotoFromResponse(response(photo("another",candidate(2048,1184))),"1",0))
    }
}
