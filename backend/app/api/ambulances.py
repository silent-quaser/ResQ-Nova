"""Ambulance management, nearest-available selection, atomic dispatch, and live tracking APIs."""
from __future__ import annotations

import math
from datetime import datetime, timezone
from typing import Optional

from fastapi import APIRouter, Depends, HTTPException, Query, status
import httpx
from sqlalchemy.orm import Session

from app.core.config import settings
from app.core.deps import get_current_user_optional
from app.database.session import get_db
from app.models.entities import Ambulance, AmbulanceAssignment, Hospital, Incident, User
from app.schemas.dto import (
    AmbulanceAssignRequest,
    AmbulanceCreateRequest,
    AmbulanceLocationRequest,
    AmbulanceStatusRequest,
    LocalDemoFleetInitRequest,
)
from app.services.audit_service import add_incident_history, push_notification, record_audit
from app.utils.geo import estimate_eta_minutes, estimate_road_distance_km, get_route_with_fallback, haversine_km
from app.utils.time_utils import to_utc_iso
from app.websocket.manager import ws_manager

router = APIRouter(prefix="/ambulances", tags=["Ambulances"])

LOCAL_DEMO_RADIUS_KM = 60.0

WORKFLOW_ORDER = [
    "Available",
    "Assigned",
    "En Route",
    "Reached Accident Location",
    "Patient Picked Up",
    "En Route to Hospital",
    "Reached Hospital",
    "Completed",
]


def _serialize_ambulance(a: Ambulance, db: Session | None = None) -> dict:
    data = {
        "id": a.id,
        "vehicle_code": a.vehicle_code,
        "registration_number": a.registration_number,
        "ambulance_type": a.ambulance_type,
        "driver_name": a.driver_name,
        "driver_phone": a.driver_phone,
        "station_name": a.station_name,
        "latitude": a.latitude,
        "longitude": a.longitude,
        "status": a.status,
        "equipment_list": a.equipment_list or [],
        "active_incident_id": a.active_incident_id,
        "is_demo_fleet": True,
        "updated_at": to_utc_iso(a.updated_at),
    }
    if db and a.active_incident_id:
        inc = db.query(Incident).filter(Incident.id == a.active_incident_id).first()
        assign = (
            db.query(AmbulanceAssignment)
            .filter(
                AmbulanceAssignment.incident_id == a.active_incident_id,
                AmbulanceAssignment.ambulance_id == a.id,
            )
            .order_by(AmbulanceAssignment.assigned_at.desc())
            .first()
        )
        if inc:
            data["active_incident_code"] = inc.incident_code
            data["active_incident_location"] = inc.location_name
            data["active_incident_severity"] = inc.severity
        if assign:
            data["eta_minutes"] = assign.eta_minutes
            data["distance_km"] = assign.distance_km
            data["route_coords"] = assign.route_coords or []
    return data


@router.get("")
def list_ambulances(
    status_filter: Optional[str] = Query(default=None, alias="status"),
    db: Session = Depends(get_db),
):
    q = db.query(Ambulance)
    if status_filter and status_filter.lower() != "all":
        q = q.filter(Ambulance.status == status_filter)
    items = q.order_by(Ambulance.vehicle_code.asc()).all()
    return {
        "items": [_serialize_ambulance(a, db) for a in items],
        "total": len(items),
        "available_count": sum(1 for a in items if a.status == "Available"),
        "workflow_stages": WORKFLOW_ORDER,
    }


@router.get("/available")
def get_available_ambulances(db: Session = Depends(get_db)):
    items = (
        db.query(Ambulance)
        .filter(Ambulance.status == "Available", Ambulance.active_incident_id.is_(None))
        .order_by(Ambulance.vehicle_code.asc())
        .all()
    )
    return {"items": [_serialize_ambulance(a) for a in items], "total": len(items)}


@router.get("/nearest")
def find_nearest_ambulance(
    latitude: float = Query(...),
    longitude: float = Query(...),
    prefer_als: bool = True,
    db: Session = Depends(get_db),
):
    avail = (
        db.query(Ambulance)
        .filter(Ambulance.status == "Available", Ambulance.active_incident_id.is_(None))
        .all()
    )
    if not avail:
        return {"nearest": None, "candidates": [], "message": "No ambulances currently available."}

    ranked = []
    for a in avail:
        dist = estimate_road_distance_km(latitude, longitude, a.latitude, a.longitude)
        eta = estimate_eta_minutes(dist)
        als_bonus = -1.5 if (prefer_als and a.ambulance_type in ("ALS", "Trauma Van")) else 0.0
        row = _serialize_ambulance(a)
        row["distance_km"] = dist
        row["eta_minutes"] = eta
        row["_rank_score"] = eta + als_bonus
        ranked.append(row)

    ranked.sort(key=lambda r: r["_rank_score"])
    for r in ranked:
        r.pop("_rank_score", None)
    nearest = ranked[0]
    distance_warning = None
    if nearest["distance_km"] > 60.0:
        distance_warning = (
            f"All simulated Chennai demo ambulances are over 60 km away "
            f"(nearest: {nearest['distance_km']:.1f} km). These are synthetic demo vehicles — not real nearby ambulances."
        )
    return {
        "nearest": nearest,
        "candidates": ranked[:5],
        "is_demo_fleet": True,
        "distance_warning": distance_warning,
    }


@router.post("", status_code=status.HTTP_201_CREATED)
def register_ambulance(
    payload: AmbulanceCreateRequest,
    db: Session = Depends(get_db),
    user: Optional[User] = Depends(get_current_user_optional),
):
    if db.query(Ambulance).filter(Ambulance.vehicle_code == payload.vehicle_code).first():
        raise HTTPException(status_code=409, detail="Vehicle code already exists.")
    amb = Ambulance(
        vehicle_code=payload.vehicle_code,
        registration_number=payload.registration_number,
        ambulance_type=payload.ambulance_type,
        driver_name=payload.driver_name,
        driver_phone=payload.driver_phone,
        station_name=payload.station_name,
        latitude=payload.latitude,
        longitude=payload.longitude,
        status="Available",
        equipment_list=payload.equipment_list,
        is_demo=True,
    )
    db.add(amb)
    record_audit(db, "ambulance.registered", "ambulance", amb.vehicle_code, {"type": amb.ambulance_type}, actor=user)
    db.commit()
    db.refresh(amb)
    return _serialize_ambulance(amb)


def _region_tag(lat: float, lng: float) -> str:
    """Deterministic compact tag for a coarsened ~11 km region cell."""
    lat_i = abs(int(round(lat * 10)))
    lng_i = abs(int(round(lng * 10)))
    return f"{lat_i:03d}{lng_i:03d}"


def _snap_to_nearest_road_optional(lat: float, lng: float) -> tuple[float, float, bool]:
    """Snap a coordinate to the nearest mapped road when external OSRM is enabled."""
    if settings.ENABLE_EXTERNAL_OSRM:
        try:
            url = f"{settings.OSRM_BASE_URL}/nearest/v1/driving/{lng},{lat}?number=1"
            with httpx.Client(timeout=2.5) as client:
                resp = client.get(url)
                if resp.status_code == 200:
                    wps = resp.json().get("waypoints") or []
                    if wps and "location" in wps[0]:
                        loc = wps[0]["location"]
                        return round(float(loc[1]), 6), round(float(loc[0]), 6), True
        except Exception:
            pass
    return round(lat, 6), round(lng, 6), False


def _deterministic_local_offsets(count: int) -> list[tuple[float, float, str, str]]:
    """Deterministic (distance_km, bearing_deg, type, sector_label) placements around an incident."""
    presets = [
        (2.4, 35.0, "ALS", "North-East Standby"),
        (3.8, 145.0, "BLS", "South-East Junction"),
        (5.1, 250.0, "Trauma Van", "West Corridor Hub"),
        (6.4, 315.0, "ALS", "North-West Outpost"),
        (7.2, 95.0, "BLS", "East Approach"),
    ]
    return presets[:count]


@router.post("/init-local-demo-fleet")
def init_local_demo_fleet(
    payload: LocalDemoFleetInitRequest,
    db: Session = Depends(get_db),
    user: Optional[User] = Depends(get_current_user_optional),
):
    """Idempotently create 3–5 simulated demo ambulances around a region outside Chennai.

    Reuses existing local demo vehicles within 60 km — even if all of them are busy —
    so refreshing or creating subsequent incidents never spawns duplicate fleets.
    """
    all_demo = db.query(Ambulance).filter(Ambulance.is_demo.is_(True)).all()
    existing_local = [
        a for a in all_demo
        if haversine_km(payload.latitude, payload.longitude, a.latitude, a.longitude) <= LOCAL_DEMO_RADIUS_KM
    ]
    if existing_local:
        existing_local.sort(
            key=lambda a: estimate_road_distance_km(payload.latitude, payload.longitude, a.latitude, a.longitude)
        )
        serialized = []
        for a in existing_local:
            row = _serialize_ambulance(a, db)
            dist = estimate_road_distance_km(payload.latitude, payload.longitude, a.latitude, a.longitude)
            row["distance_km"] = dist
            row["eta_minutes"] = estimate_eta_minutes(dist)
            serialized.append(row)
        return {
            "created": False,
            "reused": True,
            "is_demo_fleet": True,
            "count": len(serialized),
            "available_count": sum(1 for a in existing_local if a.status == "Available" and not a.active_incident_id),
            "ambulances": serialized,
            "message": f"Reusing {len(serialized)} existing local demo ambulance(s) within {LOCAL_DEMO_RADIUS_KM:.0f} km.",
        }

    tag = _region_tag(payload.latitude, payload.longitude)
    label = (payload.region_label or f"Region {payload.latitude:.2f}, {payload.longitude:.2f}").strip()
    offsets = _deterministic_local_offsets(payload.count)
    created: list[Ambulance] = []
    snapped_any = False

    cos_lat = max(0.2, math.cos(math.radians(payload.latitude)))
    for idx, (dist_km, bearing_deg, amb_type, sector) in enumerate(offsets, start=1):
        rad = math.radians(bearing_deg)
        raw_lat = payload.latitude + (dist_km / 111.32) * math.cos(rad)
        raw_lng = payload.longitude + (dist_km / (111.32 * cos_lat)) * math.sin(rad)
        lat, lng, snapped = _snap_to_nearest_road_optional(raw_lat, raw_lng)
        snapped_any = snapped_any or snapped

        code = f"LDM-{tag}-0{idx}"
        if db.query(Ambulance).filter(Ambulance.vehicle_code == code).first():
            continue

        equip = (
            ["Defibrillator", "Ventilator", "Oxygen", "Trauma Kit", "Spine Board"]
            if amb_type in ("ALS", "Trauma Van")
            else ["Oxygen", "First Aid Kit", "Spine Board", "BP Monitor"]
        )
        amb = Ambulance(
            vehicle_code=code,
            registration_number=f"DEMO-{tag}-0{idx}",
            ambulance_type=amb_type,
            driver_name=f"Demo Crew {idx} (Simulated)",
            driver_phone="0000-000-000 (DEMO)",
            station_name=f"{label} · {sector} (DEMO)",
            latitude=lat,
            longitude=lng,
            status="Available",
            equipment_list=equip,
            is_demo=True,
        )
        db.add(amb)
        created.append(amb)

    if not created:
        raise HTTPException(
            status_code=409,
            detail="A local demo fleet with matching regional codes already exists.",
        )

    record_audit(
        db,
        "ambulance.local_demo_fleet_initialized",
        "ambulance_fleet",
        f"LDM-{tag}",
        {
            "region_label": label,
            "count": len(created),
            "center_lat": round(payload.latitude, 4),
            "center_lng": round(payload.longitude, 4),
            "road_snapped": snapped_any,
        },
        actor=user,
    )
    db.commit()
    for a in created:
        db.refresh(a)

    created.sort(
        key=lambda a: estimate_road_distance_km(payload.latitude, payload.longitude, a.latitude, a.longitude)
    )
    serialized = []
    for a in created:
        row = _serialize_ambulance(a, db)
        dist = estimate_road_distance_km(payload.latitude, payload.longitude, a.latitude, a.longitude)
        row["distance_km"] = dist
        row["eta_minutes"] = estimate_eta_minutes(dist)
        serialized.append(row)

    out = {
        "created": True,
        "reused": False,
        "is_demo_fleet": True,
        "road_snapped": snapped_any,
        "count": len(serialized),
        "available_count": len(serialized),
        "ambulances": serialized,
        "message": (
            f"Initialised {len(serialized)} simulated local demo ambulances"
            + (" near mapped roads." if snapped_any else " using deterministic approximate offsets (Demo).")
        ),
    }
    ws_manager.broadcast_sync("local_demo_fleet_initialized", out)
    return out


@router.post("/assign")
def assign_ambulance(
    payload: AmbulanceAssignRequest,
    db: Session = Depends(get_db),
    user: Optional[User] = Depends(get_current_user_optional),
):
    inc = db.query(Incident).filter(Incident.id == payload.incident_id).first()
    if not inc:
        raise HTTPException(status_code=404, detail="Incident not found.")

    if payload.ambulance_id:
        amb = db.query(Ambulance).filter(Ambulance.id == payload.ambulance_id).first()
        if not amb:
            raise HTTPException(status_code=404, detail="Ambulance not found.")
        # Prevent concurrent assignment to multiple incidents
        if amb.active_incident_id and amb.active_incident_id != inc.id:
            raise HTTPException(
                status_code=409,
                detail=f"{amb.vehicle_code} is already assigned to another active incident.",
            )
        if amb.status not in ("Available",) and amb.active_incident_id != inc.id:
            raise HTTPException(
                status_code=409,
                detail=f"{amb.vehicle_code} is currently '{amb.status}' and cannot be assigned.",
            )
    else:
        avail = (
            db.query(Ambulance)
            .filter(Ambulance.status == "Available", Ambulance.active_incident_id.is_(None))
            .all()
        )
        if not avail:
            raise HTTPException(status_code=409, detail="No available ambulances at this time.")
        avail.sort(key=lambda a: estimate_road_distance_km(inc.latitude, inc.longitude, a.latitude, a.longitude))
        amb = avail[0]

    # Free previous ambulance if incident is being reassigned
    if inc.assigned_ambulance_id and inc.assigned_ambulance_id != amb.id:
        prev = db.query(Ambulance).filter(Ambulance.id == inc.assigned_ambulance_id).first()
        if prev and prev.active_incident_id == inc.id:
            prev.status = "Available"
            prev.active_incident_id = None

    coords, dist_km, eta_min, route_source = get_route_with_fallback(
        amb.latitude, amb.longitude, inc.latitude, inc.longitude
    )
    now = datetime.now(timezone.utc)
    amb.status = "Assigned"
    amb.active_incident_id = inc.id
    amb.updated_at = now

    existing_assign = (
        db.query(AmbulanceAssignment)
        .filter(AmbulanceAssignment.incident_id == inc.id, AmbulanceAssignment.ambulance_id == amb.id)
        .first()
    )
    if existing_assign:
        existing_assign.status = "Assigned"
        existing_assign.distance_km = dist_km
        existing_assign.eta_minutes = eta_min
        existing_assign.route_coords = coords
    else:
        db.add(
            AmbulanceAssignment(
                incident_id=inc.id,
                ambulance_id=amb.id,
                assigned_by_user_id=user.id if user else None,
                status="Assigned",
                distance_km=dist_km,
                eta_minutes=eta_min,
                route_coords=coords,
                assigned_at=now,
            )
        )

    old_status = inc.status
    inc.assigned_ambulance_id = amb.id
    inc.status = "dispatched"
    if not inc.dispatched_at:
        inc.dispatched_at = now

    actor_name = user.full_name if user else "Dispatcher Console"
    add_incident_history(
        db,
        inc.id,
        old_status,
        "dispatched",
        actor_name,
        f"Assigned {amb.vehicle_code} ({amb.ambulance_type}, Driver: {amb.driver_name}) · {dist_km} km, ETA ~{eta_min:.0f} min ({route_source}).",
    )
    record_audit(
        db,
        "ambulance.assigned",
        "ambulance",
        amb.id,
        {"vehicle_code": amb.vehicle_code, "incident_code": inc.incident_code, "eta_minutes": eta_min},
        actor=user,
    )
    push_notification(
        db,
        event_type="ambulance_assigned",
        title=f"{amb.vehicle_code} Dispatched to {inc.incident_code}",
        message=f"ETA ~{eta_min:.0f} min ({dist_km} km) to {inc.location_name}.",
        priority="high",
        target_role="ambulance_driver",
        incident_id=inc.id,
    )
    db.commit()

    data = {
        "ambulance": _serialize_ambulance(amb, db),
        "incident_id": inc.id,
        "incident_code": inc.incident_code,
        "distance_km": dist_km,
        "eta_minutes": eta_min,
        "route_coords": coords,
        "route_source": route_source,
        "is_demo_fleet": True,
        "distance_warning": (
            f"Assigned demo vehicle is {dist_km:.1f} km from this incident (DEMO DATA ONLY)."
            if dist_km > LOCAL_DEMO_RADIUS_KM else None
        ),
    }
    ws_manager.broadcast_sync("ambulance_assigned", data)
    return data


@router.patch("/{ambulance_id}/location")
def update_ambulance_location(
    ambulance_id: str,
    payload: AmbulanceLocationRequest,
    db: Session = Depends(get_db),
):
    amb = db.query(Ambulance).filter(Ambulance.id == ambulance_id).first()
    if not amb:
        raise HTTPException(status_code=404, detail="Ambulance not found.")
    amb.latitude = payload.latitude
    amb.longitude = payload.longitude
    amb.updated_at = datetime.now(timezone.utc)

    eta_min = None
    rem_km = None
    if amb.active_incident_id:
        inc = db.query(Incident).filter(Incident.id == amb.active_incident_id).first()
        assign = (
            db.query(AmbulanceAssignment)
            .filter(AmbulanceAssignment.incident_id == amb.active_incident_id, AmbulanceAssignment.ambulance_id == amb.id)
            .first()
        )
        if inc:
            target_lat, target_lng = inc.latitude, inc.longitude
            if amb.status in ("En Route to Hospital", "Patient Picked Up") and inc.selected_hospital_id:
                hosp = db.query(Hospital).filter(Hospital.id == inc.selected_hospital_id).first()
                if hosp:
                    target_lat, target_lng = hosp.latitude, hosp.longitude
            rem_km = estimate_road_distance_km(amb.latitude, amb.longitude, target_lat, target_lng)
            eta_min = estimate_eta_minutes(rem_km)
            if assign:
                assign.distance_km = rem_km
                assign.eta_minutes = eta_min

    db.commit()
    out = _serialize_ambulance(amb, db)
    if eta_min is not None:
        out["eta_minutes"] = eta_min
        out["distance_km"] = rem_km
    ws_manager.broadcast_sync("ambulance_moved", out)
    return out


@router.patch("/{ambulance_id}/status")
def update_ambulance_status(
    ambulance_id: str,
    payload: AmbulanceStatusRequest,
    db: Session = Depends(get_db),
    user: Optional[User] = Depends(get_current_user_optional),
):
    amb = db.query(Ambulance).filter(Ambulance.id == ambulance_id).first()
    if not amb:
        raise HTTPException(status_code=404, detail="Ambulance not found.")
    if payload.status not in WORKFLOW_ORDER and payload.status != "Maintenance":
        raise HTTPException(status_code=400, detail=f"Invalid status '{payload.status}'.")

    old_amb_status = amb.status
    amb.status = payload.status
    now = datetime.now(timezone.utc)
    amb.updated_at = now

    status_to_inc = {
        "Assigned": "dispatched",
        "En Route": "en_route",
        "Reached Accident Location": "at_scene",
        "Patient Picked Up": "patient_picked_up",
        "En Route to Hospital": "en_route_hospital",
        "Reached Hospital": "arrived_hospital",
        "Completed": "resolved",
    }

    if amb.active_incident_id:
        inc = db.query(Incident).filter(Incident.id == amb.active_incident_id).first()
        assign = (
            db.query(AmbulanceAssignment)
            .filter(AmbulanceAssignment.incident_id == amb.active_incident_id, AmbulanceAssignment.ambulance_id == amb.id)
            .first()
        )
        if inc and payload.status in status_to_inc:
            old_inc = inc.status
            inc.status = status_to_inc[payload.status]
            if payload.status == "Reached Accident Location" and assign:
                assign.reached_scene_at = now
            elif payload.status == "Patient Picked Up" and assign:
                assign.picked_up_at = now
                if inc.selected_hospital_id:
                    hosp = db.query(Hospital).filter(Hospital.id == inc.selected_hospital_id).first()
                    if hosp:
                        coords, dist, eta, _ = get_route_with_fallback(
                            amb.latitude, amb.longitude, hosp.latitude, hosp.longitude
                        )
                        assign.route_coords = coords
                        assign.distance_km = dist
                        assign.eta_minutes = eta
            elif payload.status == "Reached Hospital":
                inc.hospital_arrived_at = now
                if assign:
                    assign.reached_hospital_at = now
            elif payload.status == "Completed":
                inc.resolved_at = now
                if assign:
                    assign.completed_at = now
                amb.active_incident_id = None
                amb.status = "Available"

            if assign:
                assign.status = payload.status

            actor_name = user.full_name if user else f"{amb.vehicle_code} Driver"
            add_incident_history(
                db,
                inc.id,
                old_inc,
                inc.status,
                actor_name,
                payload.note or f"Ambulance {amb.vehicle_code}: {old_amb_status} → {payload.status}",
            )
            push_notification(
                db,
                event_type="ambulance_status_updated",
                title=f"{amb.vehicle_code}: {payload.status}",
                message=f"Incident {inc.incident_code} updated by field unit.",
                priority="success" if payload.status in ("Reached Hospital", "Completed") else "info",
                incident_id=inc.id,
            )

    record_audit(db, "ambulance.status_updated", "ambulance", amb.id, {"from": old_amb_status, "to": payload.status}, actor=user)
    db.commit()
    out = _serialize_ambulance(amb, db)
    ws_manager.broadcast_sync("ambulance_status_updated", out)
    return out
