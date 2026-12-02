package com.lifetrace.ai.tracking

/** Result of the quality gate applied to every raw location fix. */
enum class FixQuality {
    /** Usable for movement analysis. */
    GOOD,
    /** Reported accuracy worse than the threshold. Stored, but not used for analysis. */
    LOW_ACCURACY,
    /** Physically implausible jump relative to the previous good fix. Stored, not analysed. */
    JUMP,
    /** Timestamp not newer than the previous good fix. Stored, not analysed. */
    OUT_OF_ORDER,
    /** NaN / out-of-range coordinates. Cannot be valid history; never stored. */
    INVALID
}

enum class EventKind { OPENED, UPDATED, CLOSED }

data class VisitSnapshot(
    val visitId: String,
    val latitude: Double,
    val longitude: Double,
    val arrivalMs: Long,
    /** Timestamp of the most recent fix seen inside the visit. */
    val lastSeenMs: Long,
    /** Set only when closed: time of the last fix inside the place. */
    val departureMs: Long?,
    val pointCount: Int,
    val meanAccuracy: Float?,
    val closed: Boolean
)

data class SessionSnapshot(
    val sessionId: String,
    val startLatitude: Double,
    val startLongitude: Double,
    val startMs: Long,
    val endLatitude: Double,
    val endLongitude: Double,
    val endMs: Long,
    val distanceMeters: Double,
    val pointCount: Int,
    /** walking | vehicle | mixed | unknown */
    val movementType: String,
    val closed: Boolean
)

data class VisitEvent(val kind: EventKind, val visit: VisitSnapshot)
data class SessionEvent(val kind: EventKind, val session: SessionSnapshot)

data class EngineOutput(
    val quality: FixQuality,
    /** False for INVALID fixes and for coalesced repeat readings while stationary. */
    val store: Boolean,
    val movement: com.lifetrace.ai.detection.MovementType,
    /** Records that were flagged JUMP earlier but are now confirmed as a real relocation. */
    val promotedRecordIds: List<String> = emptyList(),
    val visitEvents: List<VisitEvent> = emptyList(),
    val sessionEvents: List<SessionEvent> = emptyList(),
    val activeVisitId: String? = null,
    val activeSessionId: String? = null
)
