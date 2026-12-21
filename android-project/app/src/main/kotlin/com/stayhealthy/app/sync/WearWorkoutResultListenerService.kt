package com.stayhealthy.app.sync

import android.util.Log
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService
import com.stayhealthy.shared.SyncJson
import com.stayhealthy.shared.SyncPaths

/**
 * Background listener receiving queued Wear OS workout results even when :app is closed.
 * Dev 1 + Dev 2: wire this into FirestoreWorkoutRepository.saveWorkoutResult(result)
 * using result.sessionId as the document ID for idempotency, then delete the DataItem.
 */
class WearWorkoutResultListenerService : WearableListenerService() {
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            val path = event.dataItem.uri.path ?: continue
            if (!path.startsWith(SyncPaths.WORKOUT_RESULTS_PREFIX)) continue

            val payloadJson = DataMapItem.fromDataItem(event.dataItem)
                .dataMap
                .getString(SyncPaths.KEY_PAYLOAD_JSON) ?: continue

            runCatching { SyncJson.decodeResult(payloadJson) }
                .onSuccess { result ->
                    Log.i(TAG, "Received workout result session=${result.sessionId} status=${result.status}")
                    // TODO(Dev 1): Persist to Firestore workout_logs/{sessionId} & update daily_summaries,
                    // then call WearOsBridge(this).acknowledgeWorkoutResult(result.sessionId).
                }
                .onFailure { error ->
                    Log.e(TAG, "Failed to decode WorkoutResultPayload from $path", error)
                }
        }
    }

    private companion object {
        const val TAG = "WearResultListener"
    }
}
