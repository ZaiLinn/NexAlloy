package io.github.nexalloy.morphe

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class FingerprintCacheIdentityTest {
    private fun id(host: Long = 10, path: String = "/data/app/install-a/base.apk",
                   size: Long = 100, modified: Long = 20, revision: String = "commit", version: Int = 154) =
        fingerprintCacheIdentity(host, path, size, modified, revision, version)

    @Test
    fun `same build reuses results but reinstall and same version rebuild invalidate`() {
        val original = id()
        assertEquals(original, id())
        assertNotEquals(original, id(path = "/data/app/install-b/base.apk"))
        assertNotEquals(original, id(size = 101))
        assertNotEquals(original, id(modified = 21))
        assertNotEquals(original, id(host = 11))
        assertNotEquals(original, id(revision = "new-commit"))
        assertNotEquals(original, id(version = 155))
    }

    @Test
    fun `debug always resolves again while release requires exact identity`() {
        val current = id()
        assertFalse(canReuseFingerprintCache(true, current, current))
        assertFalse(canReuseFingerprintCache(true, null, current))
        assertTrue(canReuseFingerprintCache(false, current, current))
        assertFalse(canReuseFingerprintCache(false, id(modified = 21), current))
        assertFalse(canReuseFingerprintCache(false, null, current))
    }
}
