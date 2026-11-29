package io.github.nexalloy.morphe

/** Prefetch is optional; queries outside this scope still resolve on demand. */
internal class FingerprintPrefetchScope private constructor(private val prefixes: List<String>) {
    fun includes(className: String): Boolean = prefixes.any(className::startsWith)

    companion object {
        private const val ROOT = "io.github.nexalloy.morphe."

        fun forPackage(packageName: String): FingerprintPrefetchScope? = when (packageName) {
            "com.google.android.youtube" -> listOf("${ROOT}youtube.", "${ROOT}shared.")
            "com.google.android.apps.youtube.music" -> listOf("${ROOT}music.", "${ROOT}shared.")
            "com.reddit.frontpage" -> listOf("${ROOT}reddit.", "${ROOT}shared.misc.glide.")
            else -> null
        }?.let(::FingerprintPrefetchScope)
    }
}
