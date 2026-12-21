package com.stayhealthy.app.services

/**
 * Shared Cloud Firestore collection and document-key helpers matching docs/SPEC.md
 * and firebase/firestore.rules.
 */
object FirestoreCollections {
    const val USERS = "users"
    const val GROUPS = "groups"
    const val WORKOUT_PLANS = "workout_plans"
    const val WORKOUT_LOGS = "workout_logs"
    const val MEAL_LOGS = "meal_logs"
    const val DAILY_SUMMARIES = "daily_summaries"

    /** Deterministic daily summary document ID (`{userId}_{YYYY-MM-DD}`) for Squad Kiểu 3 queries. */
    fun dailySummaryId(userId: String, isoDate: String): String = "${userId}_${isoDate}"
}
