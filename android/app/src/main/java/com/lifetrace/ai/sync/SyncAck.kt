package com.lifetrace.ai.sync

data class AckResult(
    /** Explicitly accepted by the server: safe to mark as synced. */
    val confirmedIds: List<String>,
    /** Explicitly rejected by the server: keep pending, count a failure. */
    val failedIds: List<String>,
    /** Neither accepted nor rejected: keep pending, retry, no penalty. */
    val unconfirmedIds: List<String>
)

/**
 * The single place that decides which records may be marked "synced".
 * Rule: only IDs the server explicitly listed as accepted. Missing list => nothing confirmed.
 */
object SyncAck {
    fun process(sentIds: List<String>, acceptedIds: List<String>?, errorIds: Collection<String>): AckResult {
        val accepted = acceptedIds?.toHashSet() ?: emptySet()
        val errors = errorIds.toHashSet()
        val confirmed = ArrayList<String>()
        val failed = ArrayList<String>()
        val unconfirmed = ArrayList<String>()
        for (id in sentIds) {
            when {
                id in accepted -> confirmed += id
                id in errors -> failed += id
                else -> unconfirmed += id
            }
        }
        return AckResult(confirmed, failed, unconfirmed)
    }
}
