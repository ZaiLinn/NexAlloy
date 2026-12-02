package io.github.nexalloy.revanced.twitter

import io.github.nexalloy.revanced.twitter.timeline.*
import io.github.nexalloy.revanced.twitter.live.*
import io.github.nexalloy.revanced.twitter.upsell.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.luckypray.dexkit.DexKitBridge
import java.io.File
import kotlin.test.*

class X12461FingerprintTest {
    @Test fun `X 12_46_1 resolves all shipped patch boundaries`() {
        val apk = File(System.getenv("X_TEST_APK") ?: "binaries/com.twitter.android_12.46.1-prod.01.apk")
        assumeTrue(apk.isFile, "Supply X 12.46.1 base APK")
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk.absolutePath).use { bridge ->
            val expected = linkedMapOf(
                XScopeEnumInitFingerprint to "Lcom/x/models/timelines/u;-><clinit>()V",
                XRawPostToStringFingerprint to "Lcom/x/models/timelines/items/k1;->toString()Ljava/lang/String;",
                XPromotedMetadataToStringFingerprint to "Lcom/x/models/ef;->toString()Ljava/lang/String;",
                XTimelineModuleToStringFingerprint to "Lcom/x/models/timelines/items/a1;->toString()Ljava/lang/String;",
                XModuleItemToStringFingerprint to "Lcom/x/models/timelines/items/e1;->toString()Ljava/lang/String;",
                XHomeBatchFingerprint to "Lcom/x/urt/w0;->Z(Ljava/util/List;)Ljava/util/List;",
                XCommentStateConstructorFingerprint to "Lcom/x/urt/x3;-><init>(Lcom/x/models/timelines/u;Lkotlinx/collections/immutable/c;Lcom/x/urt/w3;ZZ)V",
                XUpgradeProducerFingerprint to "Lcom/x/home/tabbed/s;->q(Lkotlin/coroutines/jvm/internal/ContinuationImpl;)Ljava/lang/Object;",
                XBroadcastPillFingerprint to "Lcom/x/spaces/ui/home/o;->h(Lcom/x/spaces/model/a;Lkotlin/jvm/functions/Function0;Lkotlin/jvm/functions/Function0;Landroidx/compose/ui/Modifier;Landroidx/compose/runtime/Composer;I)V",
                XHomeLiveBannerFingerprint to "Lcom/x/spaces/ui/home/o;->j(Lkotlinx/coroutines/flow/c3;Lkotlin/jvm/functions/Function1;Landroidx/compose/ui/Modifier;ZLkotlin/jvm/functions/Function1;Lkotlin/jvm/functions/Function2;Lkotlin/jvm/functions/Function2;Lkotlin/jvm/functions/Function1;Lkotlin/jvm/functions/Function1;Lkotlin/jvm/functions/Function0;Lkotlin/jvm/functions/Function0;Landroidx/compose/runtime/Composer;II)V",
                XFeatureSwitchesGetBooleanFingerprint to "Lcom/x/featureswitches/FeatureSwitchesRepositoryImpl;->getBoolean(Ljava/lang/String;Z)Z",
                XFeatureSwitchesPeekBooleanFingerprint to "Lcom/x/featureswitches/FeatureSwitchesRepositoryImpl;->peekBoolean(Ljava/lang/String;Z)Z",
            )
            for ((fingerprint, descriptor) in expected) {
                val actual = with(bridge) { fingerprint.run().descriptor }
                println("${fingerprint.javaClass.simpleName}: $actual")
                assertEquals(descriptor, actual)
            }
            assertEquals("Lcom/x/postdetail/r;->W(Lcom/x/urt/x3;)Lcom/x/urt/x3;", xCommentBoundaryMethod(bridge).descriptor)
            val moduleConstructor = xTimelineModuleConstructor(bridge)
            assertEquals(7, moduleConstructor.paramTypeNames.size)
            assertEquals(
                moduleConstructor.paramTypeNames,
                xTimelineModuleFields(bridge).map { it.typeName },
            )
        }
    }

    @Test fun `registered Facebook and X packages are visible and in Xposed scope`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val scopes = File("src/main/resources/META-INF/xposed/scope.list").readLines()
        for (pkg in listOf("com.twitter.android", "com.facebook.katana")) {
            assertContains(scopes, pkg)
            assertContains(manifest, "<package android:name=\"$pkg\" />")
        }
    }
}
