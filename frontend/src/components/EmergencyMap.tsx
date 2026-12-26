import React, { useEffect, useMemo, useRef, useState } from 'react';
import { MapContainer, TileLayer, Marker, Popup, Polyline, Circle, Tooltip, useMap } from 'react-leaflet';
import L from 'leaflet';
import type { Ambulance, Hospital, Incident, NearbyUnverifiedFacility } from '@/types';
import { formatAlertTypeLabel, formatETA, formatIST } from '@/services/api';
import {
  clusterIncidents,
  DEMO_AMBULANCE_RADIUS_KM,
  polylineLengthKm,
} from '@/utils/dispatch';

const DEFAULT_CENTER: [number, number] = [12.95, 80.14];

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

function createPinIcon(color: string, label: string) {
  return L.divIcon({
    className: 'rn-custom-pin',
    html: `
      <div style="width:28px;height:28px;border-radius:9999px;background:${color};border:2px solid #FFFFFF;color:#FFFFFF;font-size:11px;font-weight:800;display:flex;align-items:center;justify-content:center;box-shadow:0 3px 10px rgba(8,27,61,0.22);">
        ${label}
      </div>`,
    iconSize: [28, 28],
    iconAnchor: [14, 14],
    popupAnchor: [0, -14],
  });
}

const MapController: React.FC<{ center: [number, number]; zoom: number; viewKey: string }> = ({
  center,
  zoom,
  viewKey,
}) => {
  const map = useMap();
  const prevKey = useRef<string>('');
  useEffect(() => {
    if (viewKey && prevKey.current !== viewKey) {
      prevKey.current = viewKey;
      map.setView(center, zoom, { animate: false });
    }
  }, [center, zoom, viewKey, map]);
  return null;
};

interface EmergencyMapProps {
  incidents: Incident[];
  hospitals: Hospital[];
  nearbyFacilities?: NearbyUnverifiedFacility[];
  ambulances: Ambulance[];
  selectedIncidentId?: string | null;
  onSelectIncident?: (inc: Incident) => void;
  height?: string;
  zoomOverride?: number;
  showDemoMarkers?: boolean;
  routeOverride?: [number, number][];
}

export const EmergencyMap: React.FC<EmergencyMapProps> = ({
  incidents,
  hospitals,
  nearbyFacilities = [],
  ambulances,
  selectedIncidentId,
  onSelectIncident,
  height = '470px',
  zoomOverride,
  showDemoMarkers = true,
  routeOverride,
}) => {
  const [center, setCenter] = useState<[number, number]>(DEFAULT_CENTER);
  const [zoom, setZoom] = useState<number>(zoomOverride ?? 12);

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
    () => validIncidents.find((i) => i.id === selectedIncidentId) || null,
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
    const lenKm = polylineLengthKm(candidate);
    if (lenKm > DEMO_AMBULANCE_RADIUS_KM) return null;
    return candidate;
  }, [routeOverride, selectedIncident]);

  const viewTarget = useMemo(() => {
    const sel = selectedIncident || validIncidents[0];
    if (sel && sel.latitude !== null && sel.longitude !== null) {
      return {
        lat: sel.latitude,
        lng: sel.longitude,
        z: zoomOverride ?? 13,
        key: `${sel.id}:${sel.latitude.toFixed(4)}:${sel.longitude.toFixed(4)}:${zoomOverride ?? 13}`,
      };
    }
    if (nearbyFacilities.length > 0) {
      const f = nearbyFacilities[0];
      return {
        lat: f.latitude,
        lng: f.longitude,
        z: zoomOverride ?? 12,
        key: `fac:${f.latitude.toFixed(3)}:${f.longitude.toFixed(3)}:${zoomOverride ?? 12}`,
      };
    }
    return { lat: DEFAULT_CENTER[0], lng: DEFAULT_CENTER[1], z: zoomOverride ?? 12, key: '' };
  }, [selectedIncident, validIncidents, nearbyFacilities, zoomOverride]);

  useEffect(() => {
    if (viewTarget.key) {
      setCenter([viewTarget.lat, viewTarget.lng]);
      setZoom(viewTarget.z);
    }
  }, [viewTarget]);

  const sosIcon = useMemo(() => createSosPinIcon(1), []);
  const facilityIcon = useMemo(() => createPinIcon('#FF7300', 'H'), []);
  const demoHospIcon = useMemo(() => createPinIcon('#009D83', 'H'), []);
  const ambIcon = useMemo(() => createPinIcon('#081B3D', 'A'), []);

  return (
    <div
      className="relative w-full overflow-hidden rounded-2xl border border-[#E2E8F0] bg-[#EEF2F6]"
      style={{ height }}
    >
      <MapContainer
        center={center}
        zoom={zoom}
        className="h-full w-full"
        zoomAnimation={false}
        scrollWheelZoom={true}
        zoomControl={true}
      >
        <MapController center={center} zoom={zoom} viewKey={viewTarget.key} />
        <TileLayer
          attribution='&copy; OpenStreetMap contributors'
          url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
        />

        {/* Selected-incident approximate simulated route only (dashed so it is never mistaken for verified road geometry) */}
        {activeRoute && (
          <Polyline
            positions={activeRoute}
            pathOptions={{ color: '#FF7300', weight: 3.5, opacity: 0.9, dashArray: '8, 6' }}
          >
            <Tooltip sticky>Approximate simulated path (Demo — not turn-by-turn road route)</Tooltip>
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
          ambulances.map((a) => (
            <Marker key={`amb-${a.id}`} position={[a.latitude, a.longitude]} icon={ambIcon}>
              <Popup>
                <div className="text-xs space-y-0.5 min-w-[160px]">
                  <div className="font-bold text-[#0B1835]">{a.vehicle_code} ({a.ambulance_type})</div>
                  <div className="text-[#475569]">{a.driver_name} • {a.status}</div>
                  {a.eta_minutes ? <div className="text-[#FF7300] font-semibold">ETA ~{formatETA(a.eta_minutes)}</div> : null}
                  <div className="text-[10px] text-[#64748B]">Simulated demo unit</div>
                </div>
              </Popup>
            </Marker>
          ))}

        {/* Clustered Live Incident Markers + Accuracy Circle */}
        {clusters.map((cluster) => {
          const isCluster = cluster.incidents.length > 1;
          const isSelectedCluster = cluster.incidents.some((i) => i.id === selectedIncidentId);
          const primary = cluster.incidents.find((i) => i.id === selectedIncidentId) || cluster.incidents[0];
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
