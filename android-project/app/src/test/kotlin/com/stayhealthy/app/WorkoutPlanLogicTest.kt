package com.stayhealthy.app

import com.stayhealthy.app.domain.WorkoutPlanLogic
import com.stayhealthy.app.model.WorkoutPlan
import com.stayhealthy.shared.ExerciseItem
import com.stayhealthy.shared.ExerciseType
import com.stayhealthy.shared.SyncJson
import com.stayhealthy.shared.WorkoutSource
import com.stayhealthy.shared.WorkoutStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutPlanLogicTest {
    @Test
    fun rejectsEmptyPlanNameOrNoExercises() {
        assertFalse(WorkoutPlanLogic.validatePlan("", listOf(sampleRepExercise())).isValid)
        assertFalse(WorkoutPlanLogic.validatePlan("Push Day", emptyList()).isValid)
    }

    @Test
    fun validatesTimeExerciseRules() {
        val validTime = ExerciseItem("ex_t1", "Plank", ExerciseType.TIME, sets = 3, durationSec = 60, restSec = 45)
        assertTrue(WorkoutPlanLogic.validateExercise(validTime).isValid)

        val zeroDuration = validTime.copy(durationSec = 0)
        assertFalse(WorkoutPlanLogic.validateExercise(zeroDuration).isValid)

        val zeroSets = validTime.copy(sets = 0)
        assertFalse(WorkoutPlanLogic.validateExercise(zeroSets).isValid)
    }

    @Test
    fun validatesRepExerciseRulesIncludingOptionalTargetReps() {
        val repWithNullTarget = ExerciseItem("ex_r1", "Pull-up", ExerciseType.REP, sets = 4, targetReps = null, durationSec = 0, restSec = 90)
        assertTrue(WorkoutPlanLogic.validateExercise(repWithNullTarget).isValid)

        val repWithValidTarget = repWithNullTarget.copy(targetReps = 12)
        assertTrue(WorkoutPlanLogic.validateExercise(repWithValidTarget).isValid)

        val repWithZeroTarget = repWithNullTarget.copy(targetReps = 0)
        assertFalse(WorkoutPlanLogic.validateExercise(repWithZeroTarget).isValid)
    }

    @Test
    fun reordersExercisesSafely() {
        val a = sampleRepExercise("ex_1", "Bench Press")
        val b = sampleRepExercise("ex_2", "Incline DB")
        val c = sampleRepExercise("ex_3", "Tricep Dip")

        val reordered = WorkoutPlanLogic.reorderExercises(listOf(a, b, c), fromIndex = 2, toIndex = 0)
        assertEquals(listOf("ex_3", "ex_1", "ex_2"), reordered.map { it.id })

        // Out-of-bounds indices leave list unchanged
        assertEquals(listOf(a, b, c), WorkoutPlanLogic.reorderExercises(listOf(a, b, c), -1, 1))
    }

    @Test
    fun convertsPlanToValidSyncPayloadJson() {
        val plan = WorkoutPlan(
            planId = "plan_push",
            userId = "user_1",
            name = "  Push Day  ",
            updatedAt = 1766200000000L,
            exercises = listOf(
                ExerciseItem("ex_1", "Bench Press", ExerciseType.REP, sets = 4, targetReps = 10, durationSec = 99, restSec = 90),
                ExerciseItem("ex_2", "Plank", ExerciseType.TIME, sets = 3, targetReps = 15, durationSec = 60, restSec = 45),
            ),
        )

        val payload = WorkoutPlanLogic.toPayload(plan)
        val encoded = SyncJson.encodePlan(payload)
        val decoded = SyncJson.decodePlan(encoded)

        assertEquals("plan_push", decoded.planId)
        assertEquals("Push Day", decoded.planName)
        assertEquals(2, decoded.exercises.size)
        assertEquals(0, decoded.exercises[0].durationSec)
        assertEquals(10, decoded.exercises[0].targetReps)
        assertNull(decoded.exercises[1].targetReps)
        assertEquals(60, decoded.exercises[1].durationSec)
    }

    @Test
    fun buildsPhoneCheckInResultPayload() {
        val plan = WorkoutPlan(
            planId = "plan_upper",
            userId = "user_1",
            name = "Upper Body",
            updatedAt = 1766200000000L,
            exercises = listOf(
                ExerciseItem("ex_1", "Row", ExerciseType.REP, sets = 4, targetReps = 10, restSec = 60),
                ExerciseItem("ex_2", "Plank", ExerciseType.TIME, sets = 2, durationSec = 60, restSec = 30),
            ),
        )

        val result = WorkoutPlanLogic.buildPhoneCheckInResult(
            plan = plan,
            nowMillis = 1766203600000L,
            sessionId = "session-123",
        )
        assertEquals("session-123", result.sessionId)
        assertEquals(WorkoutSource.PHONE, result.source)
        assertEquals(WorkoutStatus.COMPLETED, result.status)
        assertEquals(6, result.totalSets)
        assertEquals(6, result.completedSets)
    }

    private fun sampleRepExercise(id: String = "ex_1", name: String = "Squat") = ExerciseItem(
        id = id,
        name = name,
        type = ExerciseType.REP,
        sets = 4,
        targetReps = 8,
        durationSec = 0,
        restSec = 90,
    )
}
