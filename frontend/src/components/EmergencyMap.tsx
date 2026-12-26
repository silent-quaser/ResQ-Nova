import React, { useEffect, useMemo, useRef } from 'react';
import { MapContainer, TileLayer, Marker, Popup, Polyline, Circle, Tooltip, useMap } from 'react-leaflet';
import L from 'leaflet';
import type { Ambulance, Hospital, Incident, NearbyUnverifiedFacility } from '@/types';
import { formatAlertTypeLabel, formatETA, formatIST } from '@/services/api';
import {
  clusterIncidents,
  DEMO_AMBULANCE_RADIUS_KM,
  polylineLengthKm,
} from '@/utils/dispatch';

// Neutral India overview used ONLY when no valid incident/facility/explicit coords exist yet.
// Never silently substitute Chennai coordinates for an incident.
const NEUTRAL_CENTER: [number, number] = [12.5, 78.6];

function createSosPinIcon(count = 1) {
  const label = count > 1 ? `SOS ×${count}` : 'SOS';
  const width = count > 1 ? 66 : 44;
  return L.divIcon({
    className: 'rn-sos-pin',
    html: `
      <div style="position:relative;display:flex;flex-direction:column;align-items:center;">
        <div style="background:#DC1019;color:#FFFFFF;font-size:11px;font-weight:800;padding:4px 9px;border-radius:9999px;border:2px solid #FFFFFF;box-shadow:0 4px 12px rgba(220,16,25,0.4);letter-spacing:0.4px;white-space:nowrap;">
          ${label}
        </div>
        <div style="width:0;height:0;border-left:6px solid transparent;border-right:6px solid transparent;border-top:7px solid #DC1019;margin-top:-1px;"></div>
      </div>`,
    iconSize: [width, 34],
    iconAnchor: [width / 2, 34],
    popupAnchor: [0, -30],
  });
}

function createPinIcon(color: string, label: string, highlighted = false) {
  const ring = highlighted ? 'box-shadow:0 0 0 4px rgba(255,115,0,0.28),0 3px 10px rgba(8,27,61,0.26);' : 'box-shadow:0 3px 10px rgba(8,27,61,0.22);';
  return L.divIcon({
    className: 'rn-custom-pin',
    html: `
      <div style="width:28px;height:28px;border-radius:9999px;background:${color};border:2px solid #FFFFFF;color:#FFFFFF;font-size:11px;font-weight:800;display:flex;align-items:center;justify-content:center;${ring}">
        ${label}
      </div>`,
    iconSize: [28, 28],
    iconAnchor: [14, 14],
    popupAnchor: [0, -14],
  });
}

interface FitControllerProps {
  focusKey: string;
  center: [number, number];
  zoom: number;
  fitPoints: [number, number][];
  maxFitZoom: number;
}

/**
 * Only moves/fits the map when `focusKey` genuinely changes (new incident selected,
 * initial coordinates loaded, or nearby context switched). Preserves manual zoom/pan
 * across periodic refreshes and animated vehicle steps.
 */
const MapController: React.FC<FitControllerProps> = ({
  focusKey,
  center,
  zoom,
  fitPoints,
  maxFitZoom,
}) => {
  const map = useMap();
  const prevKey = useRef<string>('');

  useEffect(() => {
    if (!focusKey || prevKey.current === focusKey) return;
    prevKey.current = focusKey;

    if (fitPoints.length >= 2) {
      const bounds = L.latLngBounds(fitPoints.map(([lat, lng]) => L.latLng(lat, lng)));
      if (bounds.isValid()) {
        map.fitBounds(bounds, { padding: [46, 46], maxZoom: maxFitZoom, animate: false });
        return;
      }
    }
    map.setView(center, zoom, { animate: false });
  }, [focusKey, center, zoom, fitPoints, maxFitZoom, map]);

  return null;
};

interface EmergencyMapProps {
  incidents: Incident[];
  hospitals: Hospital[];
  nearbyFacilities?: NearbyUnverifiedFacility[];
  ambulances: Ambulance[];
  selectedIncidentId?: string | null;
  selectedAmbulanceId?: string | null;
  onSelectIncident?: (inc: Incident) => void;
  onSelectAmbulance?: (amb: Ambulance) => void;
  height?: string;
  zoomOverride?: number;
  showDemoMarkers?: boolean;
  routeOverride?: [number, number][];
  routeIsApproximate?: boolean;
  explicitCenter?: [number, number] | null;
  animatedAmbPosition?: { id: string; position: [number, number] } | null;
  fitToNearby?: boolean;
}

export const EmergencyMap: React.FC<EmergencyMapProps> = ({
  incidents,
  hospitals,
  nearbyFacilities = [],
  ambulances,
  selectedIncidentId,
  selectedAmbulanceId,
  onSelectIncident,
  onSelectAmbulance,
  height = '470px',
  zoomOverride,
  showDemoMarkers = true,
  routeOverride,
  routeIsApproximate = true,
  explicitCenter = null,
  animatedAmbPosition = null,
  fitToNearby = true,
}) => {
  const validIncidents = useMemo(
    () =>
      incidents.filter(
        (inc) =>
          inc.has_valid_location !== false &&
          inc.latitude !== null &&
          inc.longitude !== null
      ),
    [incidents]
  );

  const clusters = useMemo(() => clusterIncidents(validIncidents), [validIncidents]);

  const selectedIncident = useMemo(
    () => validIncidents.find((i) => i.id === selectedIncidentId) || validIncidents[0] || null,
    [validIncidents, selectedIncidentId]
  );

  // Only show a route relevant to the selected incident, and never render cross-region straight-line routes (> 60 km).
  const activeRoute = useMemo<[number, number][] | null>(() => {
    const candidate =
      routeOverride && routeOverride.length > 1
        ? routeOverride
        : selectedIncident?.route_coords && selectedIncident.route_coords.length > 1
          ? selectedIncident.route_coords
          : null;
    if (!candidate) return null;
    if (polylineLengthKm(candidate) > DEMO_AMBULANCE_RADIUS_KM) return null;
    return candidate;
  }, [routeOverride, selectedIncident]);

  // Compute target center, fit points, and stable focusKey so manual zoom survives periodic polling.
  const viewSpec = useMemo(() => {
    const pts: [number, number][] = [];
    const baseZoom = zoomOverride ?? 13;

    if (selectedIncident && selectedIncident.latitude !== null && selectedIncident.longitude !== null) {
      const incPt: [number, number] = [selectedIncident.latitude, selectedIncident.longitude];
      pts.push(incPt);

      if (fitToNearby) {
        for (const f of nearbyFacilities.slice(0, 6)) {
          pts.push([f.latitude, f.longitude]);
        }
        if (showDemoMarkers) {
          for (const a of ambulances.slice(0, 8)) {
            pts.push([a.latitude, a.longitude]);
          }
        }
        if (activeRoute && activeRoute.length > 1) {
          pts.push(activeRoute[0], activeRoute[activeRoute.length - 1]);
        }
      }

      const facSig = nearbyFacilities.length > 0 ? `f${nearbyFacilities.length}:${nearbyFacilities[0].facility_id}` : 'f0';
      const ambSig = showDemoMarkers && ambulances.length > 0 ? `a${ambulances.length}` : 'a0';
      const focusKey = `inc:${selectedIncident.id}:${selectedIncident.latitude.toFixed(4)},${selectedIncident.longitude.toFixed(4)}:${facSig}:${ambSig}:z${baseZoom}`;

      return {
        center: incPt,
        zoom: baseZoom,
        fitPoints: pts,
        focusKey,
        hasCoords: true,
      };
    }

    if (nearbyFacilities.length > 0) {
      for (const f of nearbyFacilities.slice(0, 6)) {
        pts.push([f.latitude, f.longitude]);
      }
      const f0 = nearbyFacilities[0];
      return {
        center: [f0.latitude, f0.longitude] as [number, number],
        zoom: zoomOverride ?? 12,
        fitPoints: pts,
        focusKey: `fac:${f0.facility_id}:${nearbyFacilities.length}:z${zoomOverride ?? 12}`,
        hasCoords: true,
      };
    }

    if (showDemoMarkers && hospitals.length > 0) {
      for (const h of hospitals.slice(0, 8)) {
        pts.push([h.latitude, h.longitude]);
      }
      const h0 = hospitals[0];
      return {
        center: explicitCenter || ([h0.latitude, h0.longitude] as [number, number]),
        zoom: zoomOverride ?? 11,
        fitPoints: pts,
        focusKey: `dh:${hospitals.length}:z${zoomOverride ?? 11}`,
        hasCoords: true,
      };
    }

    if (explicitCenter) {
      return {
        center: explicitCenter,
        zoom: zoomOverride ?? 12,
        fitPoints: [] as [number, number][],
        focusKey: `exp:${explicitCenter[0].toFixed(3)},${explicitCenter[1].toFixed(3)}:z${zoomOverride ?? 12}`,
        hasCoords: true,
      };
    }

    return {
      center: NEUTRAL_CENTER,
      zoom: 6,
      fitPoints: [] as [number, number][],
      focusKey: '',
      hasCoords: false,
    };
  }, [
    selectedIncident,
    nearbyFacilities,
    hospitals,
    ambulances,
    showDemoMarkers,
    activeRoute,
    explicitCenter,
    zoomOverride,
    fitToNearby,
  ]);

  const sosIcon = useMemo(() => createSosPinIcon(1), []);
  const facilityIcon = useMemo(() => createPinIcon('#FF7300', 'H'), []);
  const demoHospIcon = useMemo(() => createPinIcon('#009D83', 'H'), []);
  const ambIcon = useMemo(() => createPinIcon('#081B3D', 'A', false), []);
  const ambSelectedIcon = useMemo(() => createPinIcon('#FF7300', 'A', true), []);

  return (
    <div
      className="relative w-full overflow-hidden rounded-2xl border border-[#E2E8F0] bg-[#EEF2F6]"
      style={{ height }}
    >
      {!viewSpec.hasCoords && (
        <div className="pointer-events-none absolute top-3 left-1/2 -translate-x-1/2 z-[400] rounded-lg border border-[#E2E8F0] bg-white/95 px-3 py-1.5 text-xs font-semibold text-[#475569] shadow-sm">
          Waiting for GPS coordinates…
        </div>
      )}

      <MapContainer
        center={viewSpec.center}
        zoom={viewSpec.zoom}
        className="h-full w-full"
        zoomAnimation={false}
        scrollWheelZoom={true}
        zoomControl={true}
      >
        <MapController
          focusKey={viewSpec.focusKey}
          center={viewSpec.center}
          zoom={viewSpec.zoom}
          fitPoints={viewSpec.fitPoints}
          maxFitZoom={zoomOverride ?? 14}
        />
        <TileLayer
          attribution='&copy; OpenStreetMap contributors'
          url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
        />

        {/* Selected-incident simulated/road route only */}
        {activeRoute && (
          <Polyline
            positions={activeRoute}
            pathOptions={
              routeIsApproximate
                ? { color: '#FF7300', weight: 3.5, opacity: 0.9, dashArray: '8, 6' }
                : { color: '#FF7300', weight: 4, opacity: 0.95 }
            }
          >
            <Tooltip sticky>
              {routeIsApproximate
                ? 'Approximate simulated path (Demo — not turn-by-turn road route)'
                : 'Simulated road route (Demo)'}
            </Tooltip>
          </Polyline>
        )}

        {/* Demo Chennai Hospitals */}
        {showDemoMarkers &&
          hospitals.map((h) => (
            <Marker key={`hosp-${h.id}`} position={[h.latitude, h.longitude]} icon={demoHospIcon}>
              <Popup>
                <div className="text-xs space-y-0.5 min-w-[170px]">
                  <div className="font-bold text-[#0B1835]">{h.name}</div>
                  <div className="text-[#475569]">{h.trauma_level} • {h.ed_status}</div>
                  <div className="text-[#009D83] font-semibold">ICU {h.icu_available}/{h.icu_total} • Beds {h.available_beds}/{h.total_beds}</div>
                  <div className="text-[10px] text-[#64748B]">DEMO DATA (Synthetic Chennai)</div>
                </div>
              </Popup>
            </Marker>
          ))}

        {/* Nearby Unverified OSM Facilities */}
        {nearbyFacilities.map((f) => (
          <Marker key={f.facility_id} position={[f.latitude, f.longitude]} icon={facilityIcon}>
            <Popup>
              <div className="text-xs space-y-0.5 min-w-[190px]">
                <div className="font-bold text-[#0B1835]">{f.name}</div>
                <div className="text-[#475569]">{f.address}</div>
                <div className="font-semibold text-[#FF7300]">~{f.distance_km.toFixed(1)} km • {formatETA(f.eta_minutes)} approx.</div>
                <div className="text-[10px] text-[#64748B]">Locations only • Capabilities unverified</div>
              </div>
            </Popup>
          </Marker>
        ))}

        {/* Demo Ambulances */}
        {showDemoMarkers &&
          ambulances.map((a) => {
            const isSel = selectedAmbulanceId === a.id;
            const pos: [number, number] =
              animatedAmbPosition && animatedAmbPosition.id === a.id
                ? animatedAmbPosition.position
                : [a.latitude, a.longitude];
            return (
              <Marker
                key={`amb-${a.id}`}
                position={pos}
                icon={isSel ? ambSelectedIcon : ambIcon}
                eventHandlers={{ click: () => onSelectAmbulance?.(a) }}
              >
                <Popup>
                  <div className="text-xs space-y-0.5 min-w-[175px]">
                    <div className="font-bold text-[#0B1835]">{a.vehicle_code} ({a.ambulance_type})</div>
                    <div className="text-[#475569]">{a.driver_name} • {a.status}</div>
                    {a.station_name && <div className="text-[11px] text-[#475569]">{a.station_name}</div>}
                    {a.eta_minutes ? <div className="text-[#FF7300] font-semibold">ETA ~{formatETA(a.eta_minutes)} approx.</div> : null}
                    <div className="text-[10px] text-[#64748B]">DEMO MODE — Simulated ambulance</div>
                  </div>
                </Popup>
              </Marker>
            );
          })}

        {/* Clustered Live Incident Markers + Accuracy Circle */}
        {clusters.map((cluster) => {
          const isCluster = cluster.incidents.length > 1;
          const isSelectedCluster = cluster.incidents.some((i) => i.id === selectedIncident?.id);
          const primary = cluster.incidents.find((i) => i.id === selectedIncident?.id) || cluster.incidents[0];
          const icon = isCluster ? createSosPinIcon(cluster.incidents.length) : sosIcon;

          return (
            <React.Fragment key={`cluster-${cluster.key}`}>
              {(isSelectedCluster || validIncidents.length === 1) && (
                <Circle
                  center={[cluster.latitude, cluster.longitude]}
                  radius={cluster.maxAccuracyM}
                  pathOptions={{
                    color: '#DC1019',
                    weight: 1,
                    opacity: 0.35,
                    fillColor: '#DC1019',
                    fillOpacity: 0.14,
                  }}
                />
              )}
              <Marker
                position={[cluster.latitude, cluster.longitude]}
                icon={icon}
                eventHandlers={{
                  click: () => {
                    if (!isCluster) onSelectIncident?.(primary);
                  },
                }}
              >
                <Popup>
                  {isCluster ? (
                    <div className="text-xs space-y-1.5 min-w-[220px] max-h-[220px] overflow-y-auto">
                      <div className="font-bold text-[#DC1019]">
                        {cluster.incidents.length} nearby alerts at this location
                      </div>
                      <div className="divide-y divide-[#E2E8F0]">
                        {cluster.incidents.map((inc) => (
                          <button
                            key={inc.id}
                            onClick={() => onSelectIncident?.(inc)}
                            className="w-full py-1.5 text-left hover:bg-[#F5F7FA] rounded px-1"
                          >
                            <div className="font-mono font-bold text-[#0B1835]">{inc.incident_code}</div>
                            <div className="text-[11px] text-[#475569]">
                              {inc.rider_label || 'Demo Rider'} • {formatAlertTypeLabel(inc.alert_type)}
                            </div>
                            <div className="text-[10px] text-[#64748B]">{formatIST(inc.detected_at)}</div>
                          </button>
                        ))}
                      </div>
                    </div>
                  ) : (
                    <div className="text-xs space-y-1 min-w-[190px]">
                      <div className="font-bold text-[#0B1835]">{primary.incident_code}</div>
                      <div className="text-[#475569]">{primary.rider_label || 'Demo Rider'} • {primary.location_name}</div>
                      {primary.location_accuracy_m != null && (
                        <div className="text-[11px] text-[#009D83] font-semibold">
                          GPS ±{primary.location_accuracy_m.toFixed(0)} m
                        </div>
                      )}
                      <div className="text-[11px] text-[#475569]">{primary.transmission_method}</div>
                    </div>
                  )}
                </Popup>
              </Marker>
            </React.Fragment>
          );
        })}
      </MapContainer>
    </div>
  );
};
