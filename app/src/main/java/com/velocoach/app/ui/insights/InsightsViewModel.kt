package com.velocoach.app.ui.insights

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.velocoach.app.VeloCoachApp
import com.velocoach.app.data.ActivityEntity
import com.velocoach.app.data.AthleteProfileEntity
import com.velocoach.app.data.WorkoutBlockEntity
import com.velocoach.app.data.WorkoutEntity
import com.velocoach.app.domain.ActivityFormat
import com.velocoach.app.domain.Shape
import com.velocoach.app.domain.TrainingMath
import com.velocoach.app.domain.TrainingStatus
import com.velocoach.app.domain.WorkoutSuggester
import com.velocoach.app.strava.OAuthCallback
import com.velocoach.app.strava.StravaClient
import com.velocoach.app.strava.StravaPrefs
import com.velocoach.app.util.GpxImporter
import com.velocoach.app.util.PointsJson
import com.velocoach.app.util.PolylineDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class InsightsViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as VeloCoachApp).repository
    private val stravaPrefs = StravaPrefs(application)
    private val stravaClient = StravaClient(stravaPrefs)

    val activities: StateFlow<List<ActivityEntity>> = repo.observeActivities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val profile: StateFlow<AthleteProfileEntity?> = repo.observeProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Statut d'entraînement recalculé à chaque changement d'activités. */
    val status: StateFlow<TrainingStatus> = activities.map { acts ->
        val daily = acts.groupBy { ActivityFormat.epochDay(it.startTime) }
            .mapValues { (_, dayActivities) -> dayActivities.sumOf { activity -> activity.tss } }
        TrainingMath.computeStatus(daily)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrainingMath.computeStatus(emptyMap()))

    val suggestions: StateFlow<List<WorkoutSuggester.Suggestion>> = combine(status, profile) { st, prof ->
        WorkoutSuggester.suggest(st, prof?.goal ?: "FITNESS")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ——— État Strava / import ————————————————————————————————————————

    private val _stravaState = MutableStateFlow(
        StravaUiState(
            isConfigured = stravaPrefs.isConfigured,
            isConnected = stravaPrefs.isConnected
        )
    )
    val stravaState: StateFlow<StravaUiState> = _stravaState.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        // Consomme le code OAuth renvoyé par le navigateur après autorisation.
        viewModelScope.launch {
            OAuthCallback.code.collect { code ->
                if (code != null) {
                    OAuthCallback.code.value = null
                    handleOAuthCode(code)
                }
            }
        }
    }

    fun dismissMessage() {
        _message.value = null
    }

    fun saveStravaCredentials(clientId: String, clientSecret: String) {
        stravaPrefs.clientId = clientId
        stravaPrefs.clientSecret = clientSecret
        _stravaState.value = _stravaState.value.copy(
            isConfigured = stravaPrefs.isConfigured,
            isConnected = stravaPrefs.isConnected
        )
    }

    fun stravaAuthorizeUrl(): String = stravaClient.authorizeUrl()

    fun disconnectStrava() {
        stravaPrefs.disconnect()
        _stravaState.value = StravaUiState(
            isConfigured = stravaPrefs.isConfigured,
            isConnected = false
        )
    }

    private suspend fun handleOAuthCode(code: String) {
        _stravaState.value = _stravaState.value.copy(busy = true)
        try {
            withContext(Dispatchers.IO) {
                stravaClient.exchangeToken(code)
            }
            _stravaState.value = StravaUiState(
                isConfigured = true,
                isConnected = true
            )
            _message.value = "Strava connecté ! Synchronisation des activités…"
            syncStrava()
        } catch (e: Exception) {
            _stravaState.value = _stravaState.value.copy(busy = false)
            _message.value = "Échec de connexion Strava : ${e.message}"
        }
    }

    /** Récupère les dernières activités vélo Strava et les enregistre localement. */
    fun syncStrava() {
        if (!stravaPrefs.isConnected) return
        _stravaState.value = _stravaState.value.copy(busy = true)
        viewModelScope.launch {
            try {
                val remote = withContext(Dispatchers.IO) {
                    stravaClient.fetchActivities()
                }
                val ftp = profile.value?.ftpWatts ?: 0
                val existing = repo.getAllActivitiesOnce().map { it.externalId }.toSet()
                val newActivities = remote
                    .filter { it.externalId !in existing }
                    .map { act ->
                        ActivityEntity(
                            source = "STRAVA",
                            externalId = act.externalId,
                            name = act.name,
                            startTime = act.startTime,
                            durationSeconds = act.durationSeconds,
                            distanceMeters = act.distanceMeters,
                            averagePowerWatts = act.averageWatts,
                            averageHeartRate = act.averageHeartRate,
                            tss = TrainingMath.estimateTss(
                                act.durationSeconds, act.averageWatts, ftp
                            ),
                            pointsJson = PointsJson.encode(
                                PolylineDecoder.decode(act.summaryPolyline)
                            )
                        )
                    }
                repo.saveActivities(newActivities)
                _stravaState.value = _stravaState.value.copy(busy = false)
                _message.value =
                    if (newActivities.isEmpty()) "Strava déjà à jour."
                    else "${newActivities.size} activité(s) importée(s) depuis Strava."
            } catch (e: Exception) {
                _stravaState.value = _stravaState.value.copy(busy = false)
                _message.value = "Erreur de synchronisation : ${e.message}"
            }
        }
    }

    /** Import d'un fichier .gpx (export Garmin Connect, Strava, etc.). */
    fun importGpx(uri: Uri) {
        viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val parsed = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { GpxImporter.parse(it) }
                }
                if (parsed == null) {
                    _message.value = "Impossible de lire ce fichier."
                    return@launch
                }
                val ftp = profile.value?.ftpWatts ?: 0
                val externalId = "gpx-" + (parsed.startTime ?: System.currentTimeMillis())
                val existing = repo.getAllActivitiesOnce().map { it.externalId }.toSet()
                if (externalId in existing) {
                    _message.value = "Cette activité a déjà été importée."
                    return@launch
                }
                val activity = ActivityEntity(
                    source = "GARMIN",
                    externalId = externalId,
                    name = parsed.name,
                    startTime = parsed.startTime ?: System.currentTimeMillis(),
                    durationSeconds = parsed.durationSeconds,
                    distanceMeters = parsed.distanceMeters,
                    tss = TrainingMath.estimateTss(parsed.durationSeconds, 0, ftp),
                    pointsJson = PointsJson.encode(parsed.points.map { it.lat to it.lon })
                )
                repo.saveActivities(listOf(activity))
                _message.value = "« ${activity.name} » importée (${ActivityFormat.kilometers(activity.distanceMeters)})."
            } catch (e: Exception) {
                _message.value = "Erreur d'import : ${e.message}"
            }
        }
    }

    fun deleteActivity(id: Long) {
        viewModelScope.launch { repo.deleteActivity(id) }
    }

    /** Enregistre la séance suggérée et la place dans le planning. */
    fun addSuggestionToDay(suggestion: WorkoutSuggester.Suggestion, epochDay: Long) {
        viewModelScope.launch {
            val workout = WorkoutEntity(
                name = suggestion.title,
                description = suggestion.description
            )
            val blocks = suggestion.blocks.mapIndexed { index, block ->
                // Cible cardio équivalente (% FC max) pour rouler sans capteur de puissance.
                val (hrLow, hrHigh) = com.velocoach.app.domain.Sports.hrFromPercent(
                    com.velocoach.app.domain.Sports.RIDE, block.powerLow, block.powerHigh
                )
                WorkoutBlockEntity(
                    workoutId = 0,
                    orderIndex = index,
                    type = block.type,
                    durationSeconds = block.durationSeconds,
                    powerLow = block.powerLow,
                    powerHigh = block.powerHigh,
                    hrLow = hrLow,
                    hrHigh = hrHigh,
                    repetitions = block.repetitions,
                    recoverySeconds = block.recoverySeconds,
                    label = block.label
                )
            }
            val workoutId = repo.saveWorkout(workout, blocks)
            repo.assignToDay(epochDay, workoutId)
            _message.value = "« ${suggestion.title} » ajoutée au planning."
        }
    }
}

data class StravaUiState(
    val isConfigured: Boolean = false,
    val isConnected: Boolean = false,
    val busy: Boolean = false
)
