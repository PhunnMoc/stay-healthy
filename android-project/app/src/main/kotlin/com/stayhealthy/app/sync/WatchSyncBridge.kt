package com.stayhealthy.app.sync

import kotlinx.coroutines.flow.Flow

/**
 * Unified watch sync abstraction on :app hiding Wear OS vs Huawei Wear Engine differences.
 */
interface WatchSyncBridge {
    suspend fun sendWorkoutPlan(planJson: String): Result<Unit>
    fun observeWorkoutResults(): Flow<String>
    suspend fun acknowledgeWorkoutResult(sessionId: String): Result<Unit>
}
