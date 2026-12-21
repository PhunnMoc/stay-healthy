package com.stayhealthy.shared

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncContractTest {
    @Test
    fun roundTripsWorkoutPlanPayload() {
        val original = WorkoutPlanPayload(
            planId = "plan_push",
            planName = "Push Day",
            updatedAt = 1766200000000L,
            exercises = listOf(
                ExerciseItem(
                    id = "ex_1",
                    name = "Bench Press",
                    type = ExerciseType.REP,
                    sets = 4,
                    targetReps = 10,
                    durationSec = 0,
                    restSec = 90,
                ),
                ExerciseItem(
                    id = "ex_2",
                    name = "Plank",
                    type = ExerciseType.TIME,
                    sets = 3,
                    durationSec = 60,
                    restSec = 45,
                ),
            ),
        )

        val encoded = SyncJson.encodePlan(original)
        val decoded = SyncJson.decodePlan(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun roundTripsWorkoutResultPayloadAndIgnoresUnknownFields() {
        val raw = """
            {
              "schemaVersion": 1,
              "sessionId": "550e8400-e29b-41d4-a716-446655440000",
              "planId": "plan_push",
              "planName": "Push Day",
              "source": "HUAWEI_WATCH",
              "status": "ABORTED",
              "startedAt": 1766200000000,
              "completedAt": 1766201200000,
              "totalDurationSec": 1200,
              "completedSets": 4,
              "totalSets": 7,
              "futureField": "ignored"
            }
        """.trimIndent()

        val decoded = SyncJson.decodeResult(raw)
        assertEquals("550e8400-e29b-41d4-a716-446655440000", decoded.sessionId)
        assertEquals(WorkoutSource.HUAWEI_WATCH, decoded.source)
        assertEquals(WorkoutStatus.ABORTED, decoded.status)
        assertEquals(4, decoded.completedSets)
        assertEquals(7, decoded.totalSets)
    }

    @Test
    fun roundTripsSyncAckPayload() {
        val ack = SyncAckPayload(sessionId = "session-123")
        val decoded = SyncJson.decodeAck(SyncJson.encodeAck(ack))
        assertEquals(ack, decoded)
    }
}
