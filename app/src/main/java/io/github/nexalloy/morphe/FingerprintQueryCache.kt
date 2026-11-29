package io.github.nexalloy.morphe

import org.luckypray.dexkit.DexKitBridge
import org.luckypray.dexkit.result.MethodData
import java.util.Collections
import java.util.IdentityHashMap

/**
 * Query results belong to a bridge, even when another bridge opens the same APK.
 * Fingerprint conditions must remain stable while that bridge is open.
 */
internal class FingerprintQueryCache(private val capacity: Int = 1024) {
    init {
        require(capacity >= 0)
    }

    private class Key(val fingerprint: Fingerprint) {
        override fun equals(other: Any?) = other is Key && fingerprint === other.fingerprint
        override fun hashCode() = System.identityHashCode(fingerprint)
    }

    private class Queries(private val capacity: Int) :
        LinkedHashMap<Key, List<MethodData>>(16, 0.75f, true) {
        var hits = 0L
        var misses = 0L
        var waitNs = 0L
        var queryNs = 0L
        var evictions = 0L
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, List<MethodData>>) =
            (size > capacity).also { if (it) evictions++ }
    }

    data class Stats(val hits: Long, val misses: Long, val waitNs: Long, val queryNs: Long, val evictions: Long)

    private val bridges = IdentityHashMap<DexKitBridge, Queries>()

    fun getOrQuery(
        bridge: DexKitBridge,
        fingerprint: Fingerprint,
        query: () -> List<MethodData>,
    ): List<MethodData> {
        if (capacity == 0) return query()

        val queries = synchronized(bridges) {
            // Also discard bridges released by DexKitCacheBridge's idle timeout.
            bridges.keys.removeAll { !it.isValid }
            check(bridge.isValid) { "DexKitBridge is closed" }
            bridges.getOrPut(bridge) { Queries(capacity) }
        }

        // Reentrant for parent fingerprints; different bridges query independently.
        val waiting = System.nanoTime()
        return synchronized(queries) {
            queries.waitNs += System.nanoTime() - waiting
            check(bridge.isValid) { "DexKitBridge is closed" }
            val key = Key(fingerprint)
            queries[key]?.also { queries.hits++ } ?: run {
                queries.misses++
                val started = System.nanoTime()
                try {
                    Collections.unmodifiableList(ArrayList(query())).also { queries[key] = it }
                } finally {
                    queries.queryNs += System.nanoTime() - started
                }
            }
        }
    }

    fun stats(bridge: DexKitBridge): Stats {
        val queries = synchronized(bridges) { bridges[bridge] } ?: return Stats(0, 0, 0, 0, 0)
        return synchronized(queries) {
            Stats(queries.hits, queries.misses, queries.waitNs, queries.queryNs, queries.evictions)
        }
    }

    fun clearClosedBridges() {
        synchronized(bridges) {
            bridges.keys.removeAll { !it.isValid }
        }
    }

    companion object {
        val shared = FingerprintQueryCache()
    }
}
