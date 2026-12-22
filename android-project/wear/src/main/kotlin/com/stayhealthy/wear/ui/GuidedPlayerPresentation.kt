package com.stayhealthy.wear.ui

import com.stayhealthy.shared.ExerciseItem
import com.stayhealthy.shared.WorkoutPlanPayload
import com.stayhealthy.shared.WorkoutStatus
import com.stayhealthy.wear.session.OngoingStatusFormatter

/** Pure display helpers for the Guided Player, kept out of Composables so they are unit-testable. */
object GuidedPlayerPresentation {
    /** Fraction of the countdown still remaining, for the ring around the round screen. */
    fun remainingFraction(remainingSec: Int, totalSec: Int): Float =
        if (totalSec <= 0) 0f else (remainingSec.toFloat() / totalSec).coerceIn(0f, 1f)

    fun setLabel(currentSet: Int, totalSetsOfExercise: Int): String = "Hiệp $currentSet/$totalSetsOfExercise"

    fun exercisePosition(index: Int, totalExercises: Int): String = "Bài ${index + 1}/$totalExercises"

    fun repTarget(exercise: ExerciseItem): String? =
        exercise.targetReps?.takeIf { it > 0 }?.let { "$it reps" }

    fun nextUpLabel(exercise: ExerciseItem, nextSet: Int): String = "Tiếp: ${exercise.name} · Hiệp $nextSet"

    fun planSummary(plan: WorkoutPlanPayload): String {
        val sets = plan.exercises.filter { it.sets > 0 }.sumOf { it.sets }
        return "${plan.exercises.count { it.sets > 0 }} bài · $sets hiệp"
    }

    fun finishedTitle(status: WorkoutStatus): String = when (status) {
        WorkoutStatus.COMPLETED -> "Hoàn thành!"
        WorkoutStatus.ABORTED -> "Đã dừng"
    }

    fun setsSummary(completedSets: Int, totalSets: Int): String = "$completedSets/$totalSets hiệp"

    /** `m:ss` under an hour, `h:mm:ss` otherwise. */
    fun durationLabel(totalSec: Int): String {
        val safe = totalSec.coerceAtLeast(0)
        val hours = safe / 3600
        return if (hours == 0) {
            OngoingStatusFormatter.formatClock(safe)
        } else {
            "%d:%02d:%02d".format(hours, (safe % 3600) / 60, safe % 60)
        }
    }
}
