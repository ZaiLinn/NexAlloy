package io.github.nexalloy

/** Installs a feature's hooks once, rolls back partial installs, and removes them on disable. */
internal class SwitchableHookGroup(
    private val onDisabled: () -> Unit = {},
    private val install: MutableList<() -> Unit>.() -> Unit,
) {
    private var removers: List<() -> Unit>? = null

    @Synchronized
    fun setEnabled(enabled: Boolean) {
        if (enabled == (removers != null)) return
        if (enabled) {
            val pending = mutableListOf<() -> Unit>()
            try {
                pending.install()
                removers = pending
            } catch (error: Throwable) {
                pending.asReversed().forEach { remove ->
                    runCatching(remove).exceptionOrNull()?.let(error::addSuppressed)
                }
                throw error
            }
        } else {
            val installed = checkNotNull(removers)
            removers = null
            var failure: Throwable? = null
            installed.asReversed().forEach { remove ->
                runCatching(remove).exceptionOrNull()?.let { error ->
                    if (failure == null) failure = error else failure!!.addSuppressed(error)
                }
            }
            try {
                onDisabled()
            } finally {
                failure?.let { throw it }
            }
        }
    }
}
