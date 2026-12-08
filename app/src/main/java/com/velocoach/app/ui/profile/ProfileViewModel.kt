package com.velocoach.app.ui.profile

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.velocoach.app.VeloCoachApp
import com.velocoach.app.data.AthleteProfileEntity
import com.velocoach.app.util.AppUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** État de la recherche / installation de mise à jour. */
sealed interface UpdateState {
    /** Pas encore vérifié. */
    data object Idle : UpdateState

    /** Vérification en cours. */
    data object Checking : UpdateState

    /** Aucune mise à jour : l'app est à jour. */
    data object UpToDate : UpdateState

    /** Une version plus récente est disponible. */
    data class Available(val info: AppUpdater.UpdateInfo) : UpdateState

    /** Téléchargement en cours. */
    data class Downloading(val info: AppUpdater.UpdateInfo) : UpdateState

    /** APK téléchargé, prêt à être installé. */
    data class ReadyToInstall(val info: AppUpdater.UpdateInfo, val file: File) : UpdateState

    /** Erreur (réseau, téléchargement...). */
    data class Error(val message: String) : UpdateState
}

class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as VeloCoachApp).repository

    val profile: StateFlow<AthleteProfileEntity?> = repo.observeProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    init {
        // Vérification silencieuse au démarrage de l'écran Profil.
        checkForUpdates()
    }

    fun setFtp(watts: Int) {
        viewModelScope.launch { repo.saveFtp(watts) }
    }

    fun setMaxHeartRate(bpm: Int) {
        viewModelScope.launch { repo.saveMaxHeartRate(bpm) }
    }

    fun setGoal(goal: String) {
        viewModelScope.launch { repo.saveGoal(goal) }
    }

    /** Recherche une version plus récente sur GitHub. */
    fun checkForUpdates() {
        if (_updateState.value is UpdateState.Checking ||
            _updateState.value is UpdateState.Downloading
        ) return
        _updateState.value = UpdateState.Checking
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    AppUpdater.fetchLatest()
                } catch (e: Exception) {
                    Log.w("AppUpdate", "Vérification impossible", e)
                    null
                }
            }
            _updateState.value = if (result != null) {
                UpdateState.Available(result)
            } else if (_updateState.value is UpdateState.Checking) {
                UpdateState.UpToDate
            } else {
                _updateState.value
            }
        }
    }

    /** Télécharge l'APK de la mise à jour, puis propose l'installation. */
    fun downloadUpdate(info: AppUpdater.UpdateInfo) {
        _updateState.value = UpdateState.Downloading(info)
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    AppUpdater.downloadApk(getApplication(), info)
                }
                _updateState.value = UpdateState.ReadyToInstall(info, file)
            } catch (e: Exception) {
                Log.w("AppUpdate", "Téléchargement impossible", e)
                _updateState.value = UpdateState.Error(e.message ?: "Erreur inconnue")
            }
        }
    }

    /** Ouvre l'installateur Android. */
    fun installUpdate(context: Context, file: File) {
        AppUpdater.install(context, file)
    }

    fun dismissUpdate() {
        _updateState.value = UpdateState.Idle
    }
}
