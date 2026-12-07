package com.velocoach.app.domain

import java.time.LocalDate

/**
 * Générateur de semaine structurée :
 * - lundi → vendredi : deux séances de 15 km par jour (matin / soir),
 *   avec deux jours d'intensité dans la semaine,
 * - samedi : sortie longue OU séance home trainer (au choix),
 * - dimanche : repos (place libre pour muscu ou course).
 */
object WeeklyPlanner {

    enum class WeekendMode { LONG_RIDE, HOME_TRAINER }

    data class PlannedSession(
        val epochDay: Long,
        val template: WorkoutTemplates.Template
    )

    fun generate(weekStartEpochDay: Long, mode: WeekendMode): List<PlannedSession> {
        val monday = LocalDate.ofEpochDay(weekStartEpochDay)
        fun day(offsetDays: Int): Long = monday.plusDays(offsetDays.toLong()).toEpochDay()

        val weekday = listOf(
            // offsetJour, séance du matin, séance du soir
            Triple(0, "Vélo de base — 32 min (15 km)", "Spin de récupération — 32 min (15 km)"),
            Triple(1, "Fractionné court — 32 min (15 km)", "Vélo de base — 32 min (15 km)"),
            Triple(2, "Endurance progressive — 35 min (15 km)", "Vélo de base — 32 min (15 km)"),
            Triple(3, "Tempo soutenu — 35 min (15 km)", "Spin de récupération — 32 min (15 km)"),
            Triple(4, "Vélo de base — 32 min (15 km)", "Endurance progressive — 35 min (15 km)")
        )

        val cycling = WorkoutTemplates.cycling()
        val weekendTemplate = when (mode) {
            WeekendMode.LONG_RIDE ->
                cycling.first { it.name.startsWith("Sortie longue") }
            WeekendMode.HOME_TRAINER ->
                cycling.first { it.name.startsWith("Home trainer") }
        }

        val sessions = mutableListOf<PlannedSession>()
        weekday.forEach { (offset, morning, evening) ->
            sessions += PlannedSession(day(offset), cycling.first { it.name == morning })
            sessions += PlannedSession(day(offset), cycling.first { it.name == evening })
        }
        sessions += PlannedSession(day(5), weekendTemplate)
        // Dimanche : repos — l'utilisateur peut y ajouter muscu ou course depuis la bibliothèque.
        return sessions
    }
}
