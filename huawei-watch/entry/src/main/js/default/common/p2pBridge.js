// Thin Wear Engine P2P adapter for Stay Healthy Lite Wearable.
// Routes incoming WorkoutPlanPayload and SyncAckPayload JSON, and flushes
// pending WorkoutResultPayload items sequentially without deleting until ACK arrives.

import { P2pClient, Message, Builder } from './wearengine.js';
import { isValidWorkoutPlan } from './sessionEngine.js';

export const PHONE_PACKAGE_NAME = 'com.stayhealthy.app';
// Replace with the SHA-256 signing fingerprint (uppercase, no colons) from Issue #1 / #2.
export const PHONE_SHA256_FINGERPRINT = 'REPLACE_WITH_ANDROID_APP_SHA256_NO_COLONS';

export function parseIncomingP2pPayload(rawText) {
    if (typeof rawText !== 'string' || rawText.length === 0) {
        return { kind: 'INVALID' };
    }
    let parsed;
    try {
        parsed = JSON.parse(rawText);
    } catch (_e) {
        return { kind: 'INVALID' };
    }

    if (!parsed || typeof parsed !== 'object') {
        return { kind: 'INVALID' };
    }

    if (parsed.type === 'ACK' && typeof parsed.sessionId === 'string' && parsed.sessionId.length > 0) {
        return {
            kind: 'ACK',
            sessionId: parsed.sessionId,
        };
    }

    if (isValidWorkoutPlan(parsed)) {
        return {
            kind: 'PLAN',
            plan: parsed,
        };
    }

    return { kind: 'INVALID' };
}

export function createP2pBridge(options) {
    const opts = options || {};
    const ClientCtor = opts.P2pClient || P2pClient;
    const MessageCtor = opts.Message || Message;
    const BuilderCtor = opts.Builder || Builder;
    const peerPkgName = opts.peerPkgName || PHONE_PACKAGE_NAME;
    const peerFingerPrint = opts.peerFingerPrint || PHONE_SHA256_FINGERPRINT;

    const client = new ClientCtor();
    client.setPeerPkgName(peerPkgName);
    if (typeof client.setPeerFingerPrint === 'function' && peerFingerPrint) {
        client.setPeerFingerPrint(peerFingerPrint);
    }

    let registered = false;

    function extractMessageText(message) {
        if (typeof message === 'string') return message;
        if (message && typeof message.data === 'string') return message.data;
        if (message && typeof message.messageInfo === 'string') return message.messageInfo;
        return '';
    }

    return {
        startListening(handlers) {
            const onPlan = handlers && typeof handlers.onPlan === 'function' ? handlers.onPlan : () => {};
            const onAck = handlers && typeof handlers.onAck === 'function' ? handlers.onAck : () => {};
            const onInvalid =
                handlers && typeof handlers.onInvalid === 'function' ? handlers.onInvalid : () => {};

            client.registerReceiver({
                onSuccess() {
                    registered = true;
                },
                onFailure() {
                    registered = false;
                },
                onReceiveMessage(message) {
                    const text = extractMessageText(message);
                    const envelope = parseIncomingP2pPayload(text);
                    if (envelope.kind === 'PLAN') {
                        onPlan(envelope.plan);
                    } else if (envelope.kind === 'ACK') {
                        onAck(envelope.sessionId);
                    } else {
                        onInvalid(text);
                    }
                },
            });
        },

        stopListening() {
            if (!registered) return;
            registered = false;
            client.unregisterReceiver({
                onSuccess() {},
                onFailure() {},
            });
        },

        sendResult(resultPayload, callback) {
            const done = typeof callback === 'function' ? callback : () => {};
            const json = JSON.stringify(resultPayload);
            const builder = new BuilderCtor();
            builder.setDescription('workout_result');
            builder.setMessage(json);
            const msg = new MessageCtor(builder);

            let settled = false;
            function finish(ok, code) {
                if (settled) return;
                settled = true;
                done(ok, code);
            }

            client.send(msg, {
                onSuccess() {},
                onFailure() {
                    finish(false, -1);
                },
                onSendResult(resultCode) {
                    const code = resultCode && typeof resultCode.code === 'number' ? resultCode.code : -1;
                    // Huawei Wear Engine code 207 = message sent successfully to phone.
                    finish(code === 207, code);
                },
                onSendProgress() {},
            });
        },

        /**
         * Sends all queued WorkoutResultPayload items sequentially.
         * Does NOT delete items locally — deletion happens exclusively on ACK.
         */
        flushPendingResults(store, callback) {
            const done = typeof callback === 'function' ? callback : () => {};
            const self = this;
            store.loadPendingResults((_err, items) => {
                if (!items || items.length === 0) {
                    done({ attempted: 0, sent: 0 });
                    return;
                }

                let idx = 0;
                let sent = 0;

                function sendNext() {
                    if (idx >= items.length) {
                        done({ attempted: items.length, sent: sent });
                        return;
                    }
                    const current = items[idx];
                    idx += 1;
                    self.sendResult(current, (ok) => {
                        if (ok) sent += 1;
                        sendNext();
                    });
                }

                sendNext();
            });
        },
    };
}
