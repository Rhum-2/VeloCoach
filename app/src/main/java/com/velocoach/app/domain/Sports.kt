package com.velocoach.app.domain

import com.velocoach.app.data.BlockType
import com.velocoach.app.data.WorkoutBlockEntity

/**
 * Les trois sports gérés par l'app, à la manière de l'onglet Entraînement
 * de Strava : séances suggérées de vélo, de course à pied et de musculation.
 */
object Sports {

    const val RIDE = "RIDE"
    const val RUN = "RUN"
    const val STRENGTH = "STRENGTH"

    val ALL = listOf(RIDE, RUN, STRENGTH)

    fun label(sport: String): String = when (sport) {
        RUN -> "Course à pied"
        STRENGTH -> "Musculation"
        else -> "Vélo"
    }

    /** Vrai si le sport utilise la puissance (% FTP) pour l'intensité. */
    fun usesPower(sport: String): Boolean = sport == RIDE

    /**
     * Résumé d'un bloc adapté au sport :
     * - vélo : "% FTP" (+ watts si FTP connue)
     * - course : "% allure seuil"
     * - muscu : séries × durée + récupération
     */
    fun blockSummary(block: WorkoutBlockEntity, sport: String, ftp: Int): String {
        return when {
            sport == STRENGTH -> {
                val sets = block.repetitions.coerceAtLeast(1)
                val rec = if (block.recoverySeconds > 0) " · récup ${block.recoverySeconds} s" else ""
                "$sets × ${block.durationSeconds} s$rec"
            }
            sport == RUN -> {
                val range = WorkoutMath.formatPowerRange(block.powerLow, block.powerHigh)
                if (block.type == BlockType.INTERVAL) {
                    val rec = if (block.recoverySeconds > 0) " · récup ${block.recoverySeconds} s" else ""
                    "${block.repetitions} × ${block.durationSeconds} s @ $range % allure$rec"
                } else {
                    "${WorkoutMath.formatDuration(block.durationSeconds)} @ $range % allure"
                }
            }
            else -> {
                val watts = if (ftp > 0 && sport == RIDE) {
                    " · ${block.powerLow * ftp / 100}–${block.powerHigh * ftp / 100} W"
                } else ""
                if (block.type == BlockType.INTERVAL) {
                    val rec = if (block.recoverySeconds > 0) " · récup ${block.recoverySeconds} s" else ""
                    "${block.repetitions} × ${block.durationSeconds} s @ " +
                        WorkoutMath.formatPowerRange(block.powerLow, block.powerHigh) + "$watts$rec"
                } else {
                    "${WorkoutMath.formatDuration(block.durationSeconds)} @ " +
                        WorkoutMath.formatPowerRange(block.powerLow, block.powerHigh) + watts
                }
            }
        }
    }

    /** Libellé de l'intensité moyenne affichée sous le profil. */
    fun intensityLabel(sport: String): String = when {
        sport == STRENGTH -> "Volume"
        sport == RUN -> "% allure seuil"
        else -> "% FTP"
    }
}
