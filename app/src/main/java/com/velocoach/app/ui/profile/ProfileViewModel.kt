package com.velocoach.app.ui.profile

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.velocoach.app.VeloCoachApp
import com.velocoach.app.data.AthleteProfileEntity
import com.velocoach.app.data.RaceGoalEntity
import com.velocoach.app.garmin.GarminClient
import com.velocoach.app.garmin.GarminPrefs
import com.velocoach.app.util.AppUpdateChecker
import com.velocoach.app.util.AppUpdater
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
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

/** État de la connexion Garmin Connect. */
sealed interface GarminState {
    /** Non connecté. */
    data object Disconnected : GarminState

    /** Connexion en cours (ou attente du code de vérification). */
    data object LoggingIn : GarminState

    /** Connecté (jeton valide, renouvelé automatiquement). */
    data class Connected(val email: String) : GarminState

    /** Échec de connexion. */
    data class Error(val message: String) : GarminState
}

class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as VeloCoachApp).repository
    private val garminPrefs = GarminPrefs(application)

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

    /**
     * Force le mode de cible des entraînements : "FTP" (% FTP, watts) ou
     * "HR" (% FC max, bpm). Sert à la génération de semaine, à l'affichage,
     * à l'export .fit et à la synchro Garmin.
     */
    fun setTargetMode(mode: String) {
        viewModelScope.launch { repo.saveTargetMode(mode) }
    }

    fun setGoal(goal: String) {
        viewModelScope.launch { repo.saveGoal(goal) }
    }

    // ———— Objectifs course (plan multi-semaines, plusieurs par an) ————

    val raceGoals: StateFlow<List<RaceGoalEntity>> = repo.observeRaceGoals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Enregistre un objectif de course (id = 0 pour en créer un nouveau).
     * [dateText] au format AAAA-MM-JJ ; renvoie un message d'erreur ou null.
     */
    fun saveRaceGoal(
        id: Long,
        name: String,
        dateText: String,
        distanceKm: Int,
        dPlusM: Int,
        targetSpeedKmh: Double,
        targetPaceSecPerKm: Int,
        sport: String,
        onResult: (String?) -> Unit
    ) {
        val date = try {
            java.time.LocalDate.parse(dateText.trim())
        } catch (e: Exception) {
            onResult("Date invalide — format attendu AAAA-MM-JJ (ex. 2025-07-06).")
            return
        }
        if (name.isBlank()) {
            onResult("Donne un nom à ta course ou ton objectif.")
            return
        }
        viewModelScope.launch {
            repo.saveRaceGoal(
                RaceGoalEntity(
                    id = id,
                    name = name.trim(),
                    raceDateEpochDay = date.toEpochDay(),
                    distanceKm = distanceKm,
                    dPlusM = dPlusM,
                    targetSpeedKmh = targetSpeedKmh,
                    targetPaceSecPerKm = targetPaceSecPerKm,
                    sport = sport
                )
            )
            onResult(null)
        }
    }

    fun deleteRaceGoal(id: Long) {
        viewModelScope.launch { repo.deleteRaceGoal(id) }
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

    // ————— Garmin Connect —————

    private val _garminState = MutableStateFlow<GarminState>(
        if (garminPrefs.connected && garminPrefs.email.isNotBlank()) {
            GarminState.Connected(garminPrefs.email)
        } else {
            GarminState.Disconnected
        }
    )
    val garminState: StateFlow<GarminState> = _garminState.asStateFlow()

    /** Email déjà enregistré (pour pré-remplir le champ de connexion). */
    val garminEmailPrefill: String = garminPrefs.email

    /** Méthode MFA demandée par Garmin (email/SMS), ou null si aucune attente. */
    private val _garminMfa = MutableStateFlow<String?>(null)
    val garminMfa: StateFlow<String?> = _garminMfa.asStateFlow()

    private var mfaDeferred: CompletableDeferred<String>? = null

    /** Connexion à Garmin Connect (email + mot de passe, code de vérification si besoin). */
    fun loginGarmin(email: String, password: String) {
        viewModelScope.launch {
            _garminState.value = GarminState.LoggingIn
            try {
                // Réseau bloquant : obligatoirement hors du thread principal.
                withContext(Dispatchers.IO) {
                    GarminClient(garminPrefs).login(email, password) { method ->
                        mfaDeferred = CompletableDeferred()
                        _garminMfa.value = method
                        val code = mfaDeferred!!.await()
                        _garminMfa.value = null
                        if (code.isBlank()) {
                            throw GarminClient.GarminException("Connexion annulée.")
                        }
                        code
                    }
                }
                _garminState.value = GarminState.Connected(email)
            } catch (e: Exception) {
                _garminMfa.value = null
                _garminState.value = GarminState.Error(
                    e.message?.takeIf { it.isNotBlank() }
                        ?: "Erreur réseau (${e.javaClass.simpleName}) — vérifie ta connexion"
                )
            }
        }
    }

    /** Code de vérification saisi par l'utilisateur (dialog MFA). */
    fun submitGarminMfaCode(code: String) {
        mfaDeferred?.complete(code)
    }

    /** Annule l'attente du code MFA. */
    fun cancelGarminMfa() {
        mfaDeferred?.complete("")
    }

    fun logoutGarmin() {
        garminPrefs.logout()
        _garminState.value = GarminState.Disconnected
    }
}
