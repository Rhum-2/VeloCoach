package com.velocoach.app.util

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.time.Instant

/**
 * Lecteur de fichiers .gpx (export Garmin Connect, Strava, Komoot…).
 * Extraction : nom, date de début, points GPS (lat/lon + heure si présente),
 * durée et distance calculées côté app.
 */
object GpxImporter {

    data class GpxActivity(
        val name: String,
        val startTime: Long?,
        val points: List<GpxPoint>,
        val durationSeconds: Long,
        val distanceMeters: Double
    )

    data class GpxPoint(val lat: Double, val lon: Double, val time: Long?)

    fun parse(stream: InputStream): GpxActivity {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(stream, null)

        var trackName = ""
        var firstName: String? = null
        var startTime: Long? = null
        val points = mutableListOf<GpxPoint>()

        var currentLat = 0.0
        var currentLon = 0.0
        var currentTime: Long? = null
        var inTrkpt = false
        var inTime = false
        var inName = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "trkpt" -> {
                        inTrkpt = true
                        currentTime = null
                        currentLat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull() ?: 0.0
                        currentLon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull() ?: 0.0
                    }
                    "name" -> if (!inTrkpt) inName = true
                    "time" -> {
                        inTime = true
                        currentTime = null
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inTime) {
                        currentTime = try {
                            Instant.parse(parser.text.trim()).toEpochMilli()
                        } catch (_: Exception) {
                            null
                        }
                    } else if (inName) {
                        val text = parser.text.trim()
                        if (text.isNotEmpty() && firstName == null) firstName = text
                        if (inTrkpt.not() && trackName.isEmpty()) trackName = text
                    }
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "trkpt" -> {
                        inTrkpt = false
                        points.add(GpxPoint(currentLat, currentLon, currentTime))
                        if (startTime == null) startTime = currentTime
                    }
                    "time" -> inTime = false
                    "name" -> inName = false
                }
            }
            event = parser.next()
        }

        var distance = 0.0
        for (i in 1 until points.size) {
            distance += com.velocoach.app.domain.TrainingMath.haversineMeters(
                points[i - 1].lat, points[i - 1].lon,
                points[i].lat, points[i].lon
            )
        }

        val times = points.mapNotNull { it.time }
        val duration = if (times.size >= 2) {
            (times.last() - times.first()) / 1000
        } else {
            // Pas d'horodatage : hypothèse ~25 km/h pour estimer la durée.
            (distance / 6.94).toLong()
        }

        return GpxActivity(
            name = firstName ?: trackName.ifEmpty { "Import GPX" },
            startTime = startTime,
            points = points,
            durationSeconds = duration,
            distanceMeters = distance
        )
    }
}
