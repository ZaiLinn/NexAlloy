package io.github.nexalloy.revanced.pinterest

import java.io.File
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.luckypray.dexkit.DexKitBridge
import kotlin.test.*

class Pinterest14450FingerprintTest {
    @Test fun `14_45_0 promoted predicate and feed boundaries resolve`() {
        val apk = File(System.getenv("PINTEREST_TEST_APK") ?: "/tmp/pinterest_14450/base.apk")
        assumeTrue(apk.isFile, "Supply Pinterest 14.45.0 base APK through PINTEREST_TEST_APK")
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk.absolutePath).use { bridge ->
            assertEquals("Lcom/pinterest/api/model/uu;->Z5()Ljava/lang/Boolean;", pinterestIsPromoted(bridge).descriptor)
            assertEquals("Lcom/pinterest/legacy/feeds/Feed;->J(Ljava/util/List;)V", pinterestFeedSetter(bridge).descriptor)
            assertEquals(setOf("Lcom/pinterest/legacy/feeds/Feed;->D()V", "Lcom/pinterest/legacy/feeds/PinFeed;->D()V"),
                pinterestFeedRebuilds(bridge).map { it.descriptor }.toSet())
            assertEquals("Lcom/pinterest/legacy/feeds/DynamicFeed;-><init>(Ljava/lang/String;Ljava/lang/String;Ljava/util/List;Ljava/util/List;)V",
                pinterestDynamicFeedConstructor(bridge).descriptor)
            // The patch sources are kept for reference, but Pinterest is deliberately
            // unregistered: no scope, no package visibility, no settings entry.
            assertFalse(File("src/main/resources/META-INF/xposed/scope.list").readLines().contains("com.pinterest"))
            assertFalse(File("src/main/AndroidManifest.xml").readText().contains("com.pinterest"))
        }
    }
}
