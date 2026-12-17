package com.velocoach.app.ui.plan

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.velocoach.app.VeloCoachApp
import com.velocoach.app.data.AthleteProfileEntity
import com.velocoach.app.data.RaceGoalEntity
import com.velocoach.app.data.WorkoutWithBlocks
import com.velocoach.app.domain.ActivityFormat
import com.velocoach.app.domain.TrainingMath
import com.velocoach.app.domain.TrainingStatus
import com.velocoach.app.domain.WeeklyPlanner
import com.velocoach.app.domain.Weeks
import com.velocoach.app.garmin.GarminClient
import com.velocoach.app.garmin.GarminPrefs
import com.velocoach.app.garmin.GarminWorkoutBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** État de la synchronisation de la semaine vers le calendrier Garmin Connect. */
sealed interface GarminSyncState {
    /** Aucune synchronisation en cours. */
    data object Idle : GarminSyncState

    /** Séances créées et planifiées (done/total). */
    data class InProgress(val done: Int, val total: Int) : GarminSyncState

    /** Terminé : count séances ajoutées au calendrier Garmin. */
    data class Success(val count: Int) : GarminSyncState

    /** Échec (connexion, refus Garmin...). */
    data class Error(val message: String) : GarminSyncState
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlanViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as VeloCoachApp).repository

    private val _weekStart = MutableStateFlow(Weeks.currentWeekStart())
    val weekStart: StateFlow<Long> = _weekStart.asStateFlow()

    /** Plusieurs séances possibles par jour (matin/soir, sports différents). */
    val plan: StateFlow<Map<Long, List<WorkoutWithBlocks>>> = _weekStart
        .flatMapLatest { start -> repo.observePlanBetween(start, start + 6) }
        .map { entries ->
            entries
                .filter { it.workout != null }
                .groupBy({ it.entry.epochDay }, { it.workout!! })
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val workouts: StateFlow<List<WorkoutWithBlocks>> = repo.observeWorkouts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** État de forme (CTL/ATL/TSS) recalculé à chaque import d'activité. */
    val trainingStatus: StateFlow<TrainingStatus> = repo.observeActivities()
        .map { acts ->
            val daily = acts.groupBy { ActivityFormat.epochDay(it.startTime) }
                .mapValues { (_, dayActivities) -> dayActivities.sumOf { it.tss } }
            TrainingMath.computeStatus(daily)
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            TrainingMath.computeStatus(emptyMap())
        )

    private val _generating = MutableStateFlow(false)
    val generating: StateFlow<Boolean> = _generating.asStateFlow()

    // ———— Calendrier défilable sur 4 semaines ————

    private val _calendarStart = MutableStateFlow(Weeks.currentWeekStart())
    val calendarStart: StateFlow<Long> = _calendarStart.asStateFlow()

    /** Décale la fenêtre du calendrier de [weeks] semaines (négatif = passé). */
    fun shiftCalendar(weeks: Int) {
        _calendarStart.value += weeks * 7
    }

    /** Recentre le calendrier sur la semaine courante. */
    fun resetCalendar() {
        _calendarStart.value = Weeks.currentWeekStart()
    }

    /** Séances des 4 semaines affichées dans le calendrier. */
    val calendarPlan: StateFlow<Map<Long, List<WorkoutWithBlocks>>> = _calendarStart
        .flatMapLatest { start -> repo.observePlanBetween(start, start + 27) }
        .map { entries ->
            entries
                .filter { it.workout != null }
                .groupBy({ it.entry.epochDay }, { it.workout!! })
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Profil (FTP / FC max) pour convertir les cibles en watts / bpm. */
    val profile: StateFlow<AthleteProfileEntity?> = repo.observeProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Objectifs de course (plusieurs possibles dans l'année). */
    val raceGoals: StateFlow<List<RaceGoalEntity>> = repo.observeRaceGoals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Objectif sélectionné manuellement pour l'affichage du plan (ou null). */
    private val selectedGoalId = MutableStateFlow<Long?>(null)

    fun selectGoal(id: Long) {
        selectedGoalId.value = id
    }

    /**
     * Objectif actif du plan : celui sélectionné par l'utilisateur, sinon le
     * prochain objectif à venir, sinon le plus récent (course passée).
     */
    val raceGoal: StateFlow<RaceGoalEntity?> = combine(raceGoals, selectedGoalId) { goals, selected ->
        val today = LocalDate.now().toEpochDay()
        selected?.let { id -> goals.firstOrNull { it.id == id } }
            ?: goals.firstOrNull { it.raceDateEpochDay >= today }
            ?: goals.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _garminSync = MutableStateFlow<GarminSyncState>(GarminSyncState.Idle)
    val garminSync: StateFlow<GarminSyncState> = _garminSync.asStateFlow()

    /**
     * Crée chaque séance planifiée de la semaine affichée dans Garmin Connect
     * et la place dans le calendrier Garmin à sa date (API mobile Garmin).
     */
    fun syncWeekToGarmin() {
        viewModelScope.launch {
            val entries = plan.value.toSortedMap()
            val total = entries.values.sumOf { it.size }
            if (total == 0) {
                _garminSync.value =
                    GarminSyncState.Error("Aucune séance planifiée cette semaine.")
                return@launch
            }
            _garminSync.value = GarminSyncState.InProgress(0, total)
            try {
                val synced = withContext(Dispatchers.IO) {
                    val p = profile.value
                    val ftp = p?.ftpWatts ?: 0
                    val maxHr = p?.maxHeartRate ?: 0
                    val mode = p?.targetMode ?: "FTP"
                    val client = GarminClient(GarminPrefs(getApplication()))
                    var done = 0
                    for ((day, dayWorkouts) in entries) {
                        val date = LocalDate.ofEpochDay(day)
                            .format(DateTimeFormatter.ISO_LOCAL_DATE)
                        for (w in dayWorkouts) {
                            val json = GarminWorkoutBuilder.build(w, ftp, maxHr, mode)
                            val workoutId = client.createWorkout(json)
                            client.scheduleWorkout(workoutId, date)
                            done++
                            _garminSync.value = GarminSyncState.InProgress(done, total)
                        }
                    }
                    done
                }
                _garminSync.value = GarminSyncState.Success(synced)
            } catch (e: Exception) {
                _garminSync.value =
                    GarminSyncState.Error(e.message ?: "Synchronisation Garmin impossible")
            }
        }
    }

    fun resetGarminSync() {
        if (_garminSync.value !is GarminSyncState.InProgress) {
            _garminSync.value = GarminSyncState.Idle
        }
    }

    fun previousWeek() {
        _weekStart.value = _weekStart.value - 7
    }

    fun nextWeek() {
        _weekStart.value = _weekStart.value + 7
    }

    fun assign(epochDay: Long, workoutId: Long) {
        viewModelScope.launch { repo.assignToDay(epochDay, workoutId) }
    }

    /** Crée une séance depuis le catalogue et l'assigne directement au jour choisi. */
    fun createAndAssign(epochDay: Long, template: com.velocoach.app.domain.WorkoutTemplates.Template) {
        viewModelScope.launch {
            val workoutId = repo.createFromTemplate(template)
            repo.assignToDay(epochDay, workoutId)
        }
    }

    fun removeEntry(epochDay: Long, workoutId: Long) {
        viewModelScope.launch { repo.removeEntry(epochDay, workoutId) }
    }

    fun removeDay(epochDay: Long) {
        viewModelScope.launch { repo.removeFromDay(epochDay) }
    }

    /**
     * Génère la semaine :
     * - si un objectif de course daté est défini, la semaine suit le plan
     *   multi-semaines avant la course (périodisation foncier → vélocité →
     *   force → puissance → spécifique → affûtage), adapté à la fois à
     *   l'objectif (km, D+, allure/vitesse) et à la forme du moment ;
     * - sinon : semaine type 2 × 15 km / jour pilotée par la forme.
     * Les jours déjà remplis ne sont pas modifiés.
     */
    fun generateWeek(
        weekStartEpochDay: Long,
        mode: WeeklyPlanner.WeekendMode,
        targetMode: String = "FTP"
    ) {
        viewModelScope.launch {
            _generating.value = true
            // Mémorise le choix des cibles (% FTP ou % FC max) : il pilote
            // ensuite l'affichage, l'export .fit et la synchro Garmin.
            repo.saveTargetMode(targetMode)
            // Le coach choisit le type de semaine selon la forme du moment
            // (allègement si fatigué, développement si en forme, etc.).
            val shape = trainingStatus.value.shape
            val filledDays = plan.value.keys
            val goal = raceGoal.value
            val sessions = if (goal != null && goal.raceDateEpochDay > 0) {
                com.velocoach.app.domain.RacePlanGenerator.generateWeek(
                    com.velocoach.app.domain.RacePlanGenerator.inputOf(goal),
                    weekStartEpochDay, shape, mode
                ).sessions
            } else {
                WeeklyPlanner.generate(weekStartEpochDay, mode, shape).sessions
            }
            sessions.forEach { session ->
                // Ne remplit que les jours encore vides, pour ne pas écraser le planning existant.
                if (session.epochDay !in filledDays) {
                    val workoutId = repo.createFromTemplate(session.template)
                    repo.assignToDay(session.epochDay, workoutId)
                }
            }
            _generating.value = false
        }
    }
}
