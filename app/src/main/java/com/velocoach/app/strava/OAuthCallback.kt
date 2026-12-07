package com.velocoach.app.strava

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Réception du retour OAuth. Strava renvoie l'app vers velocoach://oauth?code=…
 * via le navigateur ; MainActivity écrit le code ici et l'écran Forme le consomme.
 */
object OAuthCallback {
    val code = MutableStateFlow<String?>(null)
}
