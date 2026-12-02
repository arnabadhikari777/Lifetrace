package com.lifetrace.ai.data.remote.dto

// NOTE: all response fields are nullable on purpose. Gson ignores Kotlin default values, so a
// field the server did not send would otherwise become null in a non-null type.

data class GpsRecordDto(
    val record_id: String,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float? = null,
    val speed: Float? = null,
    val altitude: Double? = null,
    val bearing: Float? = null,
    val battery_percent: Int? = null,
    val provider: String? = null,
    val gps_timestamp: String
)

data class GpsBatchRequest(val records: List<GpsRecordDto>)

data class SyncErrorDto(val id: String? = null, val error: String? = null)

/** Server confirmation. ONLY ids in [accepted_ids] may be marked synced locally. */
data class GpsBatchResponse(
    val inserted: Int? = null,
    val skipped: Int? = null,
    val accepted_ids: List<String>? = null,
    val errors: List<SyncErrorDto>? = null,
    val total_received: Int? = null
)

data class SyncBatchResponse(
    val inserted: Int? = null,
    val updated: Int? = null,
    val skipped: Int? = null,
    val accepted_ids: List<String>? = null,
    val errors: List<SyncErrorDto>? = null
)

data class LiveLocationRequest(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float? = null,
    val speed: Float? = null,
    val altitude: Double? = null,
    val battery_percent: Int? = null,
    val gps_timestamp: String,
    val record_id: String? = null,
    val tracking_status: String? = null,
    val pending_records: Long? = null
)

data class HeartbeatRequest(
    val tracking_status: String? = null,
    val pending_records: Long? = null,
    val battery_percent: Int? = null
)

data class DevicePairRequest(
    val pairing_code: String,
    val device_id: String,
    val device_name: String? = null
)

data class DevicePairResponse(
    val device_id: String,
    val device_name: String?,
    val token: String,
    val status: String
)

data class AiChatRequest(
    val question: String,
    val date_hint: String? = null
)

data class AiChatResponse(
    val answer: String,
    val provider: String? = null,
    val context_records_used: Int? = null,
    val error: String? = null
)

data class SessionDto(
    val session_id: String,
    val start_latitude: Double? = null,
    val start_longitude: Double? = null,
    val end_latitude: Double? = null,
    val end_longitude: Double? = null,
    val start_time: String,
    val end_time: String? = null,
    val duration_seconds: Long? = null,
    val distance_meters: Double? = null,
    val movement_type: String? = null,
    val point_count: Int = 0,
    val is_complete: Boolean = false
)

data class SessionBatchRequest(val sessions: List<SessionDto>)

data class PlaceDto(
    val place_id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radius_meters: Float = 50f,
    val visit_count: Int = 0,
    val total_duration_seconds: Long = 0,
    val first_visit_at: String? = null,
    val last_visit_at: String? = null
)

data class PlaceBatchRequest(val places: List<PlaceDto>)

data class VisitDto(
    val visit_id: String,
    val place_id: String,
    val latitude: Double,
    val longitude: Double,
    val arrival_time: String,
    val last_seen_time: String,
    val departure_time: String? = null,
    val duration_seconds: Long = 0,
    val mean_accuracy: Float? = null,
    val point_count: Int = 0,
    val is_complete: Boolean = false
)

data class VisitBatchRequest(val visits: List<VisitDto>)
