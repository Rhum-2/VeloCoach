package com.velocoach.app.domain

import com.velocoach.app.data.BlockType

/**
 * Moteur de suggestions : à partir de la forme du moment (charge aiguë vs
 * chronique) et de l'objectif du coureur, il propose des séances structurées
 * réutilisables directement par le créateur de séances.
 *
 * Ce sont des règles simples et explicites (pas encore d'IA) : elles donnent
 * des séances cohérentes avec les principes d'entraînement — dure quand frais,
 * endurance sous charge, récupération quand fatigué.
 */
object WorkoutSuggester {

    data class SuggestedBlock(
        val type: BlockType,
        val durationSeconds: Int,
        val powerLow: Int,
        val powerHigh: Int,
        val repetitions: Int = 1,
        val recoverySeconds: Int = 0,
        // Nom d'exercice pour la musculation ("Squats", "Pompes"...).
        val label: String = ""
    )

    data class Suggestion(
        val title: String,
        val description: String,
        val blocks: List<SuggestedBlock>
    )

    /** Durée réelle d'un bloc (intervalles = effort × répétitions + récupérations). */
    fun blockDurationSeconds(block: SuggestedBlock): Int {
        if (block.type != BlockType.INTERVAL) return block.durationSeconds
        val reps = block.repetitions.coerceAtLeast(1)
        return block.durationSeconds * reps + block.recoverySeconds * (reps - 1)
    }

    fun totalDurationSeconds(blocks: List<SuggestedBlock>): Int =
        blocks.sumOf { blockDurationSeconds(it) }

    fun averagePowerPercent(blocks: List<SuggestedBlock>): Int {
        val total = totalDurationSeconds(blocks)
        if (total == 0) return 0
        val weighted = blocks.sumOf { block ->
            val mid = (block.powerLow + block.powerHigh) / 2.0
            blockDurationSeconds(block) * mid
        }
        return (weighted / total).toInt()
    }

    /** Objectifs proposés dans le profil. */
    val GOALS = listOf("FITNESS", "GRANFONDO", "CRITERIUM", "RANDO")

    fun goalLabel(goal: String): String = when (goal) {
        "GRANFONDO" -> "Gran Fondo"
        "CRITERIUM" -> "Critérium / course"
        "RANDO" -> "Randonnée longue"
        else -> "Forme générale"
    }

    fun suggest(status: TrainingStatus, goal: String): List<Suggestion> = when (status.shape) {
        Shape.BEGINNER -> listOf(
            endurance(2700, goal),
            sweetSpotIntro()
        )

        Shape.VERY_FRESH -> when (goal) {
            "CRITERIUM" -> listOf(vo2(), threshold())
            "GRANFONDO" -> listOf(sweetSpot(), threshold())
            else -> listOf(threshold(), vo2())
        }

        Shape.FRESH -> when (goal) {
            "CRITERIUM" -> listOf(threshold(), vo2Short())
            else -> listOf(sweetSpot(), threshold())
        }

        Shape.LOADED -> listOf(
            endurance(3600, goal),
            recovery()
        )

        Shape.FATIGUED -> listOf(
            recovery(),
            endurance(2700, goal)
        )
    }

    // ——— Séances types ————————————————————————————————————————————————

    private fun warmup() = SuggestedBlock(BlockType.WARMUP, 900, 40, 65)
    private fun cooldown() = SuggestedBlock(BlockType.COOLDOWN, 600, 40, 50)

    private fun endurance(totalSeconds: Int, goal: String): Suggestion {
        val title = if (goal == "GRANFONDO" || goal == "RANDO") {
            "Endurance longue — ${ActivityFormat.hours(totalSeconds.toLong())}"
        } else {
            "Endurance fondamentale — ${ActivityFormat.hours(totalSeconds.toLong())}"
        }
        return Suggestion(
            title = title,
            description = "Sortie facile en zone 2, respiration fluide, cadence élevée. " +
                "Tu dois pouvoir tenir une conversation.",
            blocks = listOf(warmup(), SuggestedBlock(BlockType.STEADY, totalSeconds - 1500, 60, 70), cooldown())
        )
    }

    private fun threshold(): Suggestion = Suggestion(
        title = "Seuil — 3\u00d78 min",
        description = "Trois blocs au seuil (95\u2013100 % FTP) avec récupération courte. " +
            "Le travail clé pour remonter ta puissance de course.",
        blocks = listOf(
            warmup(),
            SuggestedBlock(BlockType.INTERVAL, 480, 95, 100, repetitions = 3, recoverySeconds = 180),
            cooldown()
        )
    )

    private fun vo2(): Suggestion = Suggestion(
        title = "VO2max — 5\u00d73 min",
        description = "Cinq blocs intenses au-dessus de 110 % FTP. " +
            "Séance exigeante, à placer uniquement quand tu es frais.",
        blocks = listOf(
            warmup(),
            SuggestedBlock(BlockType.INTERVAL, 180, 110, 120, repetitions = 5, recoverySeconds = 180),
            cooldown()
        )
    )

    private fun vo2Short(): Suggestion = Suggestion(
        title = "VO2max — 6\u00d72 min",
        description = "Six blocs courts très intenses (115\u2013125 % FTP), " +
            "récupération égale à l'effort.",
        blocks = listOf(
            warmup(),
            SuggestedBlock(BlockType.INTERVAL, 120, 115, 125, repetitions = 6, recoverySeconds = 120),
            cooldown()
        )
    )

    private fun sweetSpot(): Suggestion = Suggestion(
        title = "Sweet Spot — 3\u00d712 min",
        description = "Trois blocs à 88\u201394 % FTP : le meilleur rapport effort/bénéfice " +
            "pour préparer les longues sorties.",
        blocks = listOf(
            warmup(),
            SuggestedBlock(BlockType.INTERVAL, 720, 88, 94, repetitions = 3, recoverySeconds = 240),
            cooldown()
        )
    )

    private fun sweetSpotIntro(): Suggestion = Suggestion(
        title = "Sweet Spot — 2\u00d78 min",
        description = "Deux blocs modérés (88\u201394 % FTP) pour découvrir le travail " +
            "de seuil sans trop de fatigue.",
        blocks = listOf(
            warmup(),
            SuggestedBlock(BlockType.INTERVAL, 480, 88, 94, repetitions = 2, recoverySeconds = 240),
            cooldown()
        )
    )

    private fun recovery(): Suggestion = Suggestion(
        title = "Récupération active — 40 min",
        description = "Sortie très facile en zone 1 (45\u201355 % FTP) pour faire redescendre " +
            "la fatigue tout en gardant les jambes en mouvement.",
        blocks = listOf(
            SuggestedBlock(BlockType.WARMUP, 600, 45, 55),
            SuggestedBlock(BlockType.STEADY, 1500, 45, 55),
            SuggestedBlock(BlockType.COOLDOWN, 300, 40, 50)
        )
    )
}
