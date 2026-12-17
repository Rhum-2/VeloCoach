package com.velocoach.app.util

import com.velocoach.app.data.BlockType
import com.velocoach.app.data.WorkoutBlockEntity
import com.velocoach.app.domain.Sports
import java.io.ByteArrayOutputStream

/**
 * Encodeur de fichiers FIT « workout » en Kotlin pur (aucune dépendance).
 *
 * Le fichier généré s'importe dans Garmin Connect (Entraînement → Séances →
 * Importer) et sur les montres/compteurs Garmin, à la manière des séances
 * TrainerRoad ou Runna.
 *
 * Références (profil FIT officiel, SDK 21.115) :
 * - FileId (mesg 0) : type=0, manufacturer=1, product=2, serial=3, time_created=4
 * - Workout (mesg 26) : sport=4, capabilities=5, num_valid_steps=6, wkt_name=8
 * - WorkoutStep (mesg 27) : wkt_step_name=0, duration_type=1, duration_value=2,
 *   target_type=3, target_value=4, custom_target_value_low=5,
 *   custom_target_value_high=6, intensity=7, message_index=254
 * - duration_type time=0 ; target_type open=2, power=4
 * - intensity : active=0, rest=1, warmup=2, cooldown=3
 * - File type workout = 5 ; les % FTP sont codés directement (0..1000)
 */
object FitWorkoutEncoder {

    private const val FIT_EPOCH_OFFSET = 631_065_600L // 1970-01-01 → 1989-12-31 UTC (s)

    // Types de base FIT
    private const val BASE_ENUM = 0x00
    private const val BASE_STRING = 0x01
    private const val BASE_UINT16 = 0x02
    private const val BASE_UINT32 = 0x84
    private const val BASE_UINT32Z = 0x8A

    private const val MESG_FILE_ID = 0
    private const val MESG_WORKOUT = 26
    private const val MESG_WORKOUT_STEP = 27

    private const val FILE_TYPE_WORKOUT = 5

    private const val DURATION_TIME = 0
    private const val TARGET_OPEN = 2
    private const val TARGET_HEART_RATE = 1
    private const val TARGET_POWER = 4

    private const val INTENSITY_ACTIVE = 0
    private const val INTENSITY_REST = 1
    private const val INTENSITY_WARMUP = 2
    private const val INTENSITY_COOLDOWN = 3

    /** Un step FIT prêt à écrire (blocs INTERVAL déjà étendus). */
    private data class FitStep(
        val name: String,
        val durationSeconds: Int,
        val targetType: Int,
        val targetLow: Int,
        val targetHigh: Int,
        val intensity: Int
    )

    /**
     * Construit le fichier .fit complet pour une séance.
     *
     * @param sport un des Sports.* (RIDE / RUN / STRENGTH)
     * @param maxHeartRate FC max du profil (bpm) : convertit les cibles cardio
     *   (% FC max) en bpm concrets pour Garmin. 0 = pas de cible cardio.
     */
    fun encode(
        workoutName: String,
        sport: String,
        blocks: List<WorkoutBlockEntity>,
        maxHeartRate: Int = 0,
        targetMode: String = "FTP"
    ): ByteArray {
        val steps = buildSteps(sport, blocks, maxHeartRate, targetMode)
        val out = ByteWriter()

        // —— En-tête (14 octets) ——
        val data = ByteWriter()
        data.writeU8(0x40 or 0) // définition FileId, local 0
        data.writeDefinition(MESG_FILE_ID, listOf(
            Triple(0, 1, BASE_ENUM),      // type
            Triple(1, 2, BASE_UINT16),    // manufacturer
            Triple(2, 2, BASE_UINT16),    // product
            Triple(3, 4, BASE_UINT32Z),   // serial_number
            Triple(4, 4, BASE_UINT32)     // time_created
        ))
        data.writeU8(0) // data FileId, local 0
        data.writeU8(FILE_TYPE_WORKOUT)
        data.writeU16(255)                     // manufacturer 255 = development
        data.writeU16(1)                       // product
        data.writeU32(0x56454C4F)              // "VELO" comme numéro de série
        data.writeU32((System.currentTimeMillis() / 1000L - FIT_EPOCH_OFFSET).coerceAtLeast(0))

        data.writeU8(0x40 or 1) // définition Workout, local 1
        val workoutNameSize = workoutName.toByteArray(Charsets.UTF_8).size.coerceIn(1, 120)
        data.writeDefinition(MESG_WORKOUT, listOf(
            Triple(4, 1, BASE_ENUM),       // sport
            Triple(5, 4, BASE_UINT32),     // capabilities
            Triple(6, 2, BASE_UINT16),     // num_valid_steps
            Triple(8, workoutNameSize, BASE_STRING),
            Triple(11, 1, BASE_ENUM)       // sub_sport
        ))
        data.writeU8(1) // data Workout, local 1
        data.writeU8(fitSport(sport))
        data.writeU32(0)                       // capabilities
        data.writeU16(steps.size)
        data.writeString(workoutName, workoutNameSize)
        data.writeU8(fitSubSport(sport))

        data.writeU8(0x40 or 2) // définition WorkoutStep, local 2
        val nameSize = steps.maxOf { it.name.toByteArray(Charsets.UTF_8).size }.coerceIn(1, 120)
        data.writeDefinition(MESG_WORKOUT_STEP, listOf(
            Triple(0, nameSize, BASE_STRING), // wkt_step_name
            Triple(1, 1, BASE_ENUM),          // duration_type
            Triple(2, 4, BASE_UINT32),        // duration_value
            Triple(3, 1, BASE_ENUM),          // target_type
            Triple(4, 4, BASE_UINT32),        // target_value
            Triple(5, 4, BASE_UINT32),        // custom_target_value_low
            Triple(6, 4, BASE_UINT32),        // custom_target_value_high
            Triple(7, 1, BASE_ENUM),          // intensity
            Triple(254, 2, BASE_UINT16)       // message_index
        ))
        steps.forEachIndexed { index, step ->
            data.writeU8(2) // data WorkoutStep, local 2
            data.writeString(step.name, nameSize)
            data.writeU8(DURATION_TIME)
            data.writeU32(step.durationSeconds.coerceAtLeast(1))
            data.writeU8(step.targetType)
            data.writeU32(0) // target_value = 0 : zone personnalisée
            data.writeU32(step.targetLow)
            data.writeU32(step.targetHigh)
            data.writeU8(step.intensity)
            data.writeU16(index)
        }

        // —— Assemblage header + données ——
        val payload = data.toByteArray()
        out.writeU8(14)                       // taille d'en-tête
        out.writeU8(0x10)                     // protocole 1.0
        out.writeU16(21115)                   // profil 21.115
        out.writeU32(payload.size)
        out.writeBytes(".FIT".toByteArray(Charsets.US_ASCII))
        out.writeU16(0)                       // CRC d'en-tête (0 accepté)
        out.writeBytes(payload)
        out.writeU16(crc16(payload))
        return out.toByteArray()
    }

    // ——————————————————————— Steps ———————————————————————

    private fun buildSteps(
        sport: String,
        blocks: List<WorkoutBlockEntity>,
        maxHeartRate: Int,
        targetMode: String
    ): List<FitStep> {
        val steps = mutableListOf<FitStep>()
        blocks.sortedBy { it.orderIndex }.forEach { block ->
            when (block.type) {
                BlockType.INTERVAL -> {
                    val reps = block.repetitions.coerceAtLeast(1)
                    repeat(reps) { i ->
                        val (targetType, targetLow, targetHigh) = stepTarget(sport, block, maxHeartRate)
                        steps += FitStep(
                            name = "Effort",
                            durationSeconds = block.durationSeconds,
                            targetType = targetType,
                            targetLow = targetLow,
                            targetHigh = targetHigh,
                            intensity = INTENSITY_ACTIVE
                        )
                        if (i < reps - 1 && block.recoverySeconds > 0) {
                            steps += FitStep(
                                name = "Récupération",
                                durationSeconds = block.recoverySeconds,
                                targetType = TARGET_OPEN,
                                targetLow = 0,
                                targetHigh = 0,
                                intensity = INTENSITY_REST
                            )
                        }
                    }
                }
                BlockType.WARMUP -> {
                    val (targetType, targetLow, targetHigh) = stepTarget(sport, block, maxHeartRate)
                    steps += FitStep(
                        name = "Échauffement",
                        durationSeconds = block.durationSeconds,
                        targetType = targetType,
                        targetLow = targetLow,
                        targetHigh = targetHigh,
                        intensity = INTENSITY_WARMUP
                    )
                }
                BlockType.COOLDOWN -> {
                    val (targetType, targetLow, targetHigh) = stepTarget(sport, block, maxHeartRate)
                    steps += FitStep(
                        name = "Retour au calme",
                        durationSeconds = block.durationSeconds,
                        targetType = targetType,
                        targetLow = targetLow,
                        targetHigh = targetHigh,
                        intensity = INTENSITY_COOLDOWN
                    )
                }
                BlockType.RECOVERY -> steps += FitStep(
                    name = "Récupération",
                    durationSeconds = block.durationSeconds,
                    targetType = TARGET_OPEN,
                    targetLow = 0,
                    targetHigh = 0,
                    intensity = INTENSITY_REST
                )
                else -> { // STEADY
                    if (sport == Sports.STRENGTH) {
                        // 1 bloc = 1 exercice : séries × durée d'une série.
                        val sets = block.repetitions.coerceAtLeast(1)
                        val name = block.label.ifBlank { "Exercice" } +
                            " ($sets × ${block.durationSeconds} s)"
                        steps += FitStep(
                            name = name,
                            durationSeconds = sets * block.durationSeconds,
                            targetType = TARGET_OPEN,
                            targetLow = 0,
                            targetHigh = 0,
                            intensity = INTENSITY_ACTIVE
                        )
                    } else {
                        val name = if (sport == Sports.RUN) "Endurance" else "Steady"
                        val (targetType, targetLow, targetHigh) = stepTarget(sport, block, maxHeartRate)
                        steps += FitStep(
                            name = name,
                            durationSeconds = block.durationSeconds,
                            targetType = targetType,
                            targetLow = targetLow,
                            targetHigh = targetHigh,
                            intensity = INTENSITY_ACTIVE
                        )
                    }
                }
            }
        }
        return steps.ifEmpty {
            listOf(FitStep("Séance", 1800, TARGET_OPEN, 0, 0, INTENSITY_ACTIVE))
        }
    }

    /**
     * Cible du step, par priorité :
     * 1. puissance (vélo, valeurs en % FTP : 0..1000),
     * 2. cardio (bpm réels, calculés à partir de % FC max × FC max du profil),
     * 3. pas de cible (ouvert).
     * wkt_step_target : heart_rate = 1, open = 2, power = 4 (profil FIT officiel).
     */
    private fun stepTarget(
        sport: String,
        block: WorkoutBlockEntity,
        maxHeartRate: Int,
        targetMode: String = "FTP"
    ): Triple<Int, Int, Int> {
        val (hrL, hrH) = Sports.effectiveHrPercent(block, sport)
        // Mode % FC max choisi à la génération : cible cardio prioritaire,
        // même si le bloc a aussi des % FTP.
        if (targetMode == "HR" && maxHeartRate > 0 && (hrL > 0 || hrH > 0)) {
            return Triple(
                TARGET_HEART_RATE,
                hrL * maxHeartRate / 100,
                hrH * maxHeartRate / 100
            )
        }
        if (sport == Sports.RIDE && (block.powerLow > 0 || block.powerHigh > 0)) {
            return Triple(TARGET_POWER, block.powerLow, block.powerHigh)
        }
        if ((hrL > 0 || hrH > 0) && maxHeartRate > 0) {
            return Triple(
                TARGET_HEART_RATE,
                hrL * maxHeartRate / 100,
                hrH * maxHeartRate / 100
            )
        }
        return Triple(TARGET_OPEN, 0, 0)
    }

    private fun fitSport(sport: String): Int = when (sport) {
        Sports.RUN -> 1      // running
        Sports.STRENGTH -> 10 // training — c'est ainsi que Garmin catégorise la muscu
        else -> 2            // cycling
    }

    /**
     * Sous-sport du message Workout (profil FIT officiel) :
     * 20 = strength_training pour la muscu ; 255 (invalid) = non défini pour
     * le vélo et la course, qui héritent du sport seul.
     */
    private fun fitSubSport(sport: String): Int = when (sport) {
        Sports.STRENGTH -> 20 // strength_training
        else -> 255           // invalid
    }

    // ——————————————————————— Écriture binaire ———————————————————————

    private class ByteWriter {
        private val out = ByteArrayOutputStream()

        fun writeU8(v: Int) { out.write(v and 0xFF) }

        fun writeU16(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        fun writeU32(v: Long) {
            out.write((v and 0xFF).toInt())
            out.write(((v shr 8) and 0xFF).toInt())
            out.write(((v shr 16) and 0xFF).toInt())
            out.write(((v shr 24) and 0xFF).toInt())
        }

        fun writeU32(v: Int) = writeU32(v.toLong())

        fun writeBytes(bytes: ByteArray) { out.write(bytes) }

        /** Définition de message : architecture little-endian + champs (num, taille, type). */
        fun writeDefinition(globalNum: Int, fields: List<Triple<Int, Int, Int>>) {
            writeU8(0)          // réservé
            writeU8(0)          // architecture : little-endian
            writeU16(globalNum)
            writeU8(fields.size)
            fields.forEach { (num, size, type) ->
                writeU8(num)
                writeU8(size)
                writeU8(type)
            }
        }

        /** Chaîne UTF-8 complétée par des zéros jusqu'à maxSize octets. */
        fun writeString(value: String, maxSize: Int) {
            val raw = value.toByteArray(Charsets.UTF_8)
            val bytes = if (raw.size > maxSize) raw.copyOfRange(0, maxSize) else raw
            writeBytes(bytes)
            repeat(maxSize - bytes.size) { writeU8(0) }
        }

        fun toByteArray(): ByteArray = out.toByteArray()
    }

    /** CRC-16 CCITT (poly 0x1021, init 0) — le CRC des fichiers FIT. */
    private fun crc16(bytes: ByteArray): Int {
        var crc = 0
        for (b in bytes) {
            var value = b.toInt() and 0xFF
            crc = crc xor (value shl 8)
            repeat(8) {
                crc = if (crc and 0x8000 != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc
    }
}
