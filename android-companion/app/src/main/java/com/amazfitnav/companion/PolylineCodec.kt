package com.amazfitnav.companion

import com.google.android.gms.maps.model.LatLng

object PolylineCodec {
    fun decode(encoded: String): List<LatLng> {
        val points = ArrayList<LatLng>()
        var index = 0
        var latitude = 0
        var longitude = 0
        while (index < encoded.length && points.size < 10_000) {
            val lat = readDelta(encoded, index) ?: break
            index = lat.second
            val lng = readDelta(encoded, index) ?: break
            index = lng.second
            latitude += lat.first
            longitude += lng.first
            points.add(LatLng(latitude / 1e5, longitude / 1e5))
        }
        return points
    }

    private fun readDelta(value: String, start: Int): Pair<Int, Int>? {
        var result = 0
        var shift = 0
        var index = start
        while (index < value.length && shift <= 30) {
            val part = value[index++].code - 63
            if (part !in 0..63) return null
            result = result or ((part and 0x1f) shl shift)
            if (part < 0x20) {
                val delta = if (result and 1 != 0) (result shr 1).inv() else result shr 1
                return delta to index
            }
            shift += 5
        }
        return null
    }
}
