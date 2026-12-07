package com.velocoach.app.util

import org.json.JSONArray
import org.json.JSONObject

/**
 * Sérialisation des points GPS en JSON, format partagé avec les sorties
 * enregistrées localement : [{"lat":…, "lon":…, "ele":…, "t":…}, …]
 */
object PointsJson {

    fun encode(points: List<Pair<Double, Double>>): String {
        val array = JSONArray()
        points.forEach { (lat, lon) ->
            array.put(JSONObject().put("lat", lat).put("lon", lon))
        }
        return array.toString()
    }

    fun decode(pointsJson: String): List<Pair<Double, Double>> {
        if (pointsJson.isBlank()) return emptyList()
        return try {
            val array = JSONArray(pointsJson)
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val lat = obj.optDouble("lat", Double.NaN)
                val lon = obj.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) null else lat to lon
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
