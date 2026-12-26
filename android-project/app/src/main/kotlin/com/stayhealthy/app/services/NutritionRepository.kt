package com.stayhealthy.app.services

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.stayhealthy.app.domain.NutritionCalculator
import com.stayhealthy.app.model.DailySummary
import com.stayhealthy.app.model.MealLog
import com.stayhealthy.app.model.UserProfile
import com.stayhealthy.shared.MealMacroInput
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class NutritionRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    private val mealsCollection
        get() = firestore.collection(FirestoreCollections.MEAL_LOGS)

    private val summariesCollection
        get() = firestore.collection(FirestoreCollections.DAILY_SUMMARIES)

    fun observeMealsForDate(userId: String, isoDate: String): Flow<List<MealLog>> = callbackFlow {
        val registration = mealsCollection
            .whereEqualTo("userId", userId)
            .whereEqualTo("date", isoDate)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val meals = snapshot?.documents
                    ?.mapNotNull { it.toMealLog() }
                    .orEmpty()
                trySend(meals)
            }
        awaitClose { registration.remove() }
    }

    fun observeDailySummary(userId: String, isoDate: String): Flow<DailySummary?> = callbackFlow {
        val summaryId = FirestoreCollections.dailySummaryId(userId, isoDate)
        val registration = summariesCollection.document(summaryId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.let(DailySummaryFirestoreMapper::fromSnapshot))
            }
        awaitClose { registration.remove() }
    }

    suspend fun logMeal(
        profile: UserProfile,
        isoDate: String,
        mealInput: MealMacroInput,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<MealLog> {
        val validation = NutritionCalculator.validateMealInput(mealInput)
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.errorMessage))
        }
        val normalized = NutritionCalculator.normalizeMealInput(mealInput)

        return runCatching {
            val mealRef = mealsCollection.document()
            val summaryRef = summariesCollection.document(
                FirestoreCollections.dailySummaryId(profile.userId, isoDate),
            )
            val meal = MealLog(
                mealId = mealRef.id,
                userId = profile.userId,
                groupId = profile.groupId,
                date = isoDate,
                mealName = normalized.mealName,
                protein = normalized.protein,
                carbs = normalized.carbs,
                fat = normalized.fat,
                calories = normalized.calories,
                createdAt = nowMillis,
            )

            firestore.runTransaction { transaction ->
                val existingSummary = DailySummaryFirestoreMapper.fromSnapshot(transaction.get(summaryRef))
                val updatedSummary = NutritionCalculator.addMealToSummary(
                    existing = existingSummary,
                    profile = profile,
                    isoDate = isoDate,
                    meal = normalized,
                    updatedAt = nowMillis,
                )

                val mealData = hashMapOf<String, Any?>(
                    "userId" to meal.userId,
                    "groupId" to meal.groupId,
                    "date" to meal.date,
                    "mealName" to meal.mealName,
                    "protein" to meal.protein,
                    "carbs" to meal.carbs,
                    "fat" to meal.fat,
                    "calories" to meal.calories,
                    "createdAt" to meal.createdAt,
                )
                transaction.set(mealRef, mealData)
                transaction.set(summaryRef, DailySummaryFirestoreMapper.toMap(updatedSummary))
            }.await()

            meal
        }
    }

    suspend fun deleteMeal(
        profile: UserProfile,
        meal: MealLog,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<Unit> = runCatching {
        val mealRef = mealsCollection.document(meal.mealId)
        val summaryRef = summariesCollection.document(
            FirestoreCollections.dailySummaryId(profile.userId, meal.date),
        )

        firestore.runTransaction { transaction ->
            val mealSnap = transaction.get(mealRef)
            if (!mealSnap.exists()) return@runTransaction

            val existingSummary = DailySummaryFirestoreMapper.fromSnapshot(transaction.get(summaryRef))
            transaction.delete(mealRef)

            if (existingSummary != null) {
                val updatedSummary = NutritionCalculator.subtractMealFromSummary(
                    existing = existingSummary,
                    meal = meal,
                    profile = profile,
                    updatedAt = nowMillis,
                )
                transaction.set(summaryRef, DailySummaryFirestoreMapper.toMap(updatedSummary))
            }
        }.await()
        Unit
    }

    private fun DocumentSnapshot.toMealLog(): MealLog? {
        if (!exists()) return null
        val userId = getString("userId") ?: return null
        val date = getString("date") ?: return null
        val mealName = getString("mealName") ?: return null
        return MealLog(
            mealId = id,
            userId = userId,
            groupId = getString("groupId"),
            date = date,
            mealName = mealName,
            protein = getLong("protein")?.toInt() ?: 0,
            carbs = getLong("carbs")?.toInt() ?: 0,
            fat = getLong("fat")?.toInt() ?: 0,
            calories = getLong("calories")?.toInt() ?: 0,
            createdAt = getLong("createdAt") ?: 0L,
        )
    }
}
