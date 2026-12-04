package io.github.nexalloy.revanced.twitch

import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test

class TwitchHermesPatchTest {
    @Test
    fun `selected edits keep disabled features and update the Hermes footer`() {
        val apk = File(System.getenv("TWITCH_TEST_APK") ?: "binaries/tv.twitch.android.app_32.2.0.apk")
        assumeTrue(apk.isFile, "Supply Twitch 32.2.0 base APK through TWITCH_TEST_APK")
        ZipFile(apk).use { zip ->
            val entry = zip.getEntry("assets/index.android.bundle")
            val features = setOf(TwitchHermesFeature.CLIPS, TwitchHermesFeature.BITS, TwitchHermesFeature.AUTOPLAY)
            var cursor = 0
            for (edit in twitchHermesEdits) {
                val expected = edit.original.hexToByteArray()
                assertTrue(edit.offset >= cursor)
                assertEquals(expected.size, edit.replacement.hexToByteArray().size)
                cursor = edit.offset + expected.size
            }

            val output = ByteArrayOutputStream(TWITCH_HERMES_SIZE)
            zip.getInputStream(entry).use { stock ->
                applyTwitchHermesEdits(stock, output, twitchHermesEdits.filter { it.feature in features })
            }

            val bytes = output.toByteArray()
            assertEquals(entry.size, bytes.size.toLong())
            for (edit in twitchHermesEdits) {
                val hex = if (edit.feature in features) edit.replacement else edit.original
                val expected = hex.hexToByteArray()
                assertContentEquals(expected, bytes.copyOfRange(edit.offset, edit.offset + expected.size))
            }
            val hash = MessageDigest.getInstance("SHA-1")
            hash.update(bytes, 0, bytes.size - 20)
            assertContentEquals(hash.digest(), bytes.takeLast(20).toByteArray())
        }
    }

    @Test
    fun `only the selected Twitch patches are toggleable`() {
        assertEquals(18, TwitchPatches.count { it.isToggleable })
        assertEquals(1, TwitchPatches.count { it.name == "Auto-claim channel points" })
        assertTrue(TwitchPatches.single { it.name == "Download clips" }.isToggleable)
    }
}
