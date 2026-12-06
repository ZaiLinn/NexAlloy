package io.github.nexalloy.revanced.threads

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.luckypray.dexkit.DexKitBridge

class Threads450FingerprintTest {
    @Test
    fun `post menu uses a concrete modifier and analytics finds only providers`() {
        val apk = File(System.getenv("THREADS_TEST_APK") ?: "binaries/com.instagram.barcelona_450.0.0.51.78.apk")
        assumeTrue(apk.isFile, "Supply the Threads 450.0.0.51.78 APK through THREADS_TEST_APK")
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk.absolutePath).use { bridge ->
            val menu = threadsMenuLambda(bridge)
            assertEquals("LX/Slj;->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", menu.descriptor)
            assertTrue(menu.instructions.any { it.fieldRef?.descriptor == "LX/04K;->A02:LX/04L;" })
            assertTrue(menu.instructions.any {
                it.methodRef?.descriptor == "LX/024;->A0a(LX/A1m;LX/0zI;Ljava/lang/Object;Ljava/lang/String;Z)LX/A1m;"
            })
            assertTrue(menu.instructions.any { it.fieldRef?.descriptor == "LX/BZK;->A00:LX/BZK;" })
            assertEquals(
                setOf("LX/PoA;->get()Ljava/lang/Object;", "LX/blm;->get()Ljava/lang/Object;"),
                threadsAnalyticsDefaultAddressAnswers(bridge).map { it.descriptor }.toSet(),
            )
        }
    }
}
