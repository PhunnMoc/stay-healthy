package com.stayhealthy.app.model

import com.stayhealthy.shared.ExerciseItem

const val DEFAULT_TIMEZONE = "Asia/Ho_Chi_Minh"
const val DEFAULT_WEEKLY_WORKOUT_TARGET = 4
const val DEFAULT_DAILY_CALORIE_TARGET = 2000
const val DEFAULT_DAILY_PROTEIN_TARGET = 130
const val SQUAD_SHARING_MODE_DISCIPLINE = "DISCIPLINE_STREAK"
const val SQUAD_MAX_MEMBERS = 10

data class UserProfile(
    val userId: String,
    val displayName: String,
    val photoUrl: String? = null,
    val groupId: String? = null,
    val dailyCalorieTarget: Int = DEFAULT_DAILY_CALORIE_TARGET,
    val dailyProteinTarget: Int = DEFAULT_DAILY_PROTEIN_TARGET,
    val weeklyWorkoutTarget: Int = DEFAULT_WEEKLY_WORKOUT_TARGET,
    val timezone: String = DEFAULT_TIMEZONE,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

data class SquadGroup(
    val groupId: String,
    val name: String,
    val ownerId: String,
    val inviteCode: String,
    val memberIds: List<String>,
    val sharingMode: String = SQUAD_SHARING_MODE_DISCIPLINE,
    val createdAt: Long = 0L,
)

data class WorkoutPlan(
    val planId: String,
    val userId: String,
    val name: String,
    val updatedAt: Long,
    val exercises: List<ExerciseItem>,
)

data class MealLog(
    val mealId: String,
    val userId: String,
    val groupId: String?,
    val date: String,
    val mealName: String,
    val protein: Int,
    val carbs: Int,
    val fat: Int,
    val calories: Int,
    val createdAt: Long,
)

data class DailySummary(
    val userId: String,
    val groupId: String?,
    val date: String,
    val totalCalories: Int = 0,
    val totalProtein: Int = 0,
    val totalCarbs: Int = 0,
    val totalFat: Int = 0,
    val workoutsCompleted: Int = 0,
    val calorieTarget: Int = DEFAULT_DAILY_CALORIE_TARGET,
    val proteinTarget: Int = DEFAULT_DAILY_PROTEIN_TARGET,
    val updatedAt: Long = 0L,
)

data class WorkoutLog(
    val sessionId: String,
    val planId: String,
    val planName: String,
    val source: String,
    val status: String,
    val date: String,
    val startedAt: Long,
    val completedAt: Long,
    val totalDurationSec: Int,
    val completedSets: Int,
    val totalSets: Int,
)
