package com.velocoach.app.domain

import com.velocoach.app.data.BlockType

/**
 * Catalogue de séances pré-construites, inspiré de l'onglet Entraînement de
 * Strava : des séances suggérées par sport, prêtes à ajouter au planning
 * ou à personnaliser dans l'éditeur.
 *
 * Conventions d'intensité :
 * - vélo : % FTP
 * - course : % de l'allure seuil (100 % = allure 10 km)
 * - muscu : chaque bloc = 1 exercice ; repetitions = séries,
 *   durationSeconds = durée d'une série, recoverySeconds = repos entre séries.
 */
object WorkoutTemplates {

    data class Template(
        val sport: String,
        val name: String,
        val description: String,
        val blocks: List<WorkoutSuggester.SuggestedBlock>
    )

    // ——— VÉLO ————————————————————————————————————————————————

    /** 15 km à ~28 km/h ≈ 32 min : la base des doubles séances en semaine. */
    private fun ride15(
        name: String,
        description: String,
        steadySeconds: Int = 1320,
        low: Int = 60,
        high: Int = 70
    ) = Template(
        sport = Sports.RIDE,
        name = name,
        description = description,
        blocks = listOf(
            WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 60),
            WorkoutSuggester.SuggestedBlock(BlockType.STEADY, steadySeconds, low, high),
            WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
        )
    )

    /** 15 km incluant des intervalles : durée totale ≈ 32 min. */
    private fun ride15Intervals(
        name: String,
        description: String,
        intervalSeconds: Int,
        reps: Int,
        recoverySeconds: Int,
        low: Int,
        high: Int
    ): Template {
        val intervalTotal = intervalSeconds * reps + recoverySeconds * (reps - 1)
        val steady = (1320 - intervalTotal).coerceAtLeast(300)
        return Template(
            sport = Sports.RIDE,
            name = name,
            description = description,
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 65),
                WorkoutSuggester.SuggestedBlock(
                    BlockType.INTERVAL, intervalSeconds, low, high,
                    repetitions = reps, recoverySeconds = recoverySeconds
                ),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, steady, 55, 65),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
            )
        )
    }

    fun cycling(): List<Template> = listOf(
        Template(
            Sports.RIDE,
            "Spin de récupération — 32 min (15 km)",
            "Monte sur le vélo pour un spin doux pour détendre tes jambes et " +
                "maintenir l'élan que tu as construit jusqu'ici.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 40, 50),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 1320, 45, 55),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 45)
            )
        ),
        ride15(
            "Vélo de base — 32 min (15 km)",
            "Garde les pédales en mouvement avec une sortie régulière à effort " +
                "modéré. La séance qui construit la base aérobie."
        ),
        Template(
            Sports.RIDE,
            "Endurance progressive — 35 min (15 km)",
            "Termine plus fort que tu ne commences : l'intensité monte par " +
                "paliers pour développer l'endurance.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 55),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 600, 55, 65),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 600, 65, 75),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
            )
        ),
        Template(
            Sports.RIDE,
            "Tempo soutenu — 35 min (15 km)",
            "Accélère ton rythme avec des efforts de tempo soutenu pour " +
                "améliorer ta vitesse et tenir la forme.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 45, 65),
                WorkoutSuggester.SuggestedBlock(
                    BlockType.INTERVAL, 480, 80, 88,
                    repetitions = 2, recoverySeconds = 180
                ),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 360, 55, 65),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
            )
        ),
        ride15Intervals(
            "Fractionné court — 32 min (15 km)",
            "Six efforts d'une minute au-dessus du seuil, récupération courte. " +
                "Séance clé pour la puissance.",
            intervalSeconds = 60, reps = 6, recoverySeconds = 60, low = 110, high = 125
        ),
        ride15Intervals(
            "Seuil — 32 min (15 km)",
            "Deux blocs de 6 minutes au seuil pour pousser ta FTP vers le haut.",
            intervalSeconds = 360, reps = 2, recoverySeconds = 180, low = 95, high = 100
        ),
        Template(
            Sports.RIDE,
            "Home trainer — Sweet Spot 1 h",
            "Séance indoor structurée : trois blocs à 88–94 % FTP, le meilleur " +
                "rapport effort/bénéfice sur home trainer.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 600, 45, 65),
                WorkoutSuggester.SuggestedBlock(
                    BlockType.INTERVAL, 480, 88, 94,
                    repetitions = 3, recoverySeconds = 180
                ),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 600, 40, 50)
            )
        ),
        Template(
            Sports.RIDE,
            "Sortie longue — 2 h 30 endurance",
            "La séance du week-end : longue sortie en zone 2, nutrition et " +
                "hydratation à tester comme le jour de course.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 900, 45, 60),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 6600, 60, 70),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 900, 40, 50)
            )
        )
    )

    // ——— COURSE À PIED ————————————————————————————————————————

    fun running(): List<Template> = listOf(
        Template(
            Sports.RUN,
            "Footing — 30 min",
            "Course facile en aisance respiratoire. Tu dois pouvoir parler " +
                "pendant toute la séance.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 50, 60),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 1500, 60, 70),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 50, 60)
            )
        ),
        Template(
            Sports.RUN,
            "Fractionné — 8 × 400 m",
            "Huit tours de piste (ou 90 s rapides) à l'allure 5 km, " +
                "récupération en trottinant.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 600, 55, 65),
                WorkoutSuggester.SuggestedBlock(
                    BlockType.INTERVAL, 100, 95, 105,
                    repetitions = 8, recoverySeconds = 80
                ),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 600, 50, 60)
            )
        ),
        Template(
            Sports.RUN,
            "Seuil — 2 × 10 min",
            "Deux blocs de 10 minutes à l'allure semi-marathon pour " +
                "remonter ton seuil.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 600, 55, 65),
                WorkoutSuggester.SuggestedBlock(
                    BlockType.INTERVAL, 600, 88, 92,
                    repetitions = 2, recoverySeconds = 120
                ),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 600, 50, 60)
            )
        ),
        Template(
            Sports.RUN,
            "Sortie longue — 1 h",
            "Une heure en endurance fondamentale pour construire le moteur " +
                "aérobie du coureur.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 50, 60),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 3000, 60, 70),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 50, 60)
            )
        )
    )

    // ——— MUSCULATION ——————————————————————————————————————————

    /** (nom de l'exercice, séries to secondes par série, récup entre séries) */
    private data class Exercise(
        val label: String,
        val sets: Int,
        val secondsPerSet: Int,
        val recoverySeconds: Int
    )

    private fun strengthTemplate(
        name: String,
        description: String,
        exercises: List<Exercise>
    ) = Template(
        sport = Sports.STRENGTH,
        name = name,
        description = description,
        blocks = exercises.map { exercise ->
            WorkoutSuggester.SuggestedBlock(
                type = BlockType.STEADY,
                durationSeconds = exercise.secondsPerSet,
                powerLow = 0,
                powerHigh = 0,
                repetitions = exercise.sets,
                recoverySeconds = exercise.recoverySeconds,
                label = exercise.label
            )
        }
    )

    fun strength(): List<Template> = listOf(
        strengthTemplate(
            "Corps entier — 20 min",
            "Les bases de la musculation : une séance courte et complète, " +
                "idéale en débutant ou en entretien.",
            listOf(
                Exercise("Squats au poids du corps", 3, 40, 45),
                Exercise("Pompes", 3, 30, 45),
                Exercise("Fentes alternées", 3, 40, 45),
                Exercise("Gainage planche", 3, 30, 45),
                Exercise("Dead bug", 2, 30, 30)
            )
        ),
        strengthTemplate(
            "Un tronc solide — 30 min",
            "Abdos et gainage : des exercices pour renforcer le tronc, " +
                "le point d'appui du pedalage et de la course.",
            listOf(
                Exercise("Planche", 3, 45, 45),
                Exercise("Planche latérale (gauche)", 3, 30, 30),
                Exercise("Planche latérale (droite)", 3, 30, 30),
                Exercise("Relevés de jambes", 3, 40, 45),
                Exercise("Russian twists", 3, 40, 45)
            )
        ),
        strengthTemplate(
            "Impacts et atterrissages — 30 min",
            "Renforcement spécifique course à pied : gérer l'impact et " +
                "construire des appuis solides.",
            listOf(
                Exercise("Corde à sauter", 4, 45, 45),
                Exercise("Sauts sur place", 3, 30, 45),
                Exercise("Montées de genoux", 3, 30, 45),
                Exercise("Mollets debout", 3, 40, 40),
                Exercise("Squats sautés", 3, 20, 60)
            )
        ),
        strengthTemplate(
            "Puissance membres inférieurs — 30 min",
            "Jambes fortes pour le vélo et la course : squats, fentes " +
                "et chaîne postérieure.",
            listOf(
                Exercise("Squats (chargés si dispo)", 4, 45, 60),
                Exercise("Fentes bulgares", 3, 40, 60),
                Exercise("Soulevé de terre jambes tendues", 3, 45, 60),
                Exercise("Step-ups sur banc", 3, 40, 45),
                Exercise("Mollets", 3, 40, 30)
            )
        )
    )

    fun all(): List<Template> = cycling() + running() + strength()

    fun bySport(sport: String): List<Template> = when (sport) {
        Sports.RUN -> running()
        Sports.STRENGTH -> strength()
        else -> cycling()
    }
}
