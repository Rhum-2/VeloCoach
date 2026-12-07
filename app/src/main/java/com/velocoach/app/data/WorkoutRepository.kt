package com.velocoach.app.data

class WorkoutRepository(
    private val workoutDao: WorkoutDao,
    private val planDao: PlanDao,
    private val athleteProfileDao: AthleteProfileDao,
    private val rideDao: RideDao,
    private val activityDao: ActivityDao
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
        planDao.upsert(PlanEntryEntity(epochDay = epochDay, workoutId = workoutId))
    }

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

    fun observeRides() = rideDao.observeAll()

    suspend fun saveRide(ride: RideEntity): Long = rideDao.insert(ride)

    fun observeActivities() = activityDao.observeAll()

    suspend fun getAllActivitiesOnce() = activityDao.getAllOnce()

    suspend fun saveActivities(activities: List<ActivityEntity>) = activityDao.insertAll(activities)

    suspend fun deleteActivity(id: Long) = activityDao.delete(id)
}
