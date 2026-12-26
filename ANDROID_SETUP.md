# ResQ-Nova — Android Setup Guide

**Team Nova Minds · Road Safety Hackathon 2027 · IIT Madras**

> **Safety Notice:** This Android application is an experimental hackathon demonstration prototype. It **never** dials real `112` / `108` emergency numbers, sends real SMS messages, or dispatches real ambulances/hospitals. Crash severity estimates are generated from synthetic training data and are **not** medical diagnoses.

---

## 1. Prerequisites

- **Android Studio** (Meerkat / Narwhal / Ladybug or newer) with bundled JDK (17–25)
- **Android SDK** with Platform `android-35` / `android-36` and Build-Tools `36.0.0` (installed on this machine at `X:\Android\Sdk`)
- **Two physical Android smartphones** running Android 8.0+ (API 26+) with Bluetooth, Wi-Fi, Location, and Google Play Services — **required** for real Google Nearby Connections P2P offline relay testing
- **Python 3.11 / 3.12** running the ResQ-Nova FastAPI backend

---

## 2. Project Structure (`android/`)

```text
android/
├── build.gradle.kts              # AGP 8.13.1, Kotlin 2.2.21, Compose, KSP
├── settings.gradle.kts
├── gradle.properties
├── local.properties              # Machine-local sdk.dir (gitignored)
├── gradlew / gradlew.bat         # Gradle wrapper
└── app/
    ├── build.gradle.kts          # minSdk 26, targetSdk 35, compileSdk 36
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── assets/
        │   │   ├── crash_severity_model.json  # Exact exported NumPy MLP (14-32-16-5)
        │   │   └── relay_public_key.json      # Backend RSA-2048 PUBLIC key ONLY
        │   ├── res/xml/network_security_config.xml
        │   └── java/com/novaminds/resqnova/
        │       ├── MainActivity.kt
        │       ├── ResQNovaApplication.kt
        │       ├── crypto/EnvelopeCrypto.kt           # RSA-OAEP-SHA256 + AES-256-GCM
        │       ├── data/local/Entities.kt             # Room entities
        │       ├── data/local/ResQNovaDao.kt          # Room DAO (dedup, ACK, expiry, logs)
        │       ├── data/local/ResQNovaDatabase.kt     # Room database
        │       ├── data/prefs/SettingsStore.kt        # Dynamic backend URL & consent prefs
        │       ├── data/remote/ApiClient.kt           # Retrofit + OkHttp client
        │       ├── data/remote/ApiModels.kt
        │       ├── data/remote/ResQNovaApi.kt
        │       ├── ml/JsonCrashClassifier.kt          # Pure-Kotlin exact MLP inference
        │       ├── ml/FeatureExtractor.kt             # Unit conversion & real sensor vector
        │       ├── relay/RelayPacket.kt               # Envelope & wire frame schema
        │       ├── relay/ConnectivityMonitor.kt       # Live NetworkCallback monitoring
        │       ├── relay/NearbyRelayManager.kt        # Real Google Nearby Connections P2P
        │       ├── relay/AlertUploadWorker.kt         # WorkManager exponential backoff sync
        │       ├── service/SensorTelemetry.kt         # Shared StateFlow bus
        │       ├── service/CrashMonitoringService.kt  # Foreground IMU + GPS service
        │       └── ui/                                # Material 3 Compose MVVM UI
        └── test/
            ├── resources/ml_parity_vectors.json       # Python reference vectors
            └── java/com/novaminds/resqnova/
                ├── MlParityTest.kt
                ├── RelayPacketTest.kt
                └── EnvelopeCryptoTest.kt
```

---

## 3. Starting the FastAPI Backend

Start the backend listening on all LAN interfaces (`0.0.0.0`) so physical Android phones on the same Wi-Fi hotspot can reach it:

```powershell
# From project root (ResQ-Nova/)
python -m uvicorn app.main:app --app-dir backend --host 0.0.0.0 --port 8000
```

Find your laptop's local Wi-Fi IP address:
```powershell
ipconfig
# Look for "IPv4 Address" under your Wi-Fi adapter (e.g., 192.168.43.120)
```

Verify the backend health endpoint in a browser:
- `http://127.0.0.1:8000/health`
- `http://127.0.0.1:8000/api/relay/public-key`

---

## 4. Building the Android Debug APK

### Using Command Line (Windows PowerShell)
```powershell
cd android
$env:JAVA_HOME = "X:\Downloads\Android Studio\jbr"
$env:ANDROID_HOME = "X:\Android\Sdk"
.\gradlew.bat assembleDebug
```

Output APK location:
```text
android\app\build\outputs\apk\debug\app-debug.apk
```

### Running Android Unit Tests (ML Parity, Crypto Envelope, Relay Protocol)
```powershell
.\gradlew.bat testDebugUnitTest
```

### Installing via ADB
```powershell
adb devices
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

---

## 5. Configuring the Backend URL on Each Device

Open the **Settings** tab inside the ResQ-Nova Android app:

| Deployment Scenario | URL to Configure |
|---|---|
| Android Emulator | `http://10.0.2.2:8000` (built-in **Emulator** preset) |
| Physical Phone on Laptop Wi-Fi / Hotspot | `http://<LAPTOP-IP>:8000` (edit IP after tapping **Wi-Fi LAN**) |
| Deployed HTTPS Server | `https://resqnova-1.onrender.com` (built-in **HTTPS** preset) |

Tap **Test & Fetch Key** once while online. The app verifies `/health` and caches the backend's **RSA-2048 public key** (`key_id`) so offline emergency packets can be encrypted without ever storing any private key on the phone.

---

## 6. Regenerating Assets After Backend Changes

```powershell
# Re-export Python reference parity vectors for Android MlParityTest
python scripts/export_ml_parity_vectors.py

# Re-export backend RSA-2048 PUBLIC KEY ONLY to Android assets
python scripts/export_relay_public_key.py

# Copy latest crash_severity_model.json if retrained
Copy-Item machine-learning\models\crash_severity_model.json android\app\src\main\assets\crash_severity_model.json -Force
```

> **Security Note:** Backend private keys reside strictly under `backend/.keys/` (gitignored) or `RELAY_PRIVATE_KEY_PEM_B64` environment variable. Never copy `.keys/relay_private.pem` into `android/`.
