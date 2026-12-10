**[English](README.md) | [Tiếng Việt](README.vi.md)**

# CLMS — Children Location Monitoring System (Child Mobile App)

Android client application for the **Children Location Monitoring System (CLMS)**. Installed on the **child's Android device**, this app authenticates with a **parent account**, binds the phone to a child profile, and streams validated GPS, motion, battery, and network telemetry (plus instant SOS emergency alerts) over **MQTT over TLS (QoS 1)** with automatic **HTTP fallback** to the CLMS backend.

---

## System Architecture

CLMS consists of four coordinated parts:

```mermaid
flowchart LR
    subgraph Mobile["Child Android App (This Repo)"]
        UI["5 Screens (Login Style)\nLogin • Dashboard • Device • Profile • DeviceDashboard"]
        Store["SessionStore\n(Android Keystore AES-256-GCM)"]
        API["ClmsApiClient\n(OkHttp + Gson REST)"]
        Svc["LocationTrackingService\n(Foreground Service + 6s Heartbeat)"]
        MQTT["MqttTelemetryClient\n(Paho TLSv1.2 QoS 1)"]
    end

    subgraph Ecosystem["CLMS Backend & Web"]
        BE["FastAPI Backend (:8000 /api/v1)"]
        Broker["EMQX TLS Broker (:8883)"]
        MySQL["MySQL 8\n(Accounts, Children, Devices, Alerts)"]
        Mongo["MongoDB Atlas\n(Location History & Latest Fix)"]
        FE["Parent Web Frontend\n(Live Map, Safe Zones, Alerts)"]
    end

    UI -->|"1. Parent Login / Register Device"| API
    API -->|"HTTP/HTTPS REST"| BE
    BE -->|"One-time deviceToken + deviceId"| Store
    UI <-->|"Live StateFlow + Start/Stop + SOS"| Svc
    Svc -->|"clms/devices/<deviceId>/telemetry & /sos"| MQTT
    MQTT -->|"TLS 8883 (emqxsl_ca.crt)"| Broker
    Broker -->|"aiomqtt subscriber"| BE
    Svc -.->|"HTTP fallback if MQTT offline"| API
    BE --> MySQL
    BE --> Mongo
    FE <-->|"REST + WebSocket"| BE
```

---

## Features & 5-Screen Flow

All screens follow the unified light Login visual identity (`#FFFFFF` canvas, `@font/inter` & `@font/inter_bold`, `#1488D8` primary CTAs, `#D81445` stop/SOS controls, `#F0F2F5` rounded inputs, and HCMUT branding):

1. **Login (`LoginActivity`)**
   - Parent sign-in (`POST /api/v1/auth/login`) and parent account registration dialog (`POST /api/v1/auth/register`).
   - Top-right settings gear opens **Connection Settings** (Backend API URL, MQTT host/port/TLS/credentials, optional HMAC secret) with a **Test Backend** (`/health/ready`) check.
   - Automatically skips to **Dashboard** when a paired device session or active JWT exists.
2. **Dashboard (`DashboardActivity`)**
   - 2-column grid of registered child devices with real-time search and filter (`All` / `This Phone` / `Active`).
   - Displays pairing banner; tapping **Pair** opens the inline **Register Child Device** flow (select an existing child or create a new child via `POST /api/v1/children`, then register this phone via `POST /api/v1/children/{childId}/devices` and store the one-time `deviceToken` in Android Keystore).
   - Tapping any card navigates directly to **`DeviceDashboardActivity`**.
3. **Device (`DeviceActivity`)**
   - Linear overview of all tracking devices with live battery level and latest GPS coordinates (`GET /api/v1/children/{childId}/locations/latest` merged with local sensor readings for this device).
   - Tapping any device navigates to **`DeviceDashboardActivity`**.
4. **Device Dashboard (`DeviceDashboardActivity`)**
   - Dedicated telemetry & control screen reached from **Dashboard** or **Device**.
   - Live **MQTT connection badge** (`CONNECTED`, `CONNECTING`, `DISCONNECTED`, `ERROR`).
   - Live **Accelerometer (X, Y, Z)**, **Linear Acceleration**, **Activity Classification** (`STILL`, `WALKING`, `RUNNING`, `MOVING`), **Battery %** (with `<= 15%` low-battery highlight), **Network Status**, **Packets Sent**, and **GPS Coordinates / Accuracy / Speed / Last Sent UTC**.
   - **Start / Stop** foreground tracking button (`LocationTrackingService`) and **SOS Emergency** button with confirmation dialog.
5. **Profile (`ProfileActivity`)**
   - Shows parent account info, paired child & device IDs, and active endpoint summary.
   - Interactive **Push Notifications** and **Location Permission** badges (`ACTIVE` / `INACTIVE`).
   - **Logout / Unpair** requires **parent password verification**, stops tracking, optionally revokes the device on the backend (`DELETE /api/v1/children/{childId}/devices/{deviceId}`), and clears local encrypted storage.

---

## Package Structure (Google Kotlin Conventions)

```text
app/src/main/java/com/example/clms/
├── data/
│   ├── local/          # SecureTokenCipher (Android Keystore AES-GCM), SessionStore
│   ├── mqtt/           # MqttPayloadBuilder, MqttTelemetryClient (TLSv1.2 QoS 1)
│   └── remote/         # ClmsApiClient (OkHttp + Gson REST client)
├── domain/
│   ├── model/          # Auth, Child, Device, Telemetry & Connection models
│   └── validation/     # TelemetryValidator, TelemetrySigner (HMAC), ActivityClassifier
├── permission/         # PermissionHelper (Location & Notification runtime permissions)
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

## Prerequisites & Local Configuration

- **Android Studio** (AGP `9.2.1`, Gradle `9.4.1`, JDK 17/21+, `minSdk = 27`, `compileSdk = 37`)
- Running **CLMS FastAPI Backend**, **MySQL 8**, **MongoDB Atlas** (or local MongoDB), and **EMQX TLS Broker**

### Configure `local.properties` (Gitignored)

Add your local connection defaults to `local.properties` at the root of this Android repository (never commit secrets to Git):

```properties
sdk.dir=C\:\\Users\\<USER>\\AppData\\Local\\Android\\Sdk
clms.api.baseUrl=http://10.0.2.2:8000
clms.mqtt.host=<your-emqx-host>.emqxsl.com
clms.mqtt.port=8883
clms.mqtt.tls=true
clms.mqtt.username=<mqtt-username>
clms.mqtt.password=<mqtt-password>
```

> **Networking tip:**
> - **Android Emulator** reaching backend on your PC: use `http://10.0.2.2:8000`
> - **Physical Android Phone** on the same Wi-Fi: use `http://<YOUR_PC_LAN_IP>:8000` (or edit it in the app's **Connection Settings** gear icon without rebuilding!)

---

## Backend `.env` Summary & Running Locally

The backend (`CLMS_ChildrenLocationManagementSystem/backend/.env`) uses `CLMS_`-prefixed settings:

| Variable | Purpose | Local Setup Example |
| :--- | :--- | :--- |
| `CLMS_DATABASE_URL` | MySQL 8 connection string | `mysql+pymysql://clms:<password>@localhost:3306/clms?charset=utf8mb4` |
| `CLMS_MONGODB_URL` / `DB` | MongoDB Atlas / local Mongo URI & DB | `mongodb+srv://<user>:<password>@<cluster>.mongodb.net/` / `clms` |
| `CLMS_MQTT_ENABLED` | Enable backend MQTT ingestion worker | `true` |
| `CLMS_MQTT_HOST` / `PORT` | EMQX TLS broker host and port | `<cluster>.emqxsl.com` / `8883` |
| `CLMS_MQTT_TLS` / `CA_CERT` | TLS enabled & DigiCert CA path | `true` / `certs/emqxsl-ca.crt` |
| `CLMS_MQTT_USERNAME` / `PASSWORD` | Broker authentication credentials | `<mqtt-username>` / `<mqtt-password>` |
| `CLMS_ACCESS_TOKEN_MINUTES` | Parent JWT lifetime | `15` |
| `CLMS_HEARTBEAT_ENABLED` | Offline watchdog (`10s` timeout / `5s` check) | `true` |
| `CLMS_TELEMETRY_HMAC_SECRET` | Optional SHA-256 packet signature key | Disabled by default |

Start the backend locally:

```powershell
cd D:\Project\CLMS\CLMS_ChildrenLocationManagementSystem\backend
.\.venv\Scripts\python.exe -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

Verify readiness at `http://localhost:8000/health/ready` and Swagger docs at `http://localhost:8000/docs`.

---

## MQTT Topics & Payload Contracts

All MQTT messages are published with **QoS 1** over **TLSv1.2** using `app/src/main/res/raw/emqxsl_ca.crt`.

### Topics
- Telemetry: `clms/devices/<deviceId>/telemetry`
- Emergency SOS: `clms/devices/<deviceId>/sos`

### Telemetry Payload (`clms/devices/<deviceId>/telemetry`)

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

### SOS Payload (`clms/devices/<deviceId>/sos`)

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

### Client-Side Validation Rules
- `0 < accuracyMeters <= 100.0` (low-accuracy fixes are filtered before publish)
- `speedMps` in `[0, 70.0]` and Haversine jump speed `<= 70.0 m/s`
- UTC timestamp within `[now - 110s, now + 20s]` and non-decreasing
- Stationary heartbeat every **6 seconds** while tracking is active (preventing false `DEVICE_OFFLINE` alerts against the backend's 10s timeout)

---

## Build, Test & Lint

```powershell
# Run JVM unit tests (TelemetryValidator, TelemetrySigner, ActivityClassifier, ClmsApiClient, MqttPayload)
.\gradlew.bat testDebugUnitTest --no-daemon

# Build debug APK (app/build/outputs/apk/debug/app-debug.apk)
.\gradlew.bat assembleDebug --no-daemon

# Run Android Lint checks
.\gradlew.bat lintDebug --no-daemon
```

---

## Troubleshooting

- **Backend unreachable from phone/emulator:** Ensure uvicorn is bound to `--host 0.0.0.0 --port 8000` and Windows Firewall permits port `8000`. Use `10.0.2.2` on the emulator or your PC's Wi-Fi IP on a real phone.
- **"GPS accuracy exceeds 100m limit":** Indoors GPS fixes can exceed 100m; move near a window/outdoors or set a mock location with `accuracy <= 20m` in the emulator Extended Controls.
- **EMQX TLS handshake errors:** Verify `app/src/main/res/raw/emqxsl_ca.crt` matches your EMQX Serverless broker CA and device clock is accurate.
- **Windows `aiomqtt` timeout on backend:** If running the backend directly on Windows (`uvicorn`) and `aiomqtt` logs `Operation timed out`, run the backend inside Docker Compose / WSL2 (which uses Linux `epoll` instead of Windows `ProactorEventLoop`). HTTP telemetry/SOS fallback (`POST /api/v1/realtime/telemetry` & `/sos`) continues working seamlessly either way.
