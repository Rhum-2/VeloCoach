package com.velocoach.app.ui.profile

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.velocoach.app.VeloCoachApp
import com.velocoach.app.data.AthleteProfileEntity
import com.velocoach.app.util.AppUpdateChecker
import com.velocoach.app.util.AppUpdater
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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

    /**
     * État de mise à jour partagé avec le reste de l'app (bannière au
     * démarrage, vérification au lancement de l'écran Profil...).
     */
    val updateState: StateFlow<UpdateState> = AppUpdateChecker.state.map { st ->
        when (st) {
            is AppUpdateChecker.State.Idle -> UpdateState.Idle
            is AppUpdateChecker.State.Checking -> UpdateState.Checking
            is AppUpdateChecker.State.UpToDate -> UpdateState.UpToDate
            is AppUpdateChecker.State.Available -> UpdateState.Available(st.info)
            is AppUpdateChecker.State.Downloading -> UpdateState.Downloading(st.info)
            is AppUpdateChecker.State.ReadyToInstall -> UpdateState.ReadyToInstall(st.info, st.file)
            is AppUpdateChecker.State.Error -> UpdateState.Error(st.message)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UpdateState.Idle)

    init {
        // La vérification est partagée : si elle a déjà tourné au démarrage,
        // on ne refait pas une requête inutile.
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
        AppUpdateChecker.check()
    }

    /** Télécharge l'APK de la mise à jour, puis propose l'installation. */
    fun downloadUpdate(info: AppUpdater.UpdateInfo) {
        AppUpdateChecker.download(getApplication(), info)
    }

    /** Ouvre l'installateur Android. */
    fun installUpdate(context: Context, file: File) {
        AppUpdateChecker.install(context, file)
    }

    fun dismissUpdate() {
        AppUpdateChecker.reset()
    }
}
