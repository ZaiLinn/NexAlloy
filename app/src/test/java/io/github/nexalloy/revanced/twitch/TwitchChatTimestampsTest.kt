package io.github.nexalloy.revanced.twitch

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.luckypray.dexkit.DexKitBridge

class TwitchChatTimestampsTest {
    @Test
    fun `IRC parser calls the full chat event constructor`() {
        val apk = File(System.getenv("TWITCH_TEST_APK") ?: "binaries/tv.twitch.android.app_32.2.0.apk")
        assumeTrue(apk.isFile, "Supply the Twitch 32.2.0 APK through TWITCH_TEST_APK")
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk.absolutePath).use { bridge ->
            val parser = bridge.findMethod {
                matcher {
                    declaredClass("g8z")
                    name("J")
                    returnType("u46")
                }
            }.single()
            val eventConstructors = parser.instructions.mapNotNull { it.methodRef }
                .filter { it.declaredClassName == "u46" && it.name == "<init>" }
            assertEquals(TWITCH_IRC_EVENT_CONSTRUCTOR, eventConstructors.single().descriptor)
        }
    }
}
