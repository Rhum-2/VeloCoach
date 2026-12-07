package com.velocoach.app.ui.plan

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.velocoach.app.VeloCoachApp
import com.velocoach.app.data.WorkoutWithBlocks
import com.velocoach.app.domain.WeeklyPlanner
import com.velocoach.app.domain.Weeks
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

    private val _generating = MutableStateFlow(false)
    val generating: StateFlow<Boolean> = _generating.asStateFlow()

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
     * Génère la semaine type : 2 × 15 km par jour du lundi au vendredi
     * (dont 2 jours d'intensité), sortie longue ou home trainer le samedi,
     * repos le dimanche. Les jours déjà remplis ne sont pas modifiés.
     */
    fun generateWeek(weekStartEpochDay: Long, mode: WeeklyPlanner.WeekendMode) {
        viewModelScope.launch {
            _generating.value = true
            val filledDays = plan.value.keys
            WeeklyPlanner.generate(weekStartEpochDay, mode).forEach { session ->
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
