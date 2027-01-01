package com.stayhealthy.app.services

import com.google.firebase.firestore.DocumentSnapshot
import com.stayhealthy.app.model.DEFAULT_DAILY_CALORIE_TARGET
import com.stayhealthy.app.model.DEFAULT_DAILY_PROTEIN_TARGET
import com.stayhealthy.app.model.DailySummary

internal object DailySummaryFirestoreMapper {
    fun fromSnapshot(snapshot: DocumentSnapshot): DailySummary? {
        if (!snapshot.exists()) return null
        val userId = snapshot.getString("userId") ?: return null
        val date = snapshot.getString("date") ?: return null
        return DailySummary(
            userId = userId,
            groupId = snapshot.getString("groupId"),
            date = date,
            totalCalories = snapshot.getLong("totalCalories")?.toInt() ?: 0,
            totalProtein = snapshot.getLong("totalProtein")?.toInt() ?: 0,
            totalCarbs = snapshot.getLong("totalCarbs")?.toInt() ?: 0,
            totalFat = snapshot.getLong("totalFat")?.toInt() ?: 0,
            workoutsCompleted = snapshot.getLong("workoutsCompleted")?.toInt() ?: 0,
            calorieTarget = snapshot.getLong("calorieTarget")?.toInt() ?: DEFAULT_DAILY_CALORIE_TARGET,
            proteinTarget = snapshot.getLong("proteinTarget")?.toInt() ?: DEFAULT_DAILY_PROTEIN_TARGET,
            updatedAt = snapshot.getLong("updatedAt") ?: 0L,
        )
    }

    fun toMap(summary: DailySummary): Map<String, Any?> = hashMapOf(
        "userId" to summary.userId,
        "groupId" to summary.groupId,
        "date" to summary.date,
        "totalCalories" to summary.totalCalories.coerceAtLeast(0),
        "totalProtein" to summary.totalProtein.coerceAtLeast(0),
        "totalCarbs" to summary.totalCarbs.coerceAtLeast(0),
        "totalFat" to summary.totalFat.coerceAtLeast(0),
        "workoutsCompleted" to summary.workoutsCompleted.coerceAtLeast(0),
        "calorieTarget" to summary.calorieTarget,
        "proteinTarget" to summary.proteinTarget,
        "updatedAt" to summary.updatedAt,
    )
}
