// Local persistence wrapper for Huawei Lite Wearable (@system.storage).
// Lite Wearable @system.storage limits values to 128 bytes per key, so JSON payloads
// are automatically split into fixed-size UTF-8-safe chunks under a key prefix.

import { isValidWorkoutPlan } from './sessionEngine.js';

const PLAN_PREFIX = 'sh_plan';
const PENDING_PREFIX = 'sh_pending';
// Conservative chunk length so even multi-byte Vietnamese UTF-8 characters stay < 128 bytes.
const DEFAULT_CHUNK_CHARS = 36;
const MAX_PENDING_RESULTS = 10;

function kvGet(backend, key, onDone) {
    backend.get({
        key: key,
        default: '',
        success(data) {
            onDone(null, typeof data === 'string' ? data : '');
        },
        fail(data, code) {
            onDone({ data, code }, '');
        },
    });
}

function kvSet(backend, key, value, onDone) {
    backend.set({
        key: key,
        value: value,
        success() {
            onDone(null);
        },
        fail(data, code) {
            onDone({ data, code });
        },
    });
}

function kvDelete(backend, key, onDone) {
    backend.delete({
        key: key,
        success() {
            onDone(null);
        },
        fail() {
            // Ignore missing key on delete.
            onDone(null);
        },
    });
}

function writeChunked(backend, prefix, text, chunkSize, callback) {
    const chunks = [];
    for (let i = 0; i < text.length; i += chunkSize) {
        chunks.push(text.slice(i, i + chunkSize));
    }

    kvGet(backend, prefix + '_n', (_err, oldCountRaw) => {
        const oldCount = parseInt(oldCountRaw, 10) || 0;
        let idx = 0;

        function writeNext() {
            if (idx >= chunks.length) {
                kvSet(backend, prefix + '_n', String(chunks.length), (countErr) => {
                    if (countErr) {
                        callback(countErr);
                        return;
                    }
                    cleanupStale(chunks.length);
                });
                return;
            }
            const current = idx;
            idx += 1;
            kvSet(backend, prefix + '_' + current, chunks[current], (err) => {
                if (err) {
                    callback(err);
                    return;
                }
                writeNext();
            });
        }

        function cleanupStale(staleIdx) {
            if (staleIdx >= oldCount) {
                callback(null);
                return;
            }
            kvDelete(backend, prefix + '_' + staleIdx, () => {
                cleanupStale(staleIdx + 1);
            });
        }

        writeNext();
    });
}

function readChunked(backend, prefix, callback) {
    kvGet(backend, prefix + '_n', (err, countRaw) => {
        if (err || !countRaw) {
            callback(null, '');
            return;
        }
        const count = parseInt(countRaw, 10);
        if (!count || count <= 0) {
            callback(null, '');
            return;
        }

        const parts = [];
        let idx = 0;

        function readNext() {
            if (idx >= count) {
                callback(null, parts.join(''));
                return;
            }
            const current = idx;
            idx += 1;
            kvGet(backend, prefix + '_' + current, (chunkErr, value) => {
                if (chunkErr) {
                    callback(chunkErr, '');
                    return;
                }
                parts.push(value || '');
                readNext();
            });
        }

        readNext();
    });
}

export function createStorageStore(storageBackend, options) {
    const chunkSize =
        options && typeof options.chunkSize === 'number'
            ? options.chunkSize
            : DEFAULT_CHUNK_CHARS;

    return {
        /**
         * Validates and persists a WorkoutPlanPayload JSON string or object.
         * Malformed data is rejected without overwriting an existing valid plan.
         */
        savePlan(planOrJson, callback) {
            const done = typeof callback === 'function' ? callback : () => {};
            let parsed = planOrJson;
            if (typeof planOrJson === 'string') {
                try {
                    parsed = JSON.parse(planOrJson);
                } catch (_e) {
                    done(new Error('Invalid workout plan JSON'));
                    return;
                }
            }
            if (!isValidWorkoutPlan(parsed)) {
                done(new Error('Workout plan schema validation failed'));
                return;
            }

            const serialized = JSON.stringify(parsed);
            writeChunked(storageBackend, PLAN_PREFIX, serialized, chunkSize, (err) => {
                done(err, err ? null : parsed);
            });
        },

        loadPlan(callback) {
            const done = typeof callback === 'function' ? callback : () => {};
            readChunked(storageBackend, PLAN_PREFIX, (err, raw) => {
                if (err || !raw) {
                    done(null, null);
                    return;
                }
                try {
                    const parsed = JSON.parse(raw);
                    if (isValidWorkoutPlan(parsed)) {
                        done(null, parsed);
                    } else {
                        done(null, null);
                    }
                } catch (_e) {
                    done(null, null);
                }
            });
        },

        loadPendingResults(callback) {
            const done = typeof callback === 'function' ? callback : () => {};
            readChunked(storageBackend, PENDING_PREFIX, (err, raw) => {
                if (err || !raw) {
                    done(null, []);
                    return;
                }
                try {
                    const parsed = JSON.parse(raw);
                    done(null, Array.isArray(parsed) ? parsed : []);
                } catch (_e) {
                    done(null, []);
                }
            });
        },

        enqueuePendingResult(resultPayload, callback) {
            const done = typeof callback === 'function' ? callback : () => {};
            if (!resultPayload || !resultPayload.sessionId) {
                done(new Error('Invalid workout result payload'));
                return;
            }

            this.loadPendingResults((_err, existing) => {
                const filtered = existing.filter(
                    (item) => item && item.sessionId !== resultPayload.sessionId
                );
                filtered.push(resultPayload);
                // Keep queue bounded so Lite Wearable storage/RAM stays lean.
                const bounded =
                    filtered.length > MAX_PENDING_RESULTS
                        ? filtered.slice(filtered.length - MAX_PENDING_RESULTS)
                        : filtered;

                writeChunked(
                    storageBackend,
                    PENDING_PREFIX,
                    JSON.stringify(bounded),
                    chunkSize,
                    (writeErr) => {
                        done(writeErr, bounded);
                    }
                );
            });
        },

        /**
         * Removes a queued WorkoutResultPayload ONLY after receiving SyncAckPayload
         * with a matching sessionId from the phone app.
         */
        removePendingResultBySessionId(sessionId, callback) {
            const done = typeof callback === 'function' ? callback : () => {};
            if (!sessionId) {
                done(null, []);
                return;
            }
            this.loadPendingResults((_err, existing) => {
                const remaining = existing.filter(
                    (item) => item && item.sessionId !== sessionId
                );
                writeChunked(
                    storageBackend,
                    PENDING_PREFIX,
                    JSON.stringify(remaining),
                    chunkSize,
                    (writeErr) => {
                        done(writeErr, remaining);
                    }
                );
            });
        },
    };
}
