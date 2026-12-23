package com.stayhealthy.wear.session

import com.stayhealthy.shared.ExerciseItem
import com.stayhealthy.shared.ExerciseType
import com.stayhealthy.shared.WorkoutPlanPayload
import com.stayhealthy.shared.WorkoutResultPayload
import com.stayhealthy.shared.WorkoutSource
import com.stayhealthy.shared.WorkoutStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

enum class HapticCue {
    /** Short light pulse at 3-2-1 seconds remaining in work or rest countdown. */
    COUNTDOWN_TICK,

    /** Crisp confirmation pulse when user completes a REP set. */
    SET_CONFIRMED,

    /** Long pulse when a timed set or rest countdown reaches 0. */
    PHASE_COMPLETE,

    /** Double pulse when the entire workout plan finishes. */
    WORKOUT_COMPLETE,
}

sealed interface WorkoutSessionState {
    data object Idle : WorkoutSessionState

    data class WorkingTime(
        val planName: String,
        val exercise: ExerciseItem,
        val exerciseIndex: Int,
        val totalExercises: Int,
        val currentSet: Int,
        val remainingSec: Int,
        val totalDurationSec: Int,
        val completedSets: Int,
        val totalSets: Int,
    ) : WorkoutSessionState

    data class WorkingRep(
        val planName: String,
        val exercise: ExerciseItem,
        val exerciseIndex: Int,
        val totalExercises: Int,
        val currentSet: Int,
        val completedSets: Int,
        val totalSets: Int,
    ) : WorkoutSessionState

    data class Resting(
        val planName: String,
        val nextExercise: ExerciseItem,
        val nextExerciseIndex: Int,
        val totalExercises: Int,
        val nextSet: Int,
        val remainingSec: Int,
        val totalRestSec: Int,
        val completedSets: Int,
        val totalSets: Int,
    ) : WorkoutSessionState

    data class Finished(
        val result: WorkoutResultPayload,
    ) : WorkoutSessionState
}

/**
 * Pure Kotlin workout session state machine for Wear OS Guided Player.
 * Manages TIME/REP phases, automatic rest countdowns, flexible exercise switching
 * (preserving per-exercise progress when gym equipment is occupied), and result generation.
 */
class WorkoutSessionEngine(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {
    private val _state = MutableStateFlow<WorkoutSessionState>(WorkoutSessionState.Idle)
    val state: StateFlow<WorkoutSessionState> = _state.asStateFlow()

    private var activePlan: WorkoutPlanPayload? = null
    private var runnableExercises: List<ExerciseItem> = emptyList()
    private var completedSetsByExercise: IntArray = IntArray(0)
    private var totalSets: Int = 0
    private var sessionId: String = ""
    private var startedAt: Long = 0L
    private var activeExerciseIndex: Int = 0

    val isTimerTickRequired: Boolean
        get() = _state.value is WorkoutSessionState.WorkingTime || _state.value is WorkoutSessionState.Resting

    fun start(plan: WorkoutPlanPayload): Boolean {
        val validExercises = plan.exercises.filter { it.sets > 0 }
        if (validExercises.isEmpty()) return false

        activePlan = plan
        runnableExercises = validExercises
        completedSetsByExercise = IntArray(validExercises.size)
        totalSets = validExercises.sumOf { it.sets }
        sessionId = idGenerator()
        startedAt = clock()
        activeExerciseIndex = 0

        _state.value = buildWorkingState(exerciseIndex = 0)
        return true
    }

    /**
     * Advances countdown by 1 second when in [WorkoutSessionState.WorkingTime] or
     * [WorkoutSessionState.Resting]. Returns the [HapticCue] to play, if any.
     */
    fun onTimerTick(): HapticCue? {
        return when (val current = _state.value) {
            is WorkoutSessionState.WorkingTime -> {
                val nextRemaining = (current.remainingSec - 1).coerceAtLeast(0)
                if (nextRemaining > 0) {
                    _state.value = current.copy(remainingSec = nextRemaining)
                    if (nextRemaining in 1..3) HapticCue.COUNTDOWN_TICK else null
                } else {
                    completeActiveSet(isRepCompletion = false)
                }
            }

            is WorkoutSessionState.Resting -> {
                val nextRemaining = (current.remainingSec - 1).coerceAtLeast(0)
                if (nextRemaining > 0) {
                    _state.value = current.copy(remainingSec = nextRemaining)
                    if (nextRemaining in 1..3) HapticCue.COUNTDOWN_TICK else null
                } else {
                    activeExerciseIndex = current.nextExerciseIndex
                    _state.value = buildWorkingState(exerciseIndex = current.nextExerciseIndex)
                    HapticCue.PHASE_COMPLETE
                }
            }

            else -> null
        }
    }

    /**
     * Marks the current [WorkoutSessionState.WorkingRep] set as done and transitions to rest
     * (or the next exercise / completion). Returns the [HapticCue] to play.
     */
    fun completeCurrentRepSet(): HapticCue? {
        if (_state.value !is WorkoutSessionState.WorkingRep) return null
        return completeActiveSet(isRepCompletion = true)
    }

    fun addRestSeconds(deltaSec: Int = 15): Boolean {
        val current = _state.value as? WorkoutSessionState.Resting ?: return false
        val updatedRemaining = (current.remainingSec + deltaSec).coerceAtLeast(1)
        _state.value = current.copy(
            remainingSec = updatedRemaining,
            totalRestSec = maxOf(current.totalRestSec, updatedRemaining),
        )
        return true
    }

    fun skipRest(): Boolean {
        val current = _state.value as? WorkoutSessionState.Resting ?: return false
        activeExerciseIndex = current.nextExerciseIndex
        _state.value = buildWorkingState(exerciseIndex = current.nextExerciseIndex)
        return true
    }

    fun nextExercise(): Boolean = switchExercise(direction = +1)

    fun previousExercise(): Boolean = switchExercise(direction = -1)

    fun abortWorkout(): WorkoutResultPayload? {
        val plan = activePlan ?: return null
        if (_state.value is WorkoutSessionState.Idle || _state.value is WorkoutSessionState.Finished) {
            return null
        }
        val result = buildResult(plan = plan, status = WorkoutStatus.ABORTED)
        _state.value = WorkoutSessionState.Finished(result)
        return result
    }

    fun reset() {
        activePlan = null
        runnableExercises = emptyList()
        completedSetsByExercise = IntArray(0)
        totalSets = 0
        sessionId = ""
        startedAt = 0L
        activeExerciseIndex = 0
        _state.value = WorkoutSessionState.Idle
    }

    private fun completeActiveSet(isRepCompletion: Boolean): HapticCue {
        val plan = requireNotNull(activePlan)
        val finishedExercise = runnableExercises[activeExerciseIndex]
        completedSetsByExercise[activeExerciseIndex]++

        val completedTotal = completedSetsByExercise.sum()
        if (completedTotal >= totalSets) {
            val result = buildResult(plan = plan, status = WorkoutStatus.COMPLETED)
            _state.value = WorkoutSessionState.Finished(result)
            return HapticCue.WORKOUT_COMPLETE
        }

        val nextIndex = findNextIncompleteIndex(startingAt = activeExerciseIndex)
        val nextExercise = runnableExercises[nextIndex]
        val nextSet = completedSetsByExercise[nextIndex] + 1
        val restSec = finishedExercise.restSec.coerceAtLeast(0)

        if (restSec > 0) {
            _state.value = WorkoutSessionState.Resting(
                planName = plan.planName,
                nextExercise = nextExercise,
                nextExerciseIndex = nextIndex,
                totalExercises = runnableExercises.size,
                nextSet = nextSet,
                remainingSec = restSec,
                totalRestSec = restSec,
                completedSets = completedTotal,
                totalSets = totalSets,
            )
        } else {
            activeExerciseIndex = nextIndex
            _state.value = buildWorkingState(exerciseIndex = nextIndex)
        }

        return if (isRepCompletion) HapticCue.SET_CONFIRMED else HapticCue.PHASE_COMPLETE
    }

    private fun switchExercise(direction: Int): Boolean {
        val current = _state.value
        val baseIndex = when (current) {
            is WorkoutSessionState.WorkingTime -> current.exerciseIndex
            is WorkoutSessionState.WorkingRep -> current.exerciseIndex
            is WorkoutSessionState.Resting -> current.nextExerciseIndex
            else -> return false
        }

        val count = runnableExercises.size
        if (count <= 1) return false

        for (step in 1 until count) {
            val candidate = Math.floorMod(baseIndex + (direction * step), count)
            if (completedSetsByExercise[candidate] < runnableExercises[candidate].sets) {
                activeExerciseIndex = candidate
                _state.value = buildWorkingState(exerciseIndex = candidate)
                return true
            }
        }
        return false
    }

    private fun findNextIncompleteIndex(startingAt: Int): Int {
        val count = runnableExercises.size
        for (offset in 0 until count) {
            val index = (startingAt + offset) % count
            if (completedSetsByExercise[index] < runnableExercises[index].sets) {
                return index
            }
        }
        return startingAt
    }

    private fun buildWorkingState(exerciseIndex: Int): WorkoutSessionState {
        val plan = requireNotNull(activePlan)
        val exercise = runnableExercises[exerciseIndex]
        val currentSet = completedSetsByExercise[exerciseIndex] + 1
        val completedTotal = completedSetsByExercise.sum()

        return when (exercise.type) {
            ExerciseType.TIME -> {
                val duration = exercise.durationSec.coerceAtLeast(1)
                WorkoutSessionState.WorkingTime(
                    planName = plan.planName,
                    exercise = exercise,
                    exerciseIndex = exerciseIndex,
                    totalExercises = runnableExercises.size,
                    currentSet = currentSet,
                    remainingSec = duration,
                    totalDurationSec = duration,
                    completedSets = completedTotal,
                    totalSets = totalSets,
                )
            }

            ExerciseType.REP -> {
                WorkoutSessionState.WorkingRep(
                    planName = plan.planName,
                    exercise = exercise,
                    exerciseIndex = exerciseIndex,
                    totalExercises = runnableExercises.size,
                    currentSet = currentSet,
                    completedSets = completedTotal,
                    totalSets = totalSets,
                )
            }
        }
    }

    private fun buildResult(plan: WorkoutPlanPayload, status: WorkoutStatus): WorkoutResultPayload {
        val completedAt = clock().coerceAtLeast(startedAt)
        val durationSec = ((completedAt - startedAt) / 1_000L).toInt().coerceAtLeast(0)
        return WorkoutResultPayload(
            sessionId = sessionId,
            planId = plan.planId,
            planName = plan.planName,
            source = WorkoutSource.WEAR_OS,
            status = status,
            startedAt = startedAt,
            completedAt = completedAt,
            totalDurationSec = durationSec,
            completedSets = completedSetsByExercise.sum(),
            totalSets = totalSets,
        )
    }
}

object OngoingStatusFormatter {
    fun format(state: WorkoutSessionState): String = when (state) {
        WorkoutSessionState.Idle -> "Stay Healthy"
        is WorkoutSessionState.WorkingTime ->
            "${state.exercise.name} · ${state.currentSet}/${state.exercise.sets} · ${formatClock(state.remainingSec)}"
        is WorkoutSessionState.WorkingRep ->
            "${state.exercise.name} · ${state.currentSet}/${state.exercise.sets}"
        is WorkoutSessionState.Resting ->
            "Nghỉ ${formatClock(state.remainingSec)} · ${state.nextExercise.name}"
        is WorkoutSessionState.Finished ->
            "${state.result.planName} · ${state.result.completedSets}/${state.result.totalSets}"
    }

    fun formatClock(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return "%d:%02d".format(mins, secs)
    }
}
