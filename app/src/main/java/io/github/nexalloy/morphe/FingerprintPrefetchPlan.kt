package io.github.nexalloy.morphe

/** Contains query identities only, never descriptors from a previous host/module APK. */
internal object FingerprintPrefetchPlan {
    const val PREFIX = "prefetch-plan:v1:"
    const val MAX_QUERIES = 128
    const val BUDGET_MS = 1000L

    // A warm hit skips the finder body, so it cannot disprove cold-only dependencies.
    fun merge(previous: List<String>, observed: Collection<String>): List<String> =
        (previous + observed).distinct()

    fun select(
        packageName: String,
        enabledPatches: List<String>,
        plans: Map<String, List<String>>,
    ): List<String> {
        val scope = FingerprintPrefetchScope.forPackage(packageName) ?: return emptyList()
        return enabledPatches.asSequence().flatMap { plans[it].orEmpty().asSequence() }
            .filter(scope::includes).distinct().take(MAX_QUERIES).toList()
    }
}

internal class PrefetchBudget(
    private val clock: () -> Long = System::nanoTime,
    durationMs: Long = FingerprintPrefetchPlan.BUDGET_MS,
) {
    private val started = clock()
    private val durationNs = durationMs * 1_000_000

    fun hasTime(): Boolean = clock() - started < durationNs
}
