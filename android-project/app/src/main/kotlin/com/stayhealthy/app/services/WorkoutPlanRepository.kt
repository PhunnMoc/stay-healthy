package com.stayhealthy.app.services

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.stayhealthy.app.domain.DateTimeUtils
import com.stayhealthy.app.domain.WorkoutPlanLogic
import com.stayhealthy.app.model.DailySummary
import com.stayhealthy.app.model.UserProfile
import com.stayhealthy.app.model.WorkoutLog
import com.stayhealthy.app.model.WorkoutPlan
import com.stayhealthy.shared.ExerciseItem
import com.stayhealthy.shared.ExerciseType
import com.stayhealthy.shared.WorkoutResultPayload
import com.stayhealthy.shared.WorkoutStatus
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class WorkoutPlanRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    private val plansCollection
        get() = firestore.collection(FirestoreCollections.WORKOUT_PLANS)

    private val logsCollection
        get() = firestore.collection(FirestoreCollections.WORKOUT_LOGS)

    private val summariesCollection
        get() = firestore.collection(FirestoreCollections.DAILY_SUMMARIES)

    fun observePlans(userId: String): Flow<List<WorkoutPlan>> = callbackFlow {
        val registration = plansCollection
            .whereEqualTo("userId", userId)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val plans = snapshot?.documents
                    ?.mapNotNull { it.toWorkoutPlan() }
                    .orEmpty()
                trySend(plans)
            }
        awaitClose { registration.remove() }
    }

    suspend fun getPlans(userId: String): Result<List<WorkoutPlan>> = runCatching {
        plansCollection
            .whereEqualTo("userId", userId)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .get()
            .await()
            .documents
            .mapNotNull { it.toWorkoutPlan() }
    }

    suspend fun savePlan(
        userId: String,
        planId: String?,
        name: String,
        exercises: List<ExerciseItem>,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<WorkoutPlan> {
        val normalizedExercises = exercises.map(WorkoutPlanLogic::normalizeExercise)
        val validation = WorkoutPlanLogic.validatePlan(name, normalizedExercises)
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.errorMessage))
        }

        return runCatching {
            val docRef = if (planId.isNullOrBlank()) {
                plansCollection.document()
            } else {
                plansCollection.document(planId)
            }
            val plan = WorkoutPlan(
                planId = docRef.id,
                userId = userId,
                name = name.trim(),
                updatedAt = nowMillis,
                exercises = normalizedExercises,
            )
            val payload = hashMapOf<String, Any?>(
                "userId" to plan.userId,
                "name" to plan.name,
                "updatedAt" to plan.updatedAt,
                "exercises" to plan.exercises.map { ex ->
                    hashMapOf<String, Any?>(
                        "id" to ex.id,
                        "name" to ex.name,
                        "type" to ex.type.name,
                        "sets" to ex.sets,
                        "targetReps" to ex.targetReps,
                        "durationSec" to ex.durationSec,
                        "restSec" to ex.restSec,
                    )
                },
            )
            docRef.set(payload).await()
            plan
        }
    }

    suspend fun deletePlan(planId: String): Result<Unit> = runCatching {
        plansCollection.document(planId).delete().await()
        Unit
    }

    /**
     * Records a workout result idempotently under `workout_logs/{sessionId}` and increments
     * `workoutsCompleted` in `daily_summaries/{userId}_{YYYY-MM-DD}` when status == COMPLETED.
     * Returns true if newly recorded, false if sessionId already existed.
     */
    suspend fun recordWorkoutResult(
        profile: UserProfile,
        result: WorkoutResultPayload,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<Boolean> = runCatching {
        val isoDate = DateTimeUtils.isoDateForEpochMillis(result.completedAt, profile.timezone)
        val logRef = logsCollection.document(result.sessionId)
        val summaryRef = summariesCollection.document(
            FirestoreCollections.dailySummaryId(profile.userId, isoDate),
        )

        firestore.runTransaction { transaction ->
            val existingLog = transaction.get(logRef)
            if (existingLog.exists()) {
                return@runTransaction false
            }

            val existingSummary = DailySummaryFirestoreMapper.fromSnapshot(transaction.get(summaryRef))

            val logData = hashMapOf<String, Any?>(
                "sessionId" to result.sessionId,
                "userId" to profile.userId,
                "groupId" to profile.groupId,
                "planId" to result.planId,
                "planName" to result.planName,
                "source" to result.source.name,
                "status" to result.status.name,
                "date" to isoDate,
                "startedAt" to result.startedAt,
                "completedAt" to result.completedAt,
                "totalDurationSec" to result.totalDurationSec,
                "completedSets" to result.completedSets,
                "totalSets" to result.totalSets,
            )
            transaction.set(logRef, logData)

            if (result.status == WorkoutStatus.COMPLETED) {
                val baseSummary = existingSummary ?: DailySummary(
                    userId = profile.userId,
                    groupId = profile.groupId,
                    date = isoDate,
                    calorieTarget = profile.dailyCalorieTarget,
                    proteinTarget = profile.dailyProteinTarget,
                    updatedAt = nowMillis,
                )
                val updatedSummary = baseSummary.copy(
                    groupId = profile.groupId,
                    workoutsCompleted = baseSummary.workoutsCompleted + 1,
                    calorieTarget = profile.dailyCalorieTarget,
                    proteinTarget = profile.dailyProteinTarget,
                    updatedAt = nowMillis,
                )
                transaction.set(summaryRef, DailySummaryFirestoreMapper.toMap(updatedSummary))
            }
            true
        }.await()
    }

    fun observeWorkoutLogs(userId: String, limit: Long = 30): Flow<List<WorkoutLog>> = callbackFlow {
        val registration = logsCollection
            .whereEqualTo("userId", userId)
            .orderBy("startedAt", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val logs = snapshot?.documents
                    ?.mapNotNull { it.toWorkoutLog() }
                    .orEmpty()
                trySend(logs)
            }
        awaitClose { registration.remove() }
    }

    private fun DocumentSnapshot.toWorkoutLog(): WorkoutLog? {
        if (!exists()) return null
        val planName = getString("planName") ?: return null
        return WorkoutLog(
            sessionId = getString("sessionId") ?: id,
            planId = getString("planId").orEmpty(),
            planName = planName,
            source = getString("source") ?: "PHONE",
            status = getString("status") ?: "COMPLETED",
            date = getString("date").orEmpty(),
            startedAt = getLong("startedAt") ?: 0L,
            completedAt = getLong("completedAt") ?: 0L,
            totalDurationSec = getLong("totalDurationSec")?.toInt() ?: 0,
            completedSets = getLong("completedSets")?.toInt() ?: 0,
            totalSets = getLong("totalSets")?.toInt() ?: 0,
        )
    }

    private fun DocumentSnapshot.toWorkoutPlan(): WorkoutPlan? {
        if (!exists()) return null
        val userId = getString("userId") ?: return null
        val name = getString("name") ?: return null
        val updatedAt = getLong("updatedAt") ?: 0L
        @Suppress("UNCHECKED_CAST")
        val rawExercises = get("exercises") as? List<Map<String, Any?>> ?: emptyList()
        val exercises = rawExercises.mapIndexedNotNull { idx, map ->
            val exName = map["name"] as? String ?: return@mapIndexedNotNull null
            val typeName = map["type"] as? String ?: ExerciseType.REP.name
            val type = runCatching { ExerciseType.valueOf(typeName) }.getOrDefault(ExerciseType.REP)
            ExerciseItem(
                id = (map["id"] as? String).takeUnless { it.isNullOrBlank() } ?: "ex_${idx + 1}",
                name = exName,
                type = type,
                sets = (map["sets"] as? Number)?.toInt() ?: 1,
                targetReps = (map["targetReps"] as? Number)?.toInt(),
                durationSec = (map["durationSec"] as? Number)?.toInt() ?: 0,
                restSec = (map["restSec"] as? Number)?.toInt() ?: 60,
            )
        }
        return WorkoutPlan(
            planId = id,
            userId = userId,
            name = name,
            updatedAt = updatedAt,
            exercises = exercises,
        )
    }
}
