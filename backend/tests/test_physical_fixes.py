"""Regression tests for issues identified during physical OnePlus Nord testing."""
from __future__ import annotations

import os
import sys
import time
from datetime import datetime, timezone
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

BACKEND_DIR = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(BACKEND_DIR))

TEST_DB = BACKEND_DIR / "test_resq_nova_physical.db"
if TEST_DB.exists():
    try:
        TEST_DB.unlink()
    except Exception:
        pass

os.environ["DATABASE_URL"] = f"sqlite:///{TEST_DB.as_posix()}"
os.environ["DEMO_MODE"] = "true"
os.environ["DEMO_AUTH_ENABLED"] = "true"

from app.core.crypto_envelope import encrypt_envelope  # noqa: E402
from app.database.session import engine  # noqa: E402
from app.main import app  # noqa: E402
from app.services import facility_discovery  # noqa: E402
from app.utils.time_utils import to_utc_iso  # noqa: E402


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


def test_to_utc_iso_attaches_timezone_to_naive_sqlite_datetime():
    naive = datetime(2026, 12, 26, 8, 32, 14)
    out = to_utc_iso(naive)
    assert out == "2026-12-26T08:32:14+00:00"
    parsed = datetime.fromisoformat(out)
    assert parsed.tzinfo == timezone.utc


def test_manual_sos_is_separated_from_ml_and_stores_rider_profile(client: TestClient):
    payload = {
        "packet_id": "PKT-MANUAL-SOS-PHYS-1",
        "rider_label": "Arjun Demo",
        "device_label": "OnePlus Nord",
        "alert_type": "manual_sos",
        "location_name": "Location Pending",
        "corridor": "Android Field Demo",
        "latitude": None,
        "longitude": None,
        "location_status": "pending",
        "alert_source": "Manual SOS Button (Demo)",
        "inference_source": "Manual Rider SOS",
        "internet_available": True,
        "sms_available": False,
        "sensor_data": {
            "accel_x": 0.4,
            "accel_y": -0.3,
            "accel_z": 10.9,
            "impact_magnitude_g": 1.12,
            "gps_speed_kmh": 0.0,
            "device_tilt_deg": 33.5678825,
            "post_impact_inactivity_sec": 0.057,
        },
    }
    r = client.post("/api/incidents", json=payload)
    assert r.status_code == 201, r.text
    inc = r.json()["incident"]

    # UTC timezone-aware timestamp returned
    assert inc["detected_at"].endswith("+00:00") or inc["detected_at"].endswith("Z")

    # Rider & device preserved
    assert inc["rider_label"] == "Arjun Demo"
    assert inc["device_label"] == "OnePlus Nord"

    # Manual SOS NEVER gets mislabeled with unrelated 100% ML confidence
    assert inc["alert_type"] == "manual_sos"
    assert inc["ml_assessed"] is False
    assert inc["ml_confidence"] is None
    assert inc["ml_predicted_class"] == "Not assessed (Manual SOS)"
    assert inc["sensor_summary"]["ml_confidence"] is None
    assert "Urgent" in inc["priority_label"]

    # No fake IIT Madras fallback coords substituted!
    assert inc["has_valid_location"] is False
    assert inc["latitude"] is None
    assert inc["longitude"] is None
    assert inc["location_name"] == "Location Pending"

    # Delayed GPS updates the SAME incident (no duplicate created)
    upd = client.patch(
        f"/api/incidents/{inc['incident_code']}/location",
        json={
            "latitude": 11.50737,
            "longitude": 78.09680,
            "location_accuracy_m": 3.2,
            "location_name": "Android Live GPS (11.50737, 78.09680)",
            "location_status": "locked",
        },
    )
    assert upd.status_code == 200, upd.text
    updated = upd.json()
    assert updated["id"] == inc["id"]
    assert updated["has_valid_location"] is True
    assert updated["latitude"] == pytest.approx(11.50737)
    assert updated["location_accuracy_m"] == pytest.approx(3.2)


def test_salem_incident_does_not_recommend_distant_chennai_hospitals(client: TestClient, monkeypatch):
    # Stub Overpass call cleanly so test is deterministic & offline-safe
    def fake_overpass(clat: float, clon: float, radius_m: int):
        # Verify privacy coarsening: must NOT receive exact 11.50737 / 78.09680
        assert clat == 11.5
        assert clon == 78.1
        return (
            [
                {
                    "facility_id": "osm-node-123",
                    "osm_ref": "node/123",
                    "name": "Government Mohan Kumaramangalam Medical College Hospital",
                    "address": "Salem, Tamil Nadu",
                    "latitude": 11.6538,
                    "longitude": 78.1510,
                    "facility_type": "hospital",
                    "emergency_tag": "yes",
                    "phone": None,
                    "operator_type": "Unknown / Unverified",
                    "trauma_level": "Unknown / Unverified",
                    "ed_status": "Unknown / Unverified",
                    "available_beds": None,
                    "icu_available": None,
                    "ventilators_available": None,
                    "trauma_team_ready": None,
                    "specialists_summary": "Unknown / Unverified",
                    "is_verified_capability": False,
                    "is_synthetic_data": False,
                    "data_source": "OpenStreetMap Overpass API (Unverified Location Data)",
                }
            ],
            None,
        )

    monkeypatch.setattr(facility_discovery, "_query_overpass", fake_overpass)
    monkeypatch.setattr(facility_discovery, "_load_cache", lambda: {})
    monkeypatch.setattr(facility_discovery, "_save_cache", lambda _c: None)

    rec = client.post(
        "/api/hospitals/recommend",
        json={"latitude": 11.50737, "longitude": 78.09680, "severity": "Critical"},
    )
    assert rec.status_code == 200, rec.text
    body = rec.json()

    # Distant Chennai demo hospitals MUST NOT appear as recommended!
    assert body["eligible_count"] == 0
    assert body["top_pick"] is None
    assert body["recommendations"] == []
    assert body["distance_warning"] is not None
    assert len(body["distant_demo_hospitals"]) >= 1

    # Nearby OSM facility appears separately with zero fabricated capabilities
    unv = body["nearby_unverified_facilities"]
    assert len(unv) == 1
    assert unv[0]["name"].startswith("Government Mohan Kumaramangalam")
    assert unv[0]["trauma_level"] == "Unknown / Unverified"
    assert unv[0]["icu_available"] is None
    assert unv[0]["available_beds"] is None
    assert unv[0]["is_verified_capability"] is False

    # Ambulance nearest check warns about distant Chennai demo fleet
    amb = client.get("/api/ambulances/nearest?latitude=11.50737&longitude=78.09680")
    assert amb.status_code == 200
    assert amb.json()["is_demo_fleet"] is True
    assert amb.json()["distance_warning"] is not None


def test_encrypted_relay_preserves_rider_and_manual_sos_without_exposing_to_relay(client: TestClient):
    pkt_id = "PKT-E2EE-PHYS-RIDER"
    now_ms = int(time.time() * 1000)
    inner = {
        "rider_label": "Private Rider Alpha",
        "device_label": "OnePlus Nord",
        "alert_type": "manual_sos",
        "location_name": "Salem Test",
        "corridor": "Android Field Demo",
        "latitude": 11.50737,
        "longitude": 78.09680,
        "location_accuracy_m": 4.0,
        "location_status": "locked",
        "severity": "Critical",
        "alert_source": "Manual SOS Button (Demo)",
        "inference_source": "Manual Rider SOS",
        "client_timestamp": "2026-12-26T08:40:00Z",
    }
    sealed = encrypt_envelope(inner, aad_packet_id=pkt_id)
    assert "Private Rider Alpha" not in sealed["ciphertext_b64"]

    resp = client.post(
        "/api/relay/upload-envelope",
        json={
            "packet_id": pkt_id,
            **sealed,
            "hop_count": 1,
            "max_hops": 5,
            "ttl_seconds": 3600,
            "created_at_ms": now_ms,
            "expires_at_ms": now_ms + 3600_000,
            "relay_node_path": ["Phone A", "Phone B"],
            "transport": "Google Nearby Connections (P2P)",
            "is_simulated": False,
        },
    )
    assert resp.status_code == 200, resp.text
    inc = resp.json()["incident"]
    assert inc["rider_label"] == "Private Rider Alpha"
    assert inc["device_label"] == "OnePlus Nord"
    assert inc["alert_type"] == "manual_sos"
    assert inc["ml_assessed"] is False
    assert inc["ml_confidence"] is None
    assert inc["detected_at"].endswith("+00:00")
