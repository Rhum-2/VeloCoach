package com.velocoach.app.domain

import java.time.LocalDate
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Calculs d'entraînement basés sur les activités importées (Strava / Garmin / GPX).
 *
 * - TSS : Training Stress Score estimé. Si la puissance moyenne est connue,
 *   TSS = heures × (puissance/FTP)² × 100. Sinon on utilise une intensité
 *   par défaut de 0.6 (endurance), raisonnable pour une sortie sans capteur.
 * - CTL (chronique, ~42 jours) = "fitness", ATL (aiguë, ~7 jours) = "fatigue",
 *   Forme = CTL − ATL (positive = frais, négative = fatigué).
 */
object TrainingMath {

    const val DEFAULT_INTENSITY_FACTOR = 0.6

    fun estimateTss(durationSeconds: Long, avgPowerWatts: Int, ftpWatts: Int): Double {
        if (durationSeconds <= 0L) return 0.0
        if (ftpWatts <= 0) return 0.0
        val intensity = if (avgPowerWatts > 0) {
            (avgPowerWatts.toDouble() / ftpWatts).coerceIn(0.3, 1.5)
        } else {
            DEFAULT_INTENSITY_FACTOR
        }
        val hours = durationSeconds / 3600.0
        return hours * intensity * intensity * 100.0
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dLat / 2).pow(2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
            Math.sin(dLon / 2).pow(2)
        return 2 * r * Math.asin(Math.sqrt(a))
    }

    /**
     * Statut d'entraînement calculé sur les 42 derniers jours.
     * [dailyTss] : charge par jour (epochDay → somme des TSS du jour).
     */
    fun computeStatus(dailyTss: Map<Long, Double>): TrainingStatus {
        val today = LocalDate.now().toEpochDay()
        var ctl = 0.0
        var atl = 0.0
        for (offset in 41 downTo 0) {
            val day = today - offset
            val load = dailyTss[day] ?: 0.0
            ctl += (load - ctl) / 42.0
            atl += (load - atl) / 7.0
        }
        val tss7 = (0..6).sumOf { dailyTss[it + today - 6] ?: 0.0 }
        val tss28 = (0..27).sumOf { dailyTss[it + today - 27] ?: 0.0 }
        val daysActive7 = (0..6).count { (dailyTss[it + today - 6] ?: 0.0) > 0.0 }
        return TrainingStatus(
            fitness = ctl,
            fatigue = atl,
            form = ctl - atl,
            tss7 = tss7,
            tss28 = tss28,
            daysActive7 = daysActive7
        )
    }
}

data class TrainingStatus(
    val fitness: Double,
    val fatigue: Double,
    val form: Double,
    val tss7: Double,
    val tss28: Double,
    val daysActive7: Int
) {
    /** Forme du moment, en mots : utilisée par le suggesteur et l'écran Forme. */
    val shape: Shape
        get() = when {
            fitness <= 0.5 -> Shape.BEGINNER
            form >= 20.0 -> Shape.VERY_FRESH
            form >= 5.0 -> Shape.FRESH
            form >= -15.0 -> Shape.LOADED
            else -> Shape.FATIGUED
        }

    fun formLabel(): String = when (shape) {
        Shape.BEGINNER -> "Pas encore de données"
        Shape.VERY_FRESH -> "Très frais"
        Shape.FRESH -> "En forme"
        Shape.LOADED -> "Sous charge"
        Shape.FATIGUED -> "Fatigué"
    }

    fun formAdvice(): String = when (shape) {
        Shape.BEGINNER ->
            "Importe tes activités Strava ou Garmin pour que le coach analyse ta forme."
        Shape.VERY_FRESH ->
            "Tu es très frais : c'est le bon moment pour une séance intense."
        Shape.FRESH ->
            "Bonne forme : une séance de qualité est adaptée aujourd'hui."
        Shape.LOADED ->
            "Tu portes une charge d'entraînement notable : privilégie l'endurance."
        Shape.FATIGUED ->
            "Signes de fatigue : mets du relief avec une sortie de récupération."
    }

    fun formValue(): Int = form.roundToInt()
}

enum class Shape { BEGINNER, VERY_FRESH, FRESH, LOADED, FATIGUED }

/** Petits formateurs réutilisables pour l'écran Forme. */
object ActivityFormat {

    /** Jour (epochDay) d'une activité, dans le fuseau local. */
    fun epochDay(startTimeMillis: Long): Long =
        java.time.Instant.ofEpochMilli(startTimeMillis)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
            .toEpochDay()

    fun hours(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        return if (h > 0) "${h}h${m.toString().padStart(2, '0')}" else "${m} min"
    }

    fun kilometers(meters: Double): String {
        val km = (meters / 100.0).roundToLong() / 10.0
        return "$km km"
    }

    fun date(epochMillis: Long): String =
        java.time.Instant.ofEpochMilli(epochMillis)
            .atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.FRENCH))
}
