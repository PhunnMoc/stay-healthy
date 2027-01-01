package com.stayhealthy.app.services

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.stayhealthy.app.domain.ProfileInput
import com.stayhealthy.app.domain.ProfileValidator
import com.stayhealthy.app.model.DEFAULT_DAILY_CALORIE_TARGET
import com.stayhealthy.app.model.DEFAULT_DAILY_PROTEIN_TARGET
import com.stayhealthy.app.model.DEFAULT_TIMEZONE
import com.stayhealthy.app.model.DEFAULT_WEEKLY_WORKOUT_TARGET
import com.stayhealthy.app.model.UserProfile
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class UserProfileRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    private val usersCollection
        get() = firestore.collection(FirestoreCollections.USERS)

    fun observeProfile(userId: String): Flow<UserProfile?> = callbackFlow {
        val registration = usersCollection.document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.toUserProfile())
            }
        awaitClose { registration.remove() }
    }

    suspend fun getProfile(userId: String): Result<UserProfile?> = runCatching {
        usersCollection.document(userId).get().await().toUserProfile()
    }

    suspend fun saveProfile(
        userId: String,
        input: ProfileInput,
        existingProfile: UserProfile? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<UserProfile> {
        val validation = ProfileValidator.validateProfile(input)
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.errorMessage))
        }

        val profile = UserProfile(
            userId = userId,
            displayName = input.displayName.trim(),
            photoUrl = existingProfile?.photoUrl,
            groupId = existingProfile?.groupId,
            dailyCalorieTarget = input.dailyCalorieTarget,
            dailyProteinTarget = input.dailyProteinTarget,
            weeklyWorkoutTarget = input.weeklyWorkoutTarget,
            timezone = input.timezone.trim(),
            createdAt = existingProfile?.createdAt?.takeIf { it > 0L } ?: nowMillis,
            updatedAt = nowMillis,
        )

        return runCatching {
            val payload = hashMapOf<String, Any?>(
                "displayName" to profile.displayName,
                "photoUrl" to profile.photoUrl,
                "groupId" to profile.groupId,
                "dailyCalorieTarget" to profile.dailyCalorieTarget,
                "dailyProteinTarget" to profile.dailyProteinTarget,
                "weeklyWorkoutTarget" to profile.weeklyWorkoutTarget,
                "timezone" to profile.timezone,
                "createdAt" to profile.createdAt,
                "updatedAt" to profile.updatedAt,
            )
            usersCollection.document(userId).set(payload, SetOptions.merge()).await()
            profile
        }
    }

    suspend fun updateGroupId(
        userId: String,
        groupId: String?,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<Unit> = runCatching {
        usersCollection.document(userId).update(
            mapOf(
                "groupId" to groupId,
                "updatedAt" to nowMillis,
            ),
        ).await()
        Unit
    }

    companion object {
        internal fun DocumentSnapshot.toUserProfile(): UserProfile? {
            if (!exists()) return null
            val displayName = getString("displayName") ?: return null
            return UserProfile(
                userId = id,
                displayName = displayName,
                photoUrl = getString("photoUrl"),
                groupId = getString("groupId"),
                dailyCalorieTarget = getLong("dailyCalorieTarget")?.toInt() ?: DEFAULT_DAILY_CALORIE_TARGET,
                dailyProteinTarget = getLong("dailyProteinTarget")?.toInt() ?: DEFAULT_DAILY_PROTEIN_TARGET,
                weeklyWorkoutTarget = getLong("weeklyWorkoutTarget")?.toInt() ?: DEFAULT_WEEKLY_WORKOUT_TARGET,
                timezone = getString("timezone") ?: DEFAULT_TIMEZONE,
                createdAt = getLong("createdAt") ?: 0L,
                updatedAt = getLong("updatedAt") ?: 0L,
            )
        }
    }
}
