package io.github.nexalloy.morphe.music.misc.spoof

import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.luckypray.dexkit.DexKitBridge
import java.io.File
import kotlin.test.assertTrue

class OnesieOptionalProbeTest {
    @Test
    fun `Music 9_46_51 represents missing compatibility check as a successful empty list`() {
        val apk = File("binaries/com.google.android.apps.youtube.music_9.46.51.apk")
        assumeTrue(apk.isFile)
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk.absolutePath).use { bridge ->
            assertTrue(onesieResponseCompatibilityMethods(bridge).isEmpty())
        }
    }
}
