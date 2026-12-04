package io.github.nexalloy.revanced.facebook.download

import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FacebookPhotoDownloadsTest {
    @Test
    fun acceptsSignedPhotoUrlsWithoutChangingThem() {
        val url = "https://scontent.example.fbcdn.net/v/photo.jpg?oh=signed&oe=123"
        assertEquals(URI(url), facebookPhotoUri(url))
        assertEquals(URI("https://lookaside.fbsbx.com/photo"), facebookPhotoUri("https://lookaside.fbsbx.com/photo"))
    }

    @Test
    fun rejectsLookalikeHostsAndInsecureUrls() {
        for (address in listOf(
            "https://notfbcdn.net/photo",
            "https://fbcdn.net.example.com/photo",
            "https://fbcdn.net@example.com/photo",
            "https://user@fbcdn.net/photo",
            "http://fbcdn.net/photo",
            "https://fbcdn.net:8443/photo",
            "https://fbcdn.net/photo#fragment",
            "//fbcdn.net/photo",
        )) {
            assertNull(facebookPhotoUri(address), address)
        }
    }

    @Test
    fun selectsLargestAreaAndPreservesPreferenceOnTies() {
        val high = FacebookPhotoImage(URI("https://fbcdn.net/high"), 1500, 1000)
        val medium = FacebookPhotoImage(URI("https://fbcdn.net/medium"), 1024, 2048)
        val matching = FacebookPhotoImage(URI("https://fbcdn.net/matching"), 2048, 1024)
        val unsized = FacebookPhotoImage(URI("https://fbcdn.net/unsized"), -1, 2000)
        assertEquals(medium.uri, largestFacebookPhoto(listOf(high, medium, matching, unsized)))
        assertEquals(unsized.uri, largestFacebookPhoto(listOf(unsized)))
        assertNull(largestFacebookPhoto(emptyList()))
    }
}
