package com.velocoach.app.garmin

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Client Garmin Connect minimaliste (aucune dépendance externe).
 *
 * Garmin Connect n'a pas d'API publique pour créer et planifier des séances ;
 * ce client utilise l'API interne de l'application mobile Garmin Connect
 * (même flux d'authentification que l'app officielle) :
 *
 * 1. POST {sso}/sso/mobile/api/login (identifiants) → ticket de service,
 *    ou MFA_REQUIRED → POST {sso}/sso/mobile/api/mfa/verifyCode (code),
 * 2. échange du ticket contre un jeton OAuth1 (signature HMAC-SHA1 avec les
 *    clés consommateur de l'app Garmin, publiées par le projet garth),
 * 3. échange OAuth1 → OAuth2 (Bearer) sur /oauth-service/oauth/exchange/user/2.0,
 * 4. appels connectapi.garmin.com avec le Bearer :
 *    - POST /workout-service/workout (création de la séance),
 *    - POST /workout-service/schedule/{id} (mise au calendrier à une date).
 *
 * Références : python-garminconnect (cyberjunky), garmin-mcp (davidmosiah).
 * Toutes les méthodes sont bloquantes : les appeler depuis Dispatchers.IO.
 */
class GarminClient(private val prefs: GarminPrefs) {

    class GarminException(message: String) : Exception(message)

    // — — — Identités d'application (publiques, identiques à l'app Garmin Android) — — —

    private val ssoClientId = "GCM_ANDROID_DARK"
    private val serviceUrl = "https://mobile.integration.garmin.com/gcm/android"
    private val oauthConsumerUrl = "https://thegarth.s3.amazonaws.com/oauth_consumer.json"
    private val uaMobile = "com.garmin.android.apps.connectmobile"
    private val uaSso = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_7 like Mac OS X) " +
        "AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148"

    // — — — Cookie jar minimal (partagé entre les requêtes SSO) — — —

    private val cookies = mutableMapOf<String, String>()

    private class Response(val status: Int, val body: String)

    private fun captureCookies(conn: HttpURLConnection) {
        val setCookies = conn.headerFields?.get("Set-Cookie") ?: return
        for (raw in setCookies) {
            val first = raw.split(";").firstOrNull() ?: continue
            val eq = first.indexOf('=')
            if (eq <= 0) continue
            val name = first.substring(0, eq).trim()
            val value = first.substring(eq + 1).trim()
            if (name.isNotBlank()) cookies[name] = value
        }
    }

    private fun cookieHeader(): String? =
        if (cookies.isEmpty()) null else cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }

    private fun httpRequest(
        urlString: String,
        method: String,
        headers: Map<String, String>,
        body: String?
    ): Response {
        val conn = URL(urlString).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        cookieHeader()?.let { conn.setRequestProperty("Cookie", it) }
        if (body != null) {
            conn.doOutput = true
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        captureCookies(conn)
        val status = conn.responseCode
        val stream = if (status in 200..399) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use(BufferedReader::readText) ?: ""
        conn.disconnect()
        return Response(status, text)
    }

    // — — — OAuth1 (HMAC-SHA1) — — —

    private fun rfc3986(value: String): String {
        val sb = StringBuilder()
        for (b in value.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xFF
            if (c in 'A'.code..'Z'.code || c in 'a'.code..'z'.code ||
                c in '0'.code..'9'.code || c == '-'.code || c == '.'.code ||
                c == '_'.code || c == '~'.code
            ) {
                sb.append(c.toChar())
            } else {
                sb.append('%').append(String.format("%02X", c))
            }
        }
        return sb.toString()
    }

    private fun oauth1Header(
        method: String,
        urlString: String,
        consumerKey: String,
        consumerSecret: String,
        token: Pair<String, String>? = null,
        bodyParams: Map<String, String> = emptyMap()
    ): String {
        val url = URL(urlString)
        val queryPairs: List<Pair<String, String>> = url.query
            ?.split("&")
            ?.filter { it.isNotBlank() }
            ?.map { pair ->
                val i = pair.indexOf('=')
                if (i < 0) pair to ""
                else URLDecoder.decode(pair.substring(0, i), "UTF-8") to
                    URLDecoder.decode(pair.substring(i + 1), "UTF-8")
            }
            ?: emptyList()

        val oauthParams = mutableMapOf(
            "oauth_consumer_key" to consumerKey,
            "oauth_nonce" to randomNonce(),
            "oauth_signature_method" to "HMAC-SHA1",
            "oauth_timestamp" to (System.currentTimeMillis() / 1000).toString(),
            "oauth_version" to "1.0"
        )
        token?.let { oauthParams["oauth_token"] = it.first }

        val all = queryPairs + oauthParams.entries.map { it.key to it.value } +
            bodyParams.entries.map { it.key to it.value }
        val normalized = all
            .map { rfc3986(it.first) to rfc3986(it.second) }
            .sortedWith(compareBy({ it.first }, { it.second }))
            .joinToString("&") { "${it.first}=${it.second}" }
        val baseUrl = "${url.protocol}://${url.host}${url.path}"
        val signatureBase = listOf(method.uppercase(), rfc3986(baseUrl), rfc3986(normalized))
            .joinToString("&")
        val signingKey = rfc3986(consumerSecret) + "&" + rfc3986(token?.second ?: "")
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(signingKey.toByteArray(Charsets.UTF_8), "HmacSHA1"))
        val signature = java.util.Base64.getEncoder()
            .encodeToString(mac.doFinal(signatureBase.toByteArray(Charsets.UTF_8)))

        val headerParams = oauthParams.toMutableMap()
        headerParams["oauth_signature"] = signature
        return "OAuth " + headerParams.entries.joinToString(", ") {
            "${rfc3986(it.key)}=\"${rfc3986(it.value)}\""
        }
    }

    private fun randomNonce(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        val sb = StringBuilder()
        for (b in bytes) sb.append(String.format("%02x", b))
        return sb.toString()
    }

    // — — — Connexion — — —

    /**
     * Connexion complète. `promptMfa` est appelée (une fois, si le compte est
     * protégé par un code de vérification) pour demander le code à
     * l'utilisateur ; elle doit suspendre jusqu'à la saisie.
     */
    suspend fun login(email: String, password: String, promptMfa: suspend (String) -> String) {
        try {
            doLogin(email, password, promptMfa)
        } catch (e: GarminException) {
            throw e
        } catch (e: java.io.IOException) {
            throw GarminException(
                "Garmin injoignable (${e.javaClass.simpleName}) — vérifie ta connexion internet."
            )
        }
    }

    private suspend fun doLogin(email: String, password: String, promptMfa: suspend (String) -> String) {
        cookies.clear()
        val sso = "https://sso.garmin.com"
        val ssoHeaders = mapOf(
            "User-Agent" to uaSso,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "en-US,en;q=0.9"
        )

        // 1. Amorçage des cookies SSO.
        // NB : les endpoints mobiles sont sso.garmin.com/mobile/... (SANS le
        // préfixe /sso — sinon Garmin répond 404, cf. python-garminconnect).
        httpRequest("$sso/mobile/sso/en/sign-in?clientId=$ssoClientId", "GET", ssoHeaders, null)

        // 2. Envoi des identifiants.
        val loginParams = "clientId=$ssoClientId&locale=en-US&service=" +
            URLEncoder.encode(serviceUrl, "UTF-8")
        val loginBody = JSONObject()
            .put("username", email)
            .put("password", password)
            .put("rememberMe", false)
            .put("captchaToken", "")
        val loginResp = httpRequest(
            "$sso/mobile/api/login?$loginParams", "POST",
            ssoHeaders + mapOf(
                "Content-Type" to "application/json",
                "Accept" to "application/json"
            ),
            loginBody.toString()
        )
        val loginJson = parseSsoJson(loginResp)
        val type = loginJson.optJSONObject("responseStatus")?.optString("type") ?: ""
        var ticket = ""
        when {
            type == "SUCCESSFUL" -> ticket = loginJson.optString("serviceTicketId")
            type == "MFA_REQUIRED" -> {
                val method = loginJson.optJSONObject("customerMfaInfo")
                    ?.optString("mfaLastMethodUsed", "email")
                    ?.takeIf { it.isNotBlank() } ?: "email"
                val code = promptMfa(method)
                val mfaBody = JSONObject()
                    .put("mfaMethod", method)
                    .put("mfaVerificationCode", code)
                    .put("rememberMyBrowser", true)
                    .put("reconsentList", JSONArray())
                    .put("mfaSetup", false)
                val mfaResp = httpRequest(
                    "$sso/mobile/api/mfa/verifyCode?$loginParams", "POST",
                    ssoHeaders + mapOf(
                        "Content-Type" to "application/json",
                        "Accept" to "application/json"
                    ),
                    mfaBody.toString()
                )
                val mfaJson = parseSsoJson(mfaResp)
                val mfaType = mfaJson.optJSONObject("responseStatus")?.optString("type") ?: ""
                if (mfaType != "SUCCESSFUL") {
                    throw GarminException("Code de vérification refusé par Garmin.")
                }
                ticket = mfaJson.optString("serviceTicketId")
            }
            else -> throw GarminException(
                "Connexion refusée par Garmin (${type.ifBlank { "HTTP ${loginResp.status}" }}) — " +
                    "vérifie ton email et ton mot de passe."
            )
        }
        if (ticket.isBlank()) {
            throw GarminException("Garmin n'a pas renvoyé de ticket de connexion, réessaie.")
        }

        // 3. Clés consommateur OAuth1 (celles de l'app mobile Garmin, publiées par garth).
        val consumerJson = JSONObject(httpRequest(oauthConsumerUrl, "GET", mapOf("User-Agent" to uaSso), null).body)
        val consumerKey = consumerJson.getString("consumer_key")
        val consumerSecret = consumerJson.getString("consumer_secret")

        // 4. Ticket → jeton OAuth1.
        val preUrl = "https://connectapi.garmin.com/oauth-service/oauth/preauthorized" +
            "?ticket=${URLEncoder.encode(ticket, "UTF-8")}" +
            "&login-url=${URLEncoder.encode(serviceUrl, "UTF-8")}" +
            "&accepts-mfa-tokens=true"
        val preResp = httpRequest(
            preUrl, "GET",
            mapOf("User-Agent" to uaMobile, "Authorization" to oauth1Header("GET", preUrl, consumerKey, consumerSecret)),
            null
        )
        if (preResp.status !in 200..299) {
            throw GarminException("Échange du ticket Garmin impossible (HTTP ${preResp.status}) — reconnecte-toi.")
        }
        val form = parseForm(preResp.body)
        val oauthToken = form["oauth_token"]
            ?: throw GarminException("Réponse OAuth1 Garmin incomplète.")
        val oauthSecret = form["oauth_token_secret"]
            ?: throw GarminException("Réponse OAuth1 Garmin incomplète.")
        val mfaToken = form["mfa_token"]

        // 5. OAuth1 → OAuth2 (Bearer).
        val exchUrl = "https://connectapi.garmin.com/oauth-service/oauth/exchange/user/2.0"
        val bodyParams = mutableMapOf("audience" to "GARMIN_CONNECT_MOBILE_ANDROID_DI")
        mfaToken?.let { bodyParams["mfa_token"] = it }
        val exchBody = bodyParams.entries.joinToString("&") {
            "${URLEncoder.encode(it.key, "UTF-8")}=${URLEncoder.encode(it.value, "UTF-8")}"
        }
        val exchResp = httpRequest(
            exchUrl, "POST",
            mapOf(
                "User-Agent" to uaMobile,
                "Authorization" to oauth1Header(
                    "POST", exchUrl, consumerKey, consumerSecret,
                    token = oauthToken to oauthSecret,
                    bodyParams = bodyParams
                ),
                "Content-Type" to "application/x-www-form-urlencoded"
            ),
            exchBody
        )
        if (exchResp.status !in 200..299) {
            throw GarminException("Obtention du jeton Garmin impossible (HTTP ${exchResp.status}).")
        }
        val exchJson = JSONObject(exchResp.body)
        prefs.accessToken = exchJson.getString("access_token")
        prefs.tokenIssuedAt = System.currentTimeMillis()
        prefs.email = email
        prefs.password = password
        prefs.connected = true
    }

    private fun parseSsoJson(resp: Response): JSONObject {
        if (resp.status == 404) {
            throw GarminException(
                "Endpoint de connexion Garmin introuvable (HTTP 404) — " +
                    "mets l'application à jour."
            )
        }
        if (resp.status == 403 || resp.status == 429 || resp.status == 503) {
            throw GarminException(
                "Garmin limite momentanément les connexions (HTTP ${resp.status}). " +
                    "Attends quelques minutes avant de réessayer."
            )
        }
        return try {
            JSONObject(resp.body)
        } catch (e: Exception) {
            throw GarminException("Réponse inattendue de Garmin (HTTP ${resp.status}).")
        }
    }

    private fun parseForm(body: String): Map<String, String> =
        body.split("&")
            .filter { it.isNotBlank() }
            .mapNotNull {
                val i = it.indexOf('=')
                if (i < 0) null
                else URLDecoder.decode(it.substring(0, i), "UTF-8") to
                    URLDecoder.decode(it.substring(i + 1), "UTF-8")
            }
            .toMap()

    /**
     * Renvoie un jeton d'accès valide : le courant s'il est frais, sinon une
     * reconnexion silencieuse avec les identifiants enregistrés.
     */
    private fun ensureToken(): String {
        if (prefs.isTokenFresh()) return prefs.accessToken
        if (prefs.email.isBlank() || prefs.password.isBlank()) {
            throw GarminException("Connecte ton compte Garmin dans l'onglet Profil.")
        }
        kotlinx.coroutines.runBlocking {
            login(prefs.email, prefs.password) { _ ->
                throw GarminException(
                    "Garmin demande un code de vérification : reconnecte-toi dans l'onglet Profil."
                )
            }
        }
        return prefs.accessToken
    }

    // — — — API séances — — —

    private fun apiCall(
        method: String,
        urlString: String,
        jsonBody: String?
    ): Response {
        val headers = mutableMapOf(
            "User-Agent" to uaMobile,
            "Authorization" to "Bearer ${ensureToken()}",
            "Accept" to "application/json"
        )
        if (jsonBody != null) headers["Content-Type"] = "application/json"
        return httpRequest(urlString, method, headers, jsonBody)
    }

    private fun apiCallWithRelogin(method: String, urlString: String, jsonBody: String?): Response {
        var resp = apiCall(method, urlString, jsonBody)
        if (resp.status == 401) {
            // Jeton expiré : reconnexion puis un seul nouvel essai.
            prefs.tokenIssuedAt = 0L
            resp = apiCall(method, urlString, jsonBody)
        }
        return resp
    }

    /**
     * Crée la séance dans la bibliothèque Garmin Connect et renvoie son id.
     * `json` est le payload au format Garmin (voir GarminWorkoutBuilder).
     */
    fun createWorkout(json: JSONObject): Long {
        val resp = apiCallWithRelogin("POST", "https://connectapi.garmin.com/workout-service/workout", json.toString())
        if (resp.status !in 200..299) {
            throw GarminException(
                "Garmin a refusé la séance (HTTP ${resp.status}) ${resp.body.take(160)}"
            )
        }
        return JSONObject(resp.body).getLong("workoutId")
    }

    /**
     * Met la séance dans le calendrier Garmin Connect à la date donnée
     * (format « yyyy-MM-dd »). Elle apparaît alors dans l'agenda et se
     * synchronise vers la montre.
     */
    fun scheduleWorkout(workoutId: Long, date: String) {
        val url = "https://connectapi.garmin.com/workout-service/schedule/$workoutId?date=$date"
        val body = JSONObject().put("date", date)
        val resp = apiCallWithRelogin("POST", url, body.toString())
        if (resp.status !in 200..299) {
            throw GarminException(
                "Garmin a refusé la planification du $date (HTTP ${resp.status})"
            )
        }
    }
}
