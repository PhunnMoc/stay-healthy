# Đặc tả Sản phẩm & Kiến trúc Kỹ thuật — Stay Healthy (v1.0)

- **Dự án:** Stay Healthy — Ứng dụng Theo dõi Tập luyện Gym & Dinh dưỡng cho Cá nhân / Nhóm nhỏ
- **Quy mô đội ngũ:** 2 Lập trình viên (có AI hỗ trợ)
- **Nền tảng Phase 1:** Android + Samsung Watch (Wear OS) + Huawei Watch GT / Watch Fit (Lite Wearable — JS) *(Tạm hoãn iOS sang Phase 2)*
- **Ngân sách giai đoạn đầu (Phase 1):** 0 VNĐ

---

## 1. Mục tiêu & Định hướng Sản phẩm

- **Đối tượng sử dụng:** Cá nhân và nhóm bạn nhỏ (3–10 người) cùng theo dõi tiến độ để duy trì kỷ luật (*accountability*).
- **Giá trị cốt lõi (USP):**
  1. **Phòng gym không cần cầm điện thoại:** Tối ưu trải nghiệm chạy giáo án tự động trên Samsung Watch và Huawei Watch theo cơ chế **Countdown + Haptic** (rung phản hồi), hạn chế tối đa thao tác chỉnh tay.
  2. **Đồng hồ siêu nhẹ, không cần đăng nhập:** Điện thoại (`:app`) đóng vai trò trung tâm (*Phone-as-Hub*), chủ động đẩy giáo án (JSON) sang đồng hồ qua Bluetooth; đồng hồ chạy độc lập trong lúc tập và đồng bộ ngược kết quả (hoàn thành / bỏ giữa chừng) về điện thoại.
  3. **Theo dõi ăn uống siêu nhanh (Frictionless):** Tận dụng gói Gemini Pro có sẵn của nhóm qua **Shared Gem + Clipboard** để ước lượng nhanh tổng Protein, Carbs, Fat từ ảnh chụp bữa ăn và tự động tính ngân sách Calo còn lại trong ngày.
  4. **Đua kỷ luật công bằng (Squad Kiểu 3):** Theo dõi tiến độ tập theo mục tiêu tuần của từng người và % bám sát mục tiêu Calo/Protein mỗi ngày.
  5. **Chi phí 0 đồng:** Toàn bộ quá trình phát triển, build file `.apk` cài đặt nội bộ (sideload) và vận hành dữ liệu đều miễn phí.

---

## 2. Kiến trúc Hệ thống & Cấu trúc Project (Phase 1)

**Nguyên tắc cốt lõi:** Không dựng Backend Server riêng ở Phase 1. **Chỉ có app điện thoại (`:app`) giao tiếp trực tiếp với Firebase.** Hai nền tảng đồng hồ chỉ nhận/gửi chuỗi JSON qua Bluetooth với điện thoại.

### 2.1. Bộ Công nghệ (Tech Stack)

| Thành phần | Công nghệ lựa chọn | Ghi chú & Cách giữ chi phí 0 đồng |
| :--- | :--- | :--- |
| **App Điện thoại (Android)** | Kotlin + Jetpack Compose | Build trực tiếp file `.apk` cài nội bộ, không cần Google Play ($25). Tích hợp thẳng Firebase và SDK Bluetooth của Samsung & Huawei. |
| **Samsung Watch (Wear OS)** | Kotlin + Jetpack Compose for Wear OS | Sideload qua Wi-Fi ADB từ Android Studio. Đồng bộ với điện thoại qua **Google Wearable Data Layer API**. |
| **Huawei Watch (GT / Fit)** | DevEco Studio (Lite Wearable — JS) | Tài khoản Huawei Developer miễn phí (cần xác minh danh tính để bật quyền Wear Engine). Đồng bộ qua **Huawei Wear Engine SDK (`P2pClient`)**. |
| **Database & Auth** | Firebase (Gói Spark — Miễn phí) | Dùng Firebase Authentication (Google Sign-In / Email-Password) và Cloud Firestore (chỉ cài trên `:app`). Phân quyền bằng Firestore Security Rules. |
| **AI Ước lượng Dinh dưỡng** | Shared Gem (Gemini Pro) + Clipboard | Tận dụng gói Gemini Pro có sẵn của nhóm, không tốn phí API và không cần server giấu API Key. |

### 2.2. Cấu trúc Thư mục (Monorepo)

```text
stay-healthy/
├── docs/
│   └── SPEC.md               # Đặc tả sản phẩm & kiến trúc kỹ thuật (tài liệu này)
├── android-project/          # Mở bằng Android Studio (100% Kotlin)
│   ├── :app                  # App điện thoại (Compose + Firebase + Shared Gem + Watch Bridges)
│   ├── :wear                 # App Samsung Watch (Compose for Wear OS + Countdown/Haptic)
│   └── :shared               # Pure Kotlin/JVM: DTO (@Serializable), JSON contract, MacroParser
├── huawei-watch/             # Mở bằng DevEco Studio (Lite Wearable — JS cho Watch GT / Fit)
└── firebase/                 # Firestore Security Rules & Composite Indexes
```

---

## 3. Đặc tả Tính năng Cốt lõi (Phase 1 — MVP)

### 3.1. Cơ chế Đồng bộ Đa đồng hồ (Companion Sync)

Trên module `:app`, toàn bộ logic giao tiếp đồng hồ đi qua 1 interface thống nhất:

```kotlin
interface WatchSyncBridge {
    suspend fun sendWorkoutPlan(planJson: String): Result<Unit>
    fun observeWorkoutResults(): Flow<String>
    suspend fun acknowledgeWorkoutResult(sessionId: String): Result<Unit>
}
```

#### Quy tắc chống mất log & chống ghi trùng (Offline Queue + Idempotency)
1. **Không dùng kênh fire-and-forget đơn thuần cho chiều `Watch → Phone`:** Trong phòng gym, đồng hồ thường tạm mất Bluetooth với điện thoại khi kết thúc buổi tập.
2. **Idempotency bằng `sessionId`:** Mỗi buổi tập trên đồng hồ tự sinh 1 `sessionId` (UUID v4). Khi `:app` nhận `WorkoutResultPayload`, `:app` ghi lên Firestore tại document `workout_logs/{sessionId}`. Đồng hồ có gửi lại bao nhiêu lần cũng không bao giờ tạo log trùng.
3. **Samsung Watch (`WearOsBridge`):**
   - **Phone → Watch:** Dùng `DataClient` (`PutDataMapRequest` tại path `/stay_healthy/workout_plan`) để đồng bộ giáo án mới nhất.
   - **Watch → Phone:** Dùng `DataClient` tại path `/stay_healthy/workout_results/{sessionId}` (tự xếp hàng đợi và đồng bộ ngay khi có lại Bluetooth). Trên `:app`, đăng ký `WearableListenerService` để nhận kết quả ngay cả khi app điện thoại đang bị đóng ngầm; sau khi ghi Firestore thành công thì xóa DataItem (hoặc gửi ACK).
   - **Luật cứng bắt buộc:** Module `:app` và `:wear` phải khai báo trùng `applicationId` (`com.stayhealthy.app`) và ký bằng **chung 1 file keystore**. Hai lập trình viên chia sẻ nội bộ 1 file `debug.keystore` chung (không commit lên git public).
4. **Huawei Watch GT / Fit (`HuaweiWearBridge`):**
   - Tích hợp Huawei Wear Engine SDK trên `:app`, dùng `P2pClient` để gửi/nhận chuỗi JSON trực tiếp qua kết nối Bluetooth của ứng dụng Huawei Health.
   - Trên đồng hồ Huawei: mọi `WorkoutResultPayload` khi kết thúc buổi tập đều được lưu vào `@system.storage` dạng hàng đợi (pending queue). Khi gửi qua `P2pClient` và nhận được gói ACK (`{"type":"ACK","sessionId":"..."}`) từ `:app`, đồng hồ mới xóa khỏi hàng đợi.
   - **Yêu cầu khớp chữ ký:** `peerPkgName` và `peerFingerPrint` (SHA-256) của app điện thoại và app đồng hồ phải khai báo khớp tuyệt đối.
   - **Lưu ý triển khai sớm:** Đăng ký xác minh danh tính tài khoản Huawei Developer và gửi form xin bật quyền **Wear Engine** trên AppGallery Connect ngay tuần đầu (thời gian duyệt 1–3 ngày). Sideload `.hap` lên Watch GT / Fit qua Huawei Health Beta kèm debug profile `.p7b` theo UDID máy.

### 3.2. App Đồng hồ (Samsung Watch & Huawei Watch)

- **Tư duy thiết kế:** Máy chạy giáo án tự động (*Guided Player*), chạy hoàn toàn độc lập trong phòng gym sau khi nhận giáo án JSON từ điện thoại.
- **Hai chế độ chạy bài tập:**
  - **Bài theo thời gian (`TIME` — Plank, Cardio, HIIT, tập theo nhịp):** Tự động đếm ngược thời gian tập → Rung Haptic phân tầng (rung nhẹ ở 3 giây cuối `3-2-1`, rung dài báo hết hiệp) → Tự động chuyển sang đếm ngược giờ nghỉ.
  - **Bài theo số rep (`REP` — Tạ, Máy):** Hiển thị chữ to, tương phản cao (`Tên bài` + `Hiệp hiện tại` + `targetReps` nếu có). Tập xong chỉ cần chạm bất kỳ đâu trên màn hình hoặc bấm nút cứng → Rung xác nhận → Tự động chạy đếm ngược giờ nghỉ.
- **Thao tác nhanh khi tay ướt mồ hôi:**
  - **Vuốt trái / phải:** Chuyển nhanh sang bài kế tiếp hoặc lùi bài (linh hoạt khi máy tập đang có người dùng).
  - **Màn hình nghỉ:** 2 nút to dễ bấm: `+15s` (nghỉ thêm) và `Bỏ qua` (vào hiệp luôn).
- **Kết thúc / Bỏ giữa chừng:** Ghi nhận trạng thái (`COMPLETED` / `ABORTED`) kèm `completedSets`, `totalSets`, thời lượng và đẩy JSON kết quả về điện thoại khi kết nối lại.
- **Yêu cầu kỹ thuật đặc thù theo từng hãng:**
  - **Samsung Watch (Wear OS):** Chạy bộ đếm trong `Foreground Service` kết hợp **Ongoing Activity API** và giữ `PARTIAL_WAKE_LOCK` (có timeout an toàn theo thời lượng buổi tập) để khi người dùng hạ cổ tay, hệ điều hành không đóng băng timer hoặc làm trễ nhịp rung `3-2-1`.
  - **Huawei Watch GT / Watch Fit (Lite Wearable — JS):** Do giới hạn chạy nền của Lite Wearable (RAM ~1–2MB), bắt buộc bật giữ sáng màn hình (`brightness.setKeepScreenOn({ keepScreenOn: true })`) trong suốt lúc chạy timer và tắt lại khi kết thúc buổi tập; dùng `@system.vibrator` cho rung phản hồi và `@system.storage` để lưu giáo án + hàng đợi kết quả.

### 3.3. App Điện thoại (`:app`) — Quản lý Tập luyện & Ăn uống Nhanh

- **Soạn giáo án tập & Fallback tập không cần đồng hồ:**
  - Tạo/sửa/sắp xếp danh sách buổi tập, bài tập (`TIME` / `REP`), số hiệp, `targetReps`, thời gian tập, thời gian nghỉ cố định và nút **"Gửi sang đồng hồ"** (hiển thị trạng thái & thời điểm đồng bộ gần nhất).
  - Hỗ trợ **chế độ chạy nhanh / check-in buổi tập trực tiếp trên điện thoại** cho thành viên chưa có đồng hồ hoặc quên sạc đồng hồ.
- **Theo dõi ăn uống bằng AI (Luồng Shared Gem 1 chạm):**
  - Tạo sẵn 1 Shared Gem trên Gemini và chia sẻ link cho nhóm với Instructions:
    > Bạn là chuyên gia dinh dưỡng am hiểu ẩm thực Việt Nam. Khi người dùng gửi ảnh bữa ăn (có thể kèm ghi chú khẩu phần), hãy ước lượng tổng Protein, Carbs, Fat (đơn vị gram, làm tròn số nguyên). KHÔNG giải thích dài dòng, chỉ trả về duy nhất 1 dòng theo đúng cấu trúc:
    > `MACRO|Tên món ăn ngắn gọn|P:số|C:số|F:số`
  - Trên `:app`, bấm nút **"Quét bữa ăn"** → mở `Intent(Intent.ACTION_VIEW, Uri.parse(GEM_URL))` sang Shared Gem → người dùng chụp/chọn ảnh, gửi và bấm Copy kết quả.
  - Quay lại app, bấm **"Dán kết quả từ Gemini"** → đọc Clipboard và bóc tách bằng `MacroParser` trong `:shared` (chịu được chữ thừa, khoảng trắng quanh `|`, số thập phân và hậu tố `g`):
    ```kotlin
    val regex = Regex(
        """MACRO\s*\|\s*([^|\n]+?)\s*\|\s*P:\s*(\d+(?:\.\d+)?)g?\s*\|\s*C:\s*(\d+(?:\.\d+)?)g?\s*\|\s*F:\s*(\d+(?:\.\d+)?)g?""",
        RegexOption.IGNORE_CASE
    )
    ```
  - App tự tính tổng Calo để tránh sai số cộng nhẩm từ AI:
    $$\text{Calo} = (\text{Protein} \times 4) + (\text{Carbs} \times 4) + (\text{Fat} \times 9)$$
  - Hiển thị bottom sheet xác nhận cho phép **sửa tay nhanh** P/C/F (và có nút **Nhập tay** dự phòng) → Lưu vào `meal_logs` + cập nhật `daily_summaries` → trừ trực tiếp vào quỹ Calo/Protein mục tiêu trong ngày.

### 3.4. Tính năng Chia sẻ Nhóm nhỏ (Squad — Đã chốt Kiểu 3: Đua kỷ luật)

- **Cơ chế Đua kỷ luật (Streak & % Mục tiêu):**
  - **Tập luyện theo mục tiêu tuần:** Mỗi thành viên tự đặt `weeklyWorkoutTarget` (VD: `4` buổi/tuần). Hoàn thành đủ số buổi trong tuần (Thứ 2 → Chủ nhật theo giờ `Asia/Ho_Chi_Minh`) sẽ cộng **+1 tuần Streak**. Cách này công bằng giữa người mới tập 3 buổi/tuần và người tập 6 buổi/tuần.
  - **Dinh dưỡng theo % bám sát ngày:** Hiển thị % đạt mục tiêu Protein và độ lệch Calo so với ngân sách ngày (`totalCalories / dailyCalorieTarget`, `totalProtein / dailyProteinTarget`) từ `daily_summaries`.
  - **Tham gia nhóm:** Tạo nhóm tự sinh `inviteCode` (6 ký tự in hoa), thành viên khác nhập mã để vào nhóm (tối đa 10 người trong Phase 1).

---

## 4. Cấu trúc Dữ liệu (Cloud Firestore & JSON Contract)

### 4.1. Cloud Firestore (Chỉ `:app` tương tác)

- `users/{userId}`
  - `displayName`, `photoUrl`, `groupId` (`String?`), `dailyCalorieTarget` (`Int`), `dailyProteinTarget` (`Int`), `weeklyWorkoutTarget` (`Int`, mặc định `4`), `timezone` (`String`, mặc định `"Asia/Ho_Chi_Minh"`), `createdAt`, `updatedAt`.
- `groups/{groupId}`
  - `name`, `ownerId`, `inviteCode` (6 ký tự), `memberIds` (`List<String>`), `sharingMode` (`"DISCIPLINE_STREAK"`), `createdAt`.
- `workout_plans/{planId}`
  - `userId`, `name`, `updatedAt`, `exercises`: mảng gồm `{ id, name, type: "TIME" | "REP", sets, targetReps?, durationSec, restSec }`.
- `workout_logs/{sessionId}` *(document ID = `sessionId` từ đồng hồ hoặc điện thoại để đảm bảo idempotency)*
  - `sessionId`, `userId`, `groupId`, `planId`, `planName`, `source` (`"WEAR_OS"` | `"HUAWEI_WATCH"` | `"PHONE"`), `status` (`"COMPLETED"` | `"ABORTED"`), `date` (`YYYY-MM-DD`), `startedAt`, `completedAt`, `totalDurationSec`, `completedSets`, `totalSets`.
- `meal_logs/{mealId}`
  - `userId`, `groupId`, `date` (`YYYY-MM-DD`), `mealName`, `protein`, `carbs`, `fat`, `calories`, `createdAt`.
- `daily_summaries/{userId}_{YYYY-MM-DD}` *(cập nhật bằng Firestore transaction/batch mỗi khi lưu bữa ăn hoặc kết quả buổi tập — bảng xếp hạng Squad chỉ cần đọc collection này để tối ưu quota gói Spark)*
  - `userId`, `groupId`, `date` (`YYYY-MM-DD`), `totalCalories`, `totalProtein`, `totalCarbs`, `totalFat`, `workoutsCompleted`, `calorieTarget`, `proteinTarget`, `updatedAt`.

### 4.2. Hợp đồng JSON giữa Điện thoại & Đồng hồ (`:shared`)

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
      },
      {
        "id": "ex_2",
        "name": "Plank",
        "type": "TIME",
        "sets": 3,
        "targetReps": null,
        "durationSec": 60,
        "restSec": 45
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
    "source": "WEAR_OS",
    "status": "COMPLETED",
    "startedAt": 1766200000000,
    "completedAt": 1766202700000,
    "totalDurationSec": 2700,
    "completedSets": 7,
    "totalSets": 7
  }
  ```
- **Phone → Watch ACK (`SyncAckPayload` — bắt buộc cho Huawei P2P queue):**
  ```json
  {
    "type": "ACK",
    "sessionId": "550e8400-e29b-41d4-a716-446655440000"
  }
  ```

---

## 5. Lộ trình & Phân chia Công việc (2 Lập trình viên)

### Giai đoạn 1A: Lõi Android + Samsung Watch (Làm trước)
- **Ngày 1 (Cả 2 Dev cùng chốt):**
  - Chốt DTO trong `:shared`, quy ước `debug.keystore` chung và `applicationId = com.stayhealthy.app`.
  - Tạo Firebase project (gói Spark), deploy `firebase/firestore.rules`, và **đăng ký xác minh Huawei Developer + xin quyền Wear Engine song song**.
- **Dev 1 (`:app` — Android Compose):**
  - Cấu hình Firebase Auth, Firestore Repository + tầng `services/` tách biệt cho Nutrition (`MealMacroInput`) để sẵn sàng thay bằng Gemini API ở Phase 2.
  - Màn hình Đăng nhập, Thiết lập mục tiêu ngày/tuần, Tạo/Tham gia Squad (`inviteCode`) và Bảng xếp hạng Đua kỷ luật (`daily_summaries`).
  - Màn hình Soạn giáo án tập luyện, nút "Gửi sang đồng hồ", và chế độ check-in nhanh trên điện thoại.
  - Luồng Dinh dưỡng: Mở Shared Gem, nút Dán + `MacroParser`, màn hình xác nhận/sửa tay và thanh tiến độ Calo/Protein còn lại.
- **Dev 2 (`:wear` — Wear OS Compose):**
  - Giao diện màn hình tròn tối giản (chữ to, tương phản cao, vuốt chuyển bài, nút `+15s` / `Bỏ qua`).
  - Bộ máy Countdown + Haptic phân tầng (`3-2-1` nhẹ, hết hiệp dài) chạy trong `Foreground Service` + `Ongoing Activity` + `PARTIAL_WAKE_LOCK`.
  - Triển khai `WearOsBridge` (`DataClient` + `WearableListenerService`) trên `:app` và lớp sync trên `:wear`.

### Giai đoạn 1B: Mở rộng sang Huawei Watch GT / Watch Fit (Lite Wearable — JS)
- Dựng project Lite Wearable trong `huawei-watch/` bằng DevEco Studio với đúng luồng UX và JSON contract của `:shared`.
- Bật `brightness.setKeepScreenOn` khi chạy timer, lưu pending result queue bằng `@system.storage`, chờ `SyncAckPayload` trước khi xóa.
- Triển khai `HuaweiWearBridge` (Huawei Wear Engine `P2pClient`) trên `:app` theo đúng interface `WatchSyncBridge`. Toàn bộ UI điện thoại và Firestore giữ nguyên 100%.

### Giai đoạn 2+: Mở rộng & Nâng cấp (Khi cần)
- **AI trực tiếp trong app:** Chuyển từ Shared Gem sang gọi Gemini API (dòng Flash-Lite) với Structured Output (JSON Schema) để chụp ảnh ra thẳng kết quả trong app.
- **Serverless siêu nhẹ (nếu cần):** Cloudflare Workers (miễn phí 100.000 request/ngày, không ngủ đông) làm proxy giấu API Key và bắn Push Notification (FCM) cho tính năng nhắc bạn đi tập.
- **Mở rộng nền tảng:** Đồng bộ nhịp tim/calo với Android Health Connect; mở rộng sang iOS khi có nhu cầu và ngân sách Apple Developer ($99/năm).
