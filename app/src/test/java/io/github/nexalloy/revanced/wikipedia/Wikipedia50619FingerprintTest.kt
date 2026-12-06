package io.github.nexalloy.revanced.wikipedia

import io.github.nexalloy.revanced.wikipedia.tracking.wikipediaHeaderCalls
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.luckypray.dexkit.DexKitBridge

class Wikipedia50619FingerprintTest {
    @Test fun `50619 install ID interceptor resolves the merged void header writer`() {
        val apk = File(System.getenv("WIKIPEDIA_TEST_APK") ?: "binaries/wikipedia-50619-r-2026-11-18.apk")
        assumeTrue(apk.isFile, "Supply Wikipedia 50619 APK through WIKIPEDIA_TEST_APK")
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk.absolutePath).use { bridge ->
            assertEquals(
                listOf("Lretrofit2/Retrofit;->header(Ljava/lang/String;Ljava/lang/String;)V"),
                wikipediaHeaderCalls(bridge).map { it.descriptor },
            )
        }
    }
}
