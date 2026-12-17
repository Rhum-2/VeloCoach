package com.velocoach.app.garmin

import com.velocoach.app.data.BlockType
import com.velocoach.app.data.WorkoutBlockEntity
import com.velocoach.app.data.WorkoutWithBlocks
import com.velocoach.app.domain.Sports
import org.json.JSONArray
import org.json.JSONObject

/**
 * Convertit une séance VeloCoach (séance + blocs) en payload JSON au format
 * de l'API Garmin Connect (DTO utilisés par l'app web Garmin).
 *
 * Valeurs canoniques (vérifiées sur des séances réelles Garmin) :
 * - sportTypeId : running = 1, cycling = 2, strength_training = 5 ;
 * - stepTypeId : warmup = 1, cooldown = 2, interval = 3, recovery = 4,
 *   rest = 5, repeat = 6 ;
 * - conditionTypeId : lap.button = 1, time = 2, distance = 3, heart.rate = 6,
 *   iterations = 7, reps = 10 ;
 * - workoutTargetTypeId : no.target = 1, power.zone = 2, heart.rate.zone = 4
 *   (plages personnalisées via targetValueOne/targetValueTwo).
 *
 * Choix de la cible (même priorité que l'export .fit) :
 * - mode "HR" (choisi à la génération de semaine) → cible FC en bpm (% FC
 *   max × FC max), même si le bloc a aussi des % FTP ;
 * - mode "FTP" → vélo avec % FTP → cible puissance en watts (FTP × %),
 * - bloc cardio (% FC max) → cible FC en bpm si la FC max est connue,
 * - course → pas de cible structurée (les % d'allure seuil restent dans la
 *   description du bloc, Garmin n'accepte pas cette unité ici ; en mode HR,
 *   la cible FC en bpm est envoyée),
 * - muscu → pas de cible.
 */
object GarminWorkoutBuilder {

    private fun sportType(sport: String): Pair<Int, String> = when (sport) {
        Sports.RUN -> 1 to "running"
        Sports.STRENGTH -> 5 to "strength_training"
        else -> 2 to "cycling"
    }

    private fun stepType(type: BlockType): JSONObject = when (type) {
        BlockType.WARMUP -> JSONObject().put("stepTypeId", 1).put("stepTypeKey", "warmup")
        BlockType.COOLDOWN -> JSONObject().put("stepTypeId", 2).put("stepTypeKey", "cooldown")
        BlockType.RECOVERY -> JSONObject().put("stepTypeId", 4).put("stepTypeKey", "recovery")
        else -> JSONObject().put("stepTypeId", 3).put("stepTypeKey", "interval")
    }

    private fun typeLabel(type: BlockType): String = when (type) {
        BlockType.WARMUP -> "Échauffement"
        BlockType.COOLDOWN -> "Retour au calme"
        BlockType.RECOVERY -> "Récupération"
        BlockType.INTERVAL -> "Intervalles"
        BlockType.STEADY -> "Effort"
    }

    /** Cible de l'étape : null = pas de cible (open). */
    private fun target(
        block: WorkoutBlockEntity,
        sport: String,
        ftp: Int,
        maxHeartRate: Int,
        preferHr: Boolean
    ): JSONObject? {
        val (hrL, hrH) = Sports.effectiveHrPercent(block, sport)
        // Mode % FC max choisi à la génération : cible cardio prioritaire
        // (bpm), même si le bloc a aussi des % FTP.
        if (preferHr && maxHeartRate > 0 && (hrL > 0 || hrH > 0)) {
            return JSONObject()
                .put("workoutTargetTypeId", 4)
                .put("workoutTargetTypeKey", "heart.rate.zone")
                .put("targetValueOne", (hrL * maxHeartRate / 100).toDouble())
                .put("targetValueTwo", (hrH * maxHeartRate / 100).toDouble())
        }
        // Puissance prioritaire (vélo uniquement) : % FTP → watts.
        if (sport == Sports.RIDE && block.powerLow > 0 && block.powerHigh > 0 && ftp > 0) {
            return JSONObject()
                .put("workoutTargetTypeId", 2)
                .put("workoutTargetTypeKey", "power.zone")
                .put("targetValueOne", (block.powerLow * ftp / 100).toDouble())
                .put("targetValueTwo", (block.powerHigh * ftp / 100).toDouble())
        }
        // Cible cardio explicite : % FC max → bpm.
        if (maxHeartRate > 0 && (hrL > 0 || hrH > 0)) {
            return JSONObject()
                .put("workoutTargetTypeId", 4)
                .put("workoutTargetTypeKey", "heart.rate.zone")
                .put("targetValueOne", (hrL * maxHeartRate / 100).toDouble())
                .put("targetValueTwo", (hrH * maxHeartRate / 100).toDouble())
        }
        return null
    }

    /** Description courte du bloc, affichée sur la montre. */
    private fun description(
        block: WorkoutBlockEntity,
        sport: String,
        ftp: Int,
        maxHeartRate: Int,
        preferHr: Boolean,
        iteration: Int,
        iterations: Int
    ): String {
        val summary = Sports.blockSummary(block, sport, ftp, maxHeartRate, preferHr)
        val label = block.label.ifBlank { typeLabel(block.type) }
        val iterationSuffix = if (iterations > 1) " (${iteration + 1}/$iterations)" else ""
        return "$label — $summary$iterationSuffix"
    }

    fun build(
        workout: WorkoutWithBlocks,
        ftp: Int,
        maxHeartRate: Int,
        targetMode: String = "FTP"
    ): JSONObject {
        val sport = workout.workout.sport
        val preferHr = targetMode == "HR"
        val (sportId, sportKey) = sportType(sport)
        val sportJson = JSONObject().put("sportTypeId", sportId).put("sportTypeKey", sportKey)

        val steps = JSONArray()
        var order = 1
        var totalSeconds = 0
        workout.blocks.sortedBy { it.orderIndex }.forEach { block ->
            val iterations = if (sport == Sports.STRENGTH) 1 else block.repetitions.coerceAtLeast(1)
            for (iteration in 0 until iterations) {
                val step = JSONObject()
                    .put("type", "ExecutableStepDTO")
                    .put("stepOrder", order++)
                    .put("stepType", stepType(block.type))
                    .put(
                        "endCondition",
                        JSONObject().put("conditionTypeId", 2).put("conditionTypeKey", "time")
                    )
                    .put("endConditionValue", block.durationSeconds.toDouble())
                    .put(
                        "description",
                        description(block, sport, ftp, maxHeartRate, preferHr, iteration, iterations)
                    )
                target(block, sport, ftp, maxHeartRate, preferHr)?.let { step.put("targetType", it) }
                steps.put(step)
                totalSeconds += block.durationSeconds
                if (iteration < iterations - 1 && block.recoverySeconds > 0) {
                    steps.put(
                        JSONObject()
                            .put("type", "ExecutableStepDTO")
                            .put("stepOrder", order++)
                            .put(
                                "stepType",
                                JSONObject().put("stepTypeId", 4).put("stepTypeKey", "recovery")
                            )
                            .put(
                                "endCondition",
                                JSONObject().put("conditionTypeId", 2).put("conditionTypeKey", "time")
                            )
                            .put("endConditionValue", block.recoverySeconds.toDouble())
                            .put("description", "Récupération")
                    )
                    totalSeconds += block.recoverySeconds
                }
            }
        }
        // Sécurité : une séance sans bloc reste planifiable (étape unique libre).
        if (steps.length() == 0) {
            steps.put(
                JSONObject()
                    .put("type", "ExecutableStepDTO")
                    .put("stepOrder", 1)
                    .put("stepType", JSONObject().put("stepTypeId", 3).put("stepTypeKey", "interval"))
                    .put(
                        "endCondition",
                        JSONObject().put("conditionTypeId", 2).put("conditionTypeKey", "time")
                    )
                    .put("endConditionValue", 1800.0)
                    .put("description", workout.workout.description.ifBlank { "Séance" })
            )
            totalSeconds = 1800
        }

        return JSONObject()
            .put("workoutName", workout.workout.name)
            .put("description", workout.workout.description)
            .put("sportType", sportJson)
            .put("estimatedDurationInSecs", totalSeconds)
            .put(
                "workoutSegments",
                JSONArray().put(
                    JSONObject()
                        .put("segmentOrder", 1)
                        .put("sportType", sportJson)
                        .put("workoutSteps", steps)
                )
            )
    }
}
