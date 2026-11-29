package io.github.nexalloy.revanced.twitch

/** Tracks a view's ad props without retaining a view or VAST payload. */
internal class AdCompletionGate {
    private var session: String? = null
    private var vastHash: Int? = null
    private var revision = 0L

    @Synchronized fun offer(sessionId: String?, vast: String?): Long? {
        if (vast.isNullOrBlank()) {
            session = null
            vastHash = null
            revision++
            return null
        }
        val hash = vast.hashCode()
        if (session == sessionId && vastHash == hash) return null
        session = sessionId
        vastHash = hash
        return ++revision
    }

    @Synchronized fun isCurrent(ticket: Long) = ticket == revision && vastHash != null
}
