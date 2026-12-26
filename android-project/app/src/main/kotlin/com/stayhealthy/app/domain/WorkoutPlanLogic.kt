package com.stayhealthy.app.domain

import com.stayhealthy.app.model.WorkoutPlan
import com.stayhealthy.shared.ExerciseItem
import com.stayhealthy.shared.ExerciseType
import com.stayhealthy.shared.WorkoutPlanPayload
import com.stayhealthy.shared.WorkoutResultPayload
import com.stayhealthy.shared.WorkoutSource
import com.stayhealthy.shared.WorkoutStatus
import java.util.UUID

object WorkoutPlanLogic {
    fun validateExercise(exercise: ExerciseItem): ValidationResult {
        if (exercise.name.trim().isEmpty()) {
            return ValidationResult.error("Tên bài tập không được để trống.")
        }
        if (exercise.sets <= 0) {
            return ValidationResult.error("Bài '${exercise.name}': số hiệp phải lớn hơn 0.")
        }
        if (exercise.restSec < 0) {
            return ValidationResult.error("Bài '${exercise.name}': thời gian nghỉ không được âm.")
        }
        return when (exercise.type) {
            ExerciseType.TIME -> {
                if (exercise.durationSec <= 0) {
                    ValidationResult.error("Bài dạng TIME ('${exercise.name}') cần thời gian tập > 0 giây.")
                } else {
                    ValidationResult.ok()
                }
            }

            ExerciseType.REP -> {
                if (exercise.durationSec < 0) {
                    ValidationResult.error("Bài '${exercise.name}': thời gian không được âm.")
                } else if (exercise.targetReps != null && exercise.targetReps!! <= 0) {
                    ValidationResult.error("Bài dạng REP ('${exercise.name}'): số rep mục tiêu phải > 0 nếu có nhập.")
                } else {
                    ValidationResult.ok()
                }
            }
        }
    }

    fun validatePlan(name: String, exercises: List<ExerciseItem>): ValidationResult {
        if (name.trim().isEmpty()) {
            return ValidationResult.error("Tên giáo án không được để trống.")
        }
        if (exercises.isEmpty()) {
            return ValidationResult.error("Giáo án phải có ít nhất 1 bài tập.")
        }
        for (exercise in exercises) {
            val result = validateExercise(exercise)
            if (!result.isValid) return result
        }
        return ValidationResult.ok()
    }

    fun normalizeExercise(exercise: ExerciseItem): ExerciseItem = when (exercise.type) {
        ExerciseType.TIME -> exercise.copy(
            name = exercise.name.trim(),
            targetReps = null,
        )

        ExerciseType.REP -> exercise.copy(
            name = exercise.name.trim(),
            durationSec = 0,
        )
    }

    fun reorderExercises(
        exercises: List<ExerciseItem>,
        fromIndex: Int,
        toIndex: Int,
    ): List<ExerciseItem> {
        if (fromIndex == toIndex) return exercises
        if (fromIndex !in exercises.indices || toIndex !in exercises.indices) return exercises
        val mutable = exercises.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable.toList()
    }

    fun toPayload(plan: WorkoutPlan): WorkoutPlanPayload = WorkoutPlanPayload(
        planId = plan.planId,
        planName = plan.name.trim(),
        updatedAt = plan.updatedAt,
        exercises = plan.exercises.map(::normalizeExercise),
    )

    fun buildPhoneCheckInResult(
        plan: WorkoutPlan,
        nowMillis: Long = System.currentTimeMillis(),
        sessionId: String = UUID.randomUUID().toString(),
    ): WorkoutResultPayload {
        val totalSets = plan.exercises.sumOf { it.sets.coerceAtLeast(0) }
        val estimatedDurationSec = plan.exercises.sumOf { ex ->
            val setWorkSec = if (ex.type == ExerciseType.TIME) ex.durationSec else 45
            (ex.sets * setWorkSec) + ((ex.sets - 1).coerceAtLeast(0) * ex.restSec)
        }.coerceAtLeast(60)
        val startedAt = (nowMillis - estimatedDurationSec * 1000L).coerceAtLeast(0L)

        return WorkoutResultPayload(
            sessionId = sessionId,
            planId = plan.planId,
            planName = plan.name.trim(),
            source = WorkoutSource.PHONE,
            status = WorkoutStatus.COMPLETED,
            startedAt = startedAt,
            completedAt = nowMillis,
            totalDurationSec = estimatedDurationSec,
            completedSets = totalSets,
            totalSets = totalSets,
        )
    }
}
