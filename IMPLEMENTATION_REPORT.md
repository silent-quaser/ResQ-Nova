# ResQ-Nova — Hybrid Android Integration Implementation Report

**Team Nova Minds · Road Safety Hackathon 2027 · IIT Madras**  
**Theme:** Emergency Care that Saves Crash Victims  
**Baseline Git Checkpoint:** `86773ed` (local only — nothing pushed to GitHub or deployed)

---

## 1. Executive Summary

The existing ResQ-Nova web simulation (React + TypeScript + Vite, FastAPI, SQLite/SQLAlchemy, WebSockets, NumPy MLP model) has been preserved intact and extended into a **compilable, unit-tested hybrid system** with:

1. A **native Android Kotlin + Jetpack Compose + Material 3 + MVVM app** (`android/app/build/outputs/apk/debug/app-debug.apk`, **11.65 MB**).
2. **Real device-to-device offline relay code** using **Google Nearby Connections (`Strategy.P2P_CLUSTER`)** with explicit consent & 4-digit verification codes, **Room** persistence, hop limits, TTL expiry, deduplication, and **WorkManager** exponential backoff uploads.
3. **True public-key E2EE envelope protection (`RSA-OAEP-256 + AES-256-GCM`)**: Phone A seals rider payloads using **only** the backend's RSA-2048 public key; relay Phone B cannot read rider identity, GPS coordinates, or sensor data; only the FastAPI backend holds the private key and decrypts envelopes.
4. **Exact on-device Kotlin ML inference** (`JsonCrashClassifier.kt`) running the exported `crash_severity_model.json` (14 -> 32 -> 16 -> 5 MLP), verified to `<= 1e-4` probability parity against Python `ml_service.py` across 6 reference vectors.
5. **Backward-compatible FastAPI integration** (`GET /api/relay/public-key`, `POST /api/relay/upload-envelope`, `GET /api/relay/status/{packet_id}`, and optional packet/relay/accuracy fields on `POST /api/incidents`).

---

## 2. Feature Status Categorization

### Implemented and Tested (Automated)
- Existing React Emergency Command Centre, Rider Simulator, Relay Visualizer, Accident Simulator, Hospitals, Ambulances, Analytics, ML page (preserved; 3/3 Vitest + `tsc` + Vite build passed)
- FastAPI backend lifecycle, dispatch, hospital recommendation, and WebSocket broadcasts (12/12 original pytest tests passed)
- Public-key E2EE relay endpoints (`/api/relay/public-key`, `/api/relay/upload-envelope`, `/api/relay/status/{packet_id}`) with dedup, expiry (HTTP 410), hop limits (HTTP 422), key mismatch (HTTP 409), and AAD tamper rejection (HTTP 400) (6/6 new pytest tests passed)
- Kotlin `JsonCrashClassifier` exact parity with Python `ml_service.py` (3/3 JUnit tests passed)
- Android `EnvelopeCrypto` hybrid RSA-OAEP-SHA256 + AES-256-GCM encryption & AAD tamper detection (2/2 JUnit tests passed)
- Android `RelayPacket` expiry, hop limit, malformed JSON, and wire-frame serialization (4/4 JUnit tests passed)
- Android Gradle wrapper (`gradlew`, `gradlew.bat`), Kotlin/Compose/Room/KSP/Retrofit/WorkManager compilation, and debug APK generation (`app-debug.apk`)
- Exact refusal to invent missing sensor readings (`RawSensorSnapshot.toFeatureVectorOrNull()` + explicit `InferenceSource` provenance labels)

### Implemented but Awaiting Physical Device Testing
- Google Nearby Connections `P2P_CLUSTER` advertising, discovery, 4-digit consent verification, encrypted packet transfer, and return ACK between two physical Android phones
- Live `SensorManager` (accelerometer + gyroscope with `rad/s -> deg/s` conversion) and `FusedLocationProviderClient` GPS foreground service (`CrashMonitoringService`)
- 20-second crash confirmation screen vibration & audible alert (`ToneGenerator`) on physical handset
- `ConnectivityManager` live network restoration triggering `AlertUploadWorker` on physical handset
- App kill/restart recovery test with pending Room alert queue
- Live cross-device Phone A -> Phone B -> laptop FastAPI backend -> React Command Centre WebSocket end-to-end demo

### Simulated
- Emergency services (`112`, `108`), ambulance fleet dispatch, hospital bed availability, and family/bystander SMS notifications
- Web **Rider Mobile Sim**, **Emergency Relay** visualizer, and **Accident Simulator** (preserved from baseline)
- Android **Simulate Crash** buttons (replay deterministic synthetic vectors through the real on-device Kotlin MLP)
- SMS fallback channel (clearly labelled as simulated — never sends real SMS)
- Synthetic training dataset (`machine-learning/datasets/synthetic_crash_sessions.csv`)

### Partially Implemented
- **Android UI visual polish:** Functional high-contrast navy/white/orange/red/green Material 3 design with accessible touch targets and `DEMO MODE` banner is complete; bottom navigation uses crisp single-letter icon badges instead of `material-icons-extended` to keep APK size and build time lean.
- **Cross-language E2EE live verification:** Python encrypt->decrypt and Java encrypt->decrypt are both tested; running an actual Android-generated envelope into the live FastAPI endpoint over Wi-Fi awaits device/emulator execution.

### Planned (Future Work)
- Real-world motorcycle/riding IMU data collection with ethical review & consent (different mounts, pockets, rain, potholes)
- Multi-hop (3+ device) physical mesh stress testing
- Hardware-backed Android Keystore key attestation & mutual device authentication
- Verified real-world hospital/EMS integration governance

---

## 3. Modified & Added Files

### Modified
- `backend/app/schemas/dto.py`
- `backend/app/api/incidents.py`
- `backend/app/api/relay.py`
- `android/settings.gradle.kts`
- `android/build.gradle.kts`
- `android/app/build.gradle.kts`
- `android/app/src/main/AndroidManifest.xml`
- `android/app/src/main/java/com/novaminds/resqnova/MainActivity.kt`
- `android/app/src/main/java/com/novaminds/resqnova/relay/NearbyRelayManager.kt`
- `android/app/src/main/java/com/novaminds/resqnova/service/CrashMonitoringService.kt`

### Removed Obsolete Placeholders
- `android/app/src/main/java/com/novaminds/resqnova/data/OfflineQueueDao.kt` (replaced by `data/local/`)
- `android/app/src/main/java/com/novaminds/resqnova/ml/TFLiteCrashClassifier.kt` (replaced by exact JSON MLP `ml/JsonCrashClassifier.kt`)

### Added
- `backend/app/core/crypto_envelope.py`
- `backend/tests/test_relay_envelope.py`
- `scripts/export_ml_parity_vectors.py`
- `scripts/export_relay_public_key.py`
- `android/gradle.properties`, `android/gradlew`, `android/gradlew.bat`, `android/gradle/`
- `android/app/src/main/assets/crash_severity_model.json`
- `android/app/src/main/assets/relay_public_key.json` (PUBLIC key ONLY)
- `android/app/src/main/res/xml/network_security_config.xml`
- `android/app/src/main/res/values/strings.xml`, `android/app/src/main/res/values/themes.xml`
- `android/app/src/main/java/com/novaminds/resqnova/ResQNovaApplication.kt`
- `android/app/src/main/java/com/novaminds/resqnova/crypto/EnvelopeCrypto.kt`
- `android/app/src/main/java/com/novaminds/resqnova/data/local/{Entities.kt, ResQNovaDao.kt, ResQNovaDatabase.kt}`
- `android/app/src/main/java/com/novaminds/resqnova/data/prefs/SettingsStore.kt`
- `android/app/src/main/java/com/novaminds/resqnova/data/remote/{ApiClient.kt, ApiModels.kt, ResQNovaApi.kt}`
- `android/app/src/main/java/com/novaminds/resqnova/ml/{FeatureExtractor.kt, JsonCrashClassifier.kt}`
- `android/app/src/main/java/com/novaminds/resqnova/relay/{AlertUploadWorker.kt, ConnectivityMonitor.kt, RelayPacket.kt}`
- `android/app/src/main/java/com/novaminds/resqnova/service/SensorTelemetry.kt`
- `android/app/src/main/java/com/novaminds/resqnova/ui/theme/Theme.kt`
- `android/app/src/main/java/com/novaminds/resqnova/ui/components/CommonComponents.kt`
- `android/app/src/main/java/com/novaminds/resqnova/ui/viewmodel/MainViewModel.kt`
- `android/app/src/main/java/com/novaminds/resqnova/ui/screens/{HomeScreen.kt, RideScreen.kt, RelayScreen.kt, HistoryScreen.kt, SettingsScreen.kt, CrashConfirmationScreen.kt}`
- `android/app/src/test/resources/ml_parity_vectors.json`
- `android/app/src/test/java/com/novaminds/resqnova/{MlParityTest.kt, RelayPacketTest.kt, EnvelopeCryptoTest.kt}`
- `ANDROID_SETUP.md`, `TWO_DEVICE_TESTING.md`, `API_CHANGES.md`, `TEST_RESULTS.md`, `IMPLEMENTATION_REPORT.md`

---

## 4. Unresolved Issues & Risks

1. **No physical device verification in this session:** Two-device Nearby Connections discovery, consent flow, encrypted transfer, ACK return, live IMU/GPS foreground service, and battery/Doze behavior must be verified on real Android hardware before the judge demo (follow `TWO_DEVICE_TESTING.md`).
2. **Gradle 9.3.1 deprecation warning:** `kotlinOptions` in `android/app/build.gradle.kts` prints a deprecation warning (future Gradle 10 migration to `compilerOptions`). Build succeeds cleanly.
3. **Demo key synchronization:** `android/app/src/main/assets/relay_public_key.json` matches the local keypair generated under `backend/.keys/`. On any fresh backend deployment with a new keypair, tap **Test & Fetch Key** once while online on each phone so it caches the active `key_id`.
4. **Cleartext HTTP permitted for LAN demo:** `network_security_config.xml` allows HTTP so physical phones can reach `http://<laptop-ip>:8000` over hotspot. Tighten to HTTPS-only domains before any public pilot.
5. **Frontend bundle size warning:** Existing Vite build emits a chunk size warning (`~1.02 MB`, unchanged from baseline).
6. **Backend `local` key file:** `backend/.keys/relay_private.pem` is gitignored (`*.pem`) and must never be committed or copied into Android.

---

## 5. Two-Minute Judge Demonstration Recording Guide

**Setup:** Laptop screen showing React Command Centre (`Incidents` + `Live Map`), Phone A (Rider, mobile data OFF / Wi-Fi disconnected, Bluetooth ON), Phone B (Volunteer Relay, Wi-Fi ON, Relay Mode ON). Start backend with `--host 0.0.0.0 --port 8000`.

| Time | Action | Narration Highlight |
|---|---|---|
| `0:00 – 0:20` | Show Laptop Command Centre + both phones side-by-side. Point out `DEMO MODE` banner. | "ResQ-Nova solves silent highway crashes when there is no mobile internet. Zero real 112/108 calls — isolated prototype." |
| `0:20 – 0:40` | Open **Ride** on Phone A, tilt/move gently to show live accelerometer/gyro waveform & Kotlin MLP readout. | "Real smartphone IMU & GPS sensors feed our exact 14-feature Kotlin neural network — verified to 1e-4 parity with Python." |
| `0:40 – 1:00` | Show Phone A is **OFFLINE**. Tap **Simulate Crash → Critical** (or **MANUAL SOS**). Show 20s countdown, then tap **SEND SOS NOW**. | "Packet is sealed with the backend's RSA-2048 public key + AES-256-GCM and stored persistently in Room." |
| `1:00 – 1:25` | Connect Phone A & Phone B via **Nearby Connections**. Show matching 4-digit consent code, tap **Accept** on both. Transfer packet. | "Phone B only forwards opaque ciphertext and cannot read rider identity, GPS, or sensor data." |
| `1:25 – 1:45` | Show Phone B upload the envelope to FastAPI -> Laptop Command Centre pops up the incident live via WebSocket! Show Phone A turns `ACK BY BACKEND`. | "Only after the backend decrypts and stores the alert does Phone A display an acknowledgement." |
| `1:45 – 2:00` | On Laptop Command Centre, click the new incident -> **Assign Nearest Ambulance** -> show **Hospital Recommendation**. | "From dead-zone phone to trauma-ready hospital routing — end to end. Real-world field pilots are our next step." |
