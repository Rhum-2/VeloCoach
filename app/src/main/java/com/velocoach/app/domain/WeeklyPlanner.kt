package com.velocoach.app.domain

import java.time.LocalDate

/**
 * Générateur de semaine structurée, piloté par l'état de forme (skill
 * « coach-entrainement ») :
 * - lundi → vendredi : deux séances de 15 km par jour (matin / soir),
 * - samedi : sortie longue OU séance home trainer (au choix),
 * - dimanche : repos (place libre pour muscu ou course).
 *
 * Le nombre de séances de qualité dépend de la forme du moment :
 * - FATIGUED  → semaine d'allègement : aucune intensité, tout en endurance douce,
 * - LOADED    → semaine foncier : une seule séance de qualité,
 * - FRESH     → semaine développement : deux séances de qualité (mardi + jeudi),
 * - VERY_FRESH→ semaine affûtage : intensité renforcée (seuil le jeudi),
 * - BEGINNER  → semaine découverte : tout en endurance, progressivité douce.
 *
 * Rappels du coach (skill) : ~70-80 % du volume en endurance fondamentale,
 * 1 à 2 séances de qualité par semaine maximum, au moins 1 jour de repos
 * complet, +10 % de volume maximum d'une semaine sur l'autre.
 */
object WeeklyPlanner {

    enum class WeekendMode { LONG_RIDE, HOME_TRAINER }

    /** Type de semaine choisi selon la forme, au sens de la skill coach-entrainement. */
    enum class WeekType(val label: String, val coachNote: String) {
        DECOUVERTE(
            "Semaine découverte",
            "Pas encore assez de données pour évaluer ta forme : semaine tout en " +
                "endurance douce pour construire la base sans te sous-charger."
        ),
        ALLEGEMENT(
            "Semaine d'allègement",
            "Forme négative : tu portes trop de fatigue. On retire toutes les " +
                "intensités, tout se fait en endurance fondamentale (Z2). Le volume " +
                "est conservé mais l'intensité tombe à zéro : la forme va remonter."
        ),
        FONCIER(
            "Semaine foncier",
            "Sous charge : une seule séance de qualité cette semaine (jeudi), tout " +
                "le reste en endurance fondamentale. Objectif : absorber la charge " +
                "sans creuser la fatigue."
        ),
        DEVELOPPEMENT(
            "Semaine développement",
            "Bonne forme : deux séances de qualité (mardi et jeudi), le reste en " +
                "endurance fondamentale (~75 % du volume hebdo)."
        ),
        AFFUTAGE(
            "Semaine affûtage",
            "Très frais : on garde deux séances de qualité et on renforce celle de " +
                "jeudi (travail au seuil). Le bon moment pour chercher la performance."
        )
    }

    /** Type de semaine recommandé selon la forme (CTL/ATL). */
    fun weekTypeFor(shape: Shape): WeekType = when (shape) {
        Shape.BEGINNER -> WeekType.DECOUVERTE
        Shape.FATIGUED -> WeekType.ALLEGEMENT
        Shape.LOADED -> WeekType.FONCIER
        Shape.FRESH -> WeekType.DEVELOPPEMENT
        Shape.VERY_FRESH -> WeekType.AFFUTAGE
    }

    data class PlannedSession(
        val epochDay: Long,
        val template: WorkoutTemplates.Template
    )

    data class WeekPlan(
        val sessions: List<PlannedSession>,
        val weekType: WeekType
    )

    /** Jour de la semaine (0 = lundi) : (offset, nom des templates matin/soir) */
    private data class DayPlan(val offset: Int, val morning: String, val evening: String)

    fun generate(weekStartEpochDay: Long, mode: WeekendMode, shape: Shape = Shape.FRESH): WeekPlan {
        val weekType = weekTypeFor(shape)
        val monday = LocalDate.ofEpochDay(weekStartEpochDay)
        fun day(offsetDays: Int): Long = monday.plusDays(offsetDays.toLong()).toEpochDay()

        // Templates par type de semaine — le volume reste 2 × 15 km / jour,
        // seule l'intensité est modulée par le coach.
        val weekday: List<DayPlan> = when (weekType) {
            WeekType.ALLEGEMENT -> listOf(
                DayPlan(0, "Vélo de base — 32 min (15 km)", "Spin de récupération — 32 min (15 km)"),
                DayPlan(1, "Spin de récupération — 32 min (15 km)", "Vélo de base — 32 min (15 km)"),
                DayPlan(2, "Vélo de base — 32 min (15 km)", "Vélo de base — 32 min (15 km)"),
                DayPlan(3, "Spin de récupération — 32 min (15 km)", "Vélo de base — 32 min (15 km)"),
                DayPlan(4, "Vélo de base — 32 min (15 km)", "Spin de récupération — 32 min (15 km)")
            )
            WeekType.FONCIER -> listOf(
                DayPlan(0, "Vélo de base — 32 min (15 km)", "Spin de récupération — 32 min (15 km)"),
                DayPlan(1, "Endurance progressive — 35 min (15 km)", "Vélo de base — 32 min (15 km)"),
                DayPlan(2, "Vélo de base — 32 min (15 km)", "Vélo de base — 32 min (15 km)"),
                DayPlan(3, "Tempo soutenu — 35 min (15 km)", "Spin de récupération — 32 min (15 km)"),
                DayPlan(4, "Vélo de base — 32 min (15 km)", "Endurance progressive — 35 min (15 km)")
            )
            WeekType.AFFUTAGE -> listOf(
                DayPlan(0, "Vélo de base — 32 min (15 km)", "Spin de récupération — 32 min (15 km)"),
                DayPlan(1, "Fractionné court — 32 min (15 km)", "Vélo de base — 32 min (15 km)"),
                DayPlan(2, "Vélo de base — 32 min (15 km)", "Vélo de base — 32 min (15 km)"),
                DayPlan(3, "Seuil — 32 min (15 km)", "Spin de récupération — 32 min (15 km)"),
                DayPlan(4, "Vélo de base — 32 min (15 km)", "Endurance progressive — 35 min (15 km)")
            )
            WeekType.DECOUVERTE -> listOf(
                DayPlan(0, "Vélo de base — 32 min (15 km)", "Spin de récupération — 32 min (15 km)"),
                DayPlan(1, "Endurance progressive — 35 min (15 km)", "Vélo de base — 32 min (15 km)"),
                DayPlan(2, "Vélo de base — 32 min (15 km)", "Vélo de base — 32 min (15 km)"),
                DayPlan(3, "Endurance progressive — 35 min (15 km)", "Spin de récupération — 32 min (15 km)"),
                DayPlan(4, "Vélo de base — 32 min (15 km)", "Vélo de base — 32 min (15 km)")
            )
            // DEVELOPPEMENT : le plan de référence (2 jours de qualité).
            WeekType.DEVELOPPEMENT -> listOf(
                DayPlan(0, "Vélo de base — 32 min (15 km)", "Spin de récupération — 32 min (15 km)"),
                DayPlan(1, "Fractionné court — 32 min (15 km)", "Vélo de base — 32 min (15 km)"),
                DayPlan(2, "Endurance progressive — 35 min (15 km)", "Vélo de base — 32 min (15 km)"),
                DayPlan(3, "Tempo soutenu — 35 min (15 km)", "Spin de récupération — 32 min (15 km)"),
                DayPlan(4, "Vélo de base — 32 min (15 km)", "Endurance progressive — 35 min (15 km)")
            )
        }

        val cycling = WorkoutTemplates.cycling()
        val weekendTemplate = when (mode) {
            WeekendMode.LONG_RIDE ->
                cycling.first { it.name.startsWith("Sortie longue") }
            WeekendMode.HOME_TRAINER ->
                cycling.first { it.name.startsWith("Home trainer") }
        }

        val sessions = mutableListOf<PlannedSession>()
        weekday.forEach { plan ->
            sessions += PlannedSession(day(plan.offset), cycling.first { it.name == plan.morning })
            sessions += PlannedSession(day(plan.offset), cycling.first { it.name == plan.evening })
        }
        sessions += PlannedSession(day(5), weekendTemplate)
        // Dimanche : repos — l'utilisateur peut y ajouter muscu ou course depuis la bibliothèque.
        return WeekPlan(sessions, weekType)
    }
}
