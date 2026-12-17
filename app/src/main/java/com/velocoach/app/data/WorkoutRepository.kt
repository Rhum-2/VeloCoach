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
        // Mode de cible choisi (% FTP ou % FC max) : en mode FC, le texte
        // coach est converti (% FTP → % FC max équivalents) pour que les
        // séances générées soient directement lisibles au cardio.
        val preferHr = (athleteProfileDao.get()?.targetMode ?: "FTP") == "HR"
        val workout = WorkoutEntity(
            name = template.name,
            description = if (preferHr) {
                com.velocoach.app.domain.Sports.descriptionToHr(template.description)
            } else {
                template.description
            },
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

    /**
     * Mémorise le mode de cible choisi à la génération de semaine :
     * "FTP" (% FTP, watts) ou "HR" (% FC max, bpm). Sert ensuite à
     * l'affichage, à l'export .fit et à la synchro Garmin.
     */
    suspend fun saveTargetMode(mode: String) {
        val current = athleteProfileDao.get()
        athleteProfileDao.upsert(
            (current ?: AthleteProfileEntity()).copy(targetMode = mode)
        )
    }

    fun observeRides() = rideDao.observeAll()

    // ———— Objectifs course (plan multi-semaines, plusieurs par an) ————

    fun observeRaceGoals() = raceGoalDao.observeAll()

    suspend fun saveRaceGoal(goal: RaceGoalEntity) = raceGoalDao.upsert(goal)

    suspend fun deleteRaceGoal(id: Long) = raceGoalDao.delete(id)

    suspend fun saveRide(ride: RideEntity): Long = rideDao.insert(ride)

    fun observeActivities() = activityDao.observeAll()

    suspend fun getAllActivitiesOnce() = activityDao.getAllOnce()

    suspend fun saveActivities(activities: List<ActivityEntity>) = activityDao.insertAll(activities)

    suspend fun deleteActivity(id: Long) = activityDao.delete(id)
}
