package io.github.nexalloy.morphe

import java.security.MessageDigest

internal fun fingerprintCacheIdentity(
    hostUpdatedAt: Long,
    modulePath: String,
    moduleSize: Long,
    moduleModifiedAt: Long,
    revision: String,
    version: Int,
    appCodeStamp: String? = null,
): String {
    require(modulePath.isNotBlank())
    val fields = if (appCodeStamp != null) {
        // Per-app scheme: a module reinstall only invalidates the host apps whose
        // patch code (or the shared fingerprint infrastructure) actually changed;
        // the module-wide size/mtime/version no longer force a global re-index.
        listOf("app", hostUpdatedAt, appCodeStamp)
    } else {
        listOf("module", hostUpdatedAt, modulePath, moduleSize, moduleModifiedAt, revision, version)
    }
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(fields.joinToString("\u0000").toByteArray(Charsets.UTF_8))
    return "fp$FINGERPRINT_CACHE_SCHEMA:" + digest.joinToString("") { "%02x".format(it) }
}

internal fun canReuseFingerprintCache(debug: Boolean, cached: String?, current: String): Boolean =
    !debug && cached == current
