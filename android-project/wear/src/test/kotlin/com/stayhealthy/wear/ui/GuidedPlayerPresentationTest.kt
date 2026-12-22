package com.stayhealthy.wear.ui

import com.stayhealthy.shared.ExerciseItem
import com.stayhealthy.shared.ExerciseType
import com.stayhealthy.shared.WorkoutPlanPayload
import com.stayhealthy.shared.WorkoutStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuidedPlayerPresentationTest {
    @Test
    fun remainingFractionIsClampedAndSafeForZeroTotal() {
        assertEquals(0.5f, GuidedPlayerPresentation.remainingFraction(30, 60), 0.0001f)
        assertEquals(1f, GuidedPlayerPresentation.remainingFraction(75, 60), 0.0001f)
        assertEquals(0f, GuidedPlayerPresentation.remainingFraction(-3, 60), 0.0001f)
        assertEquals(0f, GuidedPlayerPresentation.remainingFraction(10, 0), 0.0001f)
    }

    @Test
    fun labelsAreOneBasedAndReadable() {
        assertEquals("Hiệp 2/4", GuidedPlayerPresentation.setLabel(2, 4))
        assertEquals("Bài 1/3", GuidedPlayerPresentation.exercisePosition(0, 3))
        val bench = ExerciseItem("e1", "Bench Press", ExerciseType.REP, sets = 4, targetReps = 10)
        assertEquals("Tiếp: Bench Press · Hiệp 3", GuidedPlayerPresentation.nextUpLabel(bench, 3))
    }

    @Test
    fun repTargetHiddenWhenMissingOrZero() {
        assertEquals("12 reps", GuidedPlayerPresentation.repTarget(ExerciseItem("e", "Row", ExerciseType.REP, 3, targetReps = 12)))
        assertNull(GuidedPlayerPresentation.repTarget(ExerciseItem("e", "Row", ExerciseType.REP, 3, targetReps = null)))
        assertNull(GuidedPlayerPresentation.repTarget(ExerciseItem("e", "Row", ExerciseType.REP, 3, targetReps = 0)))
    }

    @Test
    fun planSummaryIgnoresExercisesWithoutSets() {
        val plan = WorkoutPlanPayload(
            planId = "p",
            planName = "Leg Day",
            updatedAt = 0L,
            exercises = listOf(
                ExerciseItem("a", "Squat", ExerciseType.REP, sets = 4),
                ExerciseItem("b", "Wall sit", ExerciseType.TIME, sets = 2, durationSec = 45),
                ExerciseItem("c", "Broken", ExerciseType.REP, sets = 0),
            ),
        )
        assertEquals("2 bài · 6 hiệp", GuidedPlayerPresentation.planSummary(plan))
    }

    @Test
    fun finishedTextsAndDurations() {
        assertEquals("Hoàn thành!", GuidedPlayerPresentation.finishedTitle(WorkoutStatus.COMPLETED))
        assertEquals("Đã dừng", GuidedPlayerPresentation.finishedTitle(WorkoutStatus.ABORTED))
        assertEquals("7/12 hiệp", GuidedPlayerPresentation.setsSummary(7, 12))
        assertEquals("48:05", GuidedPlayerPresentation.durationLabel(48 * 60 + 5))
        assertEquals("1:02:03", GuidedPlayerPresentation.durationLabel(3723))
        assertEquals("0:00", GuidedPlayerPresentation.durationLabel(-1))
    }
}
