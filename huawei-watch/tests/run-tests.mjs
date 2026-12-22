import test from 'node:test';
import assert from 'node:assert/strict';

import {
    HAPTIC_CUE,
    SESSION_PHASE,
    WORKOUT_SOURCE_HUAWEI,
    createWorkoutSessionEngine,
    formatClock,
} from '../entry/src/main/js/default/common/sessionEngine.js';
import { createStorageStore } from '../entry/src/main/js/default/common/storageStore.js';
import {
    createP2pBridge,
    parseIncomingP2pPayload,
} from '../entry/src/main/js/default/common/p2pBridge.js';

function makeInMemoryStorage(maxBytes = 128) {
    const map = new Map();
    return {
        _map: map,
        get({ key, default: def = '', success }) {
            success(map.has(key) ? map.get(key) : def);
        },
        set({ key, value, success, fail }) {
            const byteLen = Buffer.byteLength(String(value), 'utf8');
            if (byteLen > maxBytes) {
                fail('Value exceeds 128-byte Lite Wearable limit', 202);
                return;
            }
            map.set(key, String(value));
            success();
        },
        delete({ key, success }) {
            map.delete(key);
            success();
        },
    };
}

function makePlan() {
    return {
        schemaVersion: 1,
        planId: 'plan_push',
        planName: 'Push Day Ngực Vai',
        updatedAt: 1766200000000,
        exercises: [
            {
                id: 'ex_1',
                name: 'Plank',
                type: 'TIME',
                sets: 2,
                targetReps: null,
                durationSec: 4,
                restSec: 3,
            },
            {
                id: 'ex_2',
                name: 'Đẩy Ngực',
                type: 'REP',
                sets: 2,
                targetReps: 10,
                durationSec: 0,
                restSec: 5,
            },
        ],
    };
}

test('sessionEngine runs TIME/REP, 3-2-1 haptics, +15s, skip, swipe preserving progress, and HUAWEI_WATCH result', () => {
    let now = 1_766_200_000_000;
    const engine = createWorkoutSessionEngine({
        clock: () => now,
        idGenerator: () => 'sess-huawei-001',
    });

    assert.equal(engine.start(makePlan()), true);
    assert.equal(engine.getState().phase, SESSION_PHASE.WORKING_TIME);
    assert.equal(formatClock(engine.getState().remainingSec), '0:04');

    // 4 -> 3 -> 2 -> 1 -> 0 (transitions to RESTING)
    assert.equal(engine.onTimerTick(), HAPTIC_CUE.COUNTDOWN_TICK); // 3
    assert.equal(engine.onTimerTick(), HAPTIC_CUE.COUNTDOWN_TICK); // 2
    assert.equal(engine.onTimerTick(), HAPTIC_CUE.COUNTDOWN_TICK); // 1
    assert.equal(engine.onTimerTick(), HAPTIC_CUE.PHASE_COMPLETE); // 0 -> RESTING
    assert.equal(engine.getState().phase, SESSION_PHASE.RESTING);
    assert.equal(engine.getState().remainingSec, 3);

    // +15s rest
    assert.equal(engine.addRestSeconds(15), true);
    assert.equal(engine.getState().remainingSec, 18);

    // Swipe next while resting -> jumps to REP exercise 2 (preserving 1 completed set on ex_1)
    assert.equal(engine.nextExercise(), true);
    assert.equal(engine.getState().phase, SESSION_PHASE.WORKING_REP);
    assert.equal(engine.getState().exercise.id, 'ex_2');
    assert.equal(engine.getState().currentSet, 1);

    // Complete both REP sets on ex_2
    assert.equal(engine.completeCurrentRepSet(), HAPTIC_CUE.SET_CONFIRMED);
    assert.equal(engine.getState().phase, SESSION_PHASE.RESTING);
    assert.equal(engine.skipRest(), true);
    assert.equal(engine.getState().currentSet, 2);

    assert.equal(engine.completeCurrentRepSet(), HAPTIC_CUE.SET_CONFIRMED);
    assert.equal(engine.getState().phase, SESSION_PHASE.RESTING);
    // Next incomplete should wrap back to ex_1 set 2
    assert.equal(engine.getState().nextExercise.id, 'ex_1');
    assert.equal(engine.getState().nextSet, 2);

    assert.equal(engine.skipRest(), true);
    assert.equal(engine.getState().phase, SESSION_PHASE.WORKING_TIME);
    assert.equal(engine.getState().currentSet, 2);

    now += 600_000;
    engine.onTimerTick();
    engine.onTimerTick();
    engine.onTimerTick();
    const finalCue = engine.onTimerTick();
    assert.equal(finalCue, HAPTIC_CUE.WORKOUT_COMPLETE);

    const finished = engine.getState();
    assert.equal(finished.phase, SESSION_PHASE.FINISHED);
    assert.deepEqual(finished.result, {
        schemaVersion: 1,
        sessionId: 'sess-huawei-001',
        planId: 'plan_push',
        planName: 'Push Day Ngực Vai',
        source: WORKOUT_SOURCE_HUAWEI,
        status: 'COMPLETED',
        startedAt: 1_766_200_000_000,
        completedAt: 1_766_200_600_000,
        totalDurationSec: 600,
        completedSets: 4,
        totalSets: 4,
    });
});

test('sessionEngine abort records ABORTED status with partial completedSets', () => {
    let now = 1_000_000;
    const engine = createWorkoutSessionEngine({
        clock: () => now,
        idGenerator: () => 'sess-abort',
    });

    engine.start(makePlan());
    engine.nextExercise(); // REP ex_2
    engine.completeCurrentRepSet(); // 1 set done
    now += 120_000;

    const result = engine.abortWorkout();
    assert.equal(result.status, 'ABORTED');
    assert.equal(result.source, 'HUAWEI_WATCH');
    assert.equal(result.completedSets, 1);
    assert.equal(result.totalSets, 4);
    assert.equal(result.totalDurationSec, 120);
});

test('storageStore chunks Vietnamese JSON under 128 bytes and rejects malformed plan without overwriting', async () => {
    const backend = makeInMemoryStorage(128);
    const store = createStorageStore(backend);
    const validPlan = makePlan();

    await new Promise((resolve, reject) => {
        store.savePlan(validPlan, (err) => (err ? reject(err) : resolve()));
    });

    // Reject malformed JSON and schema-invalid payload without touching saved validPlan
    await new Promise((resolve) => {
        store.savePlan('{bad json', (err) => {
            assert.ok(err);
            resolve();
        });
    });
    await new Promise((resolve) => {
        store.savePlan({ planId: 'x', exercises: [] }, (err) => {
            assert.ok(err);
            resolve();
        });
    });

    const loaded = await new Promise((resolve) => {
        store.loadPlan((_err, plan) => resolve(plan));
    });
    assert.deepEqual(loaded, validPlan);
});

test('p2pBridge routes PLAN/ACK, flushes pending results sequentially, and deletes only matching sessionId on ACK', async () => {
    const backend = makeInMemoryStorage(128);
    const store = createStorageStore(backend);

    const r1 = {
        schemaVersion: 1,
        sessionId: 'sess-1',
        planId: 'p1',
        planName: 'Push',
        source: 'HUAWEI_WATCH',
        status: 'COMPLETED',
        startedAt: 1000,
        completedAt: 2000,
        totalDurationSec: 1,
        completedSets: 2,
        totalSets: 2,
    };
    const r2 = Object.assign({}, r1, { sessionId: 'sess-2', status: 'ABORTED' });

    await new Promise((res) => store.enqueuePendingResult(r1, res));
    await new Promise((res) => store.enqueuePendingResult(r2, res));

    const sentPayloads = [];
    let receiverCb = null;

    class MockBuilder {
        setDescription(d) { this.d = d; return this; }
        setMessage(m) { this.m = m; return this; }
    }
    class MockMessage {
        constructor(b) { this.data = b.m; }
    }
    class MockClient {
        setPeerPkgName(p) { this.pkg = p; }
        setPeerFingerPrint(f) { this.fp = f; }
        registerReceiver(cb) { receiverCb = cb; cb.onSuccess(); }
        unregisterReceiver(cb) { receiverCb = null; cb.onSuccess(); }
        send(msg, cb) {
            sentPayloads.push(JSON.parse(msg.data));
            cb.onSendResult({ code: 207 });
        }
    }

    const bridge = createP2pBridge({
        P2pClient: MockClient,
        Message: MockMessage,
        Builder: MockBuilder,
    });

    const receivedPlans = [];
    const ackedIds = [];
    bridge.startListening({
        onPlan: (p) => receivedPlans.push(p),
        onAck: (id) => {
            ackedIds.push(id);
            store.removePendingResultBySessionId(id);
        },
    });

    // Flush sends both, deletes NEITHER until ACK arrives
    const summary = await new Promise((res) => bridge.flushPendingResults(store, res));
    assert.deepEqual(summary, { attempted: 2, sent: 2 });
    assert.deepEqual(
        sentPayloads.map((p) => p.sessionId),
        ['sess-1', 'sess-2']
    );

    let pending = await new Promise((res) => store.loadPendingResults((_e, items) => res(items)));
    assert.equal(pending.length, 2);

    // Receive ACK for sess-1 only
    receiverCb.onReceiveMessage({ data: JSON.stringify({ type: 'ACK', sessionId: 'sess-1' }) });
    assert.deepEqual(ackedIds, ['sess-1']);

    pending = await new Promise((res) => store.loadPendingResults((_e, items) => res(items)));
    assert.deepEqual(
        pending.map((p) => p.sessionId),
        ['sess-2']
    );

    // Receive valid plan and malformed payload
    receiverCb.onReceiveMessage({ data: JSON.stringify(makePlan()) });
    receiverCb.onReceiveMessage({ data: 'not-json' });
    assert.equal(receivedPlans.length, 1);
    assert.equal(parseIncomingP2pPayload('{"type":"ACK"}').kind, 'INVALID');

    bridge.stopListening();
    assert.equal(receiverCb, null);
});
