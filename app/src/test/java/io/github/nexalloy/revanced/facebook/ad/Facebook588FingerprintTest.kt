package io.github.nexalloy.revanced.facebook.ad

import java.io.File
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.luckypray.dexkit.DexKitBridge
import kotlin.test.*

class Facebook588FingerprintTest {
    @Test fun `Facebook 588 hooks resolve executable methods and preserve async factories`() {
        val apk = File(System.getenv("FACEBOOK_TEST_APK") ?: "binaries/com.facebook.katana_588.0.0.42.55.apk")
        assumeTrue(apk.isFile, "Supply Facebook 588 base APK through FACEBOOK_TEST_APK")
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk.absolutePath).use { bridge ->
            val groups = linkedMapOf(
                "feedRequests" to feedRequests(bridge),
                "sponsoredPool" to sponsoredPool(bridge),
                "multiAdRenderers" to multiAdRenderers(bridge),
                "feedCacheFilters" to feedCacheFilters(bridge),
                "reelsDispatchers" to reelsDispatchers(bridge),
                "reelsBannerRenderers" to reelsBannerRenderers(bridge),
                "videoAdFetchers" to videoAdFetchers(bridge),
                "storyAdParsers" to storyAdParsers(bridge),
                "marketplaceRequests" to marketplaceRequests(bridge),
                "marketplaceRenderers" to marketplaceRenderers(bridge),
            )
            for ((name, methods) in groups) {
                println("$name: ${methods.joinToString { it.descriptor }}")
                assertTrue(methods.isNotEmpty(), "$name must resolve on 588")
                assertTrue(methods.none { it.name.startsWith('<') || it.returnTypeName == "java.lang.String" || it.returnTypeName.contains("Future") }, name)
            }
            assertEquals("LX/02fk;->run()V", feedRunnable(bridge).descriptor)
            assertEquals(2, groups.getValue("feedRequests").size)
            assertEquals(3, groups.getValue("reelsDispatchers").size)
            assertEquals(3, groups.getValue("videoAdFetchers").size)
            assertEquals(1, groups.getValue("storyAdParsers").size)
            assertTrue(legacyVideoTargets(bridge).isEmpty(), "588 event builder must not be treated as a renderer")
        }
    }
}
