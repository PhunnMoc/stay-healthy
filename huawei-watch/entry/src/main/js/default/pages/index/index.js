import app from '@system.app';
import brightness from '@system.brightness';
import storage from '@system.storage';
import vibrator from '@system.vibrator';

import {
    HAPTIC_CUE,
    SESSION_PHASE,
    createSamplePlan,
    createWorkoutSessionEngine,
    formatClock,
} from '../../common/sessionEngine.js';
import { createStorageStore } from '../../common/storageStore.js';
import { createP2pBridge } from '../../common/p2pBridge.js';

export default {
    data: {
        phase: SESSION_PHASE.IDLE,
        hasPlan: false,
        planName: 'Chưa có giáo án',
        planMeta: 'Gửi từ điện thoại hoặc tập mẫu',
        pendingCount: 0,

        exerciseProgress: '1/1',
        exerciseName: '',
        currentSet: 1,
        exerciseSets: 1,
        clockText: '0:00',
        repTargetText: 'Xong hiệp',

        nextExerciseName: '',
        nextSet: 1,
        nextExerciseSets: 1,

        showAbortConfirm: false,

        finishedStatusText: 'HOÀN THÀNH',
        finishedPlanName: '',
        finishedSetsText: '0/0 hiệp',
        finishedDurationText: '0:00',
        syncHintText: 'Đang chờ đồng bộ về điện thoại',
    },

    onInit() {
        this.engine = createWorkoutSessionEngine();
        this.store = createStorageStore(storage);
        this.p2p = createP2pBridge();
        this.loadedPlan = null;
        this.timerId = null;

        this.loadLocalState();
        this.setupP2pListener();
    },

    onDestroy() {
        this.stopTimer();
        this.setKeepScreenOn(false);
        if (this.p2p) {
            this.p2p.stopListening();
        }
    },

    loadLocalState() {
        this.store.loadPlan((_err, plan) => {
            if (plan) {
                this.applyLoadedPlan(plan);
            }
        });
        this.refreshPendingCount(() => {
            this.flushPendingResults();
        });
    },

    setupP2pListener() {
        this.p2p.startListening({
            onPlan: (plan) => {
                this.store.savePlan(plan, (err) => {
                    if (!err) {
                        this.applyLoadedPlan(plan);
                        this.playVibrate('short');
                    }
                });
            },
            onAck: (sessionId) => {
                this.store.removePendingResultBySessionId(sessionId, (_err, remaining) => {
                    this.pendingCount = remaining ? remaining.length : 0;
                    if (this.phase === SESSION_PHASE.FINISHED && this.pendingCount === 0) {
                        this.syncHintText = 'Đã đồng bộ về điện thoại';
                    }
                });
            },
            onInvalid: () => {
                console.warn('[StayHealthy] Ignored malformed P2P payload');
            },
        });
    },

    applyLoadedPlan(plan) {
        this.loadedPlan = plan;
        this.hasPlan = true;
        this.planName = plan.planName;
        const totalSets = plan.exercises.reduce((acc, ex) => acc + ex.sets, 0);
        this.planMeta = plan.exercises.length + ' bài · ' + totalSets + ' hiệp';
    },

    refreshPendingCount(done) {
        this.store.loadPendingResults((_err, items) => {
            this.pendingCount = items ? items.length : 0;
            if (typeof done === 'function') done();
        });
    },

    setKeepScreenOn(keepOn) {
        try {
            brightness.setKeepScreenOn({
                keepScreenOn: keepOn,
                success() {},
                fail(data, code) {
                    console.warn('[StayHealthy] setKeepScreenOn fail: ' + code + ' ' + data);
                },
            });
        } catch (e) {
            console.warn('[StayHealthy] brightness API unavailable');
        }
    },

    playVibrate(mode) {
        try {
            vibrator.vibrate({
                mode: mode === 'long' ? 'long' : 'short',
                success() {},
                fail() {},
            });
        } catch (e) {
            console.warn('[StayHealthy] vibrator API unavailable');
        }
    },

    playCue(cue) {
        if (!cue) return;
        if (cue === HAPTIC_CUE.COUNTDOWN_TICK || cue === HAPTIC_CUE.SET_CONFIRMED) {
            this.playVibrate('short');
        } else if (cue === HAPTIC_CUE.PHASE_COMPLETE || cue === HAPTIC_CUE.WORKOUT_COMPLETE) {
            this.playVibrate('long');
        }
    },

    startTimerIfNeeded() {
        if (!this.engine.isTimerTickRequired()) {
            this.stopTimer();
            return;
        }
        if (this.timerId !== null) return;
        this.timerId = setInterval(() => {
            const cue = this.engine.onTimerTick();
            this.playCue(cue);
            this.syncUiFromEngine();
        }, 1000);
    },

    stopTimer() {
        if (this.timerId !== null) {
            clearInterval(this.timerId);
            this.timerId = null;
        }
    },

    syncUiFromEngine() {
        const st = this.engine.getState();
        this.phase = st.phase;

        if (st.phase === SESSION_PHASE.WORKING_TIME) {
            this.exerciseProgress = (st.exerciseIndex + 1) + '/' + st.totalExercises;
            this.exerciseName = st.exercise.name;
            this.currentSet = st.currentSet;
            this.exerciseSets = st.exercise.sets;
            this.clockText = formatClock(st.remainingSec);
            this.startTimerIfNeeded();
        } else if (st.phase === SESSION_PHASE.WORKING_REP) {
            this.exerciseProgress = (st.exerciseIndex + 1) + '/' + st.totalExercises;
            this.exerciseName = st.exercise.name;
            this.currentSet = st.currentSet;
            this.exerciseSets = st.exercise.sets;
            this.repTargetText =
                st.exercise.targetReps && st.exercise.targetReps > 0
                    ? st.exercise.targetReps + ' reps'
                    : 'Tập xong chạm';
            this.stopTimer();
        } else if (st.phase === SESSION_PHASE.RESTING) {
            this.clockText = formatClock(st.remainingSec);
            this.nextExerciseName = st.nextExercise.name;
            this.nextSet = st.nextSet;
            this.nextExerciseSets = st.nextExercise.sets;
            this.startTimerIfNeeded();
        } else if (st.phase === SESSION_PHASE.FINISHED) {
            this.stopTimer();
            this.setKeepScreenOn(false);
            this.showAbortConfirm = false;
            this.handleWorkoutFinished(st.result);
        } else {
            this.stopTimer();
            this.setKeepScreenOn(false);
            this.showAbortConfirm = false;
        }
    },

    handleWorkoutFinished(result) {
        this.finishedStatusText = result.status === 'COMPLETED' ? 'HOÀN THÀNH' : 'ĐÃ DỪNG';
        this.finishedPlanName = result.planName;
        this.finishedSetsText = result.completedSets + '/' + result.totalSets + ' hiệp';
        this.finishedDurationText = formatClock(result.totalDurationSec);
        this.syncHintText = 'Đang gửi về điện thoại...';

        this.store.enqueuePendingResult(result, (_err, list) => {
            this.pendingCount = list ? list.length : this.pendingCount;
            this.flushPendingResults();
        });
    },

    flushPendingResults() {
        this.p2p.flushPendingResults(this.store, (summary) => {
            if (this.phase === SESSION_PHASE.FINISHED) {
                this.syncHintText =
                    summary.sent > 0
                        ? 'Đã gửi · Chờ xác nhận'
                        : 'Đã lưu offline · Chờ Bluetooth';
            }
        });
    },

    onStartWorkout() {
        const plan = this.loadedPlan || createSamplePlan();
        if (this.engine.start(plan)) {
            this.showAbortConfirm = false;
            this.setKeepScreenOn(true);
            this.playVibrate('short');
            this.syncUiFromEngine();
        }
    },

    onCompleteRepSet() {
        if (this.phase !== SESSION_PHASE.WORKING_REP || this.showAbortConfirm) return;
        const cue = this.engine.completeCurrentRepSet();
        this.playCue(cue);
        this.syncUiFromEngine();
    },

    onAddRest() {
        if (this.engine.addRestSeconds(15)) {
            this.playVibrate('short');
            this.syncUiFromEngine();
        }
    },

    onSkipRest() {
        if (this.engine.skipRest()) {
            this.playVibrate('short');
            this.syncUiFromEngine();
        }
    },

    onRequestAbort() {
        this.showAbortConfirm = true;
    },

    onCancelAbort() {
        this.showAbortConfirm = false;
    },

    onConfirmAbort() {
        const result = this.engine.abortWorkout();
        if (result) {
            this.playVibrate('long');
            this.syncUiFromEngine();
        }
    },

    onResetHome() {
        this.engine.reset();
        this.syncUiFromEngine();
        this.refreshPendingCount();
    },

    onManualFlush() {
        this.flushPendingResults();
    },

    onRootSwipe(e) {
        if (!e || !e.direction) return;
        if (this.showAbortConfirm) return;

        if (
            this.phase === SESSION_PHASE.WORKING_TIME ||
            this.phase === SESSION_PHASE.WORKING_REP ||
            this.phase === SESSION_PHASE.RESTING
        ) {
            if (e.direction === 'left') {
                if (this.engine.nextExercise()) {
                    this.playVibrate('short');
                    this.syncUiFromEngine();
                }
            } else if (e.direction === 'right') {
                if (this.engine.previousExercise()) {
                    this.playVibrate('short');
                    this.syncUiFromEngine();
                }
            }
            return;
        }

        // Allow standard swipe-right to exit app only when not in an active workout.
        if (e.direction === 'right' && this.phase === SESSION_PHASE.IDLE) {
            app.terminate();
        }
    },
};
