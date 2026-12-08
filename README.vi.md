**[English](README.md) | [Tiếng Việt](README.vi.md)**

# CLMS — Hệ thống Giám sát Vị trí Trẻ em (Ứng dụng Di động cho Trẻ)

Ứng dụng Android cho **Hệ thống Giám sát Vị trí Trẻ em (CLMS)**. Được cài đặt trên **điện thoại của trẻ**, ứng dụng đăng nhập bằng **tài khoản phụ huynh**, liên kết thiết bị với hồ sơ trẻ và truyền dữ liệu GPS, cảm biến chuyển động, pin, mạng (cùng cảnh báo khẩn cấp **SOS**) qua giao thức **MQTT over TLS (QoS 1)** kèm cơ chế **dự phòng HTTP** tới backend CLMS.

---

## Kiến trúc Hệ thống

Hệ thống CLMS gồm 4 thành phần phối hợp:

```mermaid
flowchart LR
    subgraph Mobile["Ứng dụng Android cho Trẻ (Repo hiện tại)"]
        UI["5 Màn hình (Phong cách Login)\nLogin • Dashboard • Device • Profile • DeviceDashboard"]
        Store["SessionStore\n(Android Keystore AES-256-GCM)"]
        API["ClmsApiClient\n(OkHttp + Gson REST)"]
        Svc["LocationTrackingService\n(Foreground Service + Heartbeat 6s)"]
        MQTT["MqttTelemetryClient\n(Paho TLSv1.2 QoS 1)"]
    end

    subgraph Ecosystem["Backend & Web Phụ huynh"]
        BE["FastAPI Backend (:8000 /api/v1)"]
        Broker["EMQX TLS Broker (:8883)"]
        MySQL["MySQL 8\n(Tài khoản, Trẻ, Thiết bị, Cảnh báo)"]
        Mongo["MongoDB Atlas\n(Lịch sử & Vị trí mới nhất)"]
        FE["Web Frontend cho Phụ huynh\n(Bản đồ, Vùng an toàn, Cảnh báo)"]
    end

    UI -->|"1. Đăng nhập phụ huynh / Đăng ký thiết bị"| API
    API -->|"HTTP/HTTPS REST"| BE
    BE -->|"deviceToken (1 lần) + deviceId"| Store
    UI <-->|"StateFlow trực tiếp + Start/Stop + SOS"| Svc
    Svc -->|"clms/devices/<deviceId>/telemetry & /sos"| MQTT
    MQTT -->|"TLS 8883 (emqxsl_ca.crt)"| Broker
    Broker -->|"aiomqtt subscriber"| BE
    Svc -.->|"Dự phòng HTTP nếu MQTT mất kết nối"| API
    BE --> MySQL
    BE --> Mongo
    FE <-->|"REST + WebSocket"| BE
```

---

## Tính năng & Luồng 5 Màn hình

Toàn bộ giao diện giữ đồng nhất phong cách của màn hình Login (`#FFFFFF` nền trắng, font `@font/inter` & `@font/inter_bold`, nút chính xanh `#1488D8`, nút dừng/SOS đỏ `#D81445`, ô nhập bo tròn `#F0F2F5` và nhận diện HCMUT):

1. **Login (`LoginActivity`)**
   - Đăng nhập phụ huynh (`POST /api/v1/auth/login`) và đăng ký tài khoản phụ huynh mới (`POST /api/v1/auth/register`).
   - Biểu tượng bánh răng góc trên phải mở **Connection Settings** (URL Backend API, MQTT host/port/TLS/tài khoản, HMAC secret tùy chọn) kèm nút **Test Backend** (`/health/ready`).
   - Tự động chuyển vào **Dashboard** nếu thiết bị đã được ghép nối hoặc còn JWT hợp lệ.
2. **Dashboard (`DashboardActivity`)**
   - Hiển thị lưới 2 cột các thiết bị của trẻ kèm tìm kiếm và bộ lọc (`All` / `This Phone` / `Active`).
   - Hiển thị thanh trạng thái ghép nối; nhấn **Pair** để chọn trẻ có sẵn hoặc tạo hồ sơ trẻ mới (`POST /api/v1/children`), sau đó đăng ký điện thoại này (`POST /api/v1/children/{childId}/devices`) và lưu `deviceToken` mã hóa bằng Android Keystore.
   - Chạm vào thẻ bất kỳ để mở **`DeviceDashboardActivity`**.
3. **Device (`DeviceActivity`)**
   - Danh sách chi tiết các thiết bị kèm mức pin và tọa độ GPS mới nhất (`GET /api/v1/children/{childId}/locations/latest` kết hợp cảm biến trực tiếp trên thiết bị hiện tại).
   - Chạm vào thiết bị để mở **`DeviceDashboardActivity`**.
4. **Device Dashboard (`DeviceDashboardActivity`)**
   - Màn hình giám sát chi tiết được mở từ **Dashboard** hoặc **Device**.
   - Hiển thị trạng thái kết nối **MQTT** trực tiếp (`CONNECTED`, `CONNECTING`, `DISCONNECTED`, `ERROR`).
   - Hiển thị **Gia tốc kế (X, Y, Z)**, **Gia tốc tuyến tính**, **Hoạt động** (`STILL`, `WALKING`, `RUNNING`, `MOVING`), **Pin %** (cảnh báo đỏ khi `<= 15%`), **Trạng thái mạng**, **Số gói đã gửi**, và **GPS (Lat, Lng, Sai số, Tốc độ, Thời gian gửi UTC)**.
   - Nút **Start / Stop** điều khiển `LocationTrackingService` và nút **SOS Emergency** có hộp thoại xác nhận.
5. **Profile (`ProfileActivity`)**
   - Hiển thị thông tin tài khoản phụ huynh, tên trẻ đã ghép nối, `deviceId` và cấu hình máy chủ.
   - Trạng thái tương tác cho quyền **Push notifications** và **Location Permission** (`ACTIVE` / `INACTIVE`).
   - Nút **Logout / Unpair** yêu cầu **xác thực mật khẩu phụ huynh**, dừng dịch vụ theo dõi, thu hồi thiết bị trên backend (`DELETE /api/v1/children/{childId}/devices/{deviceId}`) và xóa dữ liệu phiên cục bộ.

---

## Cấu trúc Mã nguồn (Theo chuẩn Google Kotlin)

```text
app/src/main/java/com/example/clms/
├── data/
│   ├── local/          # SecureTokenCipher (Android Keystore AES-GCM), SessionStore
│   ├── mqtt/           # MqttPayloadBuilder, MqttTelemetryClient (TLSv1.2 QoS 1)
│   └── remote/         # ClmsApiClient (OkHttp + Gson REST client)
├── domain/
│   ├── model/          # Models cho Auth, Child, Device, Telemetry & Connection
│   └── validation/     # TelemetryValidator, TelemetrySigner (HMAC), ActivityClassifier
├── permission/         # PermissionHelper (Quyền Vị trí & Thông báo)
├── sensor/             # MeasurableSensor, AndroidSensor, AccelerometerSensor, BatterySensor, NetworkMonitor
├── service/            # LocationTrackingService, TrackingRepository (StateFlow)
└── ui/
    ├── common/         # CardPalette, ClmsDialogs
    ├── dashboard/      # DashboardActivity, DashboardAdapter
    ├── device/         # DeviceActivity, DeviceAdapter
    ├── devicedashboard/# DeviceDashboardActivity
    ├── login/          # LoginActivity
    └── profile/        # ProfileActivity
```

---

## Yêu cầu & Cấu hình Cục bộ

- **Android Studio** (AGP `9.2.1`, Gradle `9.4.1`, JDK 17/21+, `minSdk = 27`, `compileSdk = 37`)
- Hệ thống **CLMS FastAPI Backend**, **MySQL 8**, **MongoDB Atlas** (hoặc MongoDB cục bộ), và **EMQX TLS Broker** đang hoạt động.

### Cấu hình `local.properties` (Được gitignore)

Thêm cấu hình cục bộ vào tệp `local.properties` ở thư mục gốc của repo Android (không bao giờ commit mật khẩu lên Git):

```properties
sdk.dir=C\:\\Users\\<USER>\\AppData\\Local\\Android\\Sdk
clms.api.baseUrl=http://10.0.2.2:8000
clms.mqtt.host=<your-emqx-host>.emqxsl.com
clms.mqtt.port=8883
clms.mqtt.tls=true
clms.mqtt.username=<mqtt-username>
clms.mqtt.password=<mqtt-password>
```

> **Lưu ý kết nối mạng:**
> - **Android Emulator** kết nối backend trên máy tính: dùng `http://10.0.2.2:8000`
> - **Điện thoại Android thật** cùng Wi-Fi: dùng `http://<IP_LAN_MAY_TINH>:8000` (hoặc chỉnh trực tiếp trong mục **Connection Settings** trên ứng dụng mà không cần build lại!)

---

## Tóm tắt `.env` Backend & Cách chạy Cục bộ

Backend (`CLMS_ChildrenLocationManagementSystem/backend/.env`) sử dụng các biến có tiền tố `CLMS_`:

| Biến môi trường | Mục đích | Ví dụ cấu hình cục bộ |
| :--- | :--- | :--- |
| `CLMS_DATABASE_URL` | Chuỗi kết nối MySQL 8 | `mysql+pymysql://clms:<password>@localhost:3306/clms?charset=utf8mb4` |
| `CLMS_MONGODB_URL` / `DB` | URI MongoDB Atlas / cục bộ & tên DB | `mongodb+srv://<user>:<password>@<cluster>.mongodb.net/` / `clms` |
| `CLMS_MQTT_ENABLED` | Bật worker nhận MQTT trên backend | `true` |
| `CLMS_MQTT_HOST` / `PORT` | Host và cổng EMQX TLS | `<cluster>.emqxsl.com` / `8883` |
| `CLMS_MQTT_TLS` / `CA_CERT` | Bật TLS & đường dẫn chứng chỉ CA | `true` / `certs/emqxsl-ca.crt` |
| `CLMS_MQTT_USERNAME` / `PASSWORD` | Thông tin xác thực broker MQTT | `<mqtt-username>` / `<mqtt-password>` |
| `CLMS_ACCESS_TOKEN_MINUTES` | Thời hạn JWT phụ huynh | `15` |
| `CLMS_HEARTBEAT_ENABLED` | Giám sát ngoại tuyến (`10s` timeout / `5s` check) | `true` |
| `CLMS_TELEMETRY_HMAC_SECRET` | Khóa ký HMAC SHA-256 tùy chọn | Mặc định tắt |

Chạy backend cục bộ:

```powershell
cd D:\Project\CLMS\CLMS_ChildrenLocationManagementSystem\backend
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

Kiểm tra sẵn sàng tại `http://localhost:8000/health/ready` và tài liệu Swagger tại `http://localhost:8000/docs`.

---

## MQTT Topic & Định dạng Payload

Mọi gói tin MQTT được gửi với **QoS 1** qua **TLSv1.2** sử dụng chứng chỉ `app/src/main/res/raw/emqxsl_ca.crt`.

### Topics
- Telemetry: `clms/devices/<deviceId>/telemetry`
- Khẩn cấp SOS: `clms/devices/<deviceId>/sos`

### Payload Telemetry (`clms/devices/<deviceId>/telemetry`)

```json
{
  "messageId": "9dc8fa37-42e8-4ee8-acd4-6d119ddb247f",
  "childId": "<child-uuid>",
  "deviceId": "<device-uuid>",
  "deviceToken": "<one-time-device-token>",
  "timestamp": "2026-12-08T10:00:00+00:00",
  "location": {
    "latitude": 10.7721,
    "longitude": 106.6578,
    "accuracyMeters": 5.0,
    "altitudeMeters": 12.0,
    "speedMps": 1.2,
    "source": "FUSED"
  },
  "deviceStatus": {
    "batteryLevel": 80,
    "networkStatus": "ONLINE",
    "activity": "WALKING"
  }
}
```

### Payload SOS (`clms/devices/<deviceId>/sos`)

```json
{
  "messageId": "d61b0088-d9f2-4ee2-9163-a039826b453b",
  "childId": "<child-uuid>",
  "deviceId": "<device-uuid>",
  "deviceToken": "<one-time-device-token>",
  "timestamp": "2026-12-08T10:00:00+00:00",
  "location": {
    "latitude": 10.7721,
    "longitude": 106.6578,
    "accuracyMeters": 5.0,
    "source": "FUSED"
  }
}
```

### Quy tắc Kiểm tra phía Client
- `0 < accuracyMeters <= 100.0` (lọc bỏ tín hiệu GPS kém chính xác trước khi gửi)
- `speedMps` thuộc `[0, 70.0]` và tốc độ nhảy Haversine `<= 70.0 m/s`
- Timestamp UTC nằm trong `[now - 110s, now + 20s]` và không giảm dần
- Gửi **heartbeat định kỳ mỗi 6 giây** khi thiết bị đứng yên để tránh báo giả `DEVICE_OFFLINE` (backend timeout 10s)

---

## Build, Kiểm thử & Lint

```powershell
# Chạy unit test JVM
.\gradlew.bat testDebugUnitTest --no-daemon

# Build APK debug (app/build/outputs/apk/debug/app-debug.apk)
.\gradlew.bat assembleDebug --no-daemon

# Chạy kiểm tra Android Lint
.\gradlew.bat lintDebug --no-daemon
```

---

## Xử lý Sự cố Thường gặp

- **Không kết nối được backend từ điện thoại/emulator:** Đảm bảo uvicorn chạy với `--host 0.0.0.0 --port 8000` và tường lửa Windows cho phép cổng `8000`. Dùng `10.0.2.2` trên emulator hoặc IP Wi-Fi của máy tính trên điện thoại thật.
- **Cảnh báo "GPS accuracy exceeds 100m limit":** Tín hiệu GPS trong nhà có thể sai số > 100m; hãy thử gần cửa sổ/ngoài trời hoặc thiết lập tọa độ giả lập có `accuracy <= 20m` trên emulator.
- **Lỗi bắt tay TLS với EMQX:** Kiểm tra `app/src/main/res/raw/emqxsl_ca.crt` khớp với chứng chỉ CA của EMQX và đồng hồ hệ thống thiết bị đúng giờ.
- **Lỗi timeout `aiomqtt` trên Windows khi chạy backend:** Nếu chạy backend trực tiếp bằng `uvicorn` trên Windows và `aiomqtt` báo `Operation timed out`, hãy chạy backend qua Docker Compose / WSL2 (dùng `epoll` của Linux). Cơ chế dự phòng HTTP (`POST /api/v1/realtime/telemetry` & `/sos`) của ứng dụng vẫn hoạt động bình thường.
