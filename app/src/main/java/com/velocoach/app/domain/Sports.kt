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
     * Cible cardio équivalente, en % de la FC max, pour une intensité donnée :
     * - vélo : entrée en % FTP
     * - course : entrée en % allure seuil
     * Équivalences usuelles (Coggan / skill coach-entrainement) :
     * endurance ≈ 60-75 % FTP ≈ 60-72 % FC max ; seuil ≈ 95-100 % FTP ≈ 82-90 % FC max.
     */
    fun hrFromPercent(sport: String, low: Int, high: Int): Pair<Int, Int> {
        if (low <= 0 && high <= 0) return 0 to 0
        return if (sport == RIDE) {
            val l = hrFromPower(low)
            val h = hrFromPower(high)
            minOf(l, h) to maxOf(l, h)
        } else {
            val l = hrFromRunPercent(low)
            val h = hrFromRunPercent(high)
            minOf(l, h) to maxOf(l, h)
        }
    }

    /** % FTP → % FC max (paliers des zones classiques). */
    private fun hrFromPower(power: Int): Int = when {
        power <= 0 -> 0
        power <= 55 -> 52
        power <= 65 -> 60
        power <= 75 -> 68
        power <= 88 -> 76
        power <= 95 -> 82
        power <= 105 -> 88
        power <= 120 -> 93
        else -> 96
    }

    /**
     * Convertit un texte coach : remplace les plages et valeurs « % FTP »
     * par leurs équivalents en % FC max (mode cibles cardio). Ex :
     * « reste sous 75 % FTP » → « reste sous 68 % FC max ».
     */
    fun descriptionToHr(description: String): String {
        val range = Regex("(\\d+)\\s*[-–—]\\s*(\\d+)\\s*% FTP")
        var out = range.replace(description) { m ->
            val l = hrFromPower(m.groupValues[1].toInt())
            val h = hrFromPower(m.groupValues[2].toInt())
            "${minOf(l, h)}–${maxOf(l, h)} % FC max"
        }
        out = Regex("(\\d+)\\s*% FTP").replace(out) { m ->
            "${hrFromPower(m.groupValues[1].toInt())} % FC max"
        }
        return out
    }

    /**
     * Cibles FC effectives d'un bloc, en % FC max :
     * hrLow/hrHigh si elles sont renseignées, sinon conversion depuis les
     * % FTP (vélo) ou % allure seuil (course). Sert quand l'utilisateur a
     * choisi le mode % FC max pour un bloc créé uniquement en puissance.
     */
    fun effectiveHrPercent(block: WorkoutBlockEntity, sport: String): Pair<Int, Int> {
        if (block.hrLow > 0 || block.hrHigh > 0) return block.hrLow to block.hrHigh
        return hrFromPercent(sport, block.powerLow, block.powerHigh)
    }

    /** % allure seuil (course) → % FC max. */
    private fun hrFromRunPercent(pct: Int): Int = when {
        pct <= 0 -> 0
        pct <= 70 -> 65
        pct <= 88 -> 74
        pct <= 95 -> 83
        pct <= 105 -> 89
        else -> 94
    }

    /**
     * Résumé d'un bloc adapté au sport :
     * - vélo : "% FTP" (+ watts si FTP connue)
     * - course : "% allure seuil"
     * - muscu : séries × durée + récupération
     */
    fun blockSummary(
        block: WorkoutBlockEntity,
        sport: String,
        ftp: Int,
        maxHeartRate: Int = 0,
        preferHr: Boolean = false
    ): String {
        // Cible cardio affichée si elle a été choisie explicitement (pas de
        // cible puissance / allure) ou si l'utilisateur a choisi le mode
        // % FC max — même priorité que l'export .fit et Garmin.
        val (hrL, hrH) = effectiveHrPercent(block, sport)
        val hr = if (hrL > 0 && (preferHr || (block.powerLow <= 0 && block.powerHigh <= 0))) {
            formatHrRange(hrL, hrH, block, maxHeartRate)
        } else {
            null
        }
        return when {
            sport == STRENGTH -> {
                val sets = block.repetitions.coerceAtLeast(1)
                val rec = if (block.recoverySeconds > 0) " · récup ${block.recoverySeconds} s" else ""
                "$sets × ${block.durationSeconds} s$rec"
            }
            hr != null -> hr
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

    /**
     * Cible cardio d'un bloc, formatée pour l'affichage :
     * "120–140 bpm" si la FC max est connue, "60–70 % FC max" sinon.
     * Renvoie null si le bloc n'a pas de cible cardio.
     */
    fun formatHrRange(block: WorkoutBlockEntity, maxHeartRate: Int): String? {
        if (block.hrLow <= 0 && block.hrHigh <= 0) return null
        return formatHrRange(block.hrLow, block.hrHigh, block, maxHeartRate)
    }

    /** Variante avec des % FC max explicites (calculés si besoin depuis la puissance). */
    fun formatHrRange(
        hrLow: Int,
        hrHigh: Int,
        block: WorkoutBlockEntity,
        maxHeartRate: Int
    ): String {
        val prefix = if (block.type == BlockType.INTERVAL) {
            "${block.repetitions} × ${block.durationSeconds} s @ "
        } else {
            WorkoutMath.formatDuration(block.durationSeconds) + " @ "
        }
        val rec = if (block.type == BlockType.INTERVAL && block.recoverySeconds > 0) {
            " · récup ${block.recoverySeconds} s"
        } else ""
        return if (maxHeartRate > 0) {
            "$prefix${hrLow * maxHeartRate / 100}–${hrHigh * maxHeartRate / 100} bpm$rec"
        } else {
            "$prefix${hrLow}–${hrHigh} % FC max$rec"
        }
    }

    /** Libellé de l'intensité moyenne affichée sous le profil. */
    fun intensityLabel(sport: String): String = when {
        sport == STRENGTH -> "Volume"
        sport == RUN -> "% allure seuil"
        else -> "% FTP"
    }
}
