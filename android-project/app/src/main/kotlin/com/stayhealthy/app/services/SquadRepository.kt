package com.stayhealthy.app.services

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.stayhealthy.app.domain.DateTimeUtils
import com.stayhealthy.app.domain.InviteCodeGenerator
import com.stayhealthy.app.domain.MemberDisciplineStats
import com.stayhealthy.app.domain.SquadDisciplineCalculator
import com.stayhealthy.app.model.DEFAULT_TIMEZONE
import com.stayhealthy.app.model.SQUAD_MAX_MEMBERS
import com.stayhealthy.app.model.SQUAD_SHARING_MODE_DISCIPLINE
import com.stayhealthy.app.model.SquadGroup
import com.stayhealthy.app.model.UserProfile
import com.stayhealthy.app.services.UserProfileRepository.Companion.toUserProfile
import kotlinx.coroutines.tasks.await

data class SquadDashboard(
    val group: SquadGroup,
    val leaderboard: List<MemberDisciplineStats>,
    val weekStartIso: String,
    val weekEndIso: String,
)

class SquadRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val userProfileRepository: UserProfileRepository = UserProfileRepository(firestore),
) {
    private val groupsCollection
        get() = firestore.collection(FirestoreCollections.GROUPS)

    private val usersCollection
        get() = firestore.collection(FirestoreCollections.USERS)

    private val summariesCollection
        get() = firestore.collection(FirestoreCollections.DAILY_SUMMARIES)

    suspend fun createSquad(
        profile: UserProfile,
        groupName: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<SquadGroup> {
        val trimmedName = groupName.trim()
        if (trimmedName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Vui lòng nhập tên Squad."))
        }
        return runCatching {
            val inviteCode = generateUniqueInviteCode()
            val groupRef = groupsCollection.document()
            val group = SquadGroup(
                groupId = groupRef.id,
                name = trimmedName,
                ownerId = profile.userId,
                inviteCode = inviteCode,
                memberIds = listOf(profile.userId),
                sharingMode = SQUAD_SHARING_MODE_DISCIPLINE,
                createdAt = nowMillis,
            )

            val groupData = hashMapOf<String, Any?>(
                "name" to group.name,
                "ownerId" to group.ownerId,
                "inviteCode" to group.inviteCode,
                "memberIds" to group.memberIds,
                "sharingMode" to group.sharingMode,
                "createdAt" to group.createdAt,
            )
            groupRef.set(groupData).await()
            userProfileRepository.updateGroupId(profile.userId, group.groupId, nowMillis).getOrThrow()
            group
        }
    }

    suspend fun joinSquadByCode(
        profile: UserProfile,
        rawInviteCode: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<SquadGroup> {
        val code = InviteCodeGenerator.normalize(rawInviteCode)
        if (!InviteCodeGenerator.isValidFormat(code)) {
            return Result.failure(
                IllegalArgumentException("Mã mời phải gồm 6 ký tự hợp lệ (không chứa O, 0, I, 1)."),
            )
        }
        return runCatching {
            val matchSnapshot = groupsCollection
                .whereEqualTo("inviteCode", code)
                .limit(1)
                .get()
                .await()

            val groupDoc = matchSnapshot.documents.firstOrNull()
                ?: throw IllegalArgumentException("Không tìm thấy Squad với mã mời '$code'.")

            val groupRef = groupDoc.reference
            val joinedGroup = firestore.runTransaction { transaction ->
                val freshSnap = transaction.get(groupRef)
                val group = freshSnap.toSquadGroup()
                    ?: throw IllegalStateException("Nhóm không còn tồn tại.")

                if (profile.userId in group.memberIds) {
                    return@runTransaction group
                }
                if (group.memberIds.size >= SQUAD_MAX_MEMBERS) {
                    throw IllegalStateException("Squad đã đủ tối đa $SQUAD_MAX_MEMBERS thành viên.")
                }

                val updatedMembers = group.memberIds + profile.userId
                // Only update memberIds to satisfy firebase/firestore.rules affectedKeys().hasOnly(['memberIds'])
                transaction.update(groupRef, "memberIds", updatedMembers)
                group.copy(memberIds = updatedMembers)
            }.await()

            userProfileRepository.updateGroupId(profile.userId, joinedGroup.groupId, nowMillis).getOrThrow()
            joinedGroup
        }
    }

    suspend fun leaveSquad(
        profile: UserProfile,
        groupId: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<Unit> = runCatching {
        val groupRef = groupsCollection.document(groupId)
        firestore.runTransaction { transaction ->
            val snap = transaction.get(groupRef)
            val group = snap.toSquadGroup() ?: return@runTransaction
            if (profile.userId !in group.memberIds) return@runTransaction

            val remainingMembers = group.memberIds.filter { it != profile.userId }
            when {
                remainingMembers.isEmpty() && group.ownerId == profile.userId -> {
                    transaction.delete(groupRef)
                }

                group.ownerId == profile.userId -> {
                    transaction.update(
                        groupRef,
                        mapOf(
                            "ownerId" to remainingMembers.first(),
                            "memberIds" to remainingMembers,
                        ),
                    )
                }

                else -> {
                    // Non-owner leave: only modify memberIds to satisfy firestore.rules
                    transaction.update(groupRef, "memberIds", remainingMembers)
                }
            }
        }.await()

        userProfileRepository.updateGroupId(profile.userId, null, nowMillis).getOrThrow()
    }

    /**
     * Loads Squad Kiểu 3 leaderboard reading ONLY `groups`, `users`, and `daily_summaries`
     * (never queries `meal_logs` or `workout_logs`).
     */
    suspend fun loadSquadDashboard(
        groupId: String,
        timezone: String = DEFAULT_TIMEZONE,
        weeksHistory: Int = 12,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<SquadDashboard> = runCatching {
        val group = groupsCollection.document(groupId).get().await().toSquadGroup()
            ?: throw IllegalStateException("Không tìm thấy thông tin Squad.")

        val today = SquadDisciplineCalculator.todayInTimezone(nowMillis, timezone)
        val (weekStart, weekEnd) = SquadDisciplineCalculator.weekRange(today)
        val historyStartIso = DateTimeUtils.formatIsoDate(weekStart.minusWeeks(weeksHistory.toLong()))

        val memberProfiles = group.memberIds.mapNotNull { memberUid ->
            runCatching { usersCollection.document(memberUid).get().await().toUserProfile() }
                .getOrNull()
        }

        val summaries = summariesCollection
            .whereEqualTo("groupId", groupId)
            .whereGreaterThanOrEqualTo("date", historyStartIso)
            .get()
            .await()
            .documents
            .mapNotNull(DailySummaryFirestoreMapper::fromSnapshot)

        val summariesByUser = summaries.groupBy { it.userId }
        val stats = memberProfiles.map { member ->
            SquadDisciplineCalculator.calculateMemberStats(
                profile = member,
                memberSummaries = summariesByUser[member.userId].orEmpty(),
                today = today,
            )
        }

        SquadDashboard(
            group = group,
            leaderboard = SquadDisciplineCalculator.rankMembers(stats),
            weekStartIso = DateTimeUtils.formatIsoDate(weekStart),
            weekEndIso = DateTimeUtils.formatIsoDate(weekEnd),
        )
    }

    private suspend fun generateUniqueInviteCode(): String {
        repeat(5) {
            val candidate = InviteCodeGenerator.generate()
            val existing = groupsCollection
                .whereEqualTo("inviteCode", candidate)
                .limit(1)
                .get()
                .await()
            if (existing.isEmpty) return candidate
        }
        return InviteCodeGenerator.generate()
    }

    private fun DocumentSnapshot.toSquadGroup(): SquadGroup? {
        if (!exists()) return null
        val name = getString("name") ?: return null
        val ownerId = getString("ownerId") ?: return null
        val inviteCode = getString("inviteCode") ?: return null
        @Suppress("UNCHECKED_CAST")
        val memberIds = (get("memberIds") as? List<String>).orEmpty()
        return SquadGroup(
            groupId = id,
            name = name,
            ownerId = ownerId,
            inviteCode = inviteCode,
            memberIds = memberIds,
            sharingMode = getString("sharingMode") ?: SQUAD_SHARING_MODE_DISCIPLINE,
            createdAt = getLong("createdAt") ?: 0L,
        )
    }
}
