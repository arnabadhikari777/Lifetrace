package com.lifetrace.ai.maps

import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolylineOptions

object RouteMapRenderer {
    fun drawRoute(
        map: GoogleMap,
        points: List<Pair<Double, Double>>,
        stops: List<Pair<Double, Double>> = emptyList()
    ) {
        if (points.isEmpty()) return
        map.clear()
        val latLngs = points.map { LatLng(it.first, it.second) }
        map.addPolyline(
            PolylineOptions()
                .addAll(latLngs)
                .color(MapConfiguration.ROUTE_COLOR_ARGB)
                .width(8f)
        )
        stops.forEach { (lat, lon) ->
            map.addMarker(MarkerOptions().position(LatLng(lat, lon)).title("Stop"))
        }
        val bounds = LatLngBounds.builder().apply { latLngs.forEach { include(it) } }.build()
        map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 80))
    }
}
