package io.github.nexalloy

import org.junit.jupiter.api.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

class ReversibleNullOverrideTest {
    private class Holder(var value: Any?)

    @Test
    fun `enabling affects existing and new holders and disabling restores original objects`() {
        val firstVibrator = Any()
        val secondVibrator = Any()
        val first = Holder(firstVibrator)
        val override = ReversibleNullOverride<Holder, Any>({ it.value }, { h, value -> h.value = value })
        override.track(first)
        assertSame(firstVibrator, first.value)
        override.setEnabled(true)
        assertNull(first.value)
        val second = Holder(secondVibrator)
        override.track(second)
        assertNull(second.value)
        override.track(first) // Do not replace the saved vibrator with the null override.
        override.setEnabled(false)
        assertSame(firstVibrator, first.value)
        assertSame(secondVibrator, second.value)
        override.setEnabled(true)
        override.setEnabled(false)
        assertSame(firstVibrator, first.value)
    }

    @Test
    fun `restore preserves native replacements and originally absent vibrators`() {
        val holder = Holder(Any())
        val absent = Holder(null)
        val override = ReversibleNullOverride<Holder, Any>({ it.value }, { h, value -> h.value = value })
        override.track(holder)
        override.track(absent)
        override.setEnabled(true)
        val replacement = Any()
        holder.value = replacement
        override.setEnabled(false)
        assertSame(replacement, holder.value)
        assertNull(absent.value)
        override.setEnabled(true)
        assertNull(holder.value)
        override.setEnabled(false)
        assertSame(replacement, holder.value)
    }
}
