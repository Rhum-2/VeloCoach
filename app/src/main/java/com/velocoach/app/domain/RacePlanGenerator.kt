package com.velocoach.app.domain

import com.velocoach.app.data.BlockType
import java.time.LocalDate

/**
 * Plan d'entraînement multi-semaines avant une course / un objectif daté
 * (style Kiprun Pacer), construit d'après les modèles L'Étape du Tour (FFC) :
 *
 * - Périodisation par cycles : FONCIER (construire la base) → VÉLOCITÉ
 *   (cadence 90-100 tr/min, efforts 10-20 min cumulés) → FORCE (gros braquet,
 *   cadence < 60 tr/min) → PUISSANCE (8/6/4 min r = 8/6/4) → SPÉCIFIQUE
 *   (allure course + bosses) → AFFÛTAGE (volume -50 %, intensité maintenue).
 * - Semaine d'allègement toutes les 4 semaines (volume -30 %).
 * - Spécificité objectif : la sortie longue progresse vers la durée estimée
 *   de la course (distance ÷ vitesse cible), des séances « bosses » apparaissent
 *   quand le D+ est élevé, et une séance « allure cible » quand une vitesse /
 *   allure moyenne est renseignée.
 * - Adaptation à la forme (CTL/ATL) : chaque semaine croise la phase du plan
 *   avec le type de semaine du coach adaptatif. Si la forme est négative
 *   (FATIGUED), la semaine est allégée même si le plan prévoit de l'intensité ;
 *   le volume est conservé mais les qualités tombent à zéro (skill : « écoute
 *   du corps — en cas de grosse fatigue, l'entraînement peut être reporté »).
 *
 * Structure de semaine conservée (2 × 15 km en semaine, grosse séance samedi,
 * dimanche libre) : mardi = qualité 1, jeudi = qualité 2 (bosses ou allure
 * cible), samedi = sortie longue progressive. Le jour de course, s'il tombe
 * dans la semaine, reçoit une séance « Jour J ».
 */
object RacePlanGenerator {

    /** Objectif de course utilisé par le générateur (découplé de la base). */
    data class RaceInput(
        val name: String,
        val raceEpochDay: Long,
        val distanceKm: Int,
        val dPlusM: Int,
        val targetSpeedKmh: Double,
        val targetPaceSecPerKm: Int,
        val sport: String
    )

    fun inputOf(goal: com.velocoach.app.data.RaceGoalEntity) = RaceInput(
        name = goal.name.ifBlank { "Course" },
        raceEpochDay = goal.raceDateEpochDay,
        distanceKm = goal.distanceKm,
        dPlusM = goal.dPlusM,
        targetSpeedKmh = goal.targetSpeedKmh,
        targetPaceSecPerKm = goal.targetPaceSecPerKm,
        sport = goal.sport
    )

    /** Phase de périodisation (calquée sur les plans L'Étape du Tour). */
    enum class Phase(val label: String, val focus: String) {
        FONCIER(
            "Foncier",
            "Construire la base aérobie : volume en endurance fondamentale, " +
                "peu d'intensité. C'est le capital qui portera toute la saison."
        ),
        VELOCITE(
            "Vélocité",
            "Retrouver de la souplesse : cadence 90-100 tr/min, efforts courts " +
                "et fréquent, premières bosses."
        ),
        FORCE(
            "Force",
            "Développer la force spécifique : gros braquet, cadence sous " +
                "60 tr/min, bosses à allure contrôlée."
        ),
        PUISSANCE(
            "Puissance",
            "Remonter la puissance : efforts de 8, 6 puis 4 min à 95-105 % FTP, " +
                "récupération égale au temps d'effort."
        ),
        SPECIFIQUE(
            "Spécifique",
            "Semaines les plus exigeantes : le volume baisse légèrement, " +
                "l'intensité monte. Allure course et bosses à allure soutenue."
        ),
        AFFUTAGE(
            "Affûtage",
            "Volume réduit (-40 à -50 %), intensité courte maintenue : on arrive " +
                "frais et affûté le jour de la course."
        )
    }

    /** Vue d'une semaine du plan, pour l'affichage du calendrier d'objectif. */
    data class WeekOverview(
        val startEpochDay: Long,
        val phase: Phase,
        val weeksToRace: Int,
        val isRaceWeek: Boolean,
        val note: String
    )

    data class RaceWeekPlan(
        val sessions: List<WeeklyPlanner.PlannedSession>,
        val weekType: WeeklyPlanner.WeekType,
        val phase: Phase,
        val weeksToRace: Int,
        val isRaceWeek: Boolean,
        val coachNote: String
    )

    // ———— Repères temporels ————————————————————————————————————————————

    private fun mondayOf(epochDay: Long): Long {
        val date = LocalDate.ofEpochDay(epochDay)
        // DayOfWeek : MONDAY = 1 ... SUNDAY = 7
        return date.minusDays((date.dayOfWeek.value - 1).toLong()).toEpochDay()
    }

    fun weeksToRace(input: RaceInput, weekStartEpochDay: Long): Int {
        val raceMonday = mondayOf(input.raceEpochDay)
        val weekMonday = mondayOf(weekStartEpochDay)
        return ((raceMonday - weekMonday) / 7).toInt()
    }

    fun phaseFor(input: RaceInput, weekStartEpochDay: Long): Pair<Phase, Int> {
        val wtr = weeksToRace(input, weekStartEpochDay)
        return when {
            wtr <= 0 -> Phase.AFFUTAGE to wtr
            wtr <= 2 -> Phase.AFFUTAGE to wtr
            wtr <= 4 -> Phase.SPECIFIQUE to wtr
            wtr <= 6 -> Phase.PUISSANCE to wtr
            wtr <= 8 -> Phase.FORCE to wtr
            wtr <= 10 -> Phase.VELOCITE to wtr
            else -> Phase.FONCIER to wtr
        }
    }

    // ———— Spécificité objectif ————————————————————————————————————————

    /** Durée estimée de la course (s) : distance ÷ vitesse cible. */
    fun raceDurationSeconds(input: RaceInput): Long {
        if (input.distanceKm <= 0) return 0L
        return if (input.sport == Sports.RUN) {
            val pace = if (input.targetPaceSecPerKm > 0) input.targetPaceSecPerKm else 360
            input.distanceKm.toLong() * pace
        } else {
            val speed = if (input.targetSpeedKmh > 5.0) input.targetSpeedKmh else 26.0
            (input.distanceKm / speed * 3600).toLong()
        }
    }

    /** D+ par km : au-delà de 12 m/km, l'objectif est « montagneux ». */
    private fun isHilly(input: RaceInput): Boolean =
        input.distanceKm > 0 && input.dPlusM > 0 && input.dPlusM / input.distanceKm >= 12

    /** Fraction du volume de course atteinte par la sortie longue, par phase. */
    private fun longRideFactor(phase: Phase): Double = when (phase) {
        Phase.FONCIER -> 0.45
        Phase.VELOCITE -> 0.55
        Phase.FORCE -> 0.65
        Phase.PUISSANCE -> 0.75
        Phase.SPECIFIQUE -> 0.85
        Phase.AFFUTAGE -> 0.35
    }

    private fun formatDuration(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        return if (m == 0L) "${h}h" else "${h}h${m.toString().padStart(2, '0')}"
    }

    // ———— Génération d'une semaine ————————————————————————————————————

    fun generateWeek(
        input: RaceInput,
        weekStartEpochDay: Long,
        shape: Shape,
        mode: WeeklyPlanner.WeekendMode
    ): RaceWeekPlan {
        val (phase, wtr) = phaseFor(input, weekStartEpochDay)
        val monday = mondayOf(weekStartEpochDay)
        fun day(offset: Int): Long = monday + offset

        // Allègement planifié toutes les 4 semaines (jamais en affûtage).
        val plannedEase = wtr > 0 && wtr % 4 == 0 && phase != Phase.AFFUTAGE

        // Croisement phase × forme : la forme du moment prime sur le plan.
        val effectiveType = WeeklyPlanner.weekTypeFor(shape)
        val noQuality = shape == Shape.FATIGUED || shape == Shape.BEGINNER ||
            (shape == Shape.LOADED && phase != Phase.AFFUTAGE)
        val volumeFactor = when {
            shape == Shape.FATIGUED -> 0.70
            plannedEase -> 0.70
            phase == Phase.AFFUTAGE -> 0.55
            else -> 1.0
        }

        val cycling = WorkoutTemplates.cycling()
        fun base() = cycling.first { it.name.startsWith("Vélo de base") }
        fun spin() = cycling.first { it.name.startsWith("Spin de récupération") }

        val goalLabel = buildString {
            append(input.name)
            if (input.distanceKm > 0) append(" — ${input.distanceKm} km")
            if (input.dPlusM > 0) append(" / ${input.dPlusM} m D+")
            if (input.sport == Sports.RIDE && input.targetSpeedKmh > 5.0) {
                append(" (vitesse cible ${trimEndNumbers(input.targetSpeedKmh)} km/h)")
            }
            if (input.sport == Sports.RUN && input.targetPaceSecPerKm > 0) {
                append(" (allure cible ${formatPace(input.targetPaceSecPerKm)}/km)")
            }
        }

        val hilly = isHilly(input)
        val raceSec = raceDurationSeconds(input)
        val longSeconds = if (raceSec > 0) {
            val upper = if (phase == Phase.AFFUTAGE) raceSec else raceSec * 9 / 10
            (raceSec * longRideFactor(phase) * volumeFactor)
                .toLong()
                .coerceAtLeast(2700L)
                .coerceAtMost(upper)
        } else 5400L

        // ———— Qualités de la phase (remplacées par de l'endurance si fatigue) ————
        val quality1 = if (noQuality) null else phaseQuality1(input, phase, wtr, goalLabel, hilly)
        val quality2 = if (noQuality) null else phaseQuality2(input, phase, wtr, goalLabel, hilly)

        // ———— Sortie longue progressive ————
        val longRide = longRideTemplate(input, phase, longSeconds, mode, goalLabel)

        // ———— Jour J ————
        val raceDayOffset = if (input.raceEpochDay in monday..(monday + 6)) {
            (input.raceEpochDay - monday).toInt()
        } else -1

        // Structure de semaine : on ne remplit pas tous les slots 2 × 15 km.
        // Lundi : vélo + muscu (midi) · Mardi/Jeudi : qualités · Mercredi :
        // footing (midi) · Vendredi : double · Samedi : sortie longue ·
        // Dimanche : repos.
        val sessions = mutableListOf<WeeklyPlanner.PlannedSession>()
        val weekdayCycling = listOf(base(), spin(), base(), spin(), base())
        // Lundi : vélo de base + renforcement musculaire lié à l'objectif (midi).
        sessions += WeeklyPlanner.PlannedSession(day(0), weekdayCycling[0])
        sessions += WeeklyPlanner.PlannedSession(day(0), renfoFor(input, phase, shape))
        quality1?.let {
            sessions += WeeklyPlanner.PlannedSession(day(1), it)
        } ?: run {
            sessions += WeeklyPlanner.PlannedSession(day(1), weekdayCycling[1])
            sessions += WeeklyPlanner.PlannedSession(day(1), base())
        }
        // Mercredi : footing le midi (cross-training, complément aérobie sans
        // fatigue spécifique) — remplacé par du vélo doux en affûtage.
        if (phase == Phase.AFFUTAGE) {
            sessions += WeeklyPlanner.PlannedSession(day(2), base())
        } else {
            sessions += WeeklyPlanner.PlannedSession(day(2), runCrossTraining(goalLabel))
            sessions += WeeklyPlanner.PlannedSession(day(2), spin())
        }
        quality2?.let {
            sessions += WeeklyPlanner.PlannedSession(day(3), it)
        } ?: run {
            sessions += WeeklyPlanner.PlannedSession(day(3), weekdayCycling[3])
            sessions += WeeklyPlanner.PlannedSession(day(3), spin())
        }
        sessions += WeeklyPlanner.PlannedSession(day(4), base())
        sessions += WeeklyPlanner.PlannedSession(day(4), spin())

        // Samedi : sortie longue progressive — sauf si la course tombe le samedi.
        if (raceDayOffset != 5) {
            sessions += WeeklyPlanner.PlannedSession(day(5), longRide)
        }
        // Dimanche : repos (ou course / muscu ajoutées par l'utilisateur).

        // Jour J : séance dédiée à la course.
        if (raceDayOffset >= 0) {
            sessions += WeeklyPlanner.PlannedSession(
                day(raceDayOffset),
                raceDayTemplate(input, goalLabel, raceSec)
            )
        }

        // ———— Note du coach : phase + allègement + forme ————
        val note = buildString {
            append("Phase ${phase.label} (J-${(wtr * 7).coerceAtLeast(0)}) : ${phase.focus}")
            append("\n\nStructure de la semaine : lundi vélo + muscu (midi), " +
                "mardi et jeudi qualités, mercredi footing (midi), vendredi double 15 km, " +
                "samedi sortie longue, dimanche repos. Tous les slots ne sont pas remplis : " +
                "l'équilibre vélo/course/muscu fait partie du plan.")
            if (plannedEase) {
                append("\n\nSemaine d'allègement planifiée : volume réduit de ~30 % " +
                    "pour assimiler les blocs précédents.")
            }
            when (shape) {
                Shape.FATIGUED -> append(
                    "\n\nForme négative : les intensités du plan sont remplacées par " +
                        "de l'endurance fondamentale cette semaine. Le plan reprendra " +
                        "quand la forme remontera — mieux vaut arriver fatigué en " +
                        "cours de plan que cassé au départ."
                )
                Shape.LOADED -> append(
                    "\n\nSous charge : une seule séance de qualité cette semaine " +
                        "(mardi), jeudi passe en endurance."
                )
                Shape.BEGINNER -> append(
                    "\n\nPas encore de données de forme : semaine d'endurance douce " +
                        "pour démarrer le plan sans te sous-charger."
                )
                else -> {}
            }
            if (raceDayOffset >= 0) {
                append("\n\nJour J : ${input.name}. Derniers conseils — matériel testé, " +
                    "échauffement progressif, allure objectif sur les premiers km, " +
                    "nutrition 60 g de glucides/heure au-delà de 2 h.")
            }
        }

        return RaceWeekPlan(
            sessions = sessions,
            weekType = effectiveType,
            phase = phase,
            weeksToRace = wtr,
            isRaceWeek = raceDayOffset >= 0,
            coachNote = note
        )
    }

    // ———— Séances complémentaires (cross-training + renforcement) ————

    /** Footing course à pied en complément d'un objectif vélo. */
    private fun runCrossTraining(goalLabel: String) = WorkoutTemplates.Template(
        Sports.RUN,
        "Footing complémentaire — 30 min",
        "Objectif : complément aérobie pour $goalLabel — du volume utile sans fatigue " +
            "musculaire spécifique vélo.\n\nFooting facile en aisance respiratoire.\n\n" +
            "Conseils du coach : allure 5:53-6:52/km, tu dois pouvoir parler en phrases " +
            "complètes. Si tes jambes sont lourdes des séances vélo, raccourcis en 20 min : " +
            "le rôle de cette séance est de faire du bien, jamais d'ajouter de la fatigue.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 50, 60),
            WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 1200, 60, 70),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 50, 60)
        )
    )

    /**
     * Renforcement musculaire de la semaine, lié à l'objectif et à la phase
     * (circuits inspirés du plan hivernal EDT) : lourd en phases foncier/force,
     * tronc en phases intensité, léger en affûtage ou quand la forme est négative.
     */
    private fun renfoFor(
        input: RaceInput,
        phase: Phase,
        shape: Shape
    ): WorkoutTemplates.Template {
        val catalogue = WorkoutTemplates.strength()
        fun pick(prefix: String) = catalogue.first { it.name.startsWith(prefix) }
        val isRun = input.sport == Sports.RUN
        return when {
            shape == Shape.FATIGUED || phase == Phase.AFFUTAGE ->
                pick("Corps entier — 20 min")
            phase == Phase.FONCIER || phase == Phase.VELOCITE ->
                if (isRun) pick("Un tronc solide") else pick("Circuit hiver")
            phase == Phase.FORCE ->
                if (isRun) pick("Impacts et atterrissages") else pick("Puissance membres inférieurs")
            phase == Phase.PUISSANCE ->
                if (isRun) pick("Puissance membres inférieurs") else pick("Un tronc solide")
            else -> pick("Un tronc solide") // SPÉCIFIQUE : gainage avant tout
        }
    }

    private fun trimEndNumbers(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString()
        else String.format(java.util.Locale.FRENCH, "%.1f", value)

    /** Allure en min:sec à partir de secondes/km. */
    fun formatPace(secPerKm: Int): String =
        "${secPerKm / 60}:${(secPerKm % 60).toString().padStart(2, '0')}"

    // ———— Séances de qualité par phase ————————————————————————————————

    private fun phaseQuality1(
        input: RaceInput,
        phase: Phase,
        wtr: Int,
        goalLabel: String,
        hilly: Boolean
    ): WorkoutTemplates.Template = if (input.sport == Sports.RUN) {
        when (phase) {
            Phase.FONCIER -> runEndurance(goalLabel)
            Phase.VELOCITE -> runFouilles(goalLabel)
            Phase.FORCE -> runCotes(goalLabel, reps = 6)
            Phase.PUISSANCE -> runVma(goalLabel)
            Phase.SPECIFIQUE -> runAllureCible(input, goalLabel)
            Phase.AFFUTAGE -> runAffutage(goalLabel)
        }
    } else {
        when (phase) {
            Phase.FONCIER -> enduranceProgressive(goalLabel)
            Phase.VELOCITE -> velocite(goalLabel)
            Phase.FORCE -> forceBraquet(goalLabel)
            Phase.PUISSANCE -> puissance(wtr, goalLabel)
            Phase.SPECIFIQUE -> allureCible(input, goalLabel)
            Phase.AFFUTAGE -> affutage(goalLabel)
        }
    }

    private fun phaseQuality2(
        input: RaceInput,
        phase: Phase,
        wtr: Int,
        goalLabel: String,
        hilly: Boolean
    ): WorkoutTemplates.Template? {
        if (input.sport == Sports.RUN) {
            return when (phase) {
                Phase.FONCIER -> runSeuil(goalLabel)
                Phase.VELOCITE -> if (hilly) runCotes(goalLabel, reps = 8) else runSeuil(goalLabel)
                Phase.FORCE -> runSeuil(goalLabel)
                Phase.PUISSANCE -> runAllureCible(input, goalLabel)
                Phase.SPECIFIQUE -> runSeuil(goalLabel)
                Phase.AFFUTAGE -> null
            }
        }
        return when (phase) {
            Phase.FONCIER -> sweetSpotIntro(goalLabel)
            Phase.VELOCITE -> if (hilly) bosse(input, goalLabel, cadenceHaute = true, reps = 3)
                else sweetSpotIntro(goalLabel)
            Phase.FORCE -> if (hilly) bosse(input, goalLabel, cadenceHaute = false, reps = 4)
                else seuil(goalLabel)
            Phase.PUISSANCE -> allureCible(input, goalLabel)
            Phase.SPECIFIQUE -> if (hilly) bosse(input, goalLabel, cadenceHaute = false, reps = 5)
                else puissance(wtr, goalLabel)
            Phase.AFFUTAGE -> null
        }
    }

    // ———— Variantes course à pied (objectif CAP) ————————————————

    private fun runEndurance(goalLabel: String) = WorkoutTemplates.Template(
        Sports.RUN,
        "Footing EF — 35 min (base)",
        "Objectif : construire la base aérobie du coureur vers $goalLabel.\n\n" +
            "Footing en aisance respiratoire totale.\n\nConseils du coach : " +
            "tu dois pouvoir parler en phrases complètes. En phase foncier, " +
            "ces footings font l'essentiel du volume : ne les rends jamais plus rapides.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 50, 60),
            WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 1500, 60, 70),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 50, 60)
        )
    )

    private fun runFouilles(goalLabel: String) = WorkoutTemplates.Template(
        Sports.RUN,
        "Foulées — 8 × 15 s",
        "Objectif : retrouver de la fréquence de foulée vers $goalLabel.\n\n" +
            "Huit accélérations progressives de 15 s sur terrain souple et plat.\n\n" +
            "Conseils du coach : récupération en marchant 45 s. Reste relâché — " +
            "c'est du travail de technique et de vitesse de jambe, pas du sprint.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 600, 50, 65),
            WorkoutSuggester.SuggestedBlock(
                BlockType.INTERVAL, 15, 100, 115, repetitions = 8, recoverySeconds = 45
            ),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 50, 60)
        )
    )

    private fun runCotes(goalLabel: String, reps: Int) = WorkoutTemplates.Template(
        Sports.RUN,
        "Côtes — $reps × 1 min",
        "Objectif : force spécifique du coureur vers $goalLabel.\n\n" +
            "$reps montées d'environ 1 min en côte, récupération en redescendant au calme.\n\n" +
            "Conseils du coach : appuis courts sous le bassin, regard loin. " +
            "L'allure monte mais la technique reste propre — si tu te tasses, " +
            "raccourcis la côte.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 600, 50, 65),
            WorkoutSuggester.SuggestedBlock(
                BlockType.INTERVAL, 60, 95, 110, repetitions = reps, recoverySeconds = 90
            ),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 50, 60)
        )
    )

    private fun runVma(goalLabel: String) = WorkoutTemplates.Template(
        Sports.RUN,
        "VMA — 6 × 2 min",
        "Objectif : remonter ta VMA pour $goalLabel.\n\n" +
            "Six blocs de 2 min à l'allure 3-5 km, récupération 2 min en trottinant.\n\n" +
            "Conseils du coach : allure régulière du premier au dernier bloc — " +
            "le dernier doit être aussi net que le premier. Jamais la veille de la sortie longue.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 600, 50, 65),
            WorkoutSuggester.SuggestedBlock(
                BlockType.INTERVAL, 120, 95, 105, repetitions = 6, recoverySeconds = 120
            ),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 50, 60)
        )
    )

    private fun runSeuil(goalLabel: String) = WorkoutTemplates.Template(
        Sports.RUN,
        "Seuil — 2 × 10 min",
        "Objectif : remonter le seuil du coureur pour $goalLabel.\n\n" +
            "Deux blocs de 10 min à l'allure semi-marathon, récupération 2 min en trottinant.\n\n" +
            "Conseils du coach : effort contrôlé — tu dois sentir que tu pourrais " +
            "tenir 5 min de plus à la fin de chaque bloc.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 600, 50, 65),
            WorkoutSuggester.SuggestedBlock(
                BlockType.INTERVAL, 600, 88, 92, repetitions = 2, recoverySeconds = 120
            ),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 50, 60)
        )
    )

    private fun runAllureCible(input: RaceInput, goalLabel: String) = WorkoutTemplates.Template(
        Sports.RUN,
        "Allure course — 3 × 10 min",
        "Objectif : ancrer l'allure de course pour $goalLabel.\n\n" +
            "Trois blocs de 10 min à l'allure objectif.\n\nConseils du coach : " +
            (if (input.targetPaceSecPerKm > 0) "allure cible ${formatPace(input.targetPaceSecPerKm)}/km — "
            else "allure course (85-92 %) — ") +
            "apprends à la sentir sans regarder la montre : respiration ample, " +
            "foulée relâchée, cadence stable.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 600, 50, 65),
            WorkoutSuggester.SuggestedBlock(
                BlockType.INTERVAL, 600, 85, 92, repetitions = 3, recoverySeconds = 150
            ),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 50, 60)
        )
    )

    private fun runAffutage(goalLabel: String) = WorkoutTemplates.Template(
        Sports.RUN,
        "Affûtage — dynamique",
        "Objectif : arriver frais et affûté pour $goalLabel.\n\n" +
            "Efforts courts à l'allure course dans un volume réduit.\n\n" +
            "Conseils du coach : plus rien de fatigant cette semaine — chaque sortie " +
            "doit se terminer avec l'envie d'en faire plus. Dors, hydrate, prépare ton matériel.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 600, 50, 60),
            WorkoutSuggester.SuggestedBlock(
                BlockType.INTERVAL, 60, 95, 105, repetitions = 6, recoverySeconds = 60
            ),
            WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 600, 60, 70),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 50, 60)
        )
    )

    private fun enduranceProgressive(goalLabel: String) = WorkoutTemplates.Template(
        Sports.RIDE,
        "Endurance progressive — 35 min (15 km)",
        "Objectif : construire la base du plan vers $goalLabel.\n\n" +
            "L'intensité monte par paliers en restant contrôlée.\n\n" +
            "Conseils du coach : chaque palier doit rester soutenable 10 min de plus. " +
            "En phase foncier, ces séances font 75 % du volume : ne les rends jamais plus dures.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 55),
            WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 600, 55, 65),
            WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 600, 65, 75),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
        )
    )

    private fun sweetSpotIntro(goalLabel: String) = WorkoutTemplates.Template(
        Sports.RIDE,
        "Sweet spot — 2 × 8 min (15 km)",
        "Objectif : introduire le travail de seuil sans fatigue excessive vers $goalLabel.\n\n" +
            "Deux blocs à 88-94 % FTP.\n\nConseils du coach : allure régulière, " +
            "tu dois pouvoir tenir 5 min de plus à la fin de chaque bloc. " +
            "Jamais la veille de la sortie longue.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 65),
            WorkoutSuggester.SuggestedBlock(
                BlockType.INTERVAL, 480, 88, 94, repetitions = 2, recoverySeconds = 240
            ),
            WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 300, 55, 65),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
        )
    )

    /** Vélocité : sur-spin, cadence 90-100 tr/min (plan EDT M-3). */
    private fun velocite(goalLabel: String) = WorkoutTemplates.Template(
        Sports.RIDE,
        "Vélocité — sur-spin (15 km)",
        "Objectif : retrouver de la souplesse de pédalage vers $goalLabel.\n\n" +
            "Efforts à haute cadence (90-100 tr/min), faible braquet.\n\n" +
            "Conseils du coach : reste assis, cadence maximale sans sauter sur la selle. " +
            "Si les hanches bougent, réduis la cadence. Le but est la fréquence, pas la puissance.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 60),
            WorkoutSuggester.SuggestedBlock(
                BlockType.INTERVAL, 60, 80, 90, repetitions = 6, recoverySeconds = 60
            ),
            WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 600, 60, 70),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
        )
    )

    /** Force : gros braquet, cadence < 60 tr/min (plan EDT M-2). */
    private fun forceBraquet(goalLabel: String) = WorkoutTemplates.Template(
        Sports.RIDE,
        "Force — gros braquet (15 km)",
        "Objectif : développer la force spécifique vers $goalLabel.\n\n" +
            "Efforts en braquet lourd, cadence sous 60 tr/min.\n\n" +
            "Conseils du coach : alterne assis et danseuse, dos plat et gainé. " +
            "Reste sous 75 % FTP : c'est la charge musculaire qui compte, pas le cardio. " +
            "Home trainer parfait pour contrôler la cadence.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 60),
            WorkoutSuggester.SuggestedBlock(
                BlockType.INTERVAL, 300, 65, 75, repetitions = 5, recoverySeconds = 120
            ),
            WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 420, 55, 65),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
        )
    )

    /** Puissance : 8/6/4 min à 95-105 % FTP (plan EDT M-1). */
    private fun puissance(wtr: Int, goalLabel: String): WorkoutTemplates.Template {
        // Progression EDT : 3×8 puis 3×6 puis 3×4 min à l'approche.
        val (mins, reps) = when {
            wtr >= 6 -> 8 to 3
            wtr >= 5 -> 6 to 4
            else -> 4 to 5
        }
        return WorkoutTemplates.Template(
            Sports.RIDE,
            "Puissance — $reps × $mins min (15 km)",
            "Objectif : remonter la puissance vers $goalLabel.\n\n" +
                "$reps × $mins min à 95-105 % FTP, récupération = temps d'effort.\n\n" +
                "Conseils du coach : allure régulière dès le premier bloc, " +
                "le dernier doit être aussi fort que le premier. " +
                "Récupération en moulinant, jamais à l'arrêt.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 65),
                WorkoutSuggester.SuggestedBlock(
                    BlockType.INTERVAL, mins * 60, 95, 105,
                    repetitions = reps, recoverySeconds = mins * 60
                ),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 240, 55, 65),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
            )
        )
    }

    /** Séance « allure/vitesse cible » : spécificité de l'objectif. */
    private fun allureCible(input: RaceInput, goalLabel: String): WorkoutTemplates.Template {
        val target = when {
            input.sport == Sports.RIDE && input.targetSpeedKmh > 5.0 ->
                "Vitesse moyenne cible : ${trimEndNumbers(input.targetSpeedKmh)} km/h."
            input.sport == Sports.RUN && input.targetPaceSecPerKm > 0 ->
                "Allure cible : ${formatPace(input.targetPaceSecPerKm)}/km."
            else -> "Intensité allure course : 85-92 % FTP, effort soutenu mais maîtrisé."
        }
        return WorkoutTemplates.Template(
            Sports.RIDE,
            "Allure course — 3 × 10 min (15 km)",
            "Objectif : ancrer l'allure de course pour $goalLabel.\n\n" +
                "Trois blocs de 10 min à l'intensité de la course (85-92 % FTP).\n\n" +
                "Conseils du coach : $target C'est l'allure que tu tiendras le jour J — " +
                "apprends à la sentir sans regarder l'écran, en contrôlant ta respiration " +
                "et ta cadence.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 65),
                WorkoutSuggester.SuggestedBlock(
                    BlockType.INTERVAL, 600, 85, 92, repetitions = 3, recoverySeconds = 180
                ),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 180, 55, 65),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
            )
        )
    }

    /** Séance « spécifique bosse » (plan EDT) : cadence 90 puis < 60. */
    private fun bosse(
        input: RaceInput,
        goalLabel: String,
        cadenceHaute: Boolean,
        reps: Int
    ): WorkoutTemplates.Template {
        val cadenceTxt = if (cadenceHaute) "90-100 tr/min" else "sous 60 tr/min"
        val dPlusTxt = if (input.dPlusM > 0) " (${input.dPlusM} m D+ au total)" else ""
        return WorkoutTemplates.Template(
            Sports.RIDE,
            "Spécifique bosse — $reps ascensions (15 km)",
            "Objectif : préparer le profil vallonné de $goalLabel$dPlusTxt.\n\n" +
                "$reps ascensions de plus de 1 km (effort ~4 min), allure soutenue, " +
                "récupération = temps d'effort.\n\nConseils du coach : cadence $cadenceTxt. " +
                "Repère des bosses proches de celles de la course si possible. " +
                "Reste assis sur les premiers, augmente le temps en danseuse semaine après semaine.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 65),
                WorkoutSuggester.SuggestedBlock(
                    BlockType.INTERVAL, 240, 90, 105, repetitions = reps, recoverySeconds = 240
                ),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 300, 55, 65),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
            )
        )
    }

    private fun seuil(goalLabel: String) = WorkoutTemplates.Template(
        Sports.RIDE,
        "Seuil — 2 × 6 min (15 km)",
        "Objectif : pousser ton seuil vers $goalLabel.\n\nDeux blocs de 6 min à 95-100 % FTP.\n\n" +
            "Conseils du coach : allure régulière, si tu exploses avant la fin du bloc " +
            "réduis de 5 % : le seuil se travaille en régularité, pas en à-coups.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 65),
            WorkoutSuggester.SuggestedBlock(
                BlockType.INTERVAL, 360, 95, 100, repetitions = 2, recoverySeconds = 180
            ),
            WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 300, 55, 65),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
        )
    )

    /** Affûtage : intensité courte, volume réduit. */
    private fun affutage(goalLabel: String) = WorkoutTemplates.Template(
        Sports.RIDE,
        "Affûtage — dynamique (15 km)",
        "Objectif : arriver frais et affûté pour $goalLabel.\n\n" +
            "Efforts courts dynamiques (3 × 2 min à 110-115 % FTP) dans un volume réduit.\n\n" +
            "Conseils du coach : plus rien de fatigant cette semaine — chaque séance " +
            "doit se terminer avec l'envie d'en faire plus. Dors, hydrate, teste ton matériel.",
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 60),
            WorkoutSuggester.SuggestedBlock(
                BlockType.INTERVAL, 120, 110, 115, repetitions = 3, recoverySeconds = 120
            ),
            WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 420, 60, 70),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
        )
    )

    // ———— Sortie longue progressive + jour J ——————————————————————————

    private fun longRideTemplate(
        input: RaceInput,
        phase: Phase,
        seconds: Long,
        mode: WeeklyPlanner.WeekendMode,
        goalLabel: String
    ): WorkoutTemplates.Template {
        val hilly = isHilly(input)
        val durationTxt = formatDuration(seconds)
        val cadenceTxt = when (phase) {
            Phase.FORCE, Phase.SPECIFIQUE -> "Termine par 20 min à cadence < 60 tr/min en " +
                "braquet lourd (force spécifique)."
            Phase.VELOCITE -> "Garde une cadence élevée (90+ tr/min) sur toute la sortie."
            else -> "Reste en endurance (60-70 % FTP), ne réduis jamais l'effort en fin de sortie."
        }
        val specTxt = when {
            hilly && phase != Phase.FONCIER ->
                "Intègre des bosses (> 1 km, effort ~4 min) pour préparer le D+ de la course."
            input.targetSpeedKmh > 5.0 && input.sport == Sports.RIDE ->
                "Contrôle ta vitesse moyenne : objectif ${trimEndNumbers(input.targetSpeedKmh)} km/h le jour J."
            input.targetPaceSecPerKm > 0 && input.sport == Sports.RUN ->
                "Contrôle ton allure : objectif ${formatPace(input.targetPaceSecPerKm)}/km le jour J."
            else -> "Sortie à allure modérée, aisance respiratoire."
        }
        val isRun = input.sport == Sports.RUN
        val name = when {
            isRun -> "Sortie longue course — $durationTxt"
            mode == WeeklyPlanner.WeekendMode.HOME_TRAINER -> "Home trainer progressif — $durationTxt"
            else -> "Sortie longue — $durationTxt"
        }
        return WorkoutTemplates.Template(
            input.sport,
            name,
            "Objectif : construire l'endurance pour $goalLabel — la sortie longue progresse " +
                "semaine après semaine vers la durée de la course.\n\nConseils du coach : " +
                "$specTxt $cadenceTxt Nutrition : ~60 g de glucides/heure au-delà de 2 h, " +
                "teste exactement ce que tu utiliseras le jour de la course.",
            blocks = if (isRun) {
                listOf(
                    WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 50, 60),
                    WorkoutSuggester.SuggestedBlock(
                        BlockType.STEADY, (seconds - 600).coerceAtLeast(600).toInt(), 60, 70
                    ),
                    WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 50, 60)
                )
            } else {
                listOf(
                    WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 900, 45, 60),
                    WorkoutSuggester.SuggestedBlock(
                        BlockType.STEADY, (seconds - 1500).coerceAtLeast(600).toInt(), 60, 70
                    ),
                    WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 600, 40, 50)
                )
            }
        )
    }

    private fun raceDayTemplate(
        input: RaceInput,
        goalLabel: String,
        raceSeconds: Long
    ): WorkoutTemplates.Template {
        val warmup = if (raceSeconds > 7200) 900 else 600
        val steady = (raceSeconds - warmup - 300).coerceAtLeast(600)
        val targetTxt = when {
            input.sport == Sports.RIDE && input.targetSpeedKmh > 5.0 ->
                "Vise ${trimEndNumbers(input.targetSpeedKmh)} km/h de moyenne."
            input.sport == Sports.RUN && input.targetPaceSecPerKm > 0 ->
                "Vise ${formatPace(input.targetPaceSecPerKm)}/km."
            else -> "Pars à l'allure objectif, pas plus vite."
        }
        return WorkoutTemplates.Template(
            input.sport,
            "🏁 ${input.name} — Jour J",
            "Objectif : LA course — $goalLabel.\n\n" +
                "Tout ce plan menait à ce jour. Échauffement progressif, puis allure objectif.\n\n" +
                "Conseils du coach : $targetTxt Ne pars pas plus vite que prévu : " +
                "la course se gagne dans la seconde moitié. Nutrition 60 g de glucides/h, " +
                "buvons régulièrement, garde des réserves pour la fin.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, warmup, 45, 65),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, steady.toInt(), 70, 85),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
            )
        )
    }

    // ———— Vue d'ensemble du plan (pour l'écran Semaine) ————————————————

    /**
     * Liste des semaines restantes jusqu'à la course, avec leur phase :
     * vue « calendrier d'objectif » façon Kiprun Pacer.
     */
    fun overview(input: RaceInput, currentWeekStartEpochDay: Long): List<WeekOverview> {
        val currentMonday = mondayOf(currentWeekStartEpochDay)
        val raceMonday = mondayOf(input.raceEpochDay)
        val totalWeeks = ((raceMonday - currentMonday) / 7).toInt()
        if (totalWeeks < 0) return emptyList()
        return (0..totalWeeks).map { i ->
            val start = currentMonday + i * 7
            val (phase, wtr) = phaseFor(input, start)
            val isRaceWeek = input.raceEpochDay in start..(start + 6)
            val ease = wtr > 0 && wtr % 4 == 0 && phase != Phase.AFFUTAGE
            val note = buildString {
                append(phase.focus)
                if (ease) append(" Semaine d'allègement planifiée (-30 %).")
                if (isRaceWeek) append(" Semaine de la course : affûtage final.")
            }
            WeekOverview(start, phase, wtr, isRaceWeek, note)
        }
    }
}
