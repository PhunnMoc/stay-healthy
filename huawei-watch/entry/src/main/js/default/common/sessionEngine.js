// Pure JS workout session state machine for Huawei Lite Wearable.
// Mirrors android-project/wear/.../WorkoutSessionEngine.kt and SyncContract.kt.

export const HAPTIC_CUE = {
    COUNTDOWN_TICK: 'COUNTDOWN_TICK',
    SET_CONFIRMED: 'SET_CONFIRMED',
    PHASE_COMPLETE: 'PHASE_COMPLETE',
    WORKOUT_COMPLETE: 'WORKOUT_COMPLETE',
};

export const SESSION_PHASE = {
    IDLE: 'IDLE',
    WORKING_TIME: 'WORKING_TIME',
    WORKING_REP: 'WORKING_REP',
    RESTING: 'RESTING',
    FINISHED: 'FINISHED',
};

export const WORKOUT_SOURCE_HUAWEI = 'HUAWEI_WATCH';

export function formatClock(seconds) {
    const safe = Math.max(0, Math.floor(Number(seconds) || 0));
    const mins = Math.floor(safe / 60);
    const secs = safe % 60;
    const secStr = secs < 10 ? '0' + secs : '' + secs;
    return mins + ':' + secStr;
}

export function generateSessionId(nowFn) {
    const now = typeof nowFn === 'function' ? nowFn() : Date.now();
    const rand = Math.floor(Math.random() * 0xffffffff)
        .toString(16)
        .padStart(8, '0');
    return 'hw-' + now.toString(16) + '-' + rand;
}

/**
 * Validates that an object conforms to SyncContract.kt WorkoutPlanPayload.
 */
export function isValidWorkoutPlan(plan) {
    if (!plan || typeof plan !== 'object') return false;
    if (typeof plan.planId !== 'string' || plan.planId.length === 0) return false;
    if (typeof plan.planName !== 'string' || plan.planName.length === 0) return false;
    if (!Array.isArray(plan.exercises) || plan.exercises.length === 0) return false;

    for (let i = 0; i < plan.exercises.length; i++) {
        const ex = plan.exercises[i];
        if (!ex || typeof ex !== 'object') return false;
        if (typeof ex.id !== 'string' || ex.id.length === 0) return false;
        if (typeof ex.name !== 'string' || ex.name.length === 0) return false;
        if (ex.type !== 'TIME' && ex.type !== 'REP') return false;
        if (typeof ex.sets !== 'number' || ex.sets <= 0) return false;
    }
    return true;
}

export function createSamplePlan() {
    return {
        schemaVersion: 1,
        planId: 'sample_lite_plan',
        planName: 'Full Body (Mẫu)',
        updatedAt: Date.now(),
        exercises: [
            {
                id: 'ex_1',
                name: 'Plank',
                type: 'TIME',
                sets: 2,
                targetReps: null,
                durationSec: 30,
                restSec: 15,
            },
            {
                id: 'ex_2',
                name: 'Push-up',
                type: 'REP',
                sets: 2,
                targetReps: 12,
                durationSec: 0,
                restSec: 20,
            },
        ],
    };
}

export function createWorkoutSessionEngine(options) {
    const opts = options || {};
    const clock = typeof opts.clock === 'function' ? opts.clock : () => Date.now();
    const idGenerator =
        typeof opts.idGenerator === 'function'
            ? opts.idGenerator
            : () => generateSessionId(clock);

    let activePlan = null;
    let runnableExercises = [];
    let completedSetsByExercise = [];
    let totalSets = 0;
    let sessionId = '';
    let startedAt = 0;
    let activeExerciseIndex = 0;
    let state = { phase: SESSION_PHASE.IDLE };

    function sumCompletedSets() {
        let sum = 0;
        for (let i = 0; i < completedSetsByExercise.length; i++) {
            sum += completedSetsByExercise[i];
        }
        return sum;
    }

    function findNextIncompleteIndex(startingAt) {
        const count = runnableExercises.length;
        for (let offset = 0; offset < count; offset++) {
            const idx = (startingAt + offset) % count;
            if (completedSetsByExercise[idx] < runnableExercises[idx].sets) {
                return idx;
            }
        }
        return startingAt;
    }

    function buildWorkingState(exerciseIndex) {
        const exercise = runnableExercises[exerciseIndex];
        const currentSet = completedSetsByExercise[exerciseIndex] + 1;
        const completedTotal = sumCompletedSets();

        if (exercise.type === 'TIME') {
            const duration = Math.max(1, Math.floor(exercise.durationSec || 1));
            return {
                phase: SESSION_PHASE.WORKING_TIME,
                planName: activePlan.planName,
                exercise: exercise,
                exerciseIndex: exerciseIndex,
                totalExercises: runnableExercises.length,
                currentSet: currentSet,
                remainingSec: duration,
                totalDurationSec: duration,
                completedSets: completedTotal,
                totalSets: totalSets,
            };
        }

        return {
            phase: SESSION_PHASE.WORKING_REP,
            planName: activePlan.planName,
            exercise: exercise,
            exerciseIndex: exerciseIndex,
            totalExercises: runnableExercises.length,
            currentSet: currentSet,
            completedSets: completedTotal,
            totalSets: totalSets,
        };
    }

    function buildResult(status) {
        const completedAt = Math.max(startedAt, clock());
        const durationSec = Math.max(0, Math.floor((completedAt - startedAt) / 1000));
        return {
            schemaVersion: 1,
            sessionId: sessionId,
            planId: activePlan.planId,
            planName: activePlan.planName,
            source: WORKOUT_SOURCE_HUAWEI,
            status: status,
            startedAt: startedAt,
            completedAt: completedAt,
            totalDurationSec: durationSec,
            completedSets: sumCompletedSets(),
            totalSets: totalSets,
        };
    }

    function completeActiveSet(isRepCompletion) {
        const finishedExercise = runnableExercises[activeExerciseIndex];
        completedSetsByExercise[activeExerciseIndex] += 1;

        const completedTotal = sumCompletedSets();
        if (completedTotal >= totalSets) {
            const result = buildResult('COMPLETED');
            state = {
                phase: SESSION_PHASE.FINISHED,
                result: result,
            };
            return HAPTIC_CUE.WORKOUT_COMPLETE;
        }

        const nextIndex = findNextIncompleteIndex(activeExerciseIndex);
        const nextExercise = runnableExercises[nextIndex];
        const nextSet = completedSetsByExercise[nextIndex] + 1;
        const restSec = Math.max(0, Math.floor(finishedExercise.restSec || 0));

        if (restSec > 0) {
            state = {
                phase: SESSION_PHASE.RESTING,
                planName: activePlan.planName,
                nextExercise: nextExercise,
                nextExerciseIndex: nextIndex,
                totalExercises: runnableExercises.length,
                nextSet: nextSet,
                remainingSec: restSec,
                totalRestSec: restSec,
                completedSets: completedTotal,
                totalSets: totalSets,
            };
        } else {
            activeExerciseIndex = nextIndex;
            state = buildWorkingState(nextIndex);
        }

        return isRepCompletion ? HAPTIC_CUE.SET_CONFIRMED : HAPTIC_CUE.PHASE_COMPLETE;
    }

    function switchExercise(direction) {
        let baseIndex = -1;
        if (state.phase === SESSION_PHASE.WORKING_TIME || state.phase === SESSION_PHASE.WORKING_REP) {
            baseIndex = state.exerciseIndex;
        } else if (state.phase === SESSION_PHASE.RESTING) {
            baseIndex = state.nextExerciseIndex;
        } else {
            return false;
        }

        const count = runnableExercises.length;
        if (count <= 1) return false;

        for (let step = 1; step < count; step++) {
            const candidate = ((baseIndex + direction * step) % count + count) % count;
            if (completedSetsByExercise[candidate] < runnableExercises[candidate].sets) {
                activeExerciseIndex = candidate;
                state = buildWorkingState(candidate);
                return true;
            }
        }
        return false;
    }

    return {
        getState() {
            return state;
        },

        isTimerTickRequired() {
            return (
                state.phase === SESSION_PHASE.WORKING_TIME ||
                state.phase === SESSION_PHASE.RESTING
            );
        },

        start(plan) {
            if (!isValidWorkoutPlan(plan)) return false;
            const validExercises = plan.exercises.filter((ex) => ex && ex.sets > 0);
            if (validExercises.length === 0) return false;

            activePlan = plan;
            runnableExercises = validExercises;
            completedSetsByExercise = validExercises.map(() => 0);
            totalSets = validExercises.reduce((acc, ex) => acc + ex.sets, 0);
            sessionId = idGenerator();
            startedAt = clock();
            activeExerciseIndex = 0;
            state = buildWorkingState(0);
            return true;
        },

        onTimerTick() {
            if (state.phase === SESSION_PHASE.WORKING_TIME) {
                const nextRemaining = Math.max(0, state.remainingSec - 1);
                if (nextRemaining > 0) {
                    state = Object.assign({}, state, { remainingSec: nextRemaining });
                    return nextRemaining <= 3 ? HAPTIC_CUE.COUNTDOWN_TICK : null;
                }
                return completeActiveSet(false);
            }

            if (state.phase === SESSION_PHASE.RESTING) {
                const nextRemaining = Math.max(0, state.remainingSec - 1);
                if (nextRemaining > 0) {
                    state = Object.assign({}, state, { remainingSec: nextRemaining });
                    return nextRemaining <= 3 ? HAPTIC_CUE.COUNTDOWN_TICK : null;
                }
                activeExerciseIndex = state.nextExerciseIndex;
                state = buildWorkingState(state.nextExerciseIndex);
                return HAPTIC_CUE.PHASE_COMPLETE;
            }

            return null;
        },

        completeCurrentRepSet() {
            if (state.phase !== SESSION_PHASE.WORKING_REP) return null;
            return completeActiveSet(true);
        },

        addRestSeconds(deltaSec) {
            if (state.phase !== SESSION_PHASE.RESTING) return false;
            const delta = typeof deltaSec === 'number' ? deltaSec : 15;
            const updatedRemaining = Math.max(1, state.remainingSec + delta);
            state = Object.assign({}, state, {
                remainingSec: updatedRemaining,
                totalRestSec: Math.max(state.totalRestSec, updatedRemaining),
            });
            return true;
        },

        skipRest() {
            if (state.phase !== SESSION_PHASE.RESTING) return false;
            activeExerciseIndex = state.nextExerciseIndex;
            state = buildWorkingState(state.nextExerciseIndex);
            return true;
        },

        nextExercise() {
            return switchExercise(1);
        },

        previousExercise() {
            return switchExercise(-1);
        },

        abortWorkout() {
            if (!activePlan) return null;
            if (state.phase === SESSION_PHASE.IDLE || state.phase === SESSION_PHASE.FINISHED) {
                return null;
            }
            const result = buildResult('ABORTED');
            state = {
                phase: SESSION_PHASE.FINISHED,
                result: result,
            };
            return result;
        },

        reset() {
            activePlan = null;
            runnableExercises = [];
            completedSetsByExercise = [];
            totalSets = 0;
            sessionId = '';
            startedAt = 0;
            activeExerciseIndex = 0;
            state = { phase: SESSION_PHASE.IDLE };
        },
    };
}
