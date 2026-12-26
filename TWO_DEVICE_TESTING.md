# Two-Device Offline Emergency Relay Testing Guide

**Google Nearby Connections (`Strategy.P2P_CLUSTER`) + Public-Key E2EE Envelope**

> **Important:** Real Bluetooth / Wi-Fi Direct device-to-device transfers **cannot** be validated inside an emulator or web browser. This procedure must be executed on **two physical Android phones** (Phone A = Rider, Phone B = Volunteer Relay).

---

## 1. Pre-Test Preparation

1. Install the built `app-debug.apk` on **both Phone A and Phone B**.
2. Start the FastAPI backend on your laptop:
   ```powershell
   python -m uvicorn app.main:app --app-dir backend --host 0.0.0.0 --port 8000
   ```
3. Open the React Emergency Command Centre on the laptop browser at `http://127.0.0.1:8000/login` -> **Emergency Dispatcher** -> **Incidents** (or **Live Map**).
4. Temporarily connect **both phones** to the same Wi-Fi network / laptop hotspot:
   - Open **Settings** on both phones.
   - Enter `http://<LAPTOP-IP>:8000`.
   - Tap **Test & Fetch Key** on both phones. Confirm both display the **same `key_id`** (`rk-...`) and `Connected! Backend OK`.
   - Set **Device Label** on Phone A to `RiderPhoneA` and on Phone B to `RelayPhoneB`.
   - Tap **Request Required Permissions** on both phones and grant Location, Nearby Devices, Bluetooth, and Notifications.
5. Enable **Bluetooth** and **Wi-Fi** radios on both phones (Location services toggle ON in Android quick settings — required by Android for Nearby discovery).

---

## 2. Two-Device Offline Relay Test Procedure

### Step 1 — Put Phone A in Dead-Zone Mode
- On **Phone A**, turn **OFF Mobile Data** and **disconnect from Wi-Fi** (keep the Wi-Fi *radio* toggle ON if Android asks, or enable Airplane Mode then re-enable **Bluetooth** and **Wi-Fi without connecting to a router**).
- Confirm the **Home** tab on Phone A shows `Internet Connectivity: OFFLINE (Relay Ready)`.

### Step 2 — Enable Volunteer Relay on Phone B
- Keep **Phone B** connected to the laptop's Wi-Fi (or offline first to test store-and-forward!).
- On **Phone B**, go to the **Relay** tab and switch **Act as Offline Relay Helper** **ON**.
- Confirm status shows `Advertising: ACTIVE` and `Scanning: ACTIVE`.

### Step 3 — Generate Offline Emergency Alert on Phone A
- On **Phone A**, tap **MANUAL SOS (DEMO)** (or go to **Ride** -> **Simulate Crash** -> **Critical**).
- Observe the 20-second confirmation screen with vibration and audible beep.
- Tap **SEND SOS NOW (DEMO)** (or let the 20-second timer expire).
- Go to **Relay** tab on Phone A. Confirm:
  - A packet `PKT-AND-...` appears in **Offline Packet Queue**.
  - Status is `PENDING (LOCAL QUEUE)` (NOT acknowledged!).
  - **Encrypted Envelope** shows `E2EE SEALED`.
  - Nearby radio starts advertising/scanning automatically.

### Step 4 — Discover, Verify Consent & Connect
- On **Phone B** (or Phone A), look under **DISCOVERED PEERS** for the other device (`RQ-SOS-RiderPhoneA` or `RQ-RELAY-RelayPhoneB`).
- Tap **Connect**.
- **Both phones** display a **Verify Nearby Connection Consent** card showing a matching **4-digit verification code**.
- Confirm both codes match and tap **Accept** on **both phones**.
- Confirm `Connected Peers: 1`.

### Step 5 — Transfer Encrypted Envelope (Phone A → Phone B)
- Phone A automatically flushes pending packets on connect (or tap **Send Now** next to `PKT-AND-...`).
- Observe on **Phone A**:
  - Relay log shows `SENT` (`Transferred encrypted envelope over Nearby Connections`).
  - Status updates to `FORWARDED (AWAITING ACK)` when Phone B returns the intermediate `stored_on_relay` receipt.
- Observe on **Phone B**:
  - **Relay** / **History** tab shows packet `PKT-AND-...` with role `RELAY`.
  - Verify the privacy message: **Rider identity, GPS, and sensor data are encrypted inside this envelope and unreadable on this relay phone.**

### Step 6 — Store-and-Forward & Backend Acknowledgement
- **Sub-test 6A (Phone B offline during transfer):** If Phone B was offline during Step 5, packet stays `STORED ON RELAY` in Room (even if you close & reopen the app!). Now turn Phone B's Wi-Fi ON. `ConnectivityMonitor` triggers `AlertUploadWorker` automatically (or tap **Sync / Retry Pending Alerts**).
- **Sub-test 6B (Phone B online):** Phone B uploads the sealed envelope to `POST /api/relay/upload-envelope`.
- Backend decrypts using `backend/.keys/relay_private.pem`, creates a real `Incident` + `EmergencyAlert` + `RelayEvent` (`is_simulated=false`, `channel="Offline Nearby Relay (P2P)"`), broadcasts via WebSocket, and returns an `acknowledged` ACK.
- **Phone B** updates status to `ACK BY BACKEND` and sends the verified ACK frame back over Nearby Connections to **Phone A**.
- **Phone A** updates status to `ACK BY BACKEND` with the matching `INC-2027-XXXX` code and `Server ACK ID`!
- **Laptop React Command Centre** immediately displays the new incident at Phone A's coordinates with `Offline Nearby Relay (P2P)` and real hop path!

---

## 3. Edge-Case Verification Checklist (Two Physical Devices)

| Scenario | Expected Result |
|---|---|
| Restart Phone A after creating offline alert | Alert remains in Room under **History** (`PENDING`) |
| Restart Phone B before uploading relayed packet | Sealed envelope remains in Room (`STORED ON RELAY`) |
| Duplicate upload (tap Sync twice) | Backend returns `duplicate: true` + original ACK; only **1** incident exists in Command Centre |
| Wrong 4-digit code / Decline connection | Connection rejected cleanly; packet stays queued |
| Phone B moves out of range mid-transfer | Failure logged; packet stays queued; no fake success shown |
| Phone A online directly | Direct `POST /api/incidents` upload; ACK returned immediately |
| TTL expired packet | Rejected with HTTP 410; marked `EXPIRED` in Room |

---

## 4. Troubleshooting

- **Peers not discovering each other:** Verify Bluetooth, Wi-Fi, and Android Location toggle are all ON, and `BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT`, `NEARBY_WIFI_DEVICES`, and `ACCESS_FINE_LOCATION` permissions are granted on both phones.
- **Phone B cannot reach laptop backend:** Check Windows Firewall allows inbound TCP port `8000` on Private/Hotspot networks, and verify the backend was started with `--host 0.0.0.0`.
- **HTTP 409 `Key ID mismatch`:** The backend regenerated its local `.keys/` keypair. Tap **Test & Fetch Key** in Settings on Phone A to cache the matching public key.
