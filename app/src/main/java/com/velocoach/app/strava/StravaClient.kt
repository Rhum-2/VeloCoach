package com.velocoach.app.strava

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Client Strava minimaliste, basé sur HttpURLConnection (aucune dépendance
 * supplémentaire, compatible avec la toolchain Android Studio Hedgehog).
 *
 * Flux : l'utilisateur crée une application sur strava.com/settings/api,
 * saisit client_id/secret dans l'app, autorise dans le navigateur, et Strava
 * renvoie vers velocoach://oauth?code=… → échange du code → jetons.
 */
class StravaClient(private val prefs: StravaPrefs) {

    data class TokenPair(val accessToken: String, val refreshToken: String, val expiresAt: Long)

    data class SummaryActivity(
        val externalId: String,
        val name: String,
        val startTime: Long,
        val durationSeconds: Long,
        val distanceMeters: Double,
        val averageWatts: Int,
        val averageHeartRate: Int,
        val summaryPolyline: String
    )

    class StravaException(message: String) : Exception(message)

    fun authorizeUrl(): String {
        val redirect = URLEncoder.encode(REDIRECT_URI, "UTF-8")
        val scope = URLEncoder.encode("read,activity:read_all", "UTF-8")
        return "https://www.strava.com/oauth/mobile/authorize" +
            "?client_id=${prefs.clientId}" +
            "&redirect_uri=$redirect" +
            "&response_type=code" +
            "&approval_prompt=auto" +
            "&scope=$scope"
    }

    /** Échange le code d'autorisation contre les jetons (appelé après le callback). */
    fun exchangeToken(code: String): TokenPair {
        val body = JSONObject().apply {
            put("client_id", prefs.clientId)
            put("client_secret", prefs.clientSecret)
            put("code", code)
            put("grant_type", "authorization_code")
        }
        val response = post("https://www.strava.com/oauth/token", body)
        return TokenPair(
            accessToken = response.getString("access_token"),
            refreshToken = response.getString("refresh_token"),
            expiresAt = response.getLong("expires_at")
        ).also {
            prefs.accessToken = it.accessToken
            prefs.refreshToken = it.refreshToken
            prefs.expiresAt = it.expiresAt
        }
    }

    /** Rafraîchit le jeton si nécessaire et renvoie un jeton valide. */
    private fun validAccessToken(): String {
        if (System.currentTimeMillis() / 1000 < prefs.expiresAt - 60) {
            return prefs.accessToken
        }
        val body = JSONObject().apply {
            put("client_id", prefs.clientId)
            put("client_secret", prefs.clientSecret)
            put("grant_type", "refresh_token")
            put("refresh_token", prefs.refreshToken)
        }
        val response = post("https://www.strava.com/oauth/token", body)
        prefs.accessToken = response.getString("access_token")
        prefs.refreshToken = response.getString("refresh_token")
        prefs.expiresAt = response.getLong("expires_at")
        return prefs.accessToken
    }

    /**
     * Récupère les activités vélo récentes (jusqu'à 90 activités, 3 pages).
     * [afterEpochSeconds] : ne renvoyer que les activités après cette date.
     */
    fun fetchActivities(afterEpochSeconds: Long? = null): List<SummaryActivity> {
        val token = validAccessToken()
        val result = mutableListOf<SummaryActivity>()
        for (page in 1..3) {
            var url = "https://www.strava.com/api/v3/athlete/activities?per_page=30&page=$page"
            if (afterEpochSeconds != null) url += "&after=$afterEpochSeconds"
            val array = getArray(url, token)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val type = item.optString("type", "")
                if (!type.contains("Ride", ignoreCase = true)) continue
                val map = item.optJSONObject("map")
                result.add(
                    SummaryActivity(
                        externalId = "strava-" + item.getLong("id"),
                        name = item.optString("name", "Activité Strava"),
                        startTime = parseIsoDate(item.getString("start_date")),
                        durationSeconds = item.optLong("elapsed_time", item.optLong("moving_time", 0L)),
                        distanceMeters = item.optDouble("distance", 0.0),
                        averageWatts = item.optInt("average_watts", 0),
                        averageHeartRate = item.optInt("average_heartrate", 0),
                        summaryPolyline = map?.optString("summary_polyline", "") ?: ""
                    )
                )
            }
            if (array.length() < 30) break
        }
        return result
    }

    // ——— HTTP ————————————————————————————————————————————————————————

    private fun post(urlString: String, jsonBody: JSONObject): JSONObject {
        val connection = open(urlString, "POST")
        connection.setRequestProperty("Content-Type", "application/json")
        connection.doOutput = true
        connection.outputStream.use { it.write(jsonBody.toString().toByteArray()) }
        return readJson(connection)
    }

    private fun getArray(urlString: String, token: String): org.json.JSONArray {
        val connection = open(urlString, "GET")
        connection.setRequestProperty("Authorization", "Bearer $token")
        return org.json.JSONArray(readBody(connection))
    }

    private fun open(urlString: String, method: String): HttpURLConnection {
        val connection = URL(urlString).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        return connection
    }

    private fun readBody(connection: HttpURLConnection): String {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.let {
            BufferedReader(InputStreamReader(it)).use { reader -> reader.readText() }
        } ?: ""
        if (code !in 200..299) {
            throw StravaException(
                "Strava a répondu $code. Vérifie ton client_id / client_secret et ta connexion. ($text)"
            )
        }
        return text
    }

    private fun readJson(connection: HttpURLConnection): JSONObject {
        return JSONObject(readBody(connection))
    }

    companion object {
        /**
         * Doit correspondre au champ « Authorization Callback Domain » de
         * l'application Strava : redirect_uri = scheme://callback_domain.
         * Ici : scheme "velocoach", callback domain "velocoach.app".
         */
        const val REDIRECT_URI = "velocoach://velocoach.app"

        /** "2024-01-01T10:00:00Z" → epoch millis. */
        fun parseIsoDate(iso: String): Long = try {
            java.time.Instant.parse(iso).toEpochMilli()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }
}
