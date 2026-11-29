package io.github.nexalloy.morphe

import kotlin.jvm.internal.CallableReference
import kotlin.jvm.internal.ClassBasedDeclarationContainer
import kotlin.reflect.KProperty0

// Increment when persisted query identities or their encoding change.
internal const val FINGERPRINT_CACHE_SCHEMA = 2

/** Shared by registration, prefetch and on-demand resolution. */
internal val Fingerprint.cacheKey: String
    get() {
        check(!javaClass.isAnonymousClass) { "Anonymous Fingerprint has no cache key" }
        return "fingerprint:${javaClass.name}"
    }

/** Include the declaring JVM class (including the file facade for top-level properties).
 * CallableReference exposes it through the stdlib, without requiring kotlin-reflect.
 */
internal val KProperty0<*>.cacheKey: String
    get() {
        val owner = (this as? CallableReference)?.owner as? ClassBasedDeclarationContainer
            ?: error("Finder $name has no declaring JVM class")
        return "finder:${owner.jClass.name}#$name"
    }
