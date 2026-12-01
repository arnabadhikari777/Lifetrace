package com.lifetrace.ai.maps

import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions

object LiveLocationMapRenderer {
    fun show(map: GoogleMap, lat: Double, lon: Double, title: String = "Current") {
        val pos = LatLng(lat, lon)
        map.clear()
        map.addMarker(MarkerOptions().position(pos).title(title))
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(pos, MapConfiguration.DEFAULT_ZOOM))
    }
}
