import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import {
  Ambulance,
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  ChevronDown,
  MapPin,
  Search,
  Server,
  Smartphone,
  UserCheck,
  XCircle,
} from 'lucide-react';
import { EmergencyMap } from '@/components/EmergencyMap';
import {
  api,
  formatAlertTypeLabel,
  formatETA,
  formatIST,
  formatRelativeTime,
  formatSensor,
} from '@/services/api';
import { useAppStore } from '@/store/useAppStore';
import {
  DEMO_AMBULANCE_RADIUS_KM,
  haversineKm,
} from '@/utils/dispatch';
import type { Ambulance as AmbType, HospitalRecommendation, Incident, NearbyUnverifiedFacility } from '@/types';

function transmissionShortLabel(method: string): string {
  const m = (method || '').toLowerCase();
  if (m.includes('p2p') || m.includes('nearby') || m.includes('relay')) return 'Nearby relay';
  if (m.includes('sms')) return 'SMS (Simulated)';
  return 'Direct';
}

export const IncidentsPage: React.FC = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  const navigate = useNavigate();
  const { globalSearch, addToast, selectedIncidentId: storedIncidentId, setSelectedIncidentId } = useAppStore();
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [ambulances, setAmbulances] = useState<AmbType[]>([]);
  const [activeOnly, setActiveOnly] = useState(false);
  const [localSearch, setLocalSearch] = useState(globalSearch);
  const [detail, setDetail] = useState<Incident | null>(null);
  const [recommendations, setRecommendations] = useState<HospitalRecommendation[]>([]);
  const [nearbyUnverified, setNearbyUnverified] = useState<NearbyUnverifiedFacility[]>([]);
  const [distantDemoHospitals, setDistantDemoHospitals] = useState<HospitalRecommendation[]>([]);
  const [distanceWarning, setDistanceWarning] = useState<string | null>(null);
  const [detailsExpanded, setDetailsExpanded] = useState(false);

  const load = useCallback(async () => {
    try {
      const params = new URLSearchParams();
      if (activeOnly) params.set('active_only', 'true');
      if (localSearch.trim()) params.set('search', localSearch.trim());
      const [iRes, aRes] = await Promise.all([
        api.get(`/incidents?${params.toString()}`),
        api.get('/ambulances'),
      ]);
      setIncidents(iRes.data.items || []);
      setAmbulances(aRes.data.items || []);
    } catch (err: any) {
      addToast('Failed to load incidents', err.message, 'error');
    }
  }, [activeOnly, localSearch, addToast]);

  useEffect(() => {
    load();
  }, [load]);

  const openDetail = useCallback(async (id: string) => {
    try {
      const { data } = await api.get(`/incidents/${id}`);
      setDetail(data);
      setRecommendations([]);
      setNearbyUnverified([]);
      setDistantDemoHospitals([]);
      setDistanceWarning(null);
      if (data.has_valid_location !== false && data.latitude !== null && data.longitude !== null) {
        const rec = await api.post('/hospitals/recommend', {
          latitude: data.latitude,
          longitude: data.longitude,
          severity: data.severity,
        });
        setRecommendations(rec.data.recommendations || []);
        setNearbyUnverified(rec.data.nearby_unverified_facilities || []);
        setDistantDemoHospitals(rec.data.distant_demo_hospitals || []);
        setDistanceWarning(rec.data.distance_warning || null);
      } else {
        setDistanceWarning('Location Pending or Unavailable — facility search will run once GPS arrives.');
      }
    } catch (err: any) {
      addToast('Error loading details', err.message, 'error');
    }
  }, [addToast]);

  useEffect(() => {
    const id = searchParams.get('id');
    if (id) {
      setSelectedIncidentId(id);
      openDetail(id);
    } else if (storedIncidentId && searchParams.get('list') !== '1') {
      setSearchParams({ id: storedIncidentId }, { replace: true });
    } else {
      setDetail(null);
    }
  }, [searchParams, storedIncidentId, setSelectedIncidentId, setSearchParams, openDetail]);

  const hasLocalDemoFleet = (inc: Incident | null) => {
    if (!inc || inc.latitude == null || inc.longitude == null) return false;
    return ambulances.some(
      (a) =>
        a.status === 'Available' &&
        !a.active_incident_id &&
        haversineKm(inc.latitude as number, inc.longitude as number, a.latitude, a.longitude) <= DEMO_AMBULANCE_RADIUS_KM
    );
  };

  const handleAssignNearest = async () => {
    if (!detail) return;
    if (!hasLocalDemoFleet(detail)) {
      addToast(
        'No local demo ambulance',
        `Initialise a local demo fleet from the Ambulance page to simulate dispatch near this incident.`,
        'warning'
      );
      return;
    }
    try {
      const { data } = await api.post('/ambulances/assign', { incident_id: detail.id });
      addToast(
        'Demo Ambulance Assigned',
        `${data.ambulance.vehicle_code} (${formatETA(data.eta_minutes)})`,
        data.distance_warning ? 'warning' : 'success'
      );
      await openDetail(detail.id);
      await load();
    } catch (err: any) {
      addToast('Dispatch failed', err.message, 'error');
    }
  };

  const handlePreAlert = async (rec: HospitalRecommendation) => {
    if (!detail) return;
    try {
      await api.post('/hospitals/pre-alert', {
        incident_id: detail.id,
        hospital_id: rec.hospital_id,
        recommendation_rank: rec.recommendation_rank || 99,
        recommendation_reason: rec.recommendation_reason,
        is_override: (rec.recommendation_rank || 99) > 1,
      });
      addToast('Hospital Pre-Alert Sent (DEMO)', rec.name, 'success');
      await openDetail(detail.id);
    } catch (err: any) {
      addToast('Pre-alert failed', err.message, 'error');
    }
  };

  const handleResolve = async () => {
    if (!detail) return;
    try {
      await api.post(`/incidents/${detail.id}/resolve`, { summary_note: 'Resolved from command centre.' });
      addToast('Incident Resolved', detail.incident_code, 'success');
      await openDetail(detail.id);
      await load();
    } catch (err: any) {
      addToast('Resolve failed', err.message, 'error');
    }
  };

  const handleCancel = async () => {
    if (!detail) return;
    try {
      await api.post(`/incidents/${detail.id}/cancel`, { reason: 'Marked safe / false alarm by operator.' });
      addToast('Alert Cancelled', detail.incident_code, 'info');
      await openDetail(detail.id);
      await load();
    } catch (err: any) {
      addToast('Cancel failed', err.message, 'error');
    }
  };

  // --- Full-page Incident Details View matching Reference #3 ---
  if (detail) {
    const isManualSos = detail.alert_type === 'manual_sos';
    const isRelay =
      detail.relay_hops > 0 ||
      (detail.transmission_method || '').toLowerCase().includes('nearby') ||
      (detail.transmission_method || '').toLowerCase().includes('p2p');
    const serverConfirmed = (detail.alerts || []).some((a: any) => a.delivery_status === 'acknowledged');
    const localAvailableExists = hasLocalDemoFleet(detail);
    const assignedAmbIsLocal =
      !!detail.assigned_ambulance &&
      detail.latitude != null &&
      detail.longitude != null &&
      haversineKm(
        detail.latitude,
        detail.longitude,
        detail.assigned_ambulance.latitude,
        detail.assigned_ambulance.longitude
      ) <= DEMO_AMBULANCE_RADIUS_KM;

    return (
      <div className="space-y-5 w-full">
        {/* Top Back + Incident Code Header */}
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <button
              onClick={() => {
                setDetail(null);
                setSearchParams({ list: '1' });
              }}
              className="rounded-lg p-1.5 text-[#0B1835] hover:bg-[#F5F7FA]"
              aria-label="Back to incidents"
            >
              <ArrowLeft className="h-6 w-6" />
            </button>
            <h1 className="text-2xl lg:text-3xl font-extrabold tracking-tight text-[#0B1835]">
              Incident <span className="font-mono">{detail.incident_code}</span>
            </h1>
          </div>
          <span
            className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-bold ${
              serverConfirmed
                ? 'bg-[#EAF7F5] text-[#009D83]'
                : 'bg-[#FFF0E5] text-[#FF7300]'
            }`}
          >
            <CheckCircle2 className="h-3.5 w-3.5" />
            {serverConfirmed ? 'Server confirmed' : detail.status.replace(/_/g, ' ')}
          </span>
        </div>

        {/* Main Split: Left Map | Right Prominent Summary + Journey */}
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          <div className="lg:col-span-7 xl:col-span-8">
            <EmergencyMap
              incidents={[detail]}
              hospitals={[]}
              nearbyFacilities={nearbyUnverified}
              ambulances={detail.assigned_ambulance && assignedAmbIsLocal ? [{
                id: detail.assigned_ambulance.id,
                vehicle_code: detail.assigned_ambulance.vehicle_code,
                registration_number: '',
                ambulance_type: detail.assigned_ambulance.ambulance_type,
                driver_name: detail.assigned_ambulance.driver_name,
                driver_phone: '',
                station_name: '',
                latitude: detail.assigned_ambulance.latitude,
                longitude: detail.assigned_ambulance.longitude,
                status: detail.assigned_ambulance.status,
                equipment_list: [],
                eta_minutes: detail.eta_minutes ?? undefined,
              }] : []}
              selectedIncidentId={detail.id}
              height="430px"
              zoomOverride={13}
              showDemoMarkers={false}
            />
          </div>

          <div className="lg:col-span-5 xl:col-span-4 space-y-5 pt-1">
            {/* Title */}
            <div>
              <div className="text-2xl font-extrabold text-[#0B1835] leading-tight">
                {formatAlertTypeLabel(detail.alert_type)}
              </div>
              <div className="mt-2 grid grid-cols-1 sm:grid-cols-3 lg:grid-cols-1 gap-2 rounded-xl border border-[#E2E8F0] bg-[#F5F7FA] p-3.5 text-xs">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-[#475569] font-medium">Rider</span>
                  <span className="font-bold text-[#0B1835]">{detail.rider_label || 'Demo Rider'}</span>
                </div>
                <div className="flex items-center justify-between gap-2">
                  <span className="text-[#475569] font-medium">Incident time</span>
                  <span className="font-bold text-[#0B1835] text-right">
                    {formatIST(detail.detected_at)}
                    <span className="block text-[10px] font-normal text-[#64748B]">
                      {formatRelativeTime(detail.detected_at)}
                    </span>
                  </span>
                </div>
                <div className="flex items-center justify-between gap-2">
                  <span className="text-[#475569] font-medium">Transmission mode</span>
                  <span className="font-bold text-[#0B1835]">
                    {transmissionShortLabel(detail.transmission_method)}
                    {detail.relay_hops > 0 ? ` (${detail.relay_hops} hop)` : ''}
                  </span>
                </div>
              </div>
            </div>

            {/* Location & GPS Accuracy */}
            <div className="flex flex-wrap items-center justify-between gap-2 text-sm text-[#475569] pb-4 border-b border-[#E2E8F0]">
              <span className="inline-flex items-center gap-1.5">
                <MapPin className="h-4 w-4 text-[#0B1835]" />
                {detail.has_valid_location === false
                  ? (detail.location_status === 'pending' ? 'Location Pending' : 'Location Unavailable')
                  : detail.location_name}
              </span>
              {detail.location_accuracy_m != null && (
                <span className="font-bold text-[#0B1835]">
                  GPS ±{detail.location_accuracy_m.toFixed(0)} m
                </span>
              )}
            </div>

            {/* Visual Delivery Journey */}
            <div className="space-y-3">
              <div className="text-base font-extrabold text-[#0B1835]">Journey</div>
              <div className="flex items-start justify-between gap-2 pt-1">
                <div className="flex flex-col items-center text-center w-24">
                  <div className="h-14 w-14 rounded-2xl border-2 border-[#081B3D] bg-white flex items-center justify-center">
                    <Smartphone className="h-7 w-7 text-[#081B3D]" />
                  </div>
                  <div className="mt-2 text-xs font-bold text-[#0B1835]">Rider</div>
                  <div className="text-[11px] text-[#475569]">(phone)</div>
                </div>

                {isRelay && (
                  <>
                    <ArrowRight className="h-5 w-5 text-[#FF7300] mt-4 shrink-0" />
                    <div className="flex flex-col items-center text-center w-24">
                      <div className="h-14 w-14 rounded-2xl border-2 border-[#081B3D] bg-[#EAF7F5] flex items-center justify-center">
                        <UserCheck className="h-7 w-7 text-[#009D83]" />
                      </div>
                      <div className="mt-2 text-xs font-bold text-[#0B1835]">Volunteer</div>
                      <div className="text-[11px] text-[#475569]">
                        (relay{detail.relay_hops > 0 ? ` • ${detail.relay_hops} hop${detail.relay_hops === 1 ? '' : 's'}` : ''})
                      </div>
                    </div>
                  </>
                )}

                <ArrowRight className={`h-5 w-5 mt-4 shrink-0 ${serverConfirmed ? 'text-[#009D83]' : 'text-[#FF7300]'}`} />

                <div className="flex flex-col items-center text-center w-24">
                  <div className={`h-14 w-14 rounded-2xl border-2 flex items-center justify-center ${
                    serverConfirmed ? 'border-[#009D83] bg-[#EAF7F5]' : 'border-[#081B3D] bg-white'
                  }`}>
                    <Server className={`h-7 w-7 ${serverConfirmed ? 'text-[#009D83]' : 'text-[#081B3D]'}`} />
                  </div>
                  <div className="mt-2 text-xs font-bold text-[#0B1835]">Server</div>
                  <div className="text-[11px] text-[#475569]">
                    {serverConfirmed ? '(confirmed)' : '(pending)'}
                  </div>
                </div>
              </div>
            </div>

            {/* Primary CTAs */}
            <div className="flex flex-wrap items-center justify-end gap-2 pt-2">
              <button
                onClick={() => navigate(`/app/ambulances?id=${encodeURIComponent(detail.id)}`)}
                className="inline-flex items-center gap-2 rounded-xl border border-[#081B3D] px-4 py-3 text-sm font-bold text-[#081B3D] hover:bg-[#F5F7FA] transition-colors"
              >
                <Ambulance className="h-4 w-4" /> Ambulance
              </button>
              <button
                onClick={() => navigate(`/app/hospitals?id=${encodeURIComponent(detail.id)}`)}
                className="inline-flex items-center gap-2 rounded-xl bg-[#FF7300] hover:bg-[#e56700] px-5 py-3 text-sm font-bold text-white transition-colors"
              >
                View facilities <ArrowRight className="h-4 w-4" />
              </button>
            </div>
          </div>
        </div>

        {/* Expandable Full 9-Section Technical Details & Controls */}
        <div className="rounded-2xl border border-[#E2E8F0] bg-white overflow-hidden">
          <button
            onClick={() => setDetailsExpanded((v) => !v)}
            className="w-full px-5 py-3.5 flex items-center justify-between text-sm font-bold text-[#0B1835] hover:bg-[#F5F7FA]"
          >
            <span>Full details, sensors, ML assessment &amp; dispatch actions</span>
            <ChevronDown className={`h-4 w-4 text-[#475569] transition-transform ${detailsExpanded ? 'rotate-180' : ''}`} />
          </button>

          {detailsExpanded && (
            <div className="border-t border-[#E2E8F0] p-5 space-y-5 text-xs">
              {/* Actions */}
              {detail.is_active && (
                <div className="flex flex-wrap gap-2">
                  {!detail.assigned_ambulance && detail.has_valid_location !== false && (
                    localAvailableExists ? (
                      <button
                        onClick={handleAssignNearest}
                        className="inline-flex items-center gap-1.5 rounded-lg bg-[#081B3D] px-3.5 py-2 font-bold text-white"
                      >
                        <Ambulance className="h-3.5 w-3.5" /> Assign Demo Ambulance
                      </button>
                    ) : (
                      <button
                        onClick={() => navigate(`/app/ambulances?id=${encodeURIComponent(detail.id)}`)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-[#FF7300] text-[#FF7300] px-3.5 py-2 font-bold hover:bg-[#FFF0E5]"
                      >
                        <Ambulance className="h-3.5 w-3.5" /> Initialise Local Demo Fleet
                      </button>
                    )
                  )}
                  <button onClick={handleResolve} className="inline-flex items-center gap-1.5 rounded-lg bg-[#009D83] px-3.5 py-2 font-bold text-white">
                    <CheckCircle2 className="h-3.5 w-3.5" /> Resolve
                  </button>
                  <button onClick={handleCancel} className="inline-flex items-center gap-1.5 rounded-lg border border-[#DC1019]/40 text-[#DC1019] px-3.5 py-2 font-bold">
                    <XCircle className="h-3.5 w-3.5" /> Cancel (Safe)
                  </button>
                </div>
              )}

              <div className="grid md:grid-cols-2 lg:grid-cols-3 gap-4">
                <DetailBox title="1. Rider information">
                  <Row k="Rider" v={detail.rider_label || 'Demo Rider'} />
                  <Row k="Device" v={detail.device_label || '—'} />
                  <Row k="Detected (IST)" v={formatIST(detail.detected_at)} />
                  <Row k="Elapsed" v={formatRelativeTime(detail.detected_at)} />
                </DetailBox>

                <DetailBox title="2. Sensor readings">
                  {detail.sensor_summary ? (
                    <>
                      <Row k="Impact" v={formatSensor(detail.sensor_summary.impact_magnitude_g, 2, 'g')} />
                      <Row k="Speed" v={formatSensor(detail.sensor_summary.gps_speed_kmh, 0, 'km/h')} />
                      <Row k="Tilt" v={`${formatSensor(detail.sensor_summary.device_tilt_deg, 2)}°`} />
                      <Row k="Inactivity" v={formatSensor(detail.sensor_summary.post_impact_inactivity_sec, 2, 's')} />
                    </>
                  ) : (
                    <div className="text-[#64748B]">No sensor summary attached.</div>
                  )}
                </DetailBox>

                <DetailBox title="3. ML assessment">
                  {isManualSos ? (
                    <>
                      <Row k="Priority" v="Urgent — Rider requested" />
                      <Row k="ML Severity" v="Not assessed (Manual SOS)" />
                      <Row k="Confidence" v="N/A" />
                    </>
                  ) : (
                    <>
                      <Row k="Prediction" v={detail.ml_predicted_class || 'Not assessed'} />
                      <Row k="Confidence" v={detail.ml_confidence != null ? `${Math.round(detail.ml_confidence * 100)}%` : 'N/A'} />
                      <Row k="Source" v={detail.inference_source || 'N/A'} />
                    </>
                  )}
                </DetailBox>
              </div>

              {distanceWarning && (
                <div className="rounded-xl border border-[#FF7300]/30 bg-[#FFF0E5] p-3 text-[#0B1835]">
                  {distanceWarning}
                </div>
              )}

              {nearbyUnverified.length > 0 && (
                <div className="rounded-xl border border-[#E2E8F0] overflow-hidden">
                  <div className="bg-[#F5F7FA] px-3 py-2 font-bold text-[#0B1835] border-b border-[#E2E8F0]">
                    Nearby Facilities (OpenStreetMap • Capabilities Unknown / Unverified)
                  </div>
                  <div className="divide-y divide-[#E2E8F0]">
                    {nearbyUnverified.slice(0, 5).map((f) => (
                      <div key={f.facility_id} className="px-3 py-2 flex items-center justify-between gap-2">
                        <div>
                          <div className="font-semibold text-[#0B1835]">{f.name}</div>
                          <div className="text-[11px] text-[#475569]">{f.address}</div>
                        </div>
                        <div className="text-right shrink-0">
                          <div className="font-bold text-[#0B1835]">{f.distance_km.toFixed(1)} km</div>
                          <div className="text-[10px] text-[#FF7300]">~{formatETA(f.eta_minutes)} approx.</div>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {recommendations.length > 0 && (
                <div className="rounded-xl border border-[#E2E8F0] overflow-hidden">
                  <div className="bg-[#EAF7F5] px-3 py-2 font-bold text-[#009D83] border-b border-[#E2E8F0]">
                    Eligible Demo Trauma Hospitals (Synthetic Chennai Data)
                  </div>
                  <div className="divide-y divide-[#E2E8F0]">
                    {recommendations.slice(0, 4).map((r) => (
                      <div key={r.hospital_id} className="px-3 py-2 flex items-center justify-between gap-2">
                        <div>
                          <div className="font-semibold">{r.name}</div>
                          <div className="text-[11px] text-[#475569]">{r.trauma_level} • {formatETA(r.eta_minutes)} ({r.distance_km.toFixed(1)} km)</div>
                        </div>
                        {r.is_eligible && (
                          <button
                            onClick={() => handlePreAlert(r)}
                            className="rounded-lg bg-[#009D83] px-2.5 py-1 text-[11px] font-bold text-white"
                          >
                            Pre-alert
                          </button>
                        )}
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {distantDemoHospitals.length > 0 && recommendations.length === 0 && (
                <div className="text-[11px] text-[#64748B]">
                  Distant synthetic Chennai hospitals excluded (nearest: {distantDemoHospitals[0].name}, {distantDemoHospitals[0].distance_km.toFixed(0)} km / ~{formatETA(distantDemoHospitals[0].eta_minutes)}).
                </div>
              )}

              {/* Timeline */}
              {(detail.timeline || []).length > 0 && (
                <div className="space-y-1.5">
                  <div className="font-bold text-[#0B1835]">Timeline</div>
                  {(detail.timeline || []).map((t: any) => (
                    <div key={t.id} className="border-l-2 border-[#009D83] pl-3 py-0.5">
                      <div className="flex justify-between gap-2 font-semibold capitalize">
                        <span>{(t.to_status || '').replace(/_/g, ' ')}</span>
                        <span className="text-[#64748B] font-normal">{formatIST(t.created_at)}</span>
                      </div>
                      <div className="text-[#475569]">{t.note}</div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    );
  }

  // --- Clean Incident List View ---
  return (
    <div className="space-y-5 w-full">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl lg:text-3xl font-extrabold tracking-tight text-[#0B1835]">
          Incidents
        </h1>
        <div className="flex items-center gap-3">
          <div className="relative">
            <Search className="h-4 w-4 text-[#64748B] absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              value={localSearch}
              onChange={(e) => setLocalSearch(e.target.value)}
              placeholder="Search incident ID"
              className="rounded-lg border border-[#E2E8F0] bg-white pl-9 pr-3 py-2 text-xs text-[#0B1835] focus:outline-none focus:border-[#081B3D]"
            />
          </div>
          <label className="inline-flex items-center gap-2 text-xs font-medium text-[#475569] cursor-pointer">
            <input type="checkbox" checked={activeOnly} onChange={(e) => setActiveOnly(e.target.checked)} />
            Active only
          </label>
        </div>
      </div>

      <div className="rounded-2xl border border-[#E2E8F0] bg-white overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr className="border-b border-[#E2E8F0] text-left text-[11px] font-bold uppercase tracking-wider text-[#475569]">
              <th className="px-4 py-3">Incident ID</th>
              <th className="px-4 py-3">Rider</th>
              <th className="px-4 py-3">Transmission Method</th>
              <th className="px-4 py-3">Alert Type</th>
              <th className="px-4 py-3">Time</th>
              <th className="px-4 py-3">Status</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[#E2E8F0]">
            {incidents.map((inc) => (
              <tr
                key={inc.id}
                onClick={() => {
                  setSelectedIncidentId(inc.id);
                  setSearchParams({ id: inc.id });
                }}
                className="cursor-pointer hover:bg-[#F5F7FA] transition-colors"
              >
                <td className="px-4 py-3.5 font-mono font-bold text-[#0B1835]">{inc.incident_code}</td>
                <td className="px-4 py-3.5 font-medium text-[#0B1835]">{inc.rider_label || 'Demo Rider'}</td>
                <td className="px-4 py-3.5 text-[#475569]">{transmissionShortLabel(inc.transmission_method)}</td>
                <td className="px-4 py-3.5 text-[#475569]">{formatAlertTypeLabel(inc.alert_type)}</td>
                <td className="px-4 py-3.5 text-xs text-[#475569] whitespace-nowrap">{formatRelativeTime(inc.detected_at)}</td>
                <td className="px-4 py-3.5">
                  <span className={`inline-flex items-center gap-1.5 text-xs font-bold ${
                    inc.is_active ? 'text-[#FF7300]' : 'text-[#009D83]'
                  }`}>
                    <span className={`h-2 w-2 rounded-full ${inc.is_active ? 'bg-[#FF7300]' : 'bg-[#009D83]'}`} />
                    {inc.status.replace(/_/g, ' ')}
                  </span>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
};

const DetailBox: React.FC<{ title: string; children: React.ReactNode }> = ({ title, children }) => (
  <div className="rounded-xl border border-[#E2E8F0] bg-[#F5F7FA] p-3.5 space-y-1.5">
    <div className="font-bold text-[#0B1835] mb-1">{title}</div>
    {children}
  </div>
);

const Row: React.FC<{ k: string; v: string }> = ({ k, v }) => (
  <div className="flex justify-between gap-2">
    <span className="text-[#475569]">{k}</span>
    <span className="font-semibold text-[#0B1835] text-right">{v}</span>
  </div>
);
