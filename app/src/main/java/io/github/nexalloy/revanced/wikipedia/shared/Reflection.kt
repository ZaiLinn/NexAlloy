// Adapted from JoFSlash/morphe-patches (GPL-3.0): patches/src/main/kotlin/app/jofslash/patches/wikipedia/shared/MethodLookup.kt
package io.github.nexalloy.revanced.wikipedia.shared

import java.lang.reflect.Field

/**
 * Replaces the build-time methodOf/field lookups: the Wikipedia release build keeps its
 * class and member names, so members are found by name through the host class loader.
 * The field is searched up the class chain, because a Kotlin subclass constructor can
 * store into a field declared by a parent class.
 */
internal fun findField(type: Class<*>, name: String): Field {
    var current: Class<*>? = type
    while (current != null) {
        try {
            return current.getDeclaredField(name).apply { isAccessible = true }
        } catch (_: NoSuchFieldException) {
            current = current.superclass
        }
    }
    throw NoSuchFieldException("$type has no field $name")
}
