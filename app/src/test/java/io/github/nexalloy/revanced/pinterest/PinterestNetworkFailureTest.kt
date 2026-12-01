package io.github.nexalloy.revanced.pinterest

import java.io.File
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.luckypray.dexkit.DexKitBridge
import kotlin.test.*

class PinterestNetworkFailureTest {
    @Test fun `pre-header failure completes once with the same original network error`() {
        val networkError = java.io.IOException("TLS handshake failed")
        val failures = mutableListOf<Throwable>()
        assertTrue(completePinterestMissingResponseFailure(null, networkError) { failures.add(it) })
        assertEquals(1, failures.size)
        assertSame(networkError, failures.single())
    }

    @Test fun `ordinary response failures and unknown inputs keep the original callback`() {
        var calls = 0
        assertFalse(completePinterestMissingResponseFailure(Any(), java.io.IOException()) { calls++ })
        assertFalse(completePinterestMissingResponseFailure(null, null) { calls++ })
        assertEquals(0, calls)
    }

    @Test fun `failed completion is not reported as handled`() {
        val networkError = java.io.IOException()
        val cancelled = IllegalStateException("continuation already completed")
        assertSame(cancelled, assertFailsWith<IllegalStateException> {
            completePinterestMissingResponseFailure(null, networkError) { throw cancelled }
        })
    }

    @Test fun `14_45_0 failure callback and host result factory resolve uniquely`() {
        val apk = File(System.getenv("PINTEREST_TEST_APK") ?: "/tmp/pinterest_14450/base.apk")
        assumeTrue(apk.isFile, "Supply Pinterest 14.45.0 base APK through PINTEREST_TEST_APK")
        System.loadLibrary("dexkit")
        DexKitBridge.create(apk.absolutePath).use { bridge ->
            assertEquals(
                "Lcom/google/android/recaptcha/internal/vc;->onFailed(Lorg/chromium/net/UrlRequest;Lorg/chromium/net/UrlResponseInfo;Lorg/chromium/net/CronetException;)V",
                pinterestRecaptchaFailure(bridge).descriptor,
            )
            assertEquals("Lk8/h;->t(Ljava/lang/Throwable;)Lvf3/q;", pinterestRecaptchaFailureResult(bridge).descriptor)
        }
    }
}
