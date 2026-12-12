package com.velocoach.app.garmin

import android.content.Context
import android.content.SharedPreferences

/**
 * Stockage local des identifiants et du jeton Garmin Connect.
 *
 * L'email et le mot de passe sont conservés pour pouvoir renouveler le jeton
 * d'accès automatiquement (il expire au bout d'environ une heure) sans
 * redemander la connexion à chaque synchronisation. Le stockage est celui de
 * l'application (privé, non accessible aux autres apps).
 */
class GarminPrefs(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("garmin_connect", Context.MODE_PRIVATE)

    var email: String
        get() = prefs.getString(KEY_EMAIL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_EMAIL, value).apply()

    var password: String
        get() = prefs.getString(KEY_PASSWORD, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PASSWORD, value).apply()

    var accessToken: String
        get() = prefs.getString(KEY_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_TOKEN, value).apply()

    /** Instant (ms) d'émission du jeton d'accès courant. */
    var tokenIssuedAt: Long
        get() = prefs.getLong(KEY_TOKEN_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_TOKEN_AT, value).apply()

    /** Vrai après une connexion réussie (au moins une fois). */
    var connected: Boolean
        get() = prefs.getBoolean(KEY_CONNECTED, false)
        set(value) = prefs.edit().putBoolean(KEY_CONNECTED, value).apply()

    fun isTokenFresh(): Boolean =
        accessToken.isNotBlank() &&
            System.currentTimeMillis() - tokenIssuedAt < TOKEN_TTL_MS

    fun logout() {
        accessToken = ""
        tokenIssuedAt = 0L
        connected = false
        password = ""
    }

    companion object {
        private const val KEY_EMAIL = "email"
        private const val KEY_PASSWORD = "password"
        private const val KEY_TOKEN = "access_token"
        private const val KEY_TOKEN_AT = "token_issued_at"
        private const val KEY_CONNECTED = "connected"

        /** Le jeton DI OAuth2 de Garmin vit ~1 h ; on le renouvelle à 50 min. */
        private const val TOKEN_TTL_MS = 50L * 60 * 1000
    }
}
