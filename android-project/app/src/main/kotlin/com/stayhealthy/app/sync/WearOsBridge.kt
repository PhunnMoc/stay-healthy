package com.stayhealthy.app.sync

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.stayhealthy.shared.SyncPaths
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Samsung Watch (Wear OS) sync bridge using Google Wearable Data Layer API (DataClient).
 * Uses DataClient rather than MessageClient so offline workout results queue automatically.
 */
class WearOsBridge(context: Context) : WatchSyncBridge {
    private val dataClient: DataClient = Wearable.getDataClient(context.applicationContext)

    override suspend fun sendWorkoutPlan(planJson: String): Result<Unit> = runCatching {
        val request = PutDataMapRequest.create(SyncPaths.WORKOUT_PLAN_PATH).apply {
            dataMap.putString(SyncPaths.KEY_PAYLOAD_JSON, planJson)
            dataMap.putLong(SyncPaths.KEY_UPDATED_AT, System.currentTimeMillis())
        }.asPutDataRequest().setUrgent()

        dataClient.putDataItem(request).await()
        Unit
    }

    override fun observeWorkoutResults(): Flow<String> = callbackFlow {
        val listener = DataClient.OnDataChangedListener { events ->
            for (event in events) {
                if (event.type != DataEvent.TYPE_CHANGED) continue
                val path = event.dataItem.uri.path ?: continue
                if (!path.startsWith(SyncPaths.WORKOUT_RESULTS_PREFIX)) continue

                val payloadJson = DataMapItem.fromDataItem(event.dataItem)
                    .dataMap
                    .getString(SyncPaths.KEY_PAYLOAD_JSON)
                if (!payloadJson.isNullOrBlank()) {
                    trySend(payloadJson)
                }
            }
        }

        dataClient.addListener(listener)
        awaitClose { dataClient.removeListener(listener) }
    }

    override suspend fun acknowledgeWorkoutResult(sessionId: String): Result<Unit> = runCatching {
        val uri = Uri.Builder()
            .scheme(PutDataRequest.WEAR_URI_SCHEME)
            .path(SyncPaths.workoutResultPath(sessionId))
            .build()
        dataClient.deleteDataItems(uri, DataClient.FILTER_PREFIX).await()
        Unit
    }
}
