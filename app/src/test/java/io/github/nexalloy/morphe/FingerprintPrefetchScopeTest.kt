package io.github.nexalloy.morphe

import org.junit.jupiter.api.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FingerprintPrefetchScopeTest {
    @Test
    fun `host scopes exclude other apps but retain shared dependencies`() {
        val hosts = mapOf(
            "com.google.android.youtube" to "youtube",
            "com.google.android.apps.youtube.music" to "music",
            "com.reddit.frontpage" to "reddit"
        )
        hosts.forEach { (host, app) ->
            val scope = assertNotNull(FingerprintPrefetchScope.forPackage(host))
            hosts.values.forEach { other ->
                val included = scope.includes("io.github.nexalloy.morphe.$other.misc.SampleFingerprint")
                if (app == other) assertTrue(included) else assertFalse(included)
            }
            assertTrue(scope.includes("io.github.nexalloy.morphe.shared.misc.glide.SampleFingerprint"))
            assertFalse(scope.includes("io.github.nexalloy.morphe.${app}extra.SampleFingerprint"))
        }
    }

    @Test
    fun `Reddit excludes media fingerprints and unsupported hosts skip prefetch`() {
        val reddit = assertNotNull(FingerprintPrefetchScope.forPackage("com.reddit.frontpage"))
        assertFalse(reddit.includes("io.github.nexalloy.morphe.shared.misc.spoof.SampleFingerprint"))
        assertNull(FingerprintPrefetchScope.forPackage("com.instagram.android"))
        assertNull(FingerprintPrefetchScope.forPackage("com.google.android.apps.photos"))
    }
}
