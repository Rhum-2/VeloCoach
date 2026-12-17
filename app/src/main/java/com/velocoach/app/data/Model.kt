package com.velocoach.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class BlockType {
    WARMUP,
    STEADY,
    INTERVAL,
    RECOVERY,
    COOLDOWN
}

@Entity(tableName = "workouts")
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val sport: String = "RIDE",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "blocks",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("workoutId")]
)
data class WorkoutBlockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val orderIndex: Int,
    val type: BlockType,
    val durationSeconds: Int,
    val powerLow: Int,
    val powerHigh: Int,
    // Cible cardio en % de la FC max (quand l'utilisateur n'a pas de capteur
    // de puissance). Si hrLow/hrHigh > 0, elles remplacent la puissance.
    val hrLow: Int = 0,
    val hrHigh: Int = 0,
    val repetitions: Int = 1,
    val recoverySeconds: Int = 0,
    // Nom de l'exercice (musculation) ou du bloc, façon Strava : "Squats",
    // "Pompes"... Vide pour les blocs classiques (le type est affiché).
    val label: String = ""
)

@Entity(
    tableName = "plan_entries",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutEntity::class,
            parentColumns = ["id"],
            childColumns = ["workoutId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    // Plusieurs séances possibles par jour (matin / soir, sports différents).
    indices = [Index("epochDay"), Index("workoutId")]
)
data class PlanEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val workoutId: Long
)

data class WorkoutWithBlocks(
    @Embedded val workout: WorkoutEntity,
    @Relation(parentColumn = "id", entityColumn = "workoutId")
    val blocks: List<WorkoutBlockEntity>
)

data class PlanEntryWithWorkout(
    @Embedded val entry: PlanEntryEntity,
    @Relation(entity = WorkoutEntity::class, parentColumn = "workoutId", entityColumn = "id")
    val workout: WorkoutWithBlocks?
)

@Entity(tableName = "athlete_profile")
data class AthleteProfileEntity(
    @PrimaryKey val id: Long = 1,
    val ftpWatts: Int = 0,
    val goal: String = "FITNESS",
    // Fréquence cardiaque maximale (bpm) : sert à convertir les cibles en
    // % FC max en bpm concrets (affichage + export .fit).
    val maxHeartRate: Int = 0,
    // Mode de cible choisi à la génération de semaine : "FTP" (% FTP, watts)
    // ou "HR" (% FC max, bpm). Mémorisé pour piloter l'affichage, l'export
    // .fit et les séances envoyées à Garmin Connect.
    val targetMode: String = "FTP"
)

/**
 * Objectif de course daté (style Kiprun Pacer) : sert de point d'ancrage au
 * plan d'entraînement multi-semaines. Chaque semaine du plan est adaptée à la
 * fois à cet objectif (km, D+, allure/vitesse cible) et à la forme du moment.
 */
@Entity(tableName = "race_goal")
data class RaceGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val raceDateEpochDay: Long = 0,
    val distanceKm: Int = 0,
    val dPlusM: Int = 0,
    // Vitesse moyenne cible (km/h) pour une course vélo (0 = non renseignée).
    val targetSpeedKmh: Double = 0.0,
    // Allure cible en secondes par km pour une course à pied (0 = non renseignée).
    val targetPaceSecPerKm: Int = 0,
    val sport: String = "RIDE"
)

/**
 * Activité importée (Strava, Garmin via GPX, ou autre).
 * Les points GPS sont stockés en JSON (comme pour RideEntity) pour dessiner
 * la trace sur la carte sans dépendance externe.
 */
@Entity(
    tableName = "activities",
    indices = [Index(value = ["externalId"], unique = true)]
)
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: String,
    val externalId: String = "",
    val name: String,
    val startTime: Long,
    val durationSeconds: Long,
    val distanceMeters: Double,
    val averagePowerWatts: Int = 0,
    val averageHeartRate: Int = 0,
    val tss: Double = 0.0,
    val pointsJson: String = ""
)

@Entity(tableName = "rides")
data class RideEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val durationSeconds: Long,
    val distanceMeters: Double,
    val avgSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val pointsJson: String
)
