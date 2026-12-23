package com.stayhealthy.wear.session

import com.stayhealthy.shared.ExerciseItem
import com.stayhealthy.shared.ExerciseType
import com.stayhealthy.shared.WorkoutPlanPayload
import com.stayhealthy.shared.WorkoutSource
import com.stayhealthy.shared.WorkoutStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutSessionEngineTest {

    private fun samplePlan(
        exercises: List<ExerciseItem> = listOf(
            ExerciseItem(
                id = "ex_rep",
                name = "Bench Press",
                type = ExerciseType.REP,
                sets = 2,
                targetReps = 10,
                durationSec = 0,
                restSec = 5,
            ),
            ExerciseItem(
                id = "ex_time",
                name = "Plank",
                type = ExerciseType.TIME,
                sets = 1,
                durationSec = 5,
                restSec = 3,
            ),
        ),
    ): WorkoutPlanPayload = WorkoutPlanPayload(
        planId = "plan_push",
        planName = "Push Day",
        updatedAt = 1_766_200_000_000L,
        exercises = exercises,
    )

    @Test
    fun timedExerciseEmits321TicksThenRestThenCompletesWithoutTrailingRest() {
        var now = 10_000L
        val engine = WorkoutSessionEngine(
            clock = { now },
            idGenerator = { "session-time-1" },
        )
        val plan = samplePlan(
            exercises = listOf(
                ExerciseItem("ex_1", "Plank", ExerciseType.TIME, sets = 2, durationSec = 5, restSec = 4),
            ),
        )

        assertTrue(engine.start(plan))
        val initial = engine.state.value as WorkoutSessionState.WorkingTime
        assertEquals(5, initial.remainingSec)
        assertEquals(1, initial.currentSet)
        assertTrue(engine.isTimerTickRequired)

        // 5 -> 4 (no tick), 4 -> 3 (tick), 3 -> 2 (tick), 2 -> 1 (tick), 1 -> 0 (phase complete -> Resting)
        assertNull(engine.onTimerTick())
        assertEquals(HapticCue.COUNTDOWN_TICK, engine.onTimerTick())
        assertEquals(HapticCue.COUNTDOWN_TICK, engine.onTimerTick())
        assertEquals(HapticCue.COUNTDOWN_TICK, engine.onTimerTick())
        assertEquals(HapticCue.PHASE_COMPLETE, engine.onTimerTick())

        val resting = engine.state.value as WorkoutSessionState.Resting
        assertEquals(4, resting.remainingSec)
        assertEquals(2, resting.nextSet)
        assertEquals(1, resting.completedSets)

        // Rest 4 -> 3 (tick), 3 -> 2 (tick), 2 -> 1 (tick), 1 -> 0 (phase complete -> Set 2)
        assertEquals(HapticCue.COUNTDOWN_TICK, engine.onTimerTick())
        assertEquals(HapticCue.COUNTDOWN_TICK, engine.onTimerTick())
        assertEquals(HapticCue.COUNTDOWN_TICK, engine.onTimerTick())
        assertEquals(HapticCue.PHASE_COMPLETE, engine.onTimerTick())

        val set2 = engine.state.value as WorkoutSessionState.WorkingTime
        assertEquals(2, set2.currentSet)
        assertEquals(5, set2.remainingSec)

        // Advance clock by 45s and finish set 2 -> directly Finished (no trailing rest)
        now += 45_000L
        repeat(4) { engine.onTimerTick() }
        assertEquals(HapticCue.WORKOUT_COMPLETE, engine.onTimerTick())

        val finished = engine.state.value as WorkoutSessionState.Finished
        assertEquals("session-time-1", finished.result.sessionId)
        assertEquals(WorkoutStatus.COMPLETED, finished.result.status)
        assertEquals(WorkoutSource.WEAR_OS, finished.result.source)
        assertEquals(2, finished.result.completedSets)
        assertEquals(2, finished.result.totalSets)
        assertEquals(45, finished.result.totalDurationSec)
        assertFalse(engine.isTimerTickRequired)
    }

    @Test
    fun repExerciseConfirmsSetAndSupportsAddRestAndSkipRest() {
        val engine = WorkoutSessionEngine(clock = { 1_000L }, idGenerator = { "session-rep" })
        assertTrue(engine.start(samplePlan()))

        val repState = engine.state.value as WorkoutSessionState.WorkingRep
        assertEquals("Bench Press", repState.exercise.name)
        assertEquals(1, repState.currentSet)
        assertFalse(engine.isTimerTickRequired)
        assertNull(engine.onTimerTick())

        // Complete set 1 -> SET_CONFIRMED & Resting(5s)
        assertEquals(HapticCue.SET_CONFIRMED, engine.completeCurrentRepSet())
        val resting = engine.state.value as WorkoutSessionState.Resting
        assertEquals(5, resting.remainingSec)
        assertTrue(engine.isTimerTickRequired)

        // +15s extends rest to 20s
        assertTrue(engine.addRestSeconds(15))
        val extended = engine.state.value as WorkoutSessionState.Resting
        assertEquals(20, extended.remainingSec)
        assertEquals(20, extended.totalRestSec)

        // Skip rest enters set 2 immediately
        assertTrue(engine.skipRest())
        val set2 = engine.state.value as WorkoutSessionState.WorkingRep
        assertEquals("Bench Press", set2.exercise.name)
        assertEquals(2, set2.currentSet)
        assertEquals(1, set2.completedSets)
    }

    @Test
    fun switchingExercisesPreservesProgressAndLoopsBackToSkippedExercise() {
        val engine = WorkoutSessionEngine(clock = { 5_000L }, idGenerator = { "session-switch" })
        assertTrue(engine.start(samplePlan()))

        // Finish 1 of 2 sets of Bench Press, then skip rest -> now on Bench Press set 2
        engine.completeCurrentRepSet()
        engine.skipRest()
        assertEquals(2, (engine.state.value as WorkoutSessionState.WorkingRep).currentSet)

        // Machine becomes occupied -> swipe next to Plank
        assertTrue(engine.nextExercise())
        val plank = engine.state.value as WorkoutSessionState.WorkingTime
        assertEquals("Plank", plank.exercise.name)
        assertEquals(1, plank.currentSet)

        // Swipe previous back to Bench Press -> still at set 2 (progress preserved!)
        assertTrue(engine.previousExercise())
        val backToBench = engine.state.value as WorkoutSessionState.WorkingRep
        assertEquals("Bench Press", backToBench.exercise.name)
        assertEquals(2, backToBench.currentSet)

        // Switch to Plank again and complete Plank (1/1) -> engine loops back to unfinished Bench Press set 2!
        assertTrue(engine.nextExercise())
        repeat(5) { engine.onTimerTick() }
        val restBeforeBench = engine.state.value as WorkoutSessionState.Resting
        assertEquals("Bench Press", restBeforeBench.nextExercise.name)
        assertEquals(2, restBeforeBench.nextSet)
        assertEquals(2, restBeforeBench.completedSets)

        engine.skipRest()
        assertEquals(HapticCue.WORKOUT_COMPLETE, engine.completeCurrentRepSet())
        val finished = engine.state.value as WorkoutSessionState.Finished
        assertEquals(WorkoutStatus.COMPLETED, finished.result.status)
        assertEquals(3, finished.result.completedSets)
        assertEquals(3, finished.result.totalSets)
    }

    @Test
    fun zeroRestSecSkipsRestingPhaseImmediately() {
        val engine = WorkoutSessionEngine(clock = { 1_000L }, idGenerator = { "session-norest" })
        val plan = samplePlan(
            exercises = listOf(
                ExerciseItem("ex_1", "Push-up", ExerciseType.REP, sets = 2, restSec = 0),
            ),
        )
        assertTrue(engine.start(plan))

        assertEquals(HapticCue.SET_CONFIRMED, engine.completeCurrentRepSet())
        val set2 = engine.state.value as WorkoutSessionState.WorkingRep
        assertEquals(2, set2.currentSet)
        assertEquals(1, set2.completedSets)
    }

    @Test
    fun abortWorkoutWithZeroCompletedSetsEmitsAbortedResult() {
        var now = 20_000L
        val engine = WorkoutSessionEngine(clock = { now }, idGenerator = { "session-abort" })
        assertTrue(engine.start(samplePlan()))

        now += 12_000L
        val result = engine.abortWorkout()
        assertNotNull(result)
        assertEquals("session-abort", result!!.sessionId)
        assertEquals(WorkoutStatus.ABORTED, result.status)
        assertEquals(WorkoutSource.WEAR_OS, result.source)
        assertEquals(0, result.completedSets)
        assertEquals(3, result.totalSets)
        assertEquals(12, result.totalDurationSec)

        // Aborting again after Finished is a no-op
        assertNull(engine.abortWorkout())
        engine.reset()
        assertEquals(WorkoutSessionState.Idle, engine.state.value)
    }

    @Test
    fun emptyOrInvalidPlanDoesNotStart() {
        val engine = WorkoutSessionEngine()
        assertFalse(engine.start(samplePlan(exercises = emptyList())))
        assertFalse(
            engine.start(
                samplePlan(
                    exercises = listOf(
                        ExerciseItem("ex_0", "Invalid", ExerciseType.REP, sets = 0, restSec = 30),
                    ),
                ),
            ),
        )
        assertEquals(WorkoutSessionState.Idle, engine.state.value)
    }

    @Test
    fun ongoingStatusFormatterFormatsStatesCleanly() {
        assertEquals("1:05", OngoingStatusFormatter.formatClock(65))
        assertEquals("0:00", OngoingStatusFormatter.formatClock(-5))

        val engine = WorkoutSessionEngine(clock = { 1_000L }, idGenerator = { "s1" })
        engine.start(samplePlan())
        assertEquals("Bench Press · 1/2", OngoingStatusFormatter.format(engine.state.value))

        engine.completeCurrentRepSet()
        assertEquals("Nghỉ 0:05 · Bench Press", OngoingStatusFormatter.format(engine.state.value))
    }
}
