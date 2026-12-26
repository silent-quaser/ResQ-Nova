# ResQ-Nova

**Team Nova Minds · Road Safety Hackathon 2027 · IIT Madras**  
**Theme:** *Emergency Care that Saves Crash Victims*

> **DEMO & SAFETY NOTICE:** ResQ-Nova is an academic hackathon prototype. It **never** contacts real emergency services (`112`, `108`), ambulances, police, or hospitals. Hospital bed/ICU data, ambulance fleets, and SMS notifications are clearly labelled simulated/demo workflows. Crash severity estimates are experimental engineering outputs — **not** medical diagnoses.

---

## 1. Project Overview & Road Safety Problem

A rider crashes on a quiet stretch of highway or rural road where mobile internet is unavailable. The phone may still acquire GPS coordinates and IMU telemetry, yet the rider cannot make a call and an ordinary cloud-only SOS fails silently.

**ResQ-Nova** bridges this dead-zone gap with a **hybrid native Android + FastAPI + React system**: when internet connectivity is absent, the rider's smartphone seals the emergency packet using **public-key end-to-end encryption** and transfers it offline over **Google Nearby Connections** to an opted-in passing volunteer smartphone, which stores it persistently and forwards it to the Emergency Command Centre once internet returns — returning a verified backend acknowledgement back to the rider.

---

## 2. Team Nova Minds

- **Jeevan Kumar D**
- **Naveen S K**

Both team members contributed equally across crash-detection ML experiments, offline P2P relay engineering, Android application development, FastAPI backend, React command centre, testing, and presentation.

---

## 3. Core Innovation: Offline P2P Emergency Relay

- **Transport:** Real device-to-device transfer via **Google Nearby Connections (`Strategy.P2P_CLUSTER`)** over Bluetooth and local Wi-Fi radios.
- **Explicit Consent & Verification:** Opt-in **Volunteer Mode** with matching **4-digit verification codes** required on both phones before connecting.
- **Privacy-Preserving E2EE Envelope (`RSA-OAEP-256 + AES-256-GCM`):**
  - The rider device encrypts sensitive fields (rider label, device label, GPS coordinates, sensor readings) using **only** the backend's RSA-2048 public key.
  - Intermediate volunteer relay phones **cannot decrypt or read** rider identity, location, or sensor telemetry.
  - Only the FastAPI backend holds the private key (`backend/.keys/relay_private.pem` or `RELAY_PRIVATE_KEY_PEM_B64`).
- **Store-and-Forward Reliability:**
  - Persistent **Room** database queue on both rider and volunteer phones (survives app restarts).
  - Unique `packet_id`, server-side idempotency/deduplication, hop limits, TTL expiry checks (`HTTP 410`), and **WorkManager** exponential backoff retries.
  - The rider UI never displays *SOS delivered* until a genuine backend acknowledgement (`acknowledged`) is received.

---

## 4. Technology Stack & Architecture

| Layer | Technologies |
| --- | --- |
| **Native Android App** | Kotlin, Jetpack Compose, Material 3, MVVM, StateFlow, Room (KSP), Retrofit / OkHttp, Coroutines, WorkManager, `SensorManager`, `FusedLocationProviderClient`, Google Nearby Connections API |
| **Backend API & Realtime** | Python 3.11/3.12, FastAPI, SQLAlchemy, SQLite, WebSockets, PyJWT, `cryptography` (`RSA-OAEP-256` / `AES-256-GCM`), Pydantic v2, `httpx` |
| **Emergency Command Centre** | React 18, TypeScript, Vite, Tailwind CSS, Zustand, Leaflet + OpenStreetMap, Lucide Icons, Vitest |
| **ML Pipeline** | Pure-NumPy multilayer perceptron (`14 → 32 → 16 → 5`) exported to JSON (`crash_severity_model.json`) with exact Kotlin on-device inference parity |

```text
[Phone A: Rider (Offline)]
   ├── Live IMU (Accel/Gyro) + GPS + On-device Kotlin MLP
   ├── Seals payload with Backend RSA-2048 Public Key (E2EE)
   └── Room Queue ──► Google Nearby Connections (P2P_CLUSTER)
                              │  (4-digit consent verification, 1 P2P hop)
                              ▼
[Phone B: Volunteer Relay]
   ├── Stores opaque ciphertext in Room (unreadable on relay)
   └── WorkManager / ConnectivityMonitor ──► POST /api/relay/upload-envelope
                                                    │
                                                    ▼
                                        [FastAPI Backend + SQLite]
                                           ├── Decrypts with Private Key
                                           ├── Creates Incident + RelayEvents
                                           ├── Returns verified ACK ──► back to Phone A
                                           └── WebSocket broadcast
                                                    │
                                                    ▼
                                [React Light Command Centre]
                                   ├── Live vs Demo separation + SOS clustering
                                   ├── Incident Details + P2P Journey diagram
                                   ├── OSM Nearby Facilities (unverified labels)
                                   └── Local Demo Ambulance Fleet (simulated)
```

---

## 5. Repository Structure

```text
ResQ-Nova/
├── android/                 # Native Kotlin + Jetpack Compose app + Gradle wrapper
├── apk/                     # Installable debug APK (in submission ZIP)
├── backend/                 # FastAPI API, SQLAlchemy models, E2EE envelope, tests
├── frontend/                # React + TypeScript + Vite command centre & Vitest tests
├── machine-learning/        # Synthetic dataset, training scripts, JSON model & metrics
├── scripts/                 # Key export, ML parity vector export & model check scripts
├── docs/                    # Verification notes, pitch deck PDF, idea PDF, demo guide
├── ANDROID_SETUP.md         # Android build & LAN testing guide
├── TWO_DEVICE_TESTING.md    # Two-phone Nearby Connections test procedure
├── KEY_SETUP.md             # Secure RSA-2048 key generation & env setup
├── API_CHANGES.md           # Relay & hybrid API additions
├── IMPLEMENTATION_REPORT.md # Detailed status report
└── TEST_RESULTS.md          # Historical verification notes
```

---

## 6. Setup & Run Instructions

### Prerequisites
- **Python 3.11 or 3.12**
- **Node.js 20/22/24** and `npm`
- **Android Studio / JDK 17+ & Android SDK** (only required to rebuild Android from source; a prebuilt `app-debug.apk` is included in `apk/` in the submission ZIP and on GitHub Releases)

### A. Backend & Frontend (Single-Port Local Server)

**Windows PowerShell**
```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r backend\requirements.txt
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend run build
.\.venv\Scripts\python.exe -m uvicorn app.main:app --app-dir backend --host 0.0.0.0 --port 8000
```

**Linux / macOS**
```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r backend/requirements.txt
npm --prefix frontend ci
npm --prefix frontend run build
.venv/bin/python -m uvicorn app.main:app --app-dir backend --host 0.0.0.0 --port 8000
```

- Command Centre: `http://127.0.0.1:8000/login` → select **Emergency Dispatcher**
- Health check: `http://127.0.0.1:8000/health`
- Public relay key: `http://127.0.0.1:8000/api/relay/public-key`
- Use `--host 0.0.0.0` so physical Android devices on the same Wi-Fi/hotspot can connect via `http://<YOUR-LAN-IP>:8000`.

### B. Secure Encryption Key Setup (Important on a New Computer)

Private keys are **intentionally excluded** from Git and the submission ZIP. On a fresh machine:

1. Generate a fresh RSA-2048 keypair and export **only the public key** to Android assets:
   ```sh
   python scripts/export_relay_public_key.py
   ```
   (Or supply `RELAY_PRIVATE_KEY_PEM_B64` via environment variable — see [KEY_SETUP.md](KEY_SETUP.md).)
2. On **both Android phones**, open **Settings**, enter `http://<YOUR-LAN-IP>:8000`, and tap **Test & Fetch Key** while online once so each phone caches the matching server `key_id`. (Uploading an envelope encrypted with an older key returns `HTTP 409 Key ID mismatch`.)

### C. Android App Build & Install

- **Quick install:** Install `apk/app-debug.apk` from the submission ZIP (or from the [GitHub Release](https://github.com/silent-quaser/ResQ-Nova/releases/tag/v1.0.0-demo)).
- **Build from source:**
  ```powershell
  cd android
  .\gradlew.bat testDebugUnitTest assembleDebug
  ```
  Output APK: `android/app/build/outputs/apk/debug/app-debug.apk`.  
  See [ANDROID_SETUP.md](ANDROID_SETUP.md) for emulator and physical-device setup.

---

## 7. Machine Learning Dataset, Training & Evaluation

- **Dataset:** Reproducible synthetic IMU + GPS dataset ([synthetic_crash_sessions.csv](machine-learning/datasets/synthetic_crash_sessions.csv)) generated with fixed seed `2027` — **1,090 simulated sessions** (**3,270 samples**), split strictly by `session_id` (zero session leakage): **763 train** (2,289 samples), **163 val** (489 samples), **164 test** (492 samples).
- **Features (14):** `accel_x`, `accel_y`, `accel_z`, `gyro_x`, `gyro_y`, `gyro_z`, `accel_magnitude`, `sudden_deceleration`, `impact_magnitude_g`, `gps_speed_kmh`, `speed_variation`, `orientation_change_deg`, `device_tilt_deg`, `post_impact_inactivity_sec`.
- **Classes (5):** `Normal Ride`, `Potential Minor Crash`, `Potential Moderate Crash`, `Potential Severe Crash`, `Potential Critical Crash`.
- **Model comparison ([metrics.json](machine-learning/evaluation/metrics.json)):**

| Model | Val Macro F1 | Test Accuracy | Test Macro F1 |
| --- | --- | --- | --- |
| `NearestCentroid-Baseline` | `0.9113` | `94.11%` | `0.9408` |
| `SoftmaxLogReg-v1` | `0.8583` | `89.02%` | `0.8780` |
| **`LightweightMLP-14-32-16-5` (Selected)** | **`0.9633`** | **`97.36%` (`479/492`)** | **`0.9687`** |

- **Hard-negative evaluation (183 non-crash test samples):** 2 false positives total (`1` phone drop out of `21`, `1` pothole out of `30`; `0` false positives across normal ride, sharp turn, stationary, sudden braking, and uneven road).
- **On-device parity:** `JsonCrashClassifier.kt` executes the exported `crash_severity_model.json` directly on Android and matches Python `ml_service.py` within `<= 1e-4` across reference vectors (`MlParityTest`).
- **Manual SOS separation:** Manual SOS alerts are **never** suppressed by ML and display `Not assessed` / `N/A` instead of fabricated severity or confidence scores.
- **Limitation:** These metrics are measured on **synthetic data only** and do **not** establish real-world crash detection accuracy. Real motorcycle riding involves damping, mounts, pockets, rain, and sensor saturation not modeled synthetically.

---

## 8. Documented Physical Two-Device Relay Test (`INC-2027-37F8`)

We executed a live physical two-phone offline emergency relay test using two Android devices connected to the local FastAPI backend and React Emergency Command Centre (exact personal GPS coordinates are redacted from public documentation):

- **Incident ID:** `INC-2027-37F8` (`packet_id`: `PKT-AND-903DB402`)
- **Alert Source:** Manual SOS (`Manual SEND SOS NOW`, DEMO)
- **Transmission Path:**
  1. **Offline Rider Device (Phone A)** — Created the emergency packet while offline, sealed it with the backend RSA-2048 public key (`RSA-OAEP-256 + AES-256-GCM`), and queued it in Room.
  2. **Nearby Volunteer Device (Phone B)** — Discovered Phone A via **Google Nearby Connections (`P2P_CLUSTER`)**, verified matching 4-digit consent code, and received the encrypted envelope (**1 P2P hop**, `is_simulated = 0`). Relay phone could not read rider identity, GPS, or sensors.
  3. **FastAPI Backend Server** — Phone B uploaded the sealed envelope over the local network (`POST /api/relay/upload-envelope`). The backend decrypted the envelope, verified integrity, persisted the incident and non-simulated relay hops, and broadcast to the React dashboard.
  4. **Acknowledgement Returned** — Backend returned `delivery_status: acknowledged`, and the confirmation propagated back so Phone A recorded genuine server confirmation.
- **Relay Event Log Recorded:**
  - Hop 1: `Phone A → Phone B` (`Google Nearby Connections (P2P)`, `forwarded`, `is_simulated: 0`)
  - Hop 2: `Phone B → Emergency Server` (`HTTPS/LAN Upload (Relay Device)`, `acknowledged`, `is_simulated: 0`)

See [TWO_DEVICE_TESTING.md](TWO_DEVICE_TESTING.md) to reproduce the test on two physical Android phones.

---

## 9. Location-Aware Hospital Discovery & Simulated Ambulance Coordination

- **Hybrid Hospital Discovery:**
  - Uses **OpenStreetMap Overpass API** with `0.1°` regional privacy coarsening, progressive radius search (`10 km → 25 km → 50 km`), and local caching to discover nearby medical facilities around live Android GPS incidents.
  - Real OSM facility entries are clearly marked **`Locations only • Capabilities unverified`** — ICU/trauma/bed counts are never fabricated.
  - Synthetic Chennai trauma hospitals and capacity controls are kept strictly inside **Demo mode**.
- **Location-Aware Simulated Ambulance Fleet:**
  - Provides **Initialise Local Demo Fleet** (`POST /api/ambulances/init-local-demo-fleet`) when no demo unit exists within `60 km` of an incident.
  - Deterministically creates 4 persistent clearly labelled simulated units (`LDM-<region>-01..04`) around the incident region and reuses them across refreshes and subsequent incidents (never spawns extra units when all local units are busy).
  - Enforces server-side `409` guards against duplicate or busy assignments, supports the 7-stage lifecycle (`Available → Assigned → En route → Arrived → Patient onboard → Hospital transfer → Completed`), and provides animated simulated route movement while preserving manual map zoom.
  - All simulated dispatch state is strictly labelled **`DEMO MODE — Simulated ambulance fleet`** and isolated from real Android alert delivery records.

---

## 10. Implemented vs. Simulated vs. Limitations

| Category | Status |
| --- | --- |
| **Direct Android SOS → FastAPI → React Command Centre** | Implemented & physically tested |
| **Two-device Nearby Connections offline relay (`INC-2027-37F8`)** | Implemented & physically tested (1 P2P hop) |
| **E2EE public-key envelope (`RSA-OAEP-256 + AES-256-GCM`)** | Implemented & verified (automated + physical relay test) |
| **Room offline queue, WorkManager retries, deduplication, ACK** | Implemented & tested |
| **On-device Kotlin MLP inference & Python parity** | Implemented & automated-tested (synthetic model only) |
| **OSM nearby hospital location discovery & caching** | Implemented & tested (capabilities unverified) |
| **Emergency calls (`112`/`108`), SMS fallback, ambulance fleet, bed/ICU capacity** | Simulated / Demo Mode only |
| **3+ device multi-hop physical mesh stress testing** | Not yet physically tested |
| **Real-world crash detection accuracy** | Not yet validated (synthetic dataset only) |

### Key Limitations
- Synthetic ML metrics do not represent real-world crash detection accuracy.
- Local LAN demo testing allows cleartext HTTP in `network_security_config.xml`; restrict to HTTPS-only before any public pilot.
- Live Nearby Connections discovery requires Bluetooth, Wi-Fi, and Location services enabled with runtime permissions on both Android phones.
- No verified real-world hospital bed/trauma feed or EMS dispatch integration is connected.
- Personal GPS histories and local SQLite databases are excluded from the repository and submission ZIP.

---

## 11. Running Automated Tests

```powershell
# Backend pytest
python -m pytest -q backend/tests

# Frontend Vitest + TypeScript + production build
npm.cmd --prefix frontend test
npm.cmd --prefix frontend run build

# ML model replay check
python scripts/check-model.py

# Android unit tests + debug APK build
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
```

---

## 12. Credits & Third-Party Notices

- **Maps & Facility Data:** [Leaflet](https://leafletjs.com/) and © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright) (Overpass API).
- **Icons & UI:** [Lucide Icons](https://lucide.dev/), Tailwind CSS, Material Design 3, Jetpack Compose.
- **Android Libraries:** AndroidX Room, WorkManager, Lifecycle/ViewModel, Retrofit/OkHttp, Google Play Services Location & Nearby Connections.
- **Backend & Security:** FastAPI, SQLAlchemy, Pydantic, PyJWT, Python `cryptography`, Uvicorn, NumPy.
- **Pitch & Reference Assets:** National road safety context from the Road Safety Hackathon 2027 brief; see [docs/ResQ-Nova-Pitch.pdf](docs/ResQ-Nova-Pitch.pdf) and [docs/ResQ-Nova-Idea.pdf](docs/ResQ-Nova-Idea.pdf).
