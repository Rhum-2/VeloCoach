package com.velocoach.app.util

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Vérification de mise à jour partagée par toute l'app :
 * - lancée automatiquement au démarrage (MainActivity),
 * - relançable depuis l'écran Profil,
 * - affichée sous forme de bannière dans l'app quand une version est dispo.
 *
 * C'est un singleton process-wide : le démarrage et l'écran Profil partagent
 * le même état (une seule requête, pas de double téléchargement).
 */
object AppUpdateChecker {

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val info: AppUpdater.UpdateInfo) : State
        data class Downloading(val info: AppUpdater.UpdateInfo) : State
        data class ReadyToInstall(val info: AppUpdater.UpdateInfo, val file: File) : State
        data class Error(val message: String) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _bannerDismissed = MutableStateFlow(false)
    val bannerDismissed: StateFlow<Boolean> = _bannerDismissed.asStateFlow()

    /** Vérifie s'il existe une version plus récente sur GitHub. */
    fun check() {
        // Pas de double vérification simultanée ni pendant un téléchargement.
        if (_state.value is State.Checking || _state.value is State.Downloading) return
        _state.value = State.Checking
        scope.launch {
            _state.value = try {
                val result = AppUpdater.fetchLatest()
                if (result != null) {
                    // Nouvelle version détectée : la bannière se réaffiche.
                    _bannerDismissed.value = false
                    State.Available(result)
                } else {
                    State.UpToDate
                }
            } catch (e: Exception) {
                State.Error(e.message ?: "Vérification impossible")
            }
        }
    }

    /** Télécharge l'APK de la nouvelle version, puis propose l'installation. */
    fun download(context: Context, info: AppUpdater.UpdateInfo) {
        if (_state.value is State.Downloading) return
        val appContext = context.applicationContext
        _state.value = State.Downloading(info)
        scope.launch {
            _state.value = try {
                val file = withContext(Dispatchers.IO) {
                    AppUpdater.downloadApk(appContext, info)
                }
                State.ReadyToInstall(info, file)
            } catch (e: Exception) {
                State.Error(e.message ?: "Téléchargement impossible")
            }
        }
    }

    /** Ouvre l'installateur Android sur l'APK téléchargé. */
    fun install(context: Context, file: File) {
        AppUpdater.install(context, file)
    }

    /** Bannière masquée jusqu'à la prochaine version détectée. */
    fun dismissBanner() {
        _bannerDismissed.value = true
    }

    /** Revient à un état neutre (utilisé par l'écran Profil). */
    fun reset() {
        if (_state.value !is State.Downloading) {
            _state.value = State.Idle
        }
    }
}
