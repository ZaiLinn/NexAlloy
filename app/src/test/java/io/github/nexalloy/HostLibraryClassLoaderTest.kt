package io.github.nexalloy

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class HostLibraryClassLoaderTest {
    private class Fixture

    private class Host : ClassLoader(null) {
        var lookups = 0
        override fun findClass(name: String): Class<*> {
            lookups++
            if (name == Fixture::class.java.name) return Fixture::class.java
            throw ClassNotFoundException(name)
        }
    }

    @Test
    fun `module definitions take precedence over host definitions`() {
        val host = Host()
        val loader = HostLibraryClassLoader(null, host) { Fixture::class.java }
        assertSame(Fixture::class.java, loader.loadClass(Fixture::class.java.name))
        assertEquals(0, host.lookups)
    }

    @Test
    fun `missing module classes resolve from host while bootstrap classes use parent`() {
        val host = Host()
        var moduleLookups = 0
        val loader = HostLibraryClassLoader(null, host) {
            moduleLookups++
            throw ClassNotFoundException(it)
        }
        assertSame(String::class.java, loader.loadClass("java.lang.String"))
        assertEquals(0, moduleLookups)
        assertSame(Fixture::class.java, loader.loadClass(Fixture::class.java.name))
        assertEquals(1, host.lookups)
        assertFailsWith<ClassNotFoundException> { loader.loadClass("missing.Type") }
    }

    @Test
    fun `module linkage errors propagate instead of silently choosing a host definition`() {
        val host = Host()
        val error = LinkageError("broken module dependency")
        val loader = HostLibraryClassLoader(null, host) { throw error }
        assertSame(error, assertFailsWith<LinkageError> { loader.loadClass(Fixture::class.java.name) })
        assertEquals(0, host.lookups)
    }
}
