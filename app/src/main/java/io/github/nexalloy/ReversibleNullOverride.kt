package io.github.nexalloy

import java.util.WeakHashMap

/** Keeps live holders reversible without retaining them or intercepting their high-frequency reads. */
internal class ReversibleNullOverride<T : Any, V : Any>(
    private val read: (T) -> V?,
    private val write: (T, V?) -> Unit,
) {
    private val holders = WeakHashMap<T, Boolean>()
    private val originals = WeakHashMap<T, V>()
    private var enabled = false

    @Synchronized
    fun track(holder: T) {
        holders[holder] = true
        if (enabled) suppress(holder)
    }

    @Synchronized
    fun setEnabled(value: Boolean) {
        if (value == enabled) return
        enabled = value
        if (value) {
            holders.keys.toList().forEach(::suppress)
        } else {
            for ((holder, original) in originals) {
                // Preserve changes the host made while the option was on.
                if (read(holder) == null) write(holder, original)
            }
            originals.clear()
        }
    }

    private fun suppress(holder: T) {
        val original = read(holder) ?: return
        originals[holder] = original
        write(holder, null)
    }
}
