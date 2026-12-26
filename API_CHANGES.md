# API Changes — Hybrid Android & E2EE Offline Relay Integration

All changes are **strictly backward-compatible**. Existing React Command Centre flows, simulations, and web tests continue to work without modification.

---

## 1. New Endpoints (`backend/app/api/relay.py`)

### `GET /api/relay/public-key`
Returns the backend's RSA-2048 SPKI **public key only** used by Android devices to seal offline relay envelopes. Private keys remain strictly server-side (`backend/.keys/relay_private.pem` or `RELAY_PRIVATE_KEY_PEM_B64` env var).

**Response (200 OK):**
```json
{
  "key_id": "rk-bea8e89bfdae5565",
  "scheme": "RSA-OAEP-256+AES-256-GCM",
  "public_key_pem": "-----BEGIN PUBLIC KEY-----\n...\n-----END PUBLIC KEY-----\n",
  "public_key_spki_b64": "...",
  "private_key_stored_on_client": false,
  "note": "Demo RSA-2048 public key. Private key remains exclusively on the backend."
}
```

### `POST /api/relay/upload-envelope`
Accepts a public-key-sealed emergency envelope uploaded by a volunteer relay device (Phone B).

**Server-side verification order:**
1. **Deduplication (`packet_id`):** If already acknowledged, logs `duplicate_dropped`, suppresses duplicate incident creation, and returns the original ACK (`duplicate: true`).
2. **TTL Expiry (`expires_at_ms`):** If expired, logs `expired` event and returns **HTTP 410 Gone**.
3. **Hop Limit (`hop_count <= max_hops`):** Rejects with **HTTP 422 Unprocessable Entity** if exceeded.
4. **Scheme & Key ID check:** Rejects unsupported schemes (**HTTP 400**) or stale keys (**HTTP 409**).
5. **Hybrid Decryption & Authentication:** Unwraps the ephemeral AES-256 key via RSA-OAEP-SHA256 and decrypts/verifies the payload via AES-256-GCM using `packet_id` as Additional Authenticated Data (AAD). Any tampering fails with **HTTP 400**.
6. **Persistence & Live Broadcast:** Creates genuine `Incident`, `SensorSummary` (if provided), `EmergencyAlert`, `RelayEvent` chain (`is_simulated=false` for real P2P transfers), `IncidentStatusHistory`, `AuditLog`, and `Notification`. Broadcasts `incident_created` and `relay_event` via WebSocket to the React Command Centre.

**Response (200 OK):**
```json
{
  "duplicate": false,
  "status": "acknowledged",
  "packet_id": "PKT-AND-...",
  "server_ack_id": "<alert-uuid>",
  "incident_id": "<incident-uuid>",
  "incident_code": "INC-2027-XXXX",
  "acknowledged_at": "2026-12-26T...",
  "hop_count": 2,
  "channel": "Offline Nearby Relay (P2P)",
  "events": [...],
  "incident": {...}
}
```

### `GET /api/relay/status/{packet_id}`
Allows Android devices to query and verify whether the backend has actually stored and acknowledged a specific `packet_id`.

---

## 2. Backward-Compatible Additions to `POST /api/incidents`

Optional fields added to `IncidentCreateRequest` (`backend/app/schemas/dto.py`):
- `packet_id: Optional[str]` — checked for duplicates against `EmergencyAlert.packet_id` (in addition to `idempotency_key`).
- `location_accuracy_m: Optional[float]` — recorded in incident description & alert payload.
- `client_timestamp: Optional[str]` — preserved inside alert metadata.
- `is_real_relay: bool = False` — distinguishes real Nearby P2P hops (`is_simulated=False`) from browser simulations.
- `relay_node_path: Optional[List[str]]` — preserves actual hop chain when provided.
- `inference_source: Optional[str]` — records whether severity came from live sensors, replayed synthetic sample, heuristic fallback, or manual SOS.

Response now explicitly includes:
- `packet_id`
- `server_ack_id`
- `acknowledged_at`
- `delivery_status` (`"acknowledged"` only when genuinely committed to DB)

---

## 3. New Security Module (`backend/app/core/crypto_envelope.py`)

- Implements standard `RSA-OAEP-256 + AES-256-GCM` hybrid envelope encryption/decryption using Python's `cryptography` library.
- Auto-generates local demo RSA-2048 keypair under gitignored `backend/.keys/` if `RELAY_PRIVATE_KEY_PEM_B64` is not set.
- Zero private keys or HMAC signing secrets are ever returned over HTTP or bundled inside the Android APK.
