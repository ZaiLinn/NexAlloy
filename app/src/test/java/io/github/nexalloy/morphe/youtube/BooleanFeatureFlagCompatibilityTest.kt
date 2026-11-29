package io.github.nexalloy.morphe.youtube

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BooleanFeatureFlagCompatibilityTest {
    private fun bridgeFailure(message: String) = IllegalArgumentException(message).apply {
        stackTrace = arrayOf(StackTraceElement("hook.bridge.Chain", "proceed", "Chain.java", 82))
    }

    @Test
    fun `captured boxed long bridge failure uses the caller supplied boolean default`() {
        val captured = bridgeFailure("method albv.l argument 1 has type long, got java.lang.Long")
        assertEquals(true, boxedLongBooleanFlagDefault(captured, "albv.l", arrayOf(123L, true)))
        val indexed = bridgeFailure("method albv.n argument 2 has type long, got java.lang.Long")
        assertEquals(false, boxedLongBooleanFlagDefault(indexed, "albv.n", arrayOf(4, 123L, false)))
    }

    @Test
    fun `host exceptions unrelated methods and malformed arguments are not recovered`() {
        val error = bridgeFailure("method albv.l argument 1 has type long, got java.lang.Long")
        assertNull(boxedLongBooleanFlagDefault(IllegalArgumentException(error.message), "albv.l", arrayOf(123L, true)))
        assertNull(boxedLongBooleanFlagDefault(IllegalArgumentException("host rejected value"), "albv.l", arrayOf(123L, true)))
        assertNull(boxedLongBooleanFlagDefault(error, "different.method", arrayOf(123L, true)))
        assertNull(boxedLongBooleanFlagDefault(error, "albv.l", arrayOf(123, true)))
        assertNull(boxedLongBooleanFlagDefault(error, "albv.l", arrayOf(123L, 1)))
        assertNull(boxedLongBooleanFlagDefault(null, "albv.l", arrayOf(123L, true)))
    }
}
