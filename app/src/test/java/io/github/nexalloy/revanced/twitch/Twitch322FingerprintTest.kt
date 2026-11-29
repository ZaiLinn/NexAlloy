package io.github.nexalloy.revanced.twitch

import java.io.File
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.luckypray.dexkit.DexKitBridge
import kotlin.test.*

class Twitch322FingerprintTest {
    @Test fun `32_2 native and RN ad boundaries resolve`() {
        val apk = File(System.getenv("TWITCH_TEST_APK") ?: "binaries/tv.twitch.android.app_32.2.0.apk")
        assumeTrue(apk.isFile, "Supply Twitch 32.2.0 base APK through TWITCH_TEST_APK")
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk.absolutePath).use { bridge ->
            assertEquals("Lhs;->a(Lretrofit2/adapter/rxjava2/Result;Z)Lgs;", twitchAdResponse(bridge).descriptor)
            assertEquals("Lajj;->invoke(Ljava/lang/Object;)Ljava/lang/Object;", twitchBrowseAd(bridge).descriptor)
            assertEquals("Lcom/twitchrn/player/TwitchVideoAdView;->setVastXml(Ljava/lang/String;)V", twitchVideoAdVast(bridge).descriptor)
            assertEquals(2, twitchAdMeasures(bridge).size)
            for (name in listOf("zr", "as", "bs", "fs", "gs")) {
                assertEquals(1, bridge.findClass { matcher { className(name) } }.size, name)
            }
            assertTrue(File("src/main/resources/META-INF/xposed/scope.list").readLines().contains("tv.twitch.android.app"))
            assertContains(File("src/main/AndroidManifest.xml").readText(), "tv.twitch.android.app")
        }
    }
}
