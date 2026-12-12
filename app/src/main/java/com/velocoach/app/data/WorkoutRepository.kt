package com.velocoach.app.data

class WorkoutRepository(
    private val workoutDao: WorkoutDao,
    private val planDao: PlanDao,
    private val athleteProfileDao: AthleteProfileDao,
    private val rideDao: RideDao,
    private val activityDao: ActivityDao,
    private val raceGoalDao: RaceGoalDao
) {

    fun observeWorkouts() = workoutDao.observeAll()

    fun observeWorkout(id: Long) = workoutDao.observeById(id)

    suspend fun getWorkoutOnce(id: Long) = workoutDao.getById(id)

    suspend fun getAllWorkoutsOnce() = workoutDao.getAllOnce()

    fun observePlanBetween(from: Long, to: Long) = planDao.observeBetween(from, to)

    suspend fun saveWorkout(workout: WorkoutEntity, blocks: List<WorkoutBlockEntity>): Long {
        return if (workout.id == 0L) {
            val id = workoutDao.insertWorkout(workout)
            workoutDao.insertBlocks(blocks.map { it.copy(id = 0, workoutId = id) })
            id
        } else {
            workoutDao.updateWorkout(workout)
            workoutDao.deleteBlocksFor(workout.id)
            workoutDao.insertBlocks(blocks.map { it.copy(id = 0, workoutId = workout.id) })
            workout.id
        }
    }

    suspend fun deleteWorkout(id: Long) = workoutDao.deleteWorkout(id)

    suspend fun assignToDay(epochDay: Long, workoutId: Long) {
        // Plusieurs séances possibles par jour : on ajoute, on ne remplace pas.
        planDao.insert(PlanEntryEntity(epochDay = epochDay, workoutId = workoutId))
    }

    /** Crée une séance complète depuis un modèle du catalogue et renvoie son id. */
    suspend fun createFromTemplate(template: com.velocoach.app.domain.WorkoutTemplates.Template): Long {
        val workout = WorkoutEntity(
            name = template.name,
            description = template.description,
            sport = template.sport
        )
        val blocks = template.blocks.mapIndexed { index, block ->
            // Cible cardio en % FC max : équivalent des zones de puissance,
            // pour rouler/courir sans capteur de puissance.
            val (hrLow, hrHigh) = com.velocoach.app.domain.Sports.hrFromPercent(
                template.sport, block.powerLow, block.powerHigh
            )
            WorkoutBlockEntity(
                workoutId = 0,
                orderIndex = index,
                type = block.type,
                durationSeconds = block.durationSeconds,
                powerLow = block.powerLow,
                powerHigh = block.powerHigh,
                hrLow = hrLow,
                hrHigh = hrHigh,
                repetitions = block.repetitions,
                recoverySeconds = block.recoverySeconds,
                label = block.label
            )
        }
        return saveWorkout(workout, blocks)
    }

    suspend fun removeEntry(epochDay: Long, workoutId: Long) =
        planDao.deleteEntry(epochDay, workoutId)

    suspend fun removeFromDay(epochDay: Long) = planDao.deleteForDay(epochDay)

    fun observeProfile() = athleteProfileDao.observe()

    suspend fun saveFtp(ftpWatts: Int) {
        val current = athleteProfileDao.get()
        athleteProfileDao.upsert(
            (current ?: AthleteProfileEntity()).copy(ftpWatts = ftpWatts)
        )
    }

    suspend fun saveGoal(goal: String) {
        val current = athleteProfileDao.get()
        athleteProfileDao.upsert(
            (current ?: AthleteProfileEntity()).copy(goal = goal)
        )
    }

    suspend fun saveMaxHeartRate(bpm: Int) {
        val current = athleteProfileDao.get()
        athleteProfileDao.upsert(
            (current ?: AthleteProfileEntity()).copy(maxHeartRate = bpm)
        )
    }

    fun observeRides() = rideDao.observeAll()

    // ———— Objectif course (plan multi-semaines) ————

    fun observeRaceGoal() = raceGoalDao.observe()

    suspend fun getRaceGoalOnce() = raceGoalDao.get()

    suspend fun saveRaceGoal(goal: RaceGoalEntity) = raceGoalDao.upsert(goal)

    suspend fun deleteRaceGoal() = raceGoalDao.delete()

    suspend fun saveRide(ride: RideEntity): Long = rideDao.insert(ride)

    fun observeActivities() = activityDao.observeAll()

    suspend fun getAllActivitiesOnce() = activityDao.getAllOnce()

    suspend fun saveActivities(activities: List<ActivityEntity>) = activityDao.insertAll(activities)

    suspend fun deleteActivity(id: Long) = activityDao.delete(id)
}
