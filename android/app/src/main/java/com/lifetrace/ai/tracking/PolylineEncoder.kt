package com.lifetrace.ai.tracking

import kotlin.math.roundToLong

/** Google encoded-polyline algorithm (precision 5). */
object PolylineEncoder {
    fun encode(points: List<Pair<Double, Double>>): String {
        val sb = StringBuilder()
        var prevLat = 0L
        var prevLon = 0L
        for ((lat, lon) in points) {
            val la = (lat * 1e5).roundToLong()
            val lo = (lon * 1e5).roundToLong()
            encodeValue(la - prevLat, sb)
            encodeValue(lo - prevLon, sb)
            prevLat = la
            prevLon = lo
        }
        return sb.toString()
    }

    private fun encodeValue(value: Long, sb: StringBuilder) {
        var v = if (value < 0) (value shl 1).inv() else value shl 1
        while (v >= 0x20) {
            sb.append((((v and 0x1f) or 0x20) + 63).toInt().toChar())
            v = v shr 5
        }
        sb.append((v + 63).toInt().toChar())
    }
}
