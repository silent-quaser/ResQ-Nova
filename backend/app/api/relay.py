"""Offline-first 3-level Emergency Relay APIs (Internet, Mock SMS, Nearby P2P simulation)."""
from __future__ import annotations

import uuid
from datetime import datetime, timezone
from typing import Optional

from fastapi import APIRouter, Depends, HTTPException, Query
from sqlalchemy.orm import Session

from app.api.incidents import serialize_incident
from app.core.crypto_envelope import SCHEME_NAME, decrypt_envelope, get_public_key_info
from app.core.security import encrypt_relay_payload, sign_emergency_payload
from app.database.session import get_db
from app.messaging.mqtt_adapter import mqtt_adapter
from app.models.entities import Device, EmergencyAlert, Incident, RelayEvent, SensorSummary
from app.schemas.dto import (
    EncryptedEnvelopeUploadRequest,
    RelayAckRequest,
    RelayForwardRequest,
    RelayPacketRequest,
)
from app.services.audit_service import add_incident_history, push_notification, record_audit
from app.services.ml_service import ml_service
from app.utils.time_utils import to_utc_iso
from app.websocket.manager import ws_manager

router = APIRouter(prefix="/relay", tags=["Emergency Relay"])


@router.get("/public-key")
def relay_public_key():
    """Return the backend RSA-2048 SPKI public key used by Android to seal offline relay envelopes."""
    return get_public_key_info()


@router.get("/status/{packet_id}")
def relay_packet_status(packet_id: str, db: Session = Depends(get_db)):
    """Check whether the backend has actually stored and acknowledged a relayed packet."""
    alert = db.query(EmergencyAlert).filter(EmergencyAlert.packet_id == packet_id).first()
    if alert:
        inc = db.query(Incident).filter(Incident.id == alert.incident_id).first()
        return {
            "found": True,
            "packet_id": packet_id,
            "delivery_status": alert.delivery_status,
            "server_ack_id": alert.id,
            "incident_id": alert.incident_id,
            "incident_code": inc.incident_code if inc else None,
            "hop_count": alert.hop_count,
            "acknowledged_at": to_utc_iso(alert.acknowledged_at),
        }
    return {
        "found": False,
        "packet_id": packet_id,
        "delivery_status": "not_received",
        "server_ack_id": None,
        "incident_id": None,
        "incident_code": None,
        "acknowledged_at": None,
    }


@router.post("/upload-envelope")
def upload_encrypted_envelope(payload: EncryptedEnvelopeUploadRequest, db: Session = Depends(get_db)):
    """Decrypt a public-key-sealed offline relay envelope from Phone B and create a real Incident.

    Relay devices only forward routing metadata + opaque ciphertext and cannot read rider details.
    """
    pkt_id = payload.packet_id.strip()

    # 1. Duplicate protection (idempotent — returns original ACK)
    existing_alert = db.query(EmergencyAlert).filter(EmergencyAlert.packet_id == pkt_id).first()
    if existing_alert:
        existing_inc = db.query(Incident).filter(Incident.id == existing_alert.incident_id).first()
        db.add(
            RelayEvent(
                incident_id=existing_alert.incident_id,
                packet_id=pkt_id,
                from_node=payload.relay_node_path[-1] if payload.relay_node_path else "Relay Device",
                to_node="Emergency Server",
                hop_number=max(1, payload.hop_count),
                transport="Deduplication Guard",
                status="duplicate_dropped",
                latency_ms=0,
                notes="Duplicate encrypted envelope suppressed; returning existing ACK.",
                is_simulated=payload.is_simulated,
            )
        )
        db.commit()
        return {
            "duplicate": True,
            "status": "acknowledged",
            "packet_id": pkt_id,
            "server_ack_id": existing_alert.id,
            "incident_id": existing_alert.incident_id,
            "incident_code": existing_inc.incident_code if existing_inc else None,
            "acknowledged_at": to_utc_iso(existing_alert.acknowledged_at),
            "hop_count": existing_alert.hop_count,
            "message": "Duplicate envelope suppressed; returning original server acknowledgement.",
        }

    # 2. Enforce expiry (TTL)
    now = datetime.now(timezone.utc)
    now_ms = int(now.timestamp() * 1000)
    if payload.expires_at_ms < now_ms:
        db.add(
            RelayEvent(
                incident_id=None,
                packet_id=pkt_id,
                from_node=payload.relay_node_path[-1] if payload.relay_node_path else "Relay Device",
                to_node="Emergency Server",
                hop_number=max(1, payload.hop_count),
                transport=payload.transport,
                status="expired",
                latency_ms=0,
                notes="Envelope rejected because TTL expired before reaching backend.",
                is_simulated=payload.is_simulated,
            )
        )
        db.commit()
        raise HTTPException(status_code=410, detail="Emergency packet expired before upload.")

    # 3. Enforce hop limit
    if payload.hop_count > payload.max_hops:
        raise HTTPException(
            status_code=422,
            detail=f"Relay hop count ({payload.hop_count}) exceeds max_hops ({payload.max_hops}).",
        )

    # 4. Decrypt RSA-OAEP-256 + AES-256-GCM envelope
    if payload.scheme != SCHEME_NAME:
        raise HTTPException(status_code=400, detail=f"Unsupported envelope scheme '{payload.scheme}'.")

    try:
        inner = decrypt_envelope(
            key_id=payload.key_id,
            encrypted_key_b64=payload.encrypted_key_b64,
            iv_b64=payload.iv_b64,
            ciphertext_b64=payload.ciphertext_b64,
            aad_packet_id=pkt_id,
        )
    except KeyError as exc:
        raise HTTPException(status_code=409, detail=str(exc))
    except Exception as exc:
        raise HTTPException(status_code=400, detail=f"Failed to decrypt or authenticate envelope: {exc}")

    # 5. Validate decrypted fields & create genuine Incident + EmergencyAlert + RelayEvent rows
    raw_lat = inner.get("latitude")
    raw_lng = inner.get("longitude")
    has_coords = raw_lat is not None and raw_lng is not None
    if has_coords:
        lat = float(raw_lat)
        lng = float(raw_lng)
        if not (-90.0 <= lat <= 90.0 and -180.0 <= lng <= 180.0):
            raise HTTPException(status_code=422, detail="Decrypted GPS coordinates out of range.")
    else:
        lat, lng = 0.0, 0.0

    loc_status = str(inner.get("location_status") or ("locked" if has_coords else "pending"))
    accuracy_m = inner.get("location_accuracy_m")
    location_name = (
        str(inner.get("location_name") or f"GPS {lat:.5f}, {lng:.5f}")
        if has_coords
        else ("Location Pending" if loc_status == "pending" else "Location Unavailable")
    )
    corridor = str(inner.get("corridor") or "Android Field Demo")
    alert_source = str(inner.get("alert_source") or "Android Offline Relay (Nearby P2P)")
    inference_source = str(inner.get("inference_source") or "")
    rider_label = str(inner.get("rider_label") or "Demo Rider")
    device_label = inner.get("device_label")
    alert_type_raw = str(inner.get("alert_type") or "")
    is_manual_sos = alert_type_raw == "manual_sos" or "manual sos" in alert_source.lower() or "manual" in inference_source.lower()
    alert_type = alert_type_raw if alert_type_raw else ("manual_sos" if is_manual_sos else "auto_sensor_ml")
    client_ts = inner.get("client_timestamp")

    sensor_raw = inner.get("sensor_data") if isinstance(inner.get("sensor_data"), dict) else None
    ml_result = ml_service.predict(sensor_raw) if (sensor_raw and not is_manual_sos) else None

    if is_manual_sos:
        sev_in = str(inner.get("severity") or "Critical")
        severity = sev_in if sev_in in ("Minor", "Moderate", "Severe", "Critical") else "Critical"
    else:
        severity = str(inner.get("severity") or (ml_result["estimated_severity"] if ml_result else "Severe"))
        if severity not in ("Minor", "Moderate", "Severe", "Critical"):
            severity = "Severe"
    score_map = {"Minor": 0.30, "Moderate": 0.57, "Severe": 0.80, "Critical": 0.94}

    code = f"INC-2027-{uuid.uuid4().hex[:4].upper()}"
    hops = max(1, payload.hop_count)
    channel = "Offline Nearby Relay (P2P)" if not payload.is_simulated else "Offline Nearby Relay (Simulated)"

    desc = f"Encrypted offline relay alert ({rider_label})."
    if accuracy_m is not None:
        desc += f" GPS accuracy: ±{float(accuracy_m):.1f} m."
    if inference_source:
        desc += f" Inference: {inference_source}."
    desc += f" Received via {hops} relay hop(s) using {SCHEME_NAME}."

    inc = Incident(
        incident_code=code,
        idempotency_key=f"pkt-{pkt_id}",
        title=f"Manual SOS — {location_name}" if is_manual_sos else f"{severity} offline relay alert — {location_name}",
        description=desc,
        location_name=location_name,
        corridor=corridor,
        latitude=lat,
        longitude=lng,
        severity=severity,
        severity_score=score_map[severity],
        status="alerted",
        alert_source=alert_source,
        transmission_method=channel,
        relay_hops=hops,
        detected_at=now,
        alert_generated_at=now,
        is_synthetic_timing=payload.is_simulated,
        is_demo=True,
    )
    db.add(inc)
    db.flush()

    if sensor_raw:
        ax = float(sensor_raw.get("accel_x", 0.0))
        ay = float(sensor_raw.get("accel_y", 0.0))
        az = float(sensor_raw.get("accel_z", 9.81))
        mag = float(sensor_raw.get("accel_magnitude") or (ax * ax + ay * ay + az * az) ** 0.5)
        db.add(
            SensorSummary(
                incident_id=inc.id,
                accel_x=ax,
                accel_y=ay,
                accel_z=az,
                accel_magnitude=round(mag, 2),
                gyro_x=float(sensor_raw.get("gyro_x", 0.0)),
                gyro_y=float(sensor_raw.get("gyro_y", 0.0)),
                gyro_z=float(sensor_raw.get("gyro_z", 0.0)),
                impact_magnitude_g=round(float(sensor_raw.get("impact_magnitude_g") or (mag / 9.81)), 2),
                sudden_deceleration=float(sensor_raw.get("sudden_deceleration", 0.0)),
                gps_speed_kmh=float(sensor_raw.get("gps_speed_kmh", 0.0)),
                speed_variation=float(sensor_raw.get("speed_variation", 0.0)),
                orientation_change_deg=float(sensor_raw.get("orientation_change_deg", 0.0)),
                device_tilt_deg=float(sensor_raw.get("device_tilt_deg", 0.0)),
                post_impact_inactivity_sec=float(sensor_raw.get("post_impact_inactivity_sec", 0.0)),
                ml_model_name="Not applicable (Manual SOS)" if is_manual_sos else (ml_result["model_name"] if ml_result else "Unassessed"),
                ml_confidence=0.0 if is_manual_sos else (ml_result["confidence"] if ml_result else 0.0),
                predicted_class="Not assessed (Manual SOS)" if is_manual_sos else (ml_result["predicted_class"] if ml_result else "Not assessed"),
                is_experimental_estimate=True,
            )
        )

    envelope_summary = {
        "incident_code": code,
        "packet_id": pkt_id,
        "lat": lat if has_coords else None,
        "lng": lng if has_coords else None,
        "accuracy_m": accuracy_m,
        "location_status": loc_status,
        "severity": severity,
        "alert_type": alert_type,
        "inference_source": inference_source or None,
        "rider_label": rider_label,
        "device_label": device_label,
        "scheme": payload.scheme,
        "key_id": payload.key_id,
        "client_timestamp": client_ts,
        "decrypted_at": now.isoformat(),
    }
    sig = sign_emergency_payload(envelope_summary)

    alert = EmergencyAlert(
        alert_code=f"ALT-{code}",
        incident_id=inc.id,
        packet_id=pkt_id,
        transmission_level=3,
        channel=channel,
        payload_json=envelope_summary,
        encrypted_payload=payload.ciphertext_b64,
        signature_hmac=sig,
        signature_verified=True,
        delivery_status="acknowledged",
        hop_count=hops,
        max_hops=payload.max_hops,
        ttl_seconds=payload.ttl_seconds,
        family_notified_mock=True,
        bystanders_notified_mock=severity in ("Severe", "Critical"),
        acknowledged_at=now,
    )
    db.add(alert)
    db.flush()

    nodes = [n.strip() for n in payload.relay_node_path if n.strip()]
    if not nodes:
        nodes = ["Rider Phone A", "Relay Phone B"]
    if nodes[-1] != "Emergency Server":
        nodes.append("Emergency Server")

    recorded_events = []
    for idx in range(len(nodes) - 1):
        is_last = idx == len(nodes) - 2
        ev = RelayEvent(
            incident_id=inc.id,
            packet_id=pkt_id,
            from_node=nodes[idx],
            to_node=nodes[idx + 1],
            hop_number=idx + 1,
            transport="HTTPS Upload (Relay Device)" if is_last else payload.transport,
            status="acknowledged" if is_last else "forwarded",
            latency_ms=0,
            notes=f"E2EE envelope ({SCHEME_NAME}) forwarded without exposing rider payload",
            is_simulated=payload.is_simulated,
        )
        db.add(ev)
        db.flush()
        recorded_events.append(
            {
                "id": ev.id,
                "from_node": ev.from_node,
                "to_node": ev.to_node,
                "hop_number": ev.hop_number,
                "transport": ev.transport,
                "status": ev.status,
            }
        )

    add_incident_history(db, inc.id, None, "detected", "Android Rider App", f"Offline encrypted alert created ({alert_source}).")
    add_incident_history(db, inc.id, "detected", "alerted", "ResQ-Nova E2EE Relay", f"Decrypted & acknowledged via {channel} ({hops} hop(s)).")
    mqtt_adapter.publish(f"incidents/{code}/alert", envelope_summary)
    record_audit(
        db,
        "relay.envelope_acknowledged",
        "incident",
        inc.id,
        {"packet_id": pkt_id, "code": code, "hops": hops, "scheme": payload.scheme, "is_simulated": payload.is_simulated},
    )
    push_notification(
        db,
        event_type="new_accident_detected",
        title=f"{severity} Relayed Alert — {code}",
        message=f"{location_name} via {channel} ({hops} hop(s)). Decrypted by server.",
        priority="critical" if severity == "Critical" else ("high" if severity == "Severe" else "warning"),
        target_role="dispatcher",
        incident_id=inc.id,
    )
    db.commit()
    db.refresh(inc)

    serialized = serialize_incident(inc, db, include_details=True)
    ws_manager.broadcast_sync("incident_created", serialized)
    ack = {
        "duplicate": False,
        "status": "acknowledged",
        "packet_id": pkt_id,
        "server_ack_id": alert.id,
        "incident_id": inc.id,
        "incident_code": code,
        "acknowledged_at": now.isoformat(),
        "hop_count": hops,
        "channel": channel,
        "events": recorded_events,
        "incident": serialized,
    }
    ws_manager.broadcast_sync("relay_event", ack)
    return ack


@router.get("/nodes")
def list_relay_nodes(db: Session = Depends(get_db)):
    devices = (
        db.query(Device)
        .filter(Device.nearby_enabled == True)
        .order_by(Device.device_code.asc())
        .limit(12)
        .all()
    )
    return {
        "items": [
            {
                "id": d.id,
                "device_code": d.device_code,
                "device_name": d.device_name,
                "device_role": d.device_role,
                "battery_level": d.battery_level,
                "internet_available": d.internet_available,
                "cellular_available": d.cellular_available,
                "nearby_enabled": d.nearby_enabled,
                "latitude": d.latitude,
                "longitude": d.longitude,
            }
            for d in devices
        ],
        "is_simulated": True,
    }


@router.post("/submit")
def submit_relay_packet(payload: RelayPacketRequest, db: Session = Depends(get_db)):
    pkt_id = payload.packet_id or f"PKT-SIM-{uuid.uuid4().hex[:6].upper()}"

    # Duplicate packet prevention
    existing = db.query(EmergencyAlert).filter(EmergencyAlert.packet_id == pkt_id).first()
    # Standalone visualizer packets have relay events but no incident or EmergencyAlert.
    if existing is None:
        existing = db.query(RelayEvent).filter(
            RelayEvent.packet_id == pkt_id, RelayEvent.status == "delivered"
        ).first()
    if existing:
        db.add(
            RelayEvent(
                incident_id=existing.incident_id,
                packet_id=pkt_id,
                from_node="Accident Device",
                to_node="Emergency Server",
                hop_number=0,
                transport="Deduplication Guard",
                status="duplicate_dropped",
                latency_ms=12,
                notes="Duplicate packet_id detected and dropped safely.",
                is_simulated=True,
            )
        )
        db.commit()
        return {
            "duplicate": True,
            "packet_id": pkt_id,
            "status": "duplicate_dropped",
            "message": "Duplicate emergency packet suppressed.",
        }

    now = datetime.now(timezone.utc)
    if payload.internet_available:
        level, channel, status_str = 1, "Internet (FastAPI/MQTT)", "acknowledged"
        hops = 1
        events_chain = [("Accident Device", "Emergency Server", "HTTPS / MQTT (Simulated)")]
    elif payload.sms_available:
        level, channel, status_str = 2, "SMS Fallback (Simulated)", "sent_mock_sms"
        hops = 1
        events_chain = [("Accident Device", "Mock SMS Gateway (112-DEMO)", "Compact SMS Payload (Simulated)")]
    else:
        level, channel, status_str = 3, "Offline Nearby Relay (Simulated)", "delivered"
        nodes = payload.relay_chain
        # Do not fabricate a route or report success at the last intermediate peer.
        if (len(nodes) < 3 or len(nodes) - 1 > payload.max_hops
                or nodes[-1] != "Emergency Server" or not all(n.strip() for n in nodes)):
            raise HTTPException(status_code=422, detail="No complete relay route within the hop limit.")
        hops = len(nodes) - 1
        events_chain = [
            (nodes[i], nodes[i + 1], "Google Nearby Connections (Simulated)")
            for i in range(len(nodes) - 1)
        ]

    body = {
        "packet_id": pkt_id,
        "latitude": payload.latitude,
        "longitude": payload.longitude,
        "severity": payload.severity,
        "timestamp": now.isoformat(),
    }
    sig = sign_emergency_payload(body)
    encrypted = encrypt_relay_payload(body)

    # Link to incident if valid
    inc_id = payload.incident_id
    if inc_id and not db.query(Incident).filter(Incident.id == inc_id).first():
        inc_id = None

    if inc_id:
        alert = EmergencyAlert(
            alert_code=f"ALT-{pkt_id}",
            incident_id=inc_id,
            packet_id=pkt_id,
            transmission_level=level,
            channel=channel,
            payload_json=body,
            encrypted_payload=encrypted,
            signature_hmac=sig,
            signature_verified=True,
            delivery_status=status_str,
            hop_count=hops,
            max_hops=payload.max_hops,
            ttl_seconds=payload.ttl_seconds,
            acknowledged_at=now,
        )
        db.add(alert)

    recorded_events = []
    for idx, (src, dst, transport) in enumerate(events_chain, start=1):
        ev_status = "delivered" if idx == len(events_chain) else "forwarded"
        ev = RelayEvent(
            incident_id=inc_id,
            packet_id=pkt_id,
            from_node=src,
            to_node=dst,
            hop_number=idx,
            transport=transport,
            status=ev_status,
            latency_ms=80 + idx * 45,
            notes=f"Hop {idx}/{len(events_chain)} verified · encrypted Fernet envelope (TTL {payload.ttl_seconds}s)",
            is_simulated=True,
        )
        db.add(ev)
        db.flush()
        recorded_events.append(
            {
                "id": ev.id,
                "from_node": src,
                "to_node": dst,
                "hop_number": idx,
                "transport": transport,
                "status": ev_status,
                "latency_ms": ev.latency_ms,
            }
        )

    record_audit(db, "relay.packet_submitted", "relay", pkt_id, {"level": level, "hops": hops, "channel": channel})
    push_notification(
        db,
        event_type="relay_delivery_successful" if level == 3 else "emergency_alert_received",
        title=f"Relay Delivery Confirmed — {pkt_id}",
        message=f"Delivered via {channel} in {hops} hop(s). Simulated transfer.",
        priority="info" if level == 1 else "warning",
        incident_id=inc_id,
    )
    db.commit()

    result = {
        "duplicate": False,
        "packet_id": pkt_id,
        "transmission_level": level,
        "channel": channel,
        "delivery_status": status_str,
        "hop_count": hops,
        "max_hops": payload.max_hops,
        "ttl_seconds": payload.ttl_seconds,
        "signature_hmac": sig[:24] + "...",
        "encrypted_preview": encrypted[:36] + "...",
        "events": recorded_events,
        "is_simulated": True,
        "safety_notice": "Browser relay is a simulation. No real SMS or 112/108 calls are sent.",
    }
    ws_manager.broadcast_sync("relay_event", result)
    return result


@router.post("/forward")
def forward_packet(payload: RelayForwardRequest, db: Session = Depends(get_db)):
    ev = RelayEvent(
        packet_id=payload.packet_id,
        from_node=payload.from_node,
        to_node=payload.to_node,
        hop_number=payload.hop_number,
        transport="Nearby Connections (Simulated)",
        status="forwarded",
        latency_ms=payload.latency_ms,
        notes="Manual hop forward recorded via simulator.",
        is_simulated=True,
    )
    db.add(ev)
    db.commit()
    return {"id": ev.id, "packet_id": ev.packet_id, "hop_number": ev.hop_number, "status": "forwarded"}


@router.post("/ack")
def acknowledge_packet(payload: RelayAckRequest, db: Session = Depends(get_db)):
    alert = db.query(EmergencyAlert).filter(EmergencyAlert.packet_id == payload.packet_id).first()
    if alert:
        alert.delivery_status = "acknowledged"
        alert.acknowledged_at = datetime.now(timezone.utc)
    db.add(
        RelayEvent(
            packet_id=payload.packet_id,
            from_node="Emergency Server",
            to_node="Dispatcher Dashboard",
            hop_number=99,
            transport="WebSocket Push",
            status="acknowledged",
            latency_ms=28,
            notes=payload.notes,
            is_simulated=True,
        )
    )
    db.commit()
    ws_manager.broadcast_sync("relay_ack", {"packet_id": payload.packet_id, "status": "acknowledged"})
    return {"packet_id": payload.packet_id, "status": "acknowledged"}


@router.get("/history")
def relay_history(
    limit: int = Query(default=60, ge=1, le=200),
    packet_id: Optional[str] = None,
    db: Session = Depends(get_db),
):
    q = db.query(RelayEvent)
    if packet_id:
        q = q.filter(RelayEvent.packet_id == packet_id)
    events = q.order_by(RelayEvent.created_at.desc()).limit(limit).all()
    return {
        "items": [
            {
                "id": e.id,
                "incident_id": e.incident_id,
                "packet_id": e.packet_id,
                "from_node": e.from_node,
                "to_node": e.to_node,
                "hop_number": e.hop_number,
                "transport": e.transport,
                "status": e.status,
                "latency_ms": e.latency_ms,
                "notes": e.notes,
                "is_simulated": e.is_simulated,
                "created_at": to_utc_iso(e.created_at),
            }
            for e in events
        ],
        "total": len(events),
    }


@router.get("/alerts")
def alert_history(limit: int = Query(default=100, ge=1, le=300), db: Session = Depends(get_db)):
    alerts = db.query(EmergencyAlert).order_by(EmergencyAlert.created_at.desc()).limit(limit).all()
    items = []
    for a in alerts:
        inc = db.query(Incident).filter(Incident.id == a.incident_id).first()
        items.append(
            {
                "id": a.id,
                "alert_code": a.alert_code,
                "packet_id": a.packet_id,
                "incident_id": a.incident_id,
                "incident_code": inc.incident_code if inc else "",
                "severity": inc.severity if inc else "Unknown",
                "location_name": inc.location_name if inc else "",
                "transmission_level": a.transmission_level,
                "channel": a.channel,
                "delivery_status": a.delivery_status,
                "hop_count": a.hop_count,
                "retry_count": a.retry_count,
                "signature_verified": a.signature_verified,
                "family_notified_mock": a.family_notified_mock,
                "bystanders_notified_mock": a.bystanders_notified_mock,
                "created_at": to_utc_iso(a.created_at),
                "acknowledged_at": to_utc_iso(a.acknowledged_at),
            }
        )
    return {"items": items, "total": len(items)}
