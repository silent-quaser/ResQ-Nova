# ResQ-Nova — Test & Validation Results

**Date:** 26 December 2026  
**Environment:** Windows (Python 3.11.9, Node.js, Android SDK `X:\Android\Sdk`, Build-Tools 35.0.0/36.0.0, Compile SDK 36, Android Studio JBR OpenJDK 25.0.3, Gradle 9.3.1, AGP 8.13.1, Kotlin 2.2.21)  
**Physical Android Devices Connected (`adb devices`):** **0** (none attached in this environment)

> **Integrity Notice:** No test results are fabricated. Automated tests, builds, synthetic model replays, simulations, and unverified physical-device scenarios are strictly separated below.

---

## 1. Automated Build & Test Summary

| Suite | Command | Result | Details |
|---|---|---|---|
| **Backend Pytest** | `python -m pytest -q backend/tests` | **PASSED (18/18)** | 12 original API/lifecycle tests + 6 new E2EE envelope & Android integration tests (`2.81s`) |
| **Frontend Vitest** | `npm.cmd --prefix frontend test` | **PASSED (3/3)** | `src/__tests__/primitives.test.tsx` (`3.46s`) |
| **Frontend TypeScript + Production Build** | `npm.cmd --prefix frontend run build` | **PASSED** | `tsc --noEmit && vite build` (`6.29s`; bundle size warning > 500 kB retained from original app) |
| **Python ML Replay Verification** | `python scripts/check-model.py` | **PASSED** | 479/492 held-out synthetic test samples matched saved confusion matrix; 2/183 false positives |
| **Android Debug APK Build** | `gradle wrapper --gradle-version 9.3.1 --no-validate-url testDebugUnitTest assembleDebug` | **PASSED** | `android/app/build/outputs/apk/debug/app-debug.apk` (**11.65 MB**) |
| **Android JVM Unit Tests** | `:app:testDebugUnitTest` | **PASSED (9/9)** | 0 failures, 0 errors, 0 skipped |

---

## 2. Android Unit Test Breakdown (Exact JUnit XML Output)

- **`com.novaminds.resqnova.MlParityTest`** (3/3 passed, `0.091s`)
  - `kotlinMatchesPythonInferenceAcrossAllReferenceVectors` — Exact class, severity, and probability parity (`<= 1e-4` tolerance) between Kotlin `JsonCrashClassifier` and Python `backend/app/services/ml_service.py` across 6 reference vectors (`normal_cruising`, `pothole_hard_negative`, `minor_crash_sample`, `moderate_crash_sample`, `severe_crash_sample`, `critical_crash_sample`).
  - `missingSensorSnapshotRefusesToInventDefaults` — Confirmed `toFeatureVectorOrNull()` returns `null` and reports missing sensors when inputs are incomplete.
  - `unitConversionsMatchExpectedScale` — Confirmed `rad/s -> deg/s` and `m/s -> km/h` conversions.
- **`com.novaminds.resqnova.EnvelopeCryptoTest`** (2/2 passed, `0.681s`)
  - `sealedEnvelopeHidesPlaintextAndDecryptsWithMatchingPrivateKey` — Verified `RSA-OAEP-256 + AES-256-GCM` conceals rider/location plaintext from outer JSON & ciphertext and decrypts cleanly with the matching RSA private key.
  - `tamperedPacketIdFailsGcmAuthentication` — Verified `AEADBadTagException` is thrown if `packet_id` AAD is modified.
- **`com.novaminds.resqnova.RelayPacketTest`** (4/4 passed, `0.008s`)
  - `expiryIsEnforced` — Verified expired packets cannot be forwarded.
  - `hopLimitAndPathTrackingAreEnforced` — Verified hop counter increments and stops at `maxHops`.
  - `malformedJsonIsRejected` — Verified invalid JSON returns `null` safely.
  - `wireFrameRoundTripsEnvelopeAndAck` — Verified Nearby wire wrapper serializes both `ENVELOPE` and `ACK` frames.

---

## 3. FastAPI Backend Smoke Check

Using `TestClient` against an isolated temporary SQLite DB:
- `GET /health` -> `200 OK` (127 bytes)
- `GET /` (built React SPA) -> `200 OK` (1072 bytes)
- `GET /api/relay/public-key` -> `200 OK` (1085 bytes; public key ONLY, no private key exposed)
- `GET /api/incidents?limit=2` -> `200 OK` (2830 bytes)

---

## 4. Scenario Verification Matrix

| # | Scenario | Status | Verification Method |
|---|---|---|---|
| 1 | Normal ride (ML classification) | Automated pass / Physical pending | Verified in Python & Kotlin ML parity tests; live IMU riding test awaiting physical phone |
| 2 | Simulated crash (replayed vector through Kotlin MLP) | Automated pass / Physical UI pending | Kotlin inference parity verified in `MlParityTest`; UI walkthrough awaiting device/emulator |
| 3 | Rider cancels emergency ("I AM SAFE") | Backend tested / Android UI pending | Covered in `test_api.py::test_cancel_false_alarm`; Android Compose button implemented |
| 4 | Rider manually sends SOS | Backend tested / Android UI pending | Covered in `test_relay_envelope.py::test_android_direct_incident_packet_dedup` |
| 5 | 20-second countdown expires | Implemented (not device-executed) | Logic implemented in `MainViewModel.kt`; awaiting device/emulator execution |
| 6 | Internet available (direct upload) | Backend tested / Android worker pending | Verified via FastAPI pytest; WorkManager worker compiled & packaged |
| 7 | Internet unavailable (offline queue) | Implemented / Physical pending | Room persistence & `ConnectivityMonitor` compiled; dead-zone field test pending |
| 8 | No nearby devices available | Implemented / Physical pending | Queue stays `pending` cleanly; no fake transfer performed |
| 9 | Nearby device receives encrypted packet | **Awaiting physical 2-device test** | Real Google Nearby Connections API implemented; **not tested** on physical hardware |
| 10 | Relay device reconnects to internet | Backend tested / Physical pending | Backend upload-envelope decrypt & ACK verified via pytest; live reconnect pending |
| 11 | Duplicate alert submission | **Automated pass** | Covered for both `/api/incidents` and `/api/relay/upload-envelope` in pytest |
| 12 | Expired emergency packet | **Automated pass** | Covered in `RelayPacketTest::expiryIsEnforced` and `test_expired_envelope_is_rejected` (HTTP 410) |
| 13 | Application restart with pending alert | Implemented / Physical pending | Room DB + `MainViewModel.init` recovery implemented; awaiting kill/restart test on device |
| 14 | Backend temporarily unavailable | Implemented / Physical pending | WorkManager exponential backoff (`AlertUploadWorker.kt`) & honest error state implemented |
| 15 | Ambulance assignment failure (HTTP 409) | **Automated pass** | Covered in `test_api.py::test_incident_create_dedup_and_lifecycle` |

---

## 5. Known Limitations of Automated Verification

- **No physical Android devices or emulators were attached** during this session, so live GPS acquisition, foreground service notification persistence, Bluetooth/Wi-Fi Direct Nearby Connections discovery/transfer, cross-device ACK return, vibration/audio countdown feedback, and real cross-language (Android -> live FastAPI over Wi-Fi) upload remain **unverified on hardware**.
- **No real-world crash tests, road rides, or phone-drop tests were performed.** ML metrics (`97.36%` accuracy, `96.87%` macro F1) are strictly on the **synthetic** held-out dataset and do **not** represent real-world crash detection accuracy.
