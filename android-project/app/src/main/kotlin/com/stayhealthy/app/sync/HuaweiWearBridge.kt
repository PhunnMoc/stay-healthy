package com.stayhealthy.app.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Phase 1B placeholder for Huawei Watch GT / Watch Fit (Lite Wearable) via Huawei Wear Engine SDK.
 *
 * Implementation checklist (Phase 1B):
 * 1. Add Huawei AppGallery Maven repo & wear-engine dependency to :app/build.gradle.kts.
 * 2. Configure matching peerPkgName and SHA-256 peerFingerPrint for the Lite Wearable .hap.
 * 3. Send WorkoutPlanPayload JSON and SyncAckPayload JSON via P2pClient.send().
 * 4. Receive WorkoutResultPayload JSON via P2pClient.registerReceiver(), emit to Flow,
 *    and send SyncAckPayload after Firestore confirms persistence.
 */
class HuaweiWearBridge : WatchSyncBridge {
    override suspend fun sendWorkoutPlan(planJson: String): Result<Unit> =
        Result.failure(NotImplementedError("HuaweiWearBridge is scheduled for Phase 1B"))

    override fun observeWorkoutResults(): Flow<String> = emptyFlow()

    override suspend fun acknowledgeWorkoutResult(sessionId: String): Result<Unit> =
        Result.failure(NotImplementedError("HuaweiWearBridge is scheduled for Phase 1B"))
}
