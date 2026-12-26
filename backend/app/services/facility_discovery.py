"""Privacy-aware, cached nearby hospital discovery via OpenStreetMap Overpass API.

Design rules:
1. Never transmit rider identity or precise incident coordinates to third-party services.
   Coordinates are coarsened to a 0.1-degree (~11 km) grid cell center for Overpass queries
   and cache keys.
2. Progressive radius search across configurable ranges (default: 10 km, 25 km, 50 km).
3. Persistent local JSON cache (24h TTL) minimizes repeated external API calls.
4. NEVER fabricate ICU availability, trauma levels, bed capacity, specialists, or ED readiness.
   All unverified capabilities are explicitly marked "Unknown / Unverified".
"""
from __future__ import annotations

import json
import logging
import time
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

import httpx

from app.utils.geo import estimate_eta_minutes, estimate_road_distance_km, haversine_km

logger = logging.getLogger("resqnova.facility_discovery")

CACHE_PATH = Path(__file__).resolve().parents[2] / ".cache" / "osm_facilities_cache.json"
CACHE_TTL_SECONDS = 86400  # 24 hours
DEFAULT_RADII_KM = [10, 25, 50]
OVERPASS_URL = "https://overpass-api.de/api/interpreter"
UNKNOWN_LABEL = "Unknown / Unverified"


def _coarse_grid(lat: float, lon: float) -> Tuple[float, float, str]:
    """Round coordinates to 0.1-degree grid (~11 km) for privacy-preserving cache/query."""
    clat = round(lat, 1)
    clon = round(lon, 1)
    return clat, clon, f"{clat:.1f},{clon:.1f}"


def _load_cache() -> Dict[str, Any]:
    if not CACHE_PATH.is_file():
        return {}
    try:
        return json.loads(CACHE_PATH.read_text(encoding="utf-8"))
    except Exception:
        return {}


def _save_cache(cache: Dict[str, Any]) -> None:
    try:
        CACHE_PATH.parent.mkdir(parents=True, exist_ok=True)
        CACHE_PATH.write_text(json.dumps(cache, indent=2), encoding="utf-8")
    except Exception as exc:
        logger.warning("Failed to persist facility cache: %s", exc)


def _format_address(tags: Dict[str, Any]) -> str:
    parts = [
        tags.get("addr:housenumber"),
        tags.get("addr:street"),
        tags.get("addr:suburb") or tags.get("addr:neighbourhood"),
        tags.get("addr:city") or tags.get("addr:town") or tags.get("addr:district"),
        tags.get("addr:state"),
        tags.get("addr:postcode"),
    ]
    addr = ", ".join(str(p).strip() for p in parts if p)
    return addr or tags.get("addr:full") or "Address not listed in OpenStreetMap"


def _parse_overpass_elements(elements: List[Dict[str, Any]]) -> List[Dict[str, Any]]:
    seen: set[str] = set()
    facilities: List[Dict[str, Any]] = []
    for el in elements:
        tags = el.get("tags") or {}
        name = (tags.get("name") or "").strip()
        if not name:
            continue
        el_type = el.get("type", "node")
        el_id = el.get("id")
        osm_key = f"{el_type}/{el_id}"
        if osm_key in seen:
            continue

        if el_type == "node":
            lat = el.get("lat")
            lon = el.get("lon")
        else:
            center = el.get("center") or {}
            lat = center.get("lat")
            lon = center.get("lon")

        if lat is None or lon is None:
            continue

        seen.add(osm_key)
        amenity = tags.get("amenity") or tags.get("healthcare") or "hospital"
        emergency_tag = tags.get("emergency")
        facilities.append(
            {
                "facility_id": f"osm-{el_type}-{el_id}",
                "osm_ref": osm_key,
                "name": name,
                "address": _format_address(tags),
                "latitude": round(float(lat), 6),
                "longitude": round(float(lon), 6),
                "facility_type": amenity,
                "emergency_tag": emergency_tag if emergency_tag else UNKNOWN_LABEL,
                "phone": tags.get("phone") or tags.get("contact:phone") or None,
                "operator_type": tags.get("operator:type") or UNKNOWN_LABEL,
                # STRICT HONESTY: Never fabricate clinical capabilities!
                "trauma_level": UNKNOWN_LABEL,
                "ed_status": UNKNOWN_LABEL,
                "available_beds": None,
                "icu_available": None,
                "ventilators_available": None,
                "trauma_team_ready": None,
                "specialists_summary": UNKNOWN_LABEL,
                "is_verified_capability": False,
                "is_synthetic_data": False,
                "data_source": "OpenStreetMap Overpass API (Unverified Location Data)",
            }
        )
    return facilities


def _query_overpass(coarse_lat: float, coarse_lon: float, radius_m: int) -> Tuple[List[Dict[str, Any]], Optional[str]]:
    query = (
        f"[out:json][timeout:10];"
        f"("
        f'node["amenity"="hospital"](around:{radius_m},{coarse_lat},{coarse_lon});'
        f'way["amenity"="hospital"](around:{radius_m},{coarse_lat},{coarse_lon});'
        f'relation["amenity"="hospital"](around:{radius_m},{coarse_lat},{coarse_lon});'
        f'node["healthcare"="hospital"](around:{radius_m},{coarse_lat},{coarse_lon});'
        f");"
        f"out center 40;"
    )
    try:
        with httpx.Client(timeout=12.0, headers={"User-Agent": "ResQ-Nova-Hackathon-Prototype/1.1"}) as client:
            resp = client.post(OVERPASS_URL, data={"data": query})
            if resp.status_code != 200:
                return [], f"Overpass API returned HTTP {resp.status_code}"
            payload = resp.json()
            elements = payload.get("elements") or []
            return _parse_overpass_elements(elements), None
    except Exception as exc:
        logger.info("Overpass lookup failed (non-fatal): %s", exc)
        return [], f"OpenStreetMap Overpass unreachable: {exc}"


def discover_nearby_facilities(
    latitude: float,
    longitude: float,
    radii_km: Optional[List[int]] = None,
    limit: int = 12,
    allow_network: bool = True,
) -> Dict[str, Any]:
    """Discover nearby real-world hospital locations progressively (10 km -> 25 km -> 50 km)."""
    search_radii = sorted(set(radii_km or DEFAULT_RADII_KM))
    clat, clon, grid_key = _coarse_grid(latitude, longitude)
    cache = _load_cache()
    now_ts = time.time()

    raw_facilities: List[Dict[str, Any]] = []
    used_radius_km: Optional[int] = None
    cache_hit = False
    error_note: Optional[str] = None

    for r_km in search_radii:
        cache_key = f"{grid_key}:r{r_km}"
        cached = cache.get(cache_key)
        if cached and (now_ts - float(cached.get("fetched_at", 0))) < CACHE_TTL_SECONDS:
            items = cached.get("facilities") or []
            cache_hit = True
            if items:
                raw_facilities = items
                used_radius_km = r_km
                break
            continue

        if not allow_network:
            error_note = "Offline/network disabled; no cached facility data for this region."
            continue

        # Add small padding because query uses coarsened ~11 km grid center
        items, err = _query_overpass(clat, clon, radius_m=(r_km + 6) * 1000)
        if err:
            error_note = err
            continue

        cache[cache_key] = {"fetched_at": now_ts, "coarse_grid": grid_key, "radius_km": r_km, "facilities": items}
        _save_cache(cache)
        if items:
            raw_facilities = items
            used_radius_km = r_km
            break

    # Compute distance & approximate road ETA relative to incident coordinates locally
    enriched: List[Dict[str, Any]] = []
    for f in raw_facilities:
        straight_km = haversine_km(latitude, longitude, f["latitude"], f["longitude"])
        road_km = estimate_road_distance_km(latitude, longitude, f["latitude"], f["longitude"])
        eta_min = estimate_eta_minutes(road_km)
        row = dict(f)
        row["straight_line_km"] = straight_km
        row["distance_km"] = road_km
        row["eta_minutes"] = eta_min
        row["eta_is_approximate"] = True
        row["routing_note"] = "Approximate road distance (1.28x Haversine at ~42 km/h); live routing unavailable."
        enriched.append(row)

    enriched.sort(key=lambda r: (r["distance_km"], r["name"]))
    return {
        "facilities": enriched[:limit],
        "count": len(enriched),
        "search_radii_km": search_radii,
        "radius_used_km": used_radius_km,
        "coarse_query_grid": grid_key,
        "cache_hit": cache_hit,
        "error": error_note,
        "privacy_notice": (
            "Only coarse 0.1° (~11 km) regional grid coordinates are sent to OpenStreetMap Overpass. "
            "Rider identity and precise incident GPS are never transmitted to third-party services."
        ),
        "capability_notice": (
            "Discovered facilities provide location data only. Trauma level, ICU beds, specialists, "
            "and emergency readiness are marked Unknown / Unverified."
        ),
    }
