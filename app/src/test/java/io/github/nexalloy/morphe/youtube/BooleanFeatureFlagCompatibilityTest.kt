package io.github.nexalloy.morphe.youtube

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BooleanFeatureFlagCompatibilityTest {
    private fun bridgeFailure(message: String) = IllegalArgumentException(message).apply {
        stackTrace = arrayOf<StackTraceElement>(StackTraceElement("hook.bridge.Chain", "proceed", "Chain.java", 82))
    }

    @Test
    fun `captured boxed long bridge failure uses the caller supplied boolean default`() {
        val captured = bridgeFailure("method albv.l argument 1 has type long, got java.lang.Long")
        assertEquals(true, boxedLongBooleanFlagDefault(captured, "albv.l", arrayOf<Any>(123L, true)))
        val indexed = bridgeFailure("method albv.n argument 2 has type long, got java.lang.Long")
        assertEquals(false, boxedLongBooleanFlagDefault(indexed, "albv.n", arrayOf<Any>(4, 123L, false)))
    }

    @Test
    fun `host exceptions unrelated methods and malformed arguments are not recovered`() {
        val error = bridgeFailure("method albv.l argument 1 has type long, got java.lang.Long")
        assertNull(boxedLongBooleanFlagDefault(IllegalArgumentException(error.message), "albv.l", arrayOf<Any>(123L, true)))
        assertNull(boxedLongBooleanFlagDefault(IllegalArgumentException("host rejected value"), "albv.l", arrayOf<Any>(123L, true)))
        assertNull(boxedLongBooleanFlagDefault(error, "different.method", arrayOf<Any>(123L, true)))
        assertNull(boxedLongBooleanFlagDefault(error, "albv.l", arrayOf<Any>(123, true)))
        assertNull(boxedLongBooleanFlagDefault(error, "albv.l", arrayOf<Any>(123L, 1)))
        assertNull(boxedLongBooleanFlagDefault(null, "albv.l", arrayOf<Any>(123L, true)))
    }
}
