package com.velocoach.app.domain

import com.velocoach.app.data.BlockType

/**
 * Catalogue de séances pré-construites, inspiré de l'onglet Entraînement de
 * Strava : des séances suggérées par sport, prêtes à ajouter au planning
 * ou à personnaliser dans l'éditeur.
 *
 * Format des descriptions (skill « coach-entrainement ») :
 * Objectif de la séance, puis conseils du coach (allures, zones, placement
 * dans la semaine).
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
            "Objectif : récupération active.\n\nMonte sur le vélo pour un spin " +
                "doux pour détendre tes jambes et maintenir l'élan que tu as " +
                "construit jusqu'ici.\n\nConseils du coach : cadence haute " +
                "(90-100 tr/min), tu dois pouvoir parler sans essoufflement. " +
                "Aucune accélération : c'est une séance qui doit te faire du bien " +
                "en sortant.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 40, 50),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 1320, 45, 55),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 40, 45)
            )
        ),
        ride15(
            "Vélo de base — 32 min (15 km)",
            "Objectif : construire la base aérobie.\n\nGarde les pédales en " +
                "mouvement avec une sortie régulière à effort modéré. " +
                "C'est la séance qui construit la base aérobie.\n\nConseils du " +
                "coach : reste sous 75 % FTP (zone 2, pouvoir parler en phrases " +
                "complètes). Ces séances représentent ~75 % du volume hebdo : " +
                "c'est là que se construit l'endurance, ne les rends jamais plus dures.",
        ),
        Template(
            Sports.RIDE,
            "Endurance progressive — 35 min (15 km)",
            "Objectif : étendre la zone d'endurance et apprendre à finir fort.\n\n" +
                "L'intensité monte par paliers pour développer l'endurance.\n\n" +
                "Conseils du coach : chaque palier doit rester contrôlé — si le " +
                "dernier palier n'est pas soutenable plus de 10 min, tu es allé " +
                "trop vite au premier.",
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
            "Objectif : séance de qualité — tempo soutenu.\n\nAccélère ton " +
                "rythme avec des efforts de tempo pour améliorer ta vitesse et " +
                "tenir la forme.\n\nConseils du coach : les efforts se font à " +
                "80-88 % FTP (respiration amples mais contrôlée). Échauffe-toi " +
                "sérieusement avant le premier effort, et garde les jambes fraîches : " +
                "pas de séance de qualité si tu sens une fatigue anormale.",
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
            "Objectif : séance clé — puissance et capacité au-dessus du seuil.\n\n" +
                "Six efforts d'une minute au-dessus du seuil, récupération " +
                "courte.\n\nConseils du coach : intensité constante sur les 6 " +
                "répétitions (110-125 % FTP) — le dernier doit être aussi fort " +
                "que le premier. Ne fais jamais cette séance la veille d'une " +
                "sortie longue.",
            intervalSeconds = 60, reps = 6, recoverySeconds = 60, low = 110, high = 125
        ),
        ride15Intervals(
            "Seuil — 32 min (15 km)",
            "Objectif : séance clé — pousser ta FTP vers le haut.\n\nDeux blocs " +
                "de 6 minutes au seuil.\n\nConseils du coach : cible 95-100 % " +
                "FTP, allure régulière. Si tu exploses avant la fin du bloc, " +
                "réduis la puissance de départ de 5 % : le seuil se travaille en " +
                "régularité, pas en à-coups.",
            intervalSeconds = 360, reps = 2, recoverySeconds = 180, low = 95, high = 100
        ),
        Template(
            Sports.RIDE,
            "Home trainer — Sweet Spot 1 h",
            "Objectif : séance de qualité indoor — sweet spot.\n\nTrois blocs à " +
                "88–94 % FTP : le meilleur rapport effort/bénéfice sur home " +
                "trainer.\n\nConseils du coach : ventilation de la pièce et " +
                "hydratation indispensables en indoor. Si la cadence chute sous " +
                "80 tr/min en fin de bloc, termine sur le dernier bloc et passe " +
                "au retour au calme.",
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
            "Objectif : endurance fondamentale longue — la séance du week-end.\n\n" +
                "Longue sortie en zone 2.\n\nConseils du coach : nutrition et " +
                "hydratation à tester comme le jour de course (~60 g de glucides " +
                "par heure au-delà de 2 h). Reste en zone 2 (60-70 % FTP) malgré " +
                "les relances : les bonus d'intensité se paient le lendemain.",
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
            "Objectif : endurance fondamentale.\n\nCourse facile en aisance " +
                "respiratoire.\n\nConseils du coach : allure 5:53–6:52/km — tu " +
                "dois pouvoir parler en phrases complètes pendant toute la " +
                "séance. Si tu es essoufflé, ralentis : la vitesse viendra de " +
                "l'accumulation, pas de la douleur.",
            blocks = listOf(
                WorkoutSuggester.SuggestedBlock(BlockType.WARMUP, 300, 50, 60),
                WorkoutSuggester.SuggestedBlock(BlockType.STEADY, 1500, 60, 70),
                WorkoutSuggester.SuggestedBlock(BlockType.COOLDOWN, 300, 50, 60)
            )
        ),
        Template(
            Sports.RUN,
            "Fractionné — 8 × 400 m",
            "Objectif : séance de qualité — VMA et vitesse.\n\nHuit tours de " +
                "piste (ou 90 s rapides) à l'allure 5 km.\n\nConseils du coach : " +
                "récupération en trottinant, jamais à l'arrêt. Allures régulières " +
                "sur les 8 répétitions ; jamais la veille d'une séance de qualité " +
                "vélo.",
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
            "Objectif : séance clé — remonter le seuil.\n\nDeux blocs de " +
                "10 minutes à l'allure semi-marathon.\n\nConseils du coach : " +
                "récupération 2 min en trottinant entre les blocs. Effort " +
                "contrôlé : tu dois sentir que tu pourrais tenir 5 min de plus " +
                "à la fin de chaque bloc.",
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
            "Objectif : endurance fondamentale longue.\n\nUne heure pour " +
                "construire le moteur aérobie du coureur.\n\nConseils du coach : " +
                "allure 5:53–6:52/km, terrain souple si possible. Pas de chronomètre " +
                "mental : c'est une séance d'accumulation, pas de performance.",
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
            "Circuit hiver — 3 × 10 min",
            "Objectif : circuit renforcement complet inspiré du plan hivernal " +
                "L'Étape du Tour (FFC).\n\nUn exercice par minute pendant 10 min, " +
                "récupération 4 min entre les séries.\n\nConseils du coach : technique " +
                "avant tout — arrête-toi dès que la posture se dégrade. Les succès de " +
                "l'été se bâtissent l'hiver : 2 à 3 séries, régularité sur la saison.",
            listOf(
                Exercise("Fentes", 3, 60, 60),
                Exercise("Pompes", 3, 60, 60),
                Exercise("Hip thruster 1 jambe", 3, 60, 60),
                Exercise("Gainage latéral 1 jambe", 3, 60, 60),
                Exercise("Mountain climber", 3, 60, 60),
                Exercise("Gainage facial", 3, 60, 60)
            )
        ),
        strengthTemplate(
            "Corps entier — 20 min",
            "Objectif : renforcement général — séance courte et complète.\n\n" +
                "Idéale en débutant ou en entretien.\n\nConseils du coach : " +
                "technique avant charge. À placer 2 fois par semaine, jamais la " +
                "veille d'une séance de qualité : la muscu se programme sur les " +
                "jours de repos ou après une séance facile.",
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
            "Objectif : un tronc solide — le point d'appui du pédalage et de " +
                "la course.\n\nConseils du coach : gainage en qualité, pas en " +
                "volume : stoppe la série dès que la posture se dégrade. Peut se " +
                "faire n'importe quel jour, idéalement après une séance facile.",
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
            "Objectif : appuis solides — gérer l'impact de la course.\n\n" +
                "Conseils du coach : plyométrie légère, sols stables, on reste " +
                "explosif et propre. À éviter la veille d'une séance de qualité " +
                "course à pied.",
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
            "Objectif : jambes fortes pour le vélo et la course.\n\nConseils " +
                "du coach : charge raisonnable, on privilégie l'amplitude et le " +
                "contrôle. Séance lourde = minimum 48 h avant une séance de " +
                "qualité vélo.",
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
