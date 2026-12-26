# Huawei Watch Module (`huawei-watch/`)

Module cho **Huawei Watch GT / Watch Fit (Lite Wearable — JS / FA model)**, mở bằng **DevEco Studio**.

## 1. Cấu trúc mã nguồn

```text
huawei-watch/
├── entry/src/main/
│   ├── config.json                                   # Cấu hình FA model (deviceType: liteWearable)
│   └── js/default/
│       ├── app.js                                    # Entry point
│       ├── common/
│       │   ├── sessionEngine.js                      # State machine TIME/REP/Rest/Swipe/Abort (khớp :wear)
│       │   ├── storageStore.js                       # Wrapper @system.storage tự động chia chunk <128 byte
│       │   ├── p2pBridge.js                          # Adapter Wear Engine P2P + hàng đợi ACK
│       │   └── wearengine.js                         # Stub tạm — thay bằng SDK chính thức sau Issue #2
│       └── pages/index/
│           ├── index.hml                             # UI màn tròn tương phản cao
│           ├── index.css                             # Style tối ưu 454×454px
│           └── index.js                              # Controller + keepScreenOn + vibrator + swipe
└── tests/
    └── run-tests.mjs                                 # Unit test Node.js cho engine, chunked storage & P2P ACK
```

## 2. Lưu ý kỹ thuật Lite Wearable (Watch GT / Watch Fit)

- **Giữ sáng màn hình khi chạy buổi tập:** Gọi `brightness.setKeepScreenOn({ keepScreenOn: true })` khi bắt đầu buổi tập và đặt lại `keepScreenOn: false` ngay khi hoàn thành, dừng buổi tập hoặc `onDestroy()` để tránh hệ điều hành tạm dừng timer mà vẫn tiết kiệm pin.
- **Rung phân tầng:** Dùng `@system.vibrator` với `mode: 'short'` cho `3-2-1` / xác nhận xong hiệp `REP` và `mode: 'long'` khi hết hiệp / hết nghỉ / kết thúc buổi tập.
- **Hàng đợi chống mất kết quả tập (Offline Queue + ACK):**
  - `@system.storage` trên Lite Wearable giới hạn giá trị tối đa **128 byte/key**, nên `storageStore.js` tự động chia nhỏ chuỗi JSON thành từng chunk 36 ký tự UTF-8 an toàn.
  - Sau khi đẩy `WorkoutResultPayload` sang `:app` qua Wear Engine P2P, **chỉ xóa bản ghi khỏi hàng đợi khi nhận được gói `SyncAckPayload`** có trùng `sessionId`.
  - Dữ liệu JSON lỗi / thiếu trường bị bỏ qua an toàn, không ghi đè giáo án hợp lệ đang lưu.

## 3. Tích hợp Wear Engine SDK thật (sau khi hoàn thành Issue #2)

1. Hoàn tất xác minh tài khoản Huawei Developer và xin quyền **Wear Engine** trên AppGallery Connect (Issue #2).
2. Tải **Wear Engine SDK (Lite Wearable Devices)** từ HUAWEI Developers và ghi đè file `wearengine.js` chính thức vào:
   `huawei-watch/entry/src/main/js/default/common/wearengine.js`
3. Cập nhật hằng số `PHONE_SHA256_FINGERPRINT` (chuỗi SHA-256 chữ hoa, không có dấu `:`) trong `huawei-watch/entry/src/main/js/default/common/p2pBridge.js` theo keystore của `:app`.
4. Mở thư mục `huawei-watch/` bằng **DevEco Studio**, ký `.p7b` debug profile và build file `.hap` để nạp lên Watch GT / Watch Fit qua DevEco Assistant.

## 4. Chạy Unit Test cục bộ (Node.js 22+)

```bash
node --test huawei-watch/tests/run-tests.mjs
```

## 5. Hợp đồng JSON (khớp 100% với `:shared/SyncContract.kt`)

- **Phone → Watch (`WorkoutPlanPayload`):**
  ```json
  {
    "schemaVersion": 1,
    "planId": "plan_push_day",
    "planName": "Push Day",
    "updatedAt": 1766200000000,
    "exercises": [
      {
        "id": "ex_1",
        "name": "Bench Press",
        "type": "REP",
        "sets": 4,
        "targetReps": 10,
        "durationSec": 0,
        "restSec": 90
      }
    ]
  }
  ```
- **Watch → Phone (`WorkoutResultPayload`):**
  ```json
  {
    "schemaVersion": 1,
    "sessionId": "550e8400-e29b-41d4-a716-446655440000",
    "planId": "plan_push_day",
    "planName": "Push Day",
    "source": "HUAWEI_WATCH",
    "status": "COMPLETED",
    "startedAt": 1766200000000,
    "completedAt": 1766202700000,
    "totalDurationSec": 2700,
    "completedSets": 4,
    "totalSets": 4
  }
  ```
- **Phone → Watch ACK (`SyncAckPayload`):**
  ```json
  {
    "type": "ACK",
    "sessionId": "550e8400-e29b-41d4-a716-446655440000"
  }
  ```
