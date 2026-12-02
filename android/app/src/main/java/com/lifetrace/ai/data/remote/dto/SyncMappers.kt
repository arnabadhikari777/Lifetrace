package com.lifetrace.ai.data.remote.dto

import com.lifetrace.ai.core.util.TimeUtils
import com.lifetrace.ai.data.local.entity.GpsRecordEntity
import com.lifetrace.ai.data.local.entity.PlaceVisitEntity
import com.lifetrace.ai.data.local.entity.TravelSessionEntity
import com.lifetrace.ai.data.local.entity.VisitedPlaceEntity

fun GpsRecordEntity.toDto() = GpsRecordDto(
    record_id = recordId, latitude = latitude, longitude = longitude, accuracy = accuracy,
    speed = speed, altitude = altitude, bearing = bearing, battery_percent = batteryPercent,
    provider = provider, gps_timestamp = TimeUtils.epochMillisToIso(gpsTimestamp)
)

fun GpsRecordEntity.toLiveRequest(trackingStatus: String?, pending: Long?) = LiveLocationRequest(
    latitude = latitude, longitude = longitude, accuracy = accuracy, speed = speed,
    altitude = altitude, battery_percent = batteryPercent,
    gps_timestamp = TimeUtils.epochMillisToIso(gpsTimestamp), record_id = recordId,
    tracking_status = trackingStatus, pending_records = pending
)

fun VisitedPlaceEntity.toDto() = PlaceDto(
    place_id = placeId, name = name, latitude = latitude, longitude = longitude,
    radius_meters = radiusMeters, visit_count = visitCount, total_duration_seconds = totalDurationSeconds,
    first_visit_at = firstVisitAt?.let(TimeUtils::epochMillisToIso),
    last_visit_at = lastVisitAt?.let(TimeUtils::epochMillisToIso)
)

fun PlaceVisitEntity.toDto() = VisitDto(
    visit_id = visitId, place_id = placeId, latitude = latitude, longitude = longitude,
    arrival_time = TimeUtils.epochMillisToIso(arrivalTime),
    last_seen_time = TimeUtils.epochMillisToIso(lastSeenTime),
    departure_time = departureTime?.let(TimeUtils::epochMillisToIso),
    duration_seconds = durationSeconds, mean_accuracy = meanAccuracy,
    point_count = pointCount, is_complete = isComplete
)

fun TravelSessionEntity.toDto() = SessionDto(
    session_id = sessionId, start_latitude = startLatitude, start_longitude = startLongitude,
    end_latitude = endLatitude, end_longitude = endLongitude,
    start_time = TimeUtils.epochMillisToIso(startTime),
    end_time = endTime?.let(TimeUtils::epochMillisToIso),
    duration_seconds = durationSeconds, distance_meters = distanceMeters,
    movement_type = movementType, point_count = pointCount, is_complete = isComplete
)
