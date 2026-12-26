"""Tests for public-key E2EE relay envelope endpoints and Android integration fields."""
from __future__ import annotations

import os
import sys
import time
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

BACKEND_DIR = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(BACKEND_DIR))

TEST_DB = BACKEND_DIR / "test_resq_nova_envelope.db"
if TEST_DB.exists():
    try:
        TEST_DB.unlink()
    except Exception:
        pass

os.environ["DATABASE_URL"] = f"sqlite:///{TEST_DB.as_posix()}"
os.environ["DEMO_MODE"] = "true"
os.environ["DEMO_AUTH_ENABLED"] = "true"

from app.core.crypto_envelope import decrypt_envelope, encrypt_envelope  # noqa: E402
from app.database.session import engine  # noqa: E402
from app.main import app  # noqa: E402


@pytest.fixture(scope="module")
def client():
    with TestClient(app) as c:
        yield c
    engine.dispose()
    if TEST_DB.exists():
        try:
            TEST_DB.unlink()
        except Exception:
            pass


def test_public_key_endpoint_exposes_no_private_key(client: TestClient):
    r = client.get("/api/relay/public-key")
    assert r.status_code == 200
    body = r.json()
    assert body["scheme"] == "RSA-OAEP-256+AES-256-GCM"
    assert body["key_id"].startswith("rk-")
    assert "BEGIN PUBLIC KEY" in body["public_key_pem"]
    assert "PRIVATE KEY" not in body["public_key_pem"]
    assert body["private_key_stored_on_client"] is False


def test_envelope_upload_decrypts_dedups_and_creates_real_incident(client: TestClient):
    pkt_id = "PKT-E2EE-TEST-001"
    now_ms = int(time.time() * 1000)
    secret_payload = {
        "rider_label": "Demo Rider A",
        "location_name": "IIT Madras Gate (Field Demo)",
        "corridor": "Android Field Demo",
        "latitude": 12.9915,
        "longitude": 80.2337,
        "location_accuracy_m": 4.2,
        "severity": "Severe",
        "alert_source": "Android Manual SOS (Offline Nearby Relay)",
        "inference_source": "manual_sos",
        "client_timestamp": "2026-12-26T07:30:00Z",
        "sensor_data": {
            "accel_x": 42.1, "accel_y": -28.4, "accel_z": 38.0,
            "gyro_x": 165.0, "gyro_y": -210.0, "gyro_z": 95.0,
            "accel_magnitude": 63.35, "sudden_deceleration": 29.0,
            "impact_magnitude_g": 6.458, "gps_speed_kmh": 72.0,
            "speed_variation": 58.0, "orientation_change_deg": 128.0,
            "device_tilt_deg": 78.0, "post_impact_inactivity_sec": 26.0,
        },
    }
    sealed = encrypt_envelope(secret_payload, aad_packet_id=pkt_id)
    # Relay only sees sealed ciphertext + routing metadata
    assert "IIT Madras" not in sealed["ciphertext_b64"]

    req = {
        "packet_id": pkt_id,
        "scheme": sealed["scheme"],
        "key_id": sealed["key_id"],
        "encrypted_key_b64": sealed["encrypted_key_b64"],
        "iv_b64": sealed["iv_b64"],
        "ciphertext_b64": sealed["ciphertext_b64"],
        "hop_count": 2,
        "max_hops": 5,
        "ttl_seconds": 3600,
        "created_at_ms": now_ms,
        "expires_at_ms": now_ms + 3600_000,
        "relay_node_path": ["Phone A (Rider)", "Phone B (Relay)"],
        "transport": "Google Nearby Connections (P2P)",
        "is_simulated": False,
    }
    r1 = client.post("/api/relay/upload-envelope", json=req)
    assert r1.status_code == 200, r1.text
    d1 = r1.json()
    assert d1["duplicate"] is False
    assert d1["status"] == "acknowledged"
    assert d1["hop_count"] == 2
    assert d1["channel"] == "Offline Nearby Relay (P2P)"
    assert d1["incident"]["latitude"] == pytest.approx(12.9915)
    assert d1["events"][0]["is_simulated"] if "is_simulated" in d1["events"][0] else True

    # Status check confirms ACK
    st = client.get(f"/api/relay/status/{pkt_id}")
    assert st.status_code == 200
    assert st.json()["found"] is True
    assert st.json()["incident_code"] == d1["incident_code"]

    # Duplicate upload returns original ACK without creating a second incident
    r2 = client.post("/api/relay/upload-envelope", json=req)
    assert r2.status_code == 200
    d2 = r2.json()
    assert d2["duplicate"] is True
    assert d2["incident_id"] == d1["incident_id"]
    assert d2["server_ack_id"] == d1["server_ack_id"]


def test_expired_envelope_is_rejected(client: TestClient):
    pkt_id = "PKT-EXPIRED-001"
    now_ms = int(time.time() * 1000)
    sealed = encrypt_envelope({"latitude": 12.99, "longitude": 80.23, "severity": "Minor"}, aad_packet_id=pkt_id)
    req = {
        "packet_id": pkt_id,
        **sealed,
        "hop_count": 1,
        "max_hops": 5,
        "ttl_seconds": 60,
        "created_at_ms": now_ms - 120_000,
        "expires_at_ms": now_ms - 60_000,
        "relay_node_path": ["Phone A", "Phone B"],
    }
    r = client.post("/api/relay/upload-envelope", json=req)
    assert r.status_code == 410


def test_hop_limit_exceeded_is_rejected(client: TestClient):
    pkt_id = "PKT-HOPS-001"
    now_ms = int(time.time() * 1000)
    sealed = encrypt_envelope({"latitude": 12.99, "longitude": 80.23, "severity": "Minor"}, aad_packet_id=pkt_id)
    req = {
        "packet_id": pkt_id,
        **sealed,
        "hop_count": 6,
        "max_hops": 5,
        "ttl_seconds": 3600,
        "created_at_ms": now_ms,
        "expires_at_ms": now_ms + 3600_000,
        "relay_node_path": ["A", "B", "C", "D", "E", "F", "G"],
    }
    r = client.post("/api/relay/upload-envelope", json=req)
    assert r.status_code == 422


def test_tampered_aad_or_ciphertext_is_rejected(client: TestClient):
    pkt_id = "PKT-TAMPER-001"
    now_ms = int(time.time() * 1000)
    sealed = encrypt_envelope({"latitude": 12.99, "longitude": 80.23, "severity": "Critical"}, aad_packet_id=pkt_id)
    # Wrong packet_id breaks AES-GCM AAD verification
    req = {
        "packet_id": "PKT-TAMPER-WRONG",
        **sealed,
        "hop_count": 1,
        "max_hops": 5,
        "ttl_seconds": 3600,
        "created_at_ms": now_ms,
        "expires_at_ms": now_ms + 3600_000,
    }
    r = client.post("/api/relay/upload-envelope", json=req)
    assert r.status_code == 400


def test_android_direct_incident_packet_dedup(client: TestClient):
    payload = {
        "packet_id": "PKT-ANDROID-DIRECT-001",
        "location_name": "Guindy Campus Demo",
        "corridor": "Guindy Hub",
        "latitude": 13.0067,
        "longitude": 80.2030,
        "location_accuracy_m": 6.5,
        "severity": "Moderate",
        "alert_source": "Android Direct Demo SOS",
        "inference_source": "manual_sos",
        "internet_available": True,
        "sms_available": False,
    }
    r1 = client.post("/api/incidents", json=payload)
    assert r1.status_code == 201
    assert r1.json()["duplicate"] is False
    assert r1.json()["delivery_status"] == "acknowledged"
    assert r1.json()["packet_id"] == "PKT-ANDROID-DIRECT-001"

    r2 = client.post("/api/incidents", json=payload)
    assert r2.status_code == 201
    assert r2.json()["duplicate"] is True
    assert r2.json()["incident"]["id"] == r1.json()["incident"]["id"]
