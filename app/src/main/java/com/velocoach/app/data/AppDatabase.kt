package com.velocoach.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkoutDao {

    @Transaction
    @Query("SELECT * FROM workouts ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<WorkoutWithBlocks>>

    @Transaction
    @Query("SELECT * FROM workouts WHERE id = :id")
    fun observeById(id: Long): Flow<WorkoutWithBlocks?>

    @Transaction
    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun getById(id: Long): WorkoutWithBlocks?

    @Transaction
    @Query("SELECT * FROM workouts")
    suspend fun getAllOnce(): List<WorkoutWithBlocks>

    @Insert
    suspend fun insertWorkout(workout: WorkoutEntity): Long

    @Insert
    suspend fun insertBlocks(blocks: List<WorkoutBlockEntity>)

    @Update
    suspend fun updateWorkout(workout: WorkoutEntity)

    @Query("DELETE FROM blocks WHERE workoutId = :workoutId")
    suspend fun deleteBlocksFor(workoutId: Long)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun deleteWorkout(id: Long)

    @Query("SELECT COUNT(*) FROM workouts")
    suspend fun count(): Int
}

@Dao
interface PlanDao {

    @Transaction
    @Query("SELECT * FROM plan_entries WHERE epochDay BETWEEN :from AND :to")
    fun observeBetween(from: Long, to: Long): Flow<List<PlanEntryWithWorkout>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: PlanEntryEntity)

    @Insert
    suspend fun insert(entry: PlanEntryEntity)

    @Query("DELETE FROM plan_entries WHERE epochDay = :epochDay AND workoutId = :workoutId")
    suspend fun deleteEntry(epochDay: Long, workoutId: Long)

    @Query("DELETE FROM plan_entries WHERE epochDay = :epochDay")
    suspend fun deleteForDay(epochDay: Long)
}

@Dao
interface AthleteProfileDao {

    @Query("SELECT * FROM athlete_profile WHERE id = 1")
    fun observe(): Flow<AthleteProfileEntity?>

    @Query("SELECT * FROM athlete_profile WHERE id = 1")
    suspend fun get(): AthleteProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: AthleteProfileEntity)
}

@Dao
interface RaceGoalDao {

    @Query("SELECT * FROM race_goal ORDER BY raceDateEpochDay")
    fun observeAll(): Flow<List<RaceGoalEntity>>

    @Query("SELECT * FROM race_goal WHERE id = :id")
    suspend fun getById(id: Long): RaceGoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(goal: RaceGoalEntity)

    @Query("DELETE FROM race_goal WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface RideDao {

    @Query("SELECT * FROM rides ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<RideEntity>>

    @Insert
    suspend fun insert(ride: RideEntity): Long
}

@Dao
interface ActivityDao {

    @Query("SELECT * FROM activities ORDER BY startTime DESC")
    fun observeAll(): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities ORDER BY startTime DESC")
    suspend fun getAllOnce(): List<ActivityEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(activities: List<ActivityEntity>): List<Long>

    @Query("SELECT COUNT(*) FROM activities")
    suspend fun count(): Int

    @Query("DELETE FROM activities WHERE id = :id")
    suspend fun delete(id: Long)
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS athlete_profile " +
                "(id INTEGER NOT NULL, ftpWatts INTEGER NOT NULL, PRIMARY KEY(id))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS rides (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "startedAt INTEGER NOT NULL, " +
                "durationSeconds INTEGER NOT NULL, " +
                "distanceMeters REAL NOT NULL, " +
                "avgSpeedKmh REAL NOT NULL, " +
                "maxSpeedKmh REAL NOT NULL, " +
                "pointsJson TEXT NOT NULL)"
        )
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE workouts ADD COLUMN sport TEXT NOT NULL DEFAULT 'RIDE'")
        // Plusieurs séances par jour : index unique remplacé par un index simple.
        db.execSQL("DROP INDEX IF EXISTS index_plan_entries_epochDay")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_plan_entries_epochDay ON plan_entries (epochDay)")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Nom d'exercice sur chaque bloc (musculation façon Strava).
        db.execSQL("ALTER TABLE blocks ADD COLUMN label TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Cibles cardio (% FC max) sur chaque bloc + FC max dans le profil.
        db.execSQL("ALTER TABLE blocks ADD COLUMN hrLow INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE blocks ADD COLUMN hrHigh INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE athlete_profile ADD COLUMN maxHeartRate INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Objectif de course daté : point d'ancrage du plan multi-semaines.
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS race_goal (" +
                "id INTEGER NOT NULL, " +
                "name TEXT NOT NULL, " +
                "raceDateEpochDay INTEGER NOT NULL, " +
                "distanceKm INTEGER NOT NULL, " +
                "dPlusM INTEGER NOT NULL, " +
                "targetSpeedKmh REAL NOT NULL, " +
                "targetPaceSecPerKm INTEGER NOT NULL, " +
                "sport TEXT NOT NULL DEFAULT 'RIDE', " +
                "PRIMARY KEY(id))"
        )
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Plusieurs objectifs de course dans l'année : la clé passe en
        // auto-increment (la table précédente ne contenait qu'une ligne id=1).
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS race_goal_new (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "name TEXT NOT NULL, " +
                "raceDateEpochDay INTEGER NOT NULL, " +
                "distanceKm INTEGER NOT NULL, " +
                "dPlusM INTEGER NOT NULL, " +
                "targetSpeedKmh REAL NOT NULL, " +
                "targetPaceSecPerKm INTEGER NOT NULL, " +
                "sport TEXT NOT NULL DEFAULT 'RIDE')"
        )
        db.execSQL(
            "INSERT INTO race_goal_new " +
                "(id, name, raceDateEpochDay, distanceKm, dPlusM, targetSpeedKmh, targetPaceSecPerKm, sport) " +
                "SELECT id, name, raceDateEpochDay, distanceKm, dPlusM, targetSpeedKmh, targetPaceSecPerKm, sport " +
                "FROM race_goal"
        )
        db.execSQL("DROP TABLE race_goal")
        db.execSQL("ALTER TABLE race_goal_new RENAME TO race_goal")
    }
}

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Mode de cible choisi à la génération de semaine : % FTP (défaut)
        // ou % FC max. Une seule ligne dans athlete_profile (id = 1).
        db.execSQL(
            "ALTER TABLE athlete_profile ADD COLUMN targetMode TEXT NOT NULL DEFAULT 'FTP'"
        )
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS activities (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "source TEXT NOT NULL, " +
                "externalId TEXT NOT NULL, " +
                "name TEXT NOT NULL, " +
                "startTime INTEGER NOT NULL, " +
                "durationSeconds INTEGER NOT NULL, " +
                "distanceMeters REAL NOT NULL, " +
                "averagePowerWatts INTEGER NOT NULL, " +
                "averageHeartRate INTEGER NOT NULL, " +
                "tss REAL NOT NULL, " +
                "pointsJson TEXT NOT NULL)"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_activities_externalId ON activities (externalId)")
        db.execSQL("ALTER TABLE athlete_profile ADD COLUMN goal TEXT NOT NULL DEFAULT 'FITNESS'")
    }
}

@Database(
    entities = [
        WorkoutEntity::class,
        WorkoutBlockEntity::class,
        PlanEntryEntity::class,
        AthleteProfileEntity::class,
        RideEntity::class,
        ActivityEntity::class,
        RaceGoalEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao
    abstract fun planDao(): PlanDao
    abstract fun athleteProfileDao(): AthleteProfileDao
    abstract fun rideDao(): RideDao
    abstract fun activityDao(): ActivityDao
    abstract fun raceGoalDao(): RaceGoalDao
}
