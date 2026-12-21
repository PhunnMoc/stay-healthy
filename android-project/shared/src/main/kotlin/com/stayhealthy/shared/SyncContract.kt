package com.stayhealthy.shared

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object SyncPaths {
    const val WORKOUT_PLAN_PATH = "/stay_healthy/workout_plan"
    const val WORKOUT_RESULTS_PREFIX = "/stay_healthy/workout_results/"
    const val KEY_PAYLOAD_JSON = "payload_json"
    const val KEY_UPDATED_AT = "updated_at"
    const val KEY_SESSION_ID = "session_id"

    fun workoutResultPath(sessionId: String): String = "$WORKOUT_RESULTS_PREFIX$sessionId"
}

@Serializable
enum class ExerciseType {
    TIME,
    REP,
}

@Serializable
enum class WorkoutSource {
    WEAR_OS,
    HUAWEI_WATCH,
    PHONE,
}

@Serializable
enum class WorkoutStatus {
    COMPLETED,
    ABORTED,
}

@Serializable
data class ExerciseItem(
    val id: String,
    val name: String,
    val type: ExerciseType,
    val sets: Int,
    val targetReps: Int? = null,
    val durationSec: Int = 0,
    val restSec: Int = 60,
)

@Serializable
data class WorkoutPlanPayload(
    val schemaVersion: Int = 1,
    val planId: String,
    val planName: String,
    val updatedAt: Long,
    val exercises: List<ExerciseItem>,
)

@Serializable
data class WorkoutResultPayload(
    val schemaVersion: Int = 1,
    val sessionId: String,
    val planId: String,
    val planName: String,
    val source: WorkoutSource,
    val status: WorkoutStatus,
    val startedAt: Long,
    val completedAt: Long,
    val totalDurationSec: Int,
    val completedSets: Int,
    val totalSets: Int,
)

@Serializable
data class SyncAckPayload(
    val type: String = "ACK",
    val sessionId: String,
)

object SyncJson {
    val codec: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
    }

    fun encodePlan(payload: WorkoutPlanPayload): String = codec.encodeToString(payload)

    fun decodePlan(json: String): WorkoutPlanPayload = codec.decodeFromString(json)

    fun encodeResult(payload: WorkoutResultPayload): String = codec.encodeToString(payload)

    fun decodeResult(json: String): WorkoutResultPayload = codec.decodeFromString(json)

    fun encodeAck(payload: SyncAckPayload): String = codec.encodeToString(payload)

    fun decodeAck(json: String): SyncAckPayload = codec.decodeFromString(json)
}
