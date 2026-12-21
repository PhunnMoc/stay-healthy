package com.stayhealthy.wear.sync

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.stayhealthy.shared.SyncJson
import com.stayhealthy.shared.SyncPaths
import com.stayhealthy.shared.WorkoutPlanPayload
import com.stayhealthy.shared.WorkoutResultPayload
import kotlinx.coroutines.tasks.await

private const val PREFS_NAME = "stay_healthy_wear_cache"
private const val KEY_LATEST_PLAN_JSON = "latest_workout_plan_json"

/**
 * Local offline storage on the watch so workouts run completely independently in the gym.
 */
class LocalWatchPlanStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun savePlanJson(planJson: String) {
        prefs.edit().putString(KEY_LATEST_PLAN_JSON, planJson).apply()
    }

    fun loadLatestPlan(): WorkoutPlanPayload? {
        val raw = prefs.getString(KEY_LATEST_PLAN_JSON, null) ?: return null
        return runCatching { SyncJson.decodePlan(raw) }.getOrNull()
    }
}

/**
 * Receives WorkoutPlanPayload JSON pushed from :app and caches it locally on the watch.
 */
class PhonePlanListenerService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val store = LocalWatchPlanStore(this)
        for (event in dataEvents) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            if (event.dataItem.uri.path != SyncPaths.WORKOUT_PLAN_PATH) continue

            val payloadJson = DataMapItem.fromDataItem(event.dataItem)
                .dataMap
                .getString(SyncPaths.KEY_PAYLOAD_JSON) ?: continue

            runCatching { SyncJson.decodePlan(payloadJson) }
                .onSuccess { plan ->
                    store.savePlanJson(payloadJson)
                    Log.i(TAG, "Cached workout plan '${plan.planName}' (${plan.exercises.size} exercises)")
                }
                .onFailure { error ->
                    Log.e(TAG, "Invalid WorkoutPlanPayload received from phone", error)
                }
        }
    }

    private companion object {
        const val TAG = "PhonePlanListener"
    }
}

/**
 * Queues WorkoutResultPayload onto Wearable DataClient so Bluetooth reconnection automatically
 * delivers the result to :app without data loss.
 */
class WearResultSender(context: Context) {
    private val dataClient = Wearable.getDataClient(context.applicationContext)

    suspend fun enqueueResult(result: WorkoutResultPayload): Result<Unit> = runCatching {
        val request = PutDataMapRequest.create(SyncPaths.workoutResultPath(result.sessionId)).apply {
            dataMap.putString(SyncPaths.KEY_SESSION_ID, result.sessionId)
            dataMap.putString(SyncPaths.KEY_PAYLOAD_JSON, SyncJson.encodeResult(result))
            dataMap.putLong(SyncPaths.KEY_UPDATED_AT, System.currentTimeMillis())
        }.asPutDataRequest().setUrgent()

        dataClient.putDataItem(request).await()
        Unit
    }
}
