# ResQ-Nova
**Team Nova Minds · Road Safety Hackathon 2027 · IIT Madras**

## 1. Theme and problem
**Emergency Care that Saves Crash Victims.** A rider crashes on a quiet stretch of highway. The phone can record the position, but the rider cannot call and there is no network. How can a dispatcher learn where to send help?

## 2. Solution overview
Our proposal lets a passing phone carry a copy of the emergency alert until it reconnects. A dispatcher then sees the incident, assigns an ambulance and checks which hospital can accept the case.

This repository demonstrates the proposal in a web simulator. Use fictional data only. No live emergency calls, handset relays, SMS messages, ambulance deployments or hospital bookings occur. Do not use it for medical decisions.

## 3. How it works
- **Rider Mobile Sim** shows the 20-second safety check. The rider can cancel or send immediately. A timeout submits a test incident. This screen uses an assumed three-hop path if both network switches are off.
- **Emergency Relay** is a separate scenario. Compare direct data, mock SMS and simulated peer forwarding. With no peers or coverage the tab remembers one synthetic packet ID. Refresh, restore a route and click **Retry Queued Packet**. Closing the tab or using Reset clears that pending ID. It is not a background service or a store of real patient data.
- **Accident Simulator** runs the NumPy classifier on the backend. Its fixed demonstration creates a simulated incident, assigns an ambulance, requests hospital acceptance and resolves it. The transfer and travel animations are scripted. The walkthrough uses a preset critical case, not a patient diagnosis.
- **Hospitals** filters the fictional facilities by care requirements and capacity before ranking them by estimated travel time, readiness and data freshness. A human dispatcher reviews the choice.
- **Implementation** uses React, Vite and TypeScript, FastAPI, WebSockets and SQLite. The app seeds its own example data. The Android directory contains experimental Kotlin components, without a bundled TensorFlow Lite model or a verified end-to-end device build.

## 4. Setup and run
Extract the ZIP and open a terminal in the folder containing this README. Use Python 3.12, Node.js 22 or 24 and npm. Internet access is needed to install packages. The frontend is built first so the backend can serve it on the same port. No external accounts, database server, production keys or Android device are required.

**Windows PowerShell**
```powershell
py -3.12 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r backend\requirements.txt -c constraints-py312.txt
npm.cmd --prefix frontend ci
npm.cmd --prefix frontend run build
.\.venv\Scripts\python.exe -m uvicorn app.main:app --app-dir backend --host 127.0.0.1 --port 8000
```

**Linux or macOS**
```sh
python3.12 -m venv .venv
.venv/bin/python -m pip install -r backend/requirements.txt -c constraints-py312.txt
npm --prefix frontend ci
npm --prefix frontend run build
.venv/bin/python -m uvicorn app.main:app --app-dir backend --host 127.0.0.1 --port 8000
```

Open [the local login](http://127.0.0.1:8000/login) and select **Emergency Dispatcher**. Go to **Accident Simulator**, set playback to 4x and select **Run Complete Emergency Demo**. The sequence takes about 23 seconds plus local processing time. Look for the resolved incident. Check [health](http://127.0.0.1:8000/health) if the app does not load. Restart the API after building the frontend. Use Ctrl+C to stop.

For a clean trial, set DATABASE_URL to a new local SQLite file before starting. Never point this demo at a working hospital system. Demo role buttons and built-in development settings are for isolated testing only.

## 5. Data, model and credits
- [Synthetic data](machine-learning/datasets/synthetic_crash_sessions.csv), [generator and training](machine-learning/training/train_models.py), [model](machine-learning/models/crash_severity_model.json) and [metrics](machine-learning/evaluation/metrics.json). A fixed seed of 2027 divides 1,090 simulated sessions into 763 training, 163 validation and 164 test sessions. Each contains three samples.
- The selected model is a 14-input multilayer perceptron with 32 and 16 hidden units and five classes. The alternatives are a nearest-centroid classifier and softmax logistic regression.
- [Chennai seed data](backend/app/services/seed_service.py) is fictional. Maps use Leaflet and OpenStreetMap contributors (https://www.openstreetmap.org/copyright). The corridor view is available if tiles fail. UI icons use Lucide. See [frontend packages](frontend/package.json), [npm lockfile](frontend/package-lock.json), [backend packages](backend/requirements.txt) and [Android dependencies](android/app/build.gradle.kts).
- National figures in the proposal come from the Road Safety Hackathon 2027 brief. Slide artwork includes OpenAI-generated illustrations and diagrams adapted from supplied hackathon references, including the Algo Sapiens SIH 2025 layouts on slides 9 and 10.

## 6. Results and limitations
On the synthetic test split, the model classified 479 of 492 samples correctly (97.36% accuracy, 96.87% macro F1). Two of 183 non-crash samples triggered a false alarm, one phone drop and one pothole. Eleven crash samples were assigned the wrong severity. The samples within a session are related. This does not establish performance in actual crashes, night riding, rain, different phone mounts or low-traffic areas.

From the project root, run these in a second terminal after setup. On Windows replace .venv/bin/python with .\.venv\Scripts\python.exe and use npm.cmd.
```sh
.venv/bin/python -m pytest -q backend/tests
npm --prefix frontend test
.venv/bin/python scripts/check-model.py
```
The last command replays the 492 samples through the included backend model. To regenerate data and model files in a separate working copy, run the same Python interpreter with machine-learning/training/train_models.py.

The web demo needs a running server. Turning off its network switches changes a scenario, not the computer's connection. No evidence yet establishes a reduction in dispatch time, injuries or deaths. A future pilot would compare receipt within five minutes, median delivery time, undelivered messages and false alarms per 100 riding hours. See [verification notes](docs/Verification.md).

## 7. Demo and pitch
- [Pitch deck](docs/ResQ-Nova-Pitch.pdf) and [idea submission](docs/ResQ-Nova-Idea.pdf)
- [Public demo](https://resqnova-1.onrender.com/) and [original source](https://github.com/Jeevankumardhamodharan/ResQnova). The public site may run the earlier version. Use the extracted project for the fixes described in the verification notes.
- [Recording guide](docs/DEMO_AND_JUDGES.md). The video has not yet been recorded.

## 8. Hybrid Android Extension (Updated Prototype)
The existing web simulator above is preserved unchanged. In addition, the `android/` directory now contains a complete Kotlin + Jetpack Compose + Material 3 + MVVM application integrated with the FastAPI backend:
- **Build & Setup:** [ANDROID_SETUP.md](ANDROID_SETUP.md) (compiled artifact: `apk/app-debug.apk` in the audit bundle)
- **Two-Device Offline Relay Guide:** [TWO_DEVICE_TESTING.md](TWO_DEVICE_TESTING.md) (Google Nearby Connections `Strategy.P2P_CLUSTER`, explicit 4-digit consent, Room queue, WorkManager backoff)
- **Cryptographic Key Setup:** [KEY_SETUP.md](KEY_SETUP.md) (`RSA-OAEP-256 + AES-256-GCM`; only the public key is bundled on Android)
- **API Additions:** [API_CHANGES.md](API_CHANGES.md)
- **Automated Test Results & Limitations:** [TEST_RESULTS.md](TEST_RESULTS.md)
- **Status Report & 2-Minute Demo Script:** [IMPLEMENTATION_REPORT.md](IMPLEMENTATION_REPORT.md)

Note: Automated backend (`18/18`), frontend (`3/3`), ML parity (`6` reference vectors), and Android unit tests (`9/9`) passed locally. Two-device physical Nearby Connections relay and live handset IMU/GPS tests remain pending physical Android hardware.

## 9. Team
**Jeevan Kumar D and Naveen SK** contributed equally as Team Nova Minds. We share responsibility for the crash-detection experiments, relay and dispatch prototype, testing and presentation.
