package io.github.nexalloy.revanced.tumblr

import java.io.File
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.luckypray.dexkit.DexKitBridge
import kotlin.test.*

class Tumblr473FingerprintTest {
    @Test fun `47_3 timeline and nullable interstitial bindings resolve concrete models`() {
        val apk = File(System.getenv("TUMBLR_TEST_APK") ?: "binaries/com.tumblr_47.3.0.110.apk")
        assumeTrue(apk.isFile, "Supply Tumblr base APK through TUMBLR_TEST_APK")
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk.absolutePath).use { bridge ->
            val models = tumblrTimelineBatches(bridge).map { it.descriptor }.toSet()
            for (type in listOf("model/Timeline", "response/WrappedTimelineResponse", "response/timeline/TimelineResponse")) {
                assertTrue("Lcom/tumblr/rumblr/$type;->getTimelineObjects()Ljava/util/List;" in models)
            }
            assertTrue(tumblrInterstitialSlots(bridge).any {
                it.descriptor == "Lcom/tumblr/rumblr/response/WrappedTimelineResponse;->getInterstitialAd()Lcom/tumblr/rumblr/model/TimelineObject;"
            })
            assertEquals(setOf(
                "Lcom/tumblr/premiumprompt/AdFreePromptView;->show()V",
                "Lcom/tumblr/premiumprompt/PremiumPromptView;->show()V",
            ), tumblrPremiumPrompts(bridge).map { it.descriptor }.toSet())
            assertTrue(File("src/main/resources/META-INF/xposed/scope.list").readLines().contains("com.tumblr"))
            assertEquals("Lcom/tumblr/ui/activity/RootActivity;->onCreate(Landroid/os/Bundle;)V", tumblrToolbarHost(bridge).descriptor)
            println("Tumblr model bindings: $models")
        }
    }
}
