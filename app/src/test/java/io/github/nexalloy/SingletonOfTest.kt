package io.github.nexalloy

import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private object Marker

/** Stands in for a host class whose `INSTANCE` field R8 renamed: only the type is meaningful. */
private class RenamedInstance {
    companion object {
        @JvmField
        val a: RenamedInstance = RenamedInstance()
    }
}

private class AmbiguousInstance {
    companion object {
        @JvmField
        val a: AmbiguousInstance = AmbiguousInstance()

        @JvmField
        val b: AmbiguousInstance = AmbiguousInstance()
    }
}

private class NoSingleton

class SingletonOfTest {
    @Test
    fun `finds a Kotlin object by type`() {
        assertSame(Marker, Marker::class.java.singletonOf())
    }

    @Test
    fun `finds a singleton whose field name was renamed`() {
        assertSame(RenamedInstance.a, RenamedInstance::class.java.singletonOf())
    }

    @Test
    fun `reports a class with no singleton field`() {
        val error = assertThrows(NoSuchFieldException::class.java) {
            NoSingleton::class.java.singletonOf()
        }
        assertTrue(error.message!!.contains("No static field of type"))
    }

    @Test
    fun `reports an ambiguous singleton instead of guessing`() {
        val error = assertThrows(NoSuchFieldException::class.java) {
            AmbiguousInstance::class.java.singletonOf()
        }
        assertTrue(error.message!!.contains("Ambiguous singleton"))
    }
}
