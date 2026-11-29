package io.github.nexalloy.morphe

import java.security.MessageDigest

internal fun fingerprintCacheIdentity(
    hostUpdatedAt: Long,
    modulePath: String,
    moduleSize: Long,
    moduleModifiedAt: Long,
    revision: String,
    version: Int,
): String {
    require(modulePath.isNotBlank())
    val fields = listOf(hostUpdatedAt, modulePath, moduleSize, moduleModifiedAt, revision, version)
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(fields.joinToString("\u0000").toByteArray(Charsets.UTF_8))
    return "fp$FINGERPRINT_CACHE_SCHEMA:" + digest.joinToString("") { "%02x".format(it) }
}

internal fun canReuseFingerprintCache(debug: Boolean, cached: String?, current: String): Boolean =
    !debug && cached == current
