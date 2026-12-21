# Huawei Watch GT / Watch Fit — Lite Wearable (Phase 1B)

Thư mục này dành cho project **DevEco Studio (Lite Wearable — JS)** chạy trên dòng **Huawei Watch GT / Watch Fit**, triển khai ở **Phase 1B** sau khi hoàn tất lõi Phase 1A (`:app` + `:wear`).

## 1. Checklist làm ngay từ Tuần 1 (song song với Phase 1A)

1. Đăng ký tài khoản **Huawei Developer** (miễn phí) và hoàn tất xác minh danh tính (*Identity Verification*).
2. Tạo App trên **AppGallery Connect** và gửi form xin cấp quyền **Wear Engine** (thời gian duyệt thường 1–3 ngày làm việc).
3. Ghi lại chính xác 4 thông số sau để cấu hình P2P cho cả `:app` (`HuaweiWearBridge`) và app đồng hồ:
   - Phone `packageName`: `com.stayhealthy.app`
   - Phone `SHA-256 fingerprint` (lấy từ `shared-debug.keystore` chung của nhóm)
   - Watch `bundleName` (VD: `com.stayhealthy.huawei`)
   - Watch `fingerprint` (từ chứng chỉ ký `.p7b` trên AppGallery Connect)
4. Chuẩn bị **Huawei Health Beta** và đăng ký UDID đồng hồ vào Debug Profile `.p7b` để cài thử nghiệm (sideload `.hap`).

## 2. Lưu ý kỹ thuật bắt buộc cho Lite Wearable (JS)

- **Chống tắt timer khi hạ cổ tay:** Dòng GT / Fit không hỗ trợ Foreground Service chạy nền như Wear OS. Bắt buộc gọi:
  ```js
  import brightness from '@system.brightness';
  brightness.setKeepScreenOn({ keepScreenOn: true });
  ```
  khi bắt đầu buổi tập và đặt lại `keepScreenOn: false` ngay khi kết thúc / hủy buổi tập để tiết kiệm pin.
- **Rung Haptic phân tầng:** Dùng `@system.vibrator` (`mode: 'short'` cho nhịp đếm `3-2-1`, `mode: 'long'` khi hết hiệp / hết giờ nghỉ).
- **Hàng đợi chống mất kết quả tập (Offline Queue + ACK):**
  - Lưu giáo án mới nhất và danh sách kết quả chưa gửi thành công vào `@system.storage` (giữ dung lượng JSON gọn nhẹ vì RAM Lite Wearable ~1–2MB).
  - Sau khi đẩy `WorkoutResultPayload` sang `:app` qua Wear Engine P2P, **chỉ xóa bản ghi khỏi hàng đợi khi nhận được gói `SyncAckPayload`** có trùng `sessionId`.

## 3. Hợp đồng JSON (phải khớp 100% với `:shared/SyncContract.kt`)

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
