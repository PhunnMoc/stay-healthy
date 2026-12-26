// Placeholder stub for Huawei Wear Engine Lite Wearable JS SDK.
//
// Once Issue #2 (Huawei Developer verification + Wear Engine permission) is completed:
// 1. Download "Wear Engine SDK (Lite Wearable Devices)" from HUAWEI Developers.
// 2. Replace this file with the official `wearengine.js` from the SDK package.
//
// In DevEco Simulator (without real Wear Engine), this stub allows the app to run
// cleanly without crashing on import.

export class Builder {
    constructor() {
        this.messageInfo = '';
    }

    setDescription(description) {
        this.description = description;
        return this;
    }

    setMessage(data) {
        this.messageInfo = data;
        return this;
    }
}

export class Message {
    constructor(builder) {
        this.builder = builder;
    }
}

export class P2pClient {
    constructor() {
        this.peerPkgName = '';
        this.peerFingerPrint = '';
        this.receiver = null;
    }

    setPeerPkgName(pkgName) {
        this.peerPkgName = pkgName;
    }

    setPeerFingerPrint(fingerprint) {
        this.peerFingerPrint = fingerprint;
    }

    registerReceiver(callback) {
        this.receiver = callback;
        if (callback && typeof callback.onSuccess === 'function') {
            callback.onSuccess();
        }
    }

    unregisterReceiver(callback) {
        this.receiver = null;
        if (callback && typeof callback.onSuccess === 'function') {
            callback.onSuccess();
        }
    }

    send(_message, callback) {
        if (callback && typeof callback.onFailure === 'function') {
            callback.onFailure();
        }
        if (callback && typeof callback.onSendResult === 'function') {
            // 206 = Wear Engine stub / phone unreachable
            callback.onSendResult({ code: 206, data: 'wearengine.js stub active' });
        }
    }
}
