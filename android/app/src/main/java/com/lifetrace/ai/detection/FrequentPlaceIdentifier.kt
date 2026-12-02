package com.lifetrace.ai.detection

import com.lifetrace.ai.core.constants.AppConstants

/** Minimal place reference so matching logic stays free of Room types. */
data class PlaceRef(val placeId: String, val latitude: Double, val longitude: Double)

object FrequentPlaceIdentifier {
    /** Nearest existing place within PLACE_MERGE_RADIUS_M, or null. */
    fun findMatch(existing: List<PlaceRef>, lat: Double, lon: Double): PlaceRef? =
        existing
            .map { it to StationaryDetector.haversineMeters(it.latitude, it.longitude, lat, lon) }
            .filter { it.second <= AppConstants.PLACE_MERGE_RADIUS_M }
            .minByOrNull { it.second }
            ?.first

    /** Generic, offline-safe name. No street address is ever invented. */
    fun defaultName(existingCount: Int): String = "Place ${existingCount + 1}"
}
