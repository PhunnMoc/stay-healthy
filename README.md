# Stay Healthy

Ứng dụng theo dõi tập luyện Gym & Dinh dưỡng cho cá nhân và nhóm nhỏ (3–10 người) với chi phí 0 VNĐ ở Phase 1.

- **Đặc tả đầy đủ:** [`docs/SPEC.md`](docs/SPEC.md)

## Cấu trúc Monorepo

```text
stay-healthy/
├── docs/
│   └── SPEC.md                  # Đặc tả sản phẩm & kiến trúc kỹ thuật (v1.0)
├── android-project/             # Mở bằng Android Studio (100% Kotlin)
│   ├── shared/                  # :shared — DTO (@Serializable), JSON contract, MacroParser
│   ├── app/                     # :app — Android Phone (Compose + Firebase + WatchSyncBridge)
│   └── wear/                    # :wear — Samsung Watch (Compose for Wear OS + Countdown/Haptic)
├── huawei-watch/                # DevEco Studio (Lite Wearable JS cho Watch GT / Watch Fit)
└── firebase/                    # Firestore Security Rules & Composite Indexes
```

## Thiết lập nhanh cho 2 Lập trình viên

### 1. Quy tắc bắt buộc cho `:app` ↔ `:wear` (Samsung Watch)
- Cả `:app` và `:wear` đều sử dụng chung `applicationId = "com.stayhealthy.app"`.
- Hai lập trình viên cần dùng **chung 1 file `debug.keystore`** (chia sẻ nội bộ, không commit lên git) để Wearable Data Layer cho phép đồng bộ dữ liệu giữa điện thoại và đồng hồ.
  - Tạo keystore mẫu (chạy 1 lần bởi 1 người rồi gửi file cho người còn lại):
    ```bash
    keytool -genkeypair -v -keystore android-project/shared-debug.keystore \
      -alias stayhealthy -keyalg RSA -keysize 2048 -validity 10000 \
      -storepass stayhealthy -keypass stayhealthy \
      -dname "CN=StayHealthy, OU=Dev, O=StayHealthy, L=HCM, C=VN"
    ```
  - Copy `android-project/keystore.properties.example` thành `android-project/keystore.properties` (file này đã nằm trong `.gitignore`). Nếu không có `keystore.properties`, Gradle tự fallback về debug keystore mặc định của máy.

### 2. Firebase (Dev 1)
- Tạo Firebase Project gói **Spark (Miễn phí)**, thêm Android app với package name `com.stayhealthy.app`.
- Tải `google-services.json` đặt vào `android-project/app/google-services.json`.
- Deploy Security Rules & Indexes từ thư mục `firebase/`.

### 3. Huawei Watch GT / Watch Fit (Phase 1B)
- Xem hướng dẫn chuẩn bị tài khoản Huawei Developer, xin quyền Wear Engine và hợp đồng JSON tại [`huawei-watch/README.md`](huawei-watch/README.md).
