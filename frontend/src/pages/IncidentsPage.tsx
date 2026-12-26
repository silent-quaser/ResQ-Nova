import React, { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  Ambulance,
  CheckCircle2,
  Hospital,
  Search,
  XCircle,
  Radio,
  Clock,
  MapPin,
  User,
  Activity,
  Cpu,
  AlertTriangle,
  Info,
} from 'lucide-react';
import { Modal, SectionHeader, SeverityBadge, StatusPill, EmptyState } from '@/components/ui/Primitives';
import {
  api,
  formatAlertTypeLabel,
  formatETA,
  formatIST,
  formatRelativeTime,
  formatSensor,
} from '@/services/api';
import { useAppStore } from '@/store/useAppStore';
import type { HospitalRecommendation, Incident, NearbyUnverifiedFacility } from '@/types';

export const IncidentsPage: React.FC = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  const { globalSearch, addToast } = useAppStore();
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [activeOnly, setActiveOnly] = useState(false);
  const [severityFilter, setSeverityFilter] = useState('All');
  const [localSearch, setLocalSearch] = useState(globalSearch);
  const [detail, setDetail] = useState<Incident | null>(null);
  const [recommendations, setRecommendations] = useState<HospitalRecommendation[]>([]);
  const [nearbyUnverified, setNearbyUnverified] = useState<NearbyUnverifiedFacility[]>([]);
  const [distantDemoHospitals, setDistantDemoHospitals] = useState<HospitalRecommendation[]>([]);
  const [distanceWarning, setDistanceWarning] = useState<string | null>(null);
  const [discoveryNotice, setDiscoveryNotice] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const params = new URLSearchParams();
      if (activeOnly) params.set('active_only', 'true');
      if (severityFilter !== 'All') params.set('severity', severityFilter);
      if (localSearch.trim()) params.set('search', localSearch.trim());
      const { data } = await api.get(`/incidents?${params.toString()}`);
      setIncidents(data.items || []);
    } catch (err: any) {
      addToast('Failed to load incidents', err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [activeOnly, severityFilter, localSearch, addToast]);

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
      setDiscoveryNotice(null);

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
        setDiscoveryNotice(rec.data.nearby_unverified_meta?.capability_notice || rec.data.data_notice || null);
      } else {
        setDistanceWarning('Location Pending or Unavailable — hospital discovery will run once GPS coordinates arrive.');
      }
    } catch (err: any) {
      addToast('Error loading details', err.message, 'error');
    }
  }, [addToast]);

  useEffect(() => {
    const id = searchParams.get('id');
    if (id) openDetail(id);
  }, [searchParams, openDetail]);

  const handleAssignNearest = async () => {
    if (!detail) return;
    try {
      const { data } = await api.post('/ambulances/assign', { incident_id: detail.id });
      const etaLabel = formatETA(data.eta_minutes);
      addToast(
        'Demo Ambulance Assigned',
        data.distance_warning
          ? `${data.ambulance.vehicle_code} (${etaLabel}) — ${data.distance_warning}`
          : `${data.ambulance.vehicle_code} dispatched (ETA ~${etaLabel})`,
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
      addToast('Hospital Pre-Alert Sent (DEMO)', `Notified ${rec.name}`, 'success');
      await openDetail(detail.id);
      await load();
    } catch (err: any) {
      addToast('Pre-alert failed', err.message, 'error');
    }
  };

  const handleResolve = async () => {
    if (!detail) return;
    try {
      await api.post(`/incidents/${detail.id}/resolve`, { summary_note: 'Resolved from command centre.' });
      addToast('Incident Resolved', `${detail.incident_code} closed and ambulance freed.`, 'success');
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
      addToast('Alert Cancelled', `${detail.incident_code} cancelled.`, 'info');
      await openDetail(detail.id);
      await load();
    } catch (err: any) {
      addToast('Cancel failed', err.message, 'error');
    }
  };

  const isManualSos = detail?.alert_type === 'manual_sos';

  return (
    <div className="space-y-4">
      <SectionHeader
        title="Incidents & Triage Management"
        subtitle="Inspect full emergency lifecycle, assign demo ambulances, view location-aware facilities, and resolve incidents."
      />

      {/* Filter Bar */}
      <div className="rn-card p-3 flex flex-wrap items-center gap-3">
        <div className="relative flex-1 min-w-[200px]">
          <Search className="h-3.5 w-3.5 text-[var(--rn-muted)] absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            value={localSearch}
            onChange={(e) => setLocalSearch(e.target.value)}
            placeholder="Search by code, location, corridor..."
            className="w-full rounded-xl border bg-[var(--rn-bg)] pl-8 pr-3 py-1.5 text-xs"
          />
        </div>
        <select
          value={severityFilter}
          onChange={(e) => setSeverityFilter(e.target.value)}
          className="rounded-xl border bg-[var(--rn-bg)] px-3 py-1.5 text-xs"
        >
          <option value="All">All Severities</option>
          <option value="Critical">Critical</option>
          <option value="Severe">Severe</option>
          <option value="Moderate">Moderate</option>
          <option value="Minor">Minor</option>
        </select>
        <label className="inline-flex items-center gap-2 text-xs text-[var(--rn-muted)] cursor-pointer">
          <input
            type="checkbox"
            checked={activeOnly}
            onChange={(e) => setActiveOnly(e.target.checked)}
            className="rounded"
          />
          Active only
        </label>
      </div>

      {/* Table */}
      {incidents.length === 0 && !loading ? (
        <EmptyState
          icon={<Search className="h-5 w-5" />}
          title="No matching incidents"
          description="Try clearing your search or severity filter."
        />
      ) : (
        <div className="rn-card overflow-x-auto">
          <table className="w-full text-xs">
            <thead>
              <tr className="border-b text-left text-[var(--rn-muted)] bg-[var(--rn-surface)]">
                <th className="px-4 py-3 font-medium">Incident ID</th>
                <th className="px-4 py-3 font-medium">Rider / Type</th>
                <th className="px-4 py-3 font-medium">Priority / Severity</th>
                <th className="px-4 py-3 font-medium">Location</th>
                <th className="px-4 py-3 font-medium">Channel</th>
                <th className="px-4 py-3 font-medium">Status</th>
                <th className="px-4 py-3 font-medium">Detected (IST)</th>
                <th className="px-4 py-3 font-medium text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y">
              {incidents.map((inc) => (
                <tr key={inc.id} className="hover:bg-slate-700/15">
                  <td className="px-4 py-3 font-mono font-bold">{inc.incident_code}</td>
                  <td className="px-4 py-3">
                    <div className="font-medium text-cyan-300">{inc.rider_label || 'Demo Rider'}</div>
                    <div className="text-[10px] text-[var(--rn-muted)]">{formatAlertTypeLabel(inc.alert_type)}</div>
                  </td>
                  <td className="px-4 py-3">
                    {inc.alert_type === 'manual_sos' ? (
                      <span className="rounded-full border border-red-500/40 bg-red-500/15 px-2 py-0.5 text-[10px] font-bold text-red-400">
                        Urgent · SOS
                      </span>
                    ) : (
                      <SeverityBadge severity={inc.severity} />
                    )}
                  </td>
                  <td className="px-4 py-3">
                    <div className="font-medium">
                      {inc.has_valid_location === false
                        ? (inc.location_status === 'pending' ? 'Location Pending' : 'Location Unavailable')
                        : inc.location_name}
                    </div>
                    <div className="text-[10px] text-[var(--rn-muted)]">{inc.corridor}</div>
                  </td>
                  <td className="px-4 py-3 text-[11px] text-cyan-400">
                    {inc.transmission_method.replace(' (Simulated)', '')}
                    {inc.relay_hops > 0 && <span className="ml-1 text-amber-400">({inc.relay_hops}h)</span>}
                  </td>
                  <td className="px-4 py-3"><StatusPill status={inc.status} /></td>
                  <td className="px-4 py-3 text-[10px] text-[var(--rn-muted)] whitespace-nowrap">
                    <div>{formatIST(inc.detected_at)}</div>
                    <div className="text-slate-400">{formatRelativeTime(inc.detected_at)}</div>
                  </td>
                  <td className="px-4 py-3 text-right">
                    <button
                      onClick={() => openDetail(inc.id)}
                      className="rounded-lg border px-2.5 py-1 text-[11px] font-medium hover:border-blue-500/60"
                    >
                      Inspect
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {/* Organized 9-Section Incident Detail Modal */}
      <Modal
        open={Boolean(detail)}
        onClose={() => {
          setDetail(null);
          setSearchParams({});
        }}
        title={detail ? `${detail.incident_code} — ${detail.location_name}` : 'Incident Details'}
        maxWidth="max-w-5xl"
      >
        {detail && (
          <div className="space-y-4 text-xs">
            {/* Top summary & action bar */}
            <div className="flex flex-wrap items-center justify-between gap-3 pb-3 border-b">
              <div className="flex flex-wrap items-center gap-2">
                {isManualSos ? (
                  <span className="rounded-full border border-red-500/40 bg-red-500/15 px-3 py-1 text-[11px] font-bold text-red-400">
                    Urgent — Rider Requested Assistance (Manual SOS)
                  </span>
                ) : (
                  <SeverityBadge severity={detail.severity} size="md" />
                )}
                <StatusPill status={detail.status} />
                <span className="inline-flex items-center gap-1 rounded-full border px-2.5 py-1 text-[11px] text-cyan-400">
                  <Radio className="h-3 w-3" /> {detail.transmission_method}
                </span>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                {detail.is_active && !detail.assigned_ambulance && detail.has_valid_location !== false && (
                  <button
                    onClick={handleAssignNearest}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-blue-600 px-3 py-1.5 font-semibold text-white hover:bg-blue-500"
                  >
                    <Ambulance className="h-3.5 w-3.5" /> Assign Demo Ambulance
                  </button>
                )}
                {detail.is_active && (
                  <>
                    <button
                      onClick={handleResolve}
                      className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-3 py-1.5 font-semibold text-white hover:bg-emerald-500"
                    >
                      <CheckCircle2 className="h-3.5 w-3.5" /> Resolve
                    </button>
                    <button
                      onClick={handleCancel}
                      className="inline-flex items-center gap-1.5 rounded-xl border border-red-500/40 text-red-400 px-3 py-1.5 hover:bg-red-500/10"
                    >
                      <XCircle className="h-3.5 w-3.5" /> Cancel (Safe)
                    </button>
                  </>
                )}
              </div>
            </div>

            {/* 1. Rider Information | 2. Incident Information */}
            <div className="grid md:grid-cols-2 gap-3">
              <div className="rounded-xl border bg-[var(--rn-bg)] p-3.5 space-y-1.5">
                <div className="font-semibold flex items-center gap-1.5 text-[var(--rn-text)]">
                  <User className="h-3.5 w-3.5 text-cyan-400" /> 1. Rider Information (Demo Profile)
                </div>
                <div className="grid grid-cols-2 gap-1.5 text-[11px]">
                  <div><span className="text-[var(--rn-muted)]">Rider Label:</span> <span className="font-semibold">{detail.rider_label || 'Demo Rider'}</span></div>
                  <div><span className="text-[var(--rn-muted)]">Device:</span> <span className="font-mono">{detail.device_label || 'Not specified'}</span></div>
                  <div className="col-span-2 text-[10px] text-[var(--rn-muted)]">
                    Privacy note: Intermediate relay devices never receive rider identity in plaintext.
                  </div>
                </div>
              </div>

              <div className="rounded-xl border bg-[var(--rn-bg)] p-3.5 space-y-1.5">
                <div className="font-semibold flex items-center gap-1.5 text-[var(--rn-text)]">
                  <Info className="h-3.5 w-3.5 text-blue-400" /> 2. Incident Information
                </div>
                <div className="grid grid-cols-2 gap-1.5 text-[11px]">
                  <div><span className="text-[var(--rn-muted)]">Incident ID:</span> <span className="font-mono font-bold">{detail.incident_code}</span></div>
                  <div><span className="text-[var(--rn-muted)]">Alert Type:</span> <span className="font-semibold text-cyan-300">{formatAlertTypeLabel(detail.alert_type)}</span></div>
                  <div><span className="text-[var(--rn-muted)]">Detected (IST):</span> <span>{formatIST(detail.detected_at)}</span></div>
                  <div><span className="text-[var(--rn-muted)]">Elapsed:</span> <span className="font-medium">{formatRelativeTime(detail.detected_at)}</span></div>
                  <div className="col-span-2"><span className="text-[var(--rn-muted)]">Source:</span> <span>{detail.alert_source}</span></div>
                </div>
              </div>
            </div>

            {/* 3. GPS Location & Accuracy | 4. Sensor Readings */}
            <div className="grid md:grid-cols-2 gap-3">
              <div className="rounded-xl border bg-[var(--rn-bg)] p-3.5 space-y-1.5">
                <div className="font-semibold flex items-center gap-1.5 text-[var(--rn-text)]">
                  <MapPin className="h-3.5 w-3.5 text-emerald-400" /> 3. GPS Location &amp; Accuracy
                </div>
                {detail.has_valid_location !== false && detail.latitude !== null && detail.longitude !== null ? (
                  <div className="grid grid-cols-2 gap-1.5 text-[11px]">
                    <div className="col-span-2"><span className="text-[var(--rn-muted)]">Location:</span> <span className="font-medium">{detail.location_name}</span></div>
                    <div><span className="text-[var(--rn-muted)]">Coordinates:</span> <span className="font-mono">{detail.latitude.toFixed(5)}, {detail.longitude.toFixed(5)}</span></div>
                    <div><span className="text-[var(--rn-muted)]">Accuracy:</span> <span className="font-mono">{detail.location_accuracy_m != null ? `±${detail.location_accuracy_m.toFixed(1)} m` : 'Not reported'}</span></div>
                    <div><span className="text-[var(--rn-muted)]">Status:</span> <span className="text-emerald-400 font-semibold">GPS Locked</span></div>
                    <div><span className="text-[var(--rn-muted)]">Region:</span> <span>{detail.corridor}</span></div>
                  </div>
                ) : (
                  <div className="text-[11px] text-amber-300 font-medium">
                    {detail.location_status === 'pending'
                      ? 'Location Pending — awaiting GPS fix from device. No fallback coordinates were substituted.'
                      : 'Location Unavailable — GPS was denied or could not lock.'}
                  </div>
                )}
              </div>

              <div className="rounded-xl border bg-[var(--rn-bg)] p-3.5 space-y-1.5">
                <div className="font-semibold flex items-center gap-1.5 text-[var(--rn-text)]">
                  <Activity className="h-3.5 w-3.5 text-amber-400" /> 4. Sensor Readings
                </div>
                {detail.sensor_summary ? (
                  <div className="grid grid-cols-2 gap-1.5 text-[11px]">
                    <div><span className="text-[var(--rn-muted)]">Impact:</span> <span className="font-mono font-bold">{formatSensor(detail.sensor_summary.impact_magnitude_g, 2, 'g')}</span></div>
                    <div><span className="text-[var(--rn-muted)]">Speed:</span> <span className="font-mono">{formatSensor(detail.sensor_summary.gps_speed_kmh, 0, 'km/h')}</span></div>
                    <div><span className="text-[var(--rn-muted)]">Tilt:</span> <span className="font-mono">{formatSensor(detail.sensor_summary.device_tilt_deg, 2)}°</span></div>
                    <div><span className="text-[var(--rn-muted)]">Inactivity:</span> <span className="font-mono">{formatSensor(detail.sensor_summary.post_impact_inactivity_sec, 2, 's')}</span></div>
                    <div><span className="text-[var(--rn-muted)]">Accel Mag:</span> <span className="font-mono">{formatSensor(detail.sensor_summary.accel_magnitude, 2, 'm/s²')}</span></div>
                    <div><span className="text-[var(--rn-muted)]">Orientation Δ:</span> <span className="font-mono">{formatSensor(detail.sensor_summary.orientation_change_deg, 1)}°</span></div>
                  </div>
                ) : (
                  <div className="text-[var(--rn-muted)] text-[11px]">No sensor summary attached.</div>
                )}
              </div>
            </div>

            {/* 5. ML Assessment | 6. Alert Transmission History */}
            <div className="grid md:grid-cols-2 gap-3">
              <div className="rounded-xl border bg-[var(--rn-bg)] p-3.5 space-y-1.5">
                <div className="font-semibold flex items-center gap-1.5 text-[var(--rn-text)]">
                  <Cpu className="h-3.5 w-3.5 text-purple-400" /> 5. ML Assessment (Experimental)
                </div>
                {isManualSos ? (
                  <div className="space-y-1 text-[11px]">
                    <div><span className="text-[var(--rn-muted)]">Priority:</span> <span className="text-red-400 font-bold">Urgent — rider requested assistance</span></div>
                    <div><span className="text-[var(--rn-muted)]">ML Severity:</span> <span className="font-semibold">Not assessed (Manual SOS)</span></div>
                    <div><span className="text-[var(--rn-muted)]">ML Confidence:</span> <span className="font-mono">N/A</span></div>
                    <div className="text-[10px] text-[var(--rn-muted)] pt-0.5">
                      Manual SOS alerts are never suppressed or overwritten by ML predictions.
                    </div>
                  </div>
                ) : (
                  <div className="space-y-1 text-[11px]">
                    <div><span className="text-[var(--rn-muted)]">Predicted Class:</span> <span className="font-semibold">{detail.ml_predicted_class || detail.sensor_summary?.predicted_class || 'Not assessed'}</span></div>
                    <div>
                      <span className="text-[var(--rn-muted)]">Confidence:</span>{' '}
                      <span className="font-mono">
                        {detail.ml_confidence != null ? `${Math.round(detail.ml_confidence * 100)}%` : 'N/A'}
                      </span>
                    </div>
                    <div><span className="text-[var(--rn-muted)]">Model:</span> <span className="font-mono">{detail.sensor_summary?.ml_model_name || 'N/A'}</span></div>
                    <div><span className="text-[var(--rn-muted)]">Inference Source:</span> <span>{detail.inference_source || 'N/A'}</span></div>
                    <div className="text-[10px] text-amber-300 pt-0.5">
                      Experimental engineering estimate trained on synthetic data — not a medical injury diagnosis.
                    </div>
                  </div>
                )}
              </div>

              <div className="rounded-xl border bg-[var(--rn-bg)] p-3.5 space-y-1.5">
                <div className="font-semibold flex items-center gap-1.5 text-[var(--rn-text)]">
                  <Radio className="h-3.5 w-3.5 text-cyan-400" /> 6. Alert Transmission History
                </div>
                <div className="space-y-1.5 max-h-32 overflow-y-auto text-[11px]">
                  {(detail.alerts || []).map((a: any) => (
                    <div key={a.id} className="rounded-lg border p-2">
                      <div className="flex justify-between font-mono font-semibold">
                        <span>{a.packet_id}</span>
                        <span className="text-emerald-400 uppercase">{a.delivery_status}</span>
                      </div>
                      <div className="text-[10px] text-[var(--rn-muted)]">
                        {a.channel} · {a.hop_count} hop(s) · ACK: {formatIST(a.acknowledged_at)}
                      </div>
                    </div>
                  ))}
                  {(detail.relay_events || []).map((ev: any) => (
                    <div key={ev.id} className="text-[10px] text-[var(--rn-muted)] pl-2 border-l border-cyan-500/40">
                      Hop #{ev.hop_number}: {ev.from_node} → {ev.to_node} ({ev.transport}, {ev.is_simulated ? 'SIMULATED' : 'REAL P2P'})
                    </div>
                  ))}
                </div>
              </div>
            </div>

            {/* 7. Ambulance Assignment */}
            <div className="rounded-xl border bg-[var(--rn-bg)] p-3.5 space-y-1.5">
              <div className="font-semibold flex items-center gap-1.5 text-[var(--rn-text)]">
                <Ambulance className="h-3.5 w-3.5 text-blue-400" /> 7. Ambulance Assignment (DEMO FLEET ONLY)
              </div>
              {detail.assigned_ambulance ? (
                <div className="space-y-1 text-[11px]">
                  <div className="flex flex-wrap items-center gap-3">
                    <span className="font-mono font-bold text-blue-300">{detail.assigned_ambulance.vehicle_code}</span>
                    <span>{detail.assigned_ambulance.ambulance_type}</span>
                    <span>Driver: {detail.assigned_ambulance.driver_name}</span>
                    <span>Status: <strong>{detail.assigned_ambulance.status}</strong></span>
                    <span>ETA: <strong>~{formatETA(detail.eta_minutes)}</strong></span>
                  </div>
                  {(detail.eta_minutes ?? 0) > 90 && (
                    <div className="text-amber-300 text-[10px]">
                      Warning: This synthetic Chennai demo vehicle is far from the incident location and is NOT a real nearby ambulance.
                    </div>
                  )}
                </div>
              ) : (
                <div className="text-[11px] text-[var(--rn-muted)]">
                  No ambulance assigned yet. Simulated ambulances are stationed in Chennai (DEMO DATA only — not real emergency vehicles).
                </div>
              )}
            </div>

            {/* 8. Hospital Recommendations (Location-Aware Hybrid) */}
            <div className="space-y-2.5">
              <div className="font-semibold flex items-center gap-1.5">
                <Hospital className="h-4 w-4 text-emerald-400" /> 8. Hospital Recommendations &amp; Nearby Facilities
              </div>

              {distanceWarning && (
                <div className="rounded-xl border border-amber-500/40 bg-amber-500/10 p-3 flex items-start gap-2 text-[11px] text-amber-200">
                  <AlertTriangle className="h-4 w-4 shrink-0 text-amber-400 mt-0.5" />
                  <div>
                    <div className="font-semibold">{distanceWarning}</div>
                    {discoveryNotice && <div className="text-[10px] text-amber-300/90 mt-0.5">{discoveryNotice}</div>}
                  </div>
                </div>
              )}

              {/* Eligible Demo / Capability-Filtered Recommendations */}
              {recommendations.length > 0 && (
                <div className="overflow-x-auto rounded-xl border">
                  <div className="bg-[var(--rn-surface)] px-3 py-1.5 text-[10px] font-semibold text-emerald-400 border-b">
                    Eligible Trauma Recommendations (DEMO DATA — Synthetic Chennai Capacity)
                  </div>
                  <table className="w-full text-[11px]">
                    <thead className="bg-[var(--rn-surface)] border-b text-left text-[var(--rn-muted)]">
                      <tr>
                        <th className="px-3 py-2">Rank</th>
                        <th className="px-3 py-2">Hospital</th>
                        <th className="px-3 py-2">ETA (Approx.)</th>
                        <th className="px-3 py-2">Trauma</th>
                        <th className="px-3 py-2">ICU / Beds</th>
                        <th className="px-3 py-2">Reason</th>
                        <th className="px-3 py-2 text-right">Pre-Alert</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y">
                      {recommendations.slice(0, 6).map((r) => (
                        <tr key={r.hospital_id} className={r.is_top_three ? 'bg-emerald-500/5' : ''}>
                          <td className="px-3 py-2 font-mono font-bold">{r.recommendation_rank ? `#${r.recommendation_rank}` : '—'}</td>
                          <td className="px-3 py-2 font-medium">{r.name}</td>
                          <td className="px-3 py-2 font-mono">{formatETA(r.eta_minutes)} ({r.distance_km.toFixed(1)} km)</td>
                          <td className="px-3 py-2">{r.trauma_level}</td>
                          <td className="px-3 py-2 font-mono">{r.icu_available} / {r.available_beds}</td>
                          <td className="px-3 py-2 text-[var(--rn-muted)] max-w-[240px]">{r.recommendation_reason}</td>
                          <td className="px-3 py-2 text-right">
                            {r.is_eligible ? (
                              <button
                                onClick={() => handlePreAlert(r)}
                                className="rounded-lg bg-emerald-600/20 border border-emerald-500/40 px-2 py-1 text-[10px] font-semibold text-emerald-300 hover:bg-emerald-600 hover:text-white"
                              >
                                {r.recommendation_rank === 1 ? 'Send Pre-Alert' : 'Override & Alert'}
                              </button>
                            ) : (
                              <span className="text-[10px] text-red-400">Ineligible</span>
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}

              {/* Nearby Unverified Real-World Facilities (OpenStreetMap Overpass) */}
              {nearbyUnverified.length > 0 && (
                <div className="overflow-x-auto rounded-xl border border-amber-500/30">
                  <div className="bg-amber-500/10 px-3 py-1.5 text-[10px] font-semibold text-amber-300 border-b border-amber-500/30">
                    Nearby Facilities Discovered via OpenStreetMap (Location Only — Capabilities Unknown / Unverified)
                  </div>
                  <table className="w-full text-[11px]">
                    <thead className="bg-[var(--rn-surface)] border-b text-left text-[var(--rn-muted)]">
                      <tr>
                        <th className="px-3 py-2">Facility Name</th>
                        <th className="px-3 py-2">Address / Coords</th>
                        <th className="px-3 py-2">Distance / Approx. ETA</th>
                        <th className="px-3 py-2">Trauma / ICU / Beds</th>
                        <th className="px-3 py-2">ED Readiness</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y">
                      {nearbyUnverified.map((f) => (
                        <tr key={f.facility_id}>
                          <td className="px-3 py-2 font-medium">{f.name}</td>
                          <td className="px-3 py-2 text-[var(--rn-muted)] max-w-[220px]">
                            <div>{f.address}</div>
                            <div className="font-mono text-[10px]">{f.latitude.toFixed(5)}, {f.longitude.toFixed(5)}</div>
                          </td>
                          <td className="px-3 py-2 font-mono">{f.distance_km.toFixed(1)} km · ~{formatETA(f.eta_minutes)}</td>
                          <td className="px-3 py-2 text-amber-300">{f.trauma_level}</td>
                          <td className="px-3 py-2 text-amber-300">{f.ed_status}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}

              {/* Reference-only distant Chennai demo hospitals */}
              {recommendations.length === 0 && distantDemoHospitals.length > 0 && (
                <div className="rounded-xl border p-3 text-[11px] text-[var(--rn-muted)]">
                  <div className="font-semibold mb-1">Distant Synthetic Chennai Demo Hospitals (Excluded — Not Recommended)</div>
                  <div className="flex flex-wrap gap-2">
                    {distantDemoHospitals.slice(0, 3).map((d) => (
                      <span key={d.hospital_id} className="rounded border px-2 py-0.5 text-[10px]">
                        {d.name} — {d.distance_km.toFixed(0)} km (~{formatETA(d.eta_minutes)})
                      </span>
                    ))}
                  </div>
                </div>
              )}
            </div>

            {/* 9. Incident Timeline */}
            <div className="rounded-xl border bg-[var(--rn-bg)] p-3.5">
              <div className="font-semibold mb-2 flex items-center gap-1.5">
                <Clock className="h-3.5 w-3.5 text-cyan-400" /> 9. Incident Timeline
              </div>
              <div className="space-y-2 max-h-40 overflow-y-auto">
                {(detail.timeline || []).map((t: any) => (
                  <div key={t.id} className="border-l-2 border-blue-500/50 pl-2.5 flex flex-col">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-medium capitalize">{(t.to_status || '').replace(/_/g, ' ')}</span>
                      <span className="text-[10px] text-[var(--rn-muted)]">{formatIST(t.created_at)}</span>
                    </div>
                    <div className="text-[10px] text-[var(--rn-muted)]">{t.note}</div>
                  </div>
                ))}
                {(!detail.timeline || detail.timeline.length === 0) && (
                  <div className="text-[var(--rn-muted)] text-[11px]">Historical seeded incident — basic timestamps recorded.</div>
                )}
              </div>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
};
