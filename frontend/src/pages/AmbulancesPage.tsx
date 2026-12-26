import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { AlertTriangle, ChevronDown, Pause, Play, PlusCircle } from 'lucide-react';
import { EmergencyMap } from '@/components/EmergencyMap';
import { api, formatETA } from '@/services/api';
import { useAppStore } from '@/store/useAppStore';
import {
  DEMO_AMBULANCE_RADIUS_KM,
  getEligibleAmbulances,
  haversineKm,
  isAmbulanceEligible,
} from '@/utils/dispatch';
import type { Ambulance, Incident } from '@/types';

const LIFECYCLE: { label: string; backendStatus: string }[] = [
  { label: 'Available', backendStatus: 'Available' },
  { label: 'Assigned', backendStatus: 'Assigned' },
  { label: 'En route', backendStatus: 'En Route' },
  { label: 'Arrived', backendStatus: 'Reached Accident Location' },
  { label: 'Patient onboard', backendStatus: 'Patient Picked Up' },
  { label: 'Hospital transfer', backendStatus: 'En Route to Hospital' },
  { label: 'Completed', backendStatus: 'Completed' },
];

export const AmbulancesPage: React.FC = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  const { addToast, selectedIncidentId: storedIncidentId, setSelectedIncidentId: setStoredIncidentId } = useAppStore();
  const [ambulances, setAmbulances] = useState<Ambulance[]>([]);
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [selectedAmbId, setSelectedAmbId] = useState<string | null>(null);
  const [selectedIncidentId, setSelectedIncidentId] = useState<string | null>(null);
  const [fleetExpanded, setFleetExpanded] = useState(false);
  const [assigning, setAssigning] = useState(false);
  const [initializing, setInitializing] = useState(false);
  const [playing, setPlaying] = useState(false);
  const [animatedAmbPosition, setAnimatedAmbPosition] = useState<{ id: string; position: [number, number] } | null>(null);
  const animTimerRef = useRef<number | null>(null);
  const animIdxRef = useRef<number>(0);

  const load = useCallback(async () => {
    try {
      const [aRes, iRes] = await Promise.all([
        api.get('/ambulances'),
        api.get('/incidents?active_only=true&limit=50'),
      ]);
      const items: Ambulance[] = aRes.data.items || [];
      const incItems: Incident[] = (iRes.data.items || []).filter(
        (i: Incident) => i.has_valid_location !== false && i.latitude !== null && i.longitude !== null
      );
      setAmbulances(items);
      setIncidents(incItems);

      const qId = searchParams.get('id');
      setSelectedIncidentId((prev) => {
        if (qId && incItems.some((i) => i.id === qId)) return qId;
        if (prev && incItems.some((i) => i.id === prev)) return prev;
        if (storedIncidentId && incItems.some((i) => i.id === storedIncidentId)) return storedIncidentId;
        const firstLive = incItems.find(
          (i) =>
            (i.transmission_method || '').toLowerCase().includes('android') ||
            (i.transmission_method || '').toLowerCase().includes('p2p') ||
            i.corridor === 'Android Field Demo'
        );
        return firstLive?.id || incItems[0]?.id || null;
      });
    } catch (err: any) {
      addToast('Failed to load ambulances', err.message, 'error');
    }
  }, [addToast, searchParams, storedIncidentId]);

  useEffect(() => {
    load();
  }, [load]);

  const stopAnimation = useCallback(() => {
    if (animTimerRef.current != null) {
      window.clearInterval(animTimerRef.current);
      animTimerRef.current = null;
    }
    setPlaying(false);
    setAnimatedAmbPosition(null);
  }, []);

  useEffect(() => stopAnimation, [stopAnimation]);

  const targetIncident = useMemo(
    () => incidents.find((i) => i.id === selectedIncidentId) || incidents[0] || null,
    [incidents, selectedIncidentId]
  );

  // Sync selected incident ID into URL & store so Sidebar navigation preserves it.
  useEffect(() => {
    if (targetIncident?.id) {
      if (storedIncidentId !== targetIncident.id) setStoredIncidentId(targetIncident.id);
      if (searchParams.get('id') !== targetIncident.id) {
        setSearchParams({ id: targetIncident.id }, { replace: true });
      }
    }
  }, [targetIncident?.id, storedIncidentId, setStoredIncidentId, searchParams, setSearchParams]);

  // All local demo ambulances (available OR busy) within 60 km of the selected incident.
  const localFleet = useMemo(() => {
    if (!targetIncident || targetIncident.latitude == null || targetIncident.longitude == null) {
      return [];
    }
    return ambulances
      .map((amb) => ({
        amb,
        distanceKm: haversineKm(
          targetIncident.latitude as number,
          targetIncident.longitude as number,
          amb.latitude,
          amb.longitude
        ),
      }))
      .filter((x) => x.distanceKm <= DEMO_AMBULANCE_RADIUS_KM)
      .sort((a, b) => a.distanceKm - b.distanceKm)
      .map((x) => x.amb);
  }, [ambulances, targetIncident]);

  const eligibleLocalCandidates = useMemo(
    () => getEligibleAmbulances(localFleet, targetIncident),
    [localFleet, targetIncident]
  );

  const nearestEligible = eligibleLocalCandidates[0] || null;
  const assignedForTarget = useMemo(
    () => (targetIncident?.assigned_ambulance_id ? ambulances.find((a) => a.id === targetIncident.assigned_ambulance_id) || null : null),
    [ambulances, targetIncident]
  );

  // Auto-select nearest eligible local unit (or assigned unit if inspecting an already-dispatched incident).
  useEffect(() => {
    if (selectedAmbId && localFleet.some((a) => a.id === selectedAmbId)) {
      return;
    }
    if (nearestEligible) {
      setSelectedAmbId(nearestEligible.ambulance.id);
    } else if (assignedForTarget) {
      setSelectedAmbId(assignedForTarget.id);
    } else if (localFleet[0]) {
      setSelectedAmbId(localFleet[0].id);
    } else {
      setSelectedAmbId(null);
    }
  }, [selectedAmbId, localFleet, nearestEligible, assignedForTarget]);

  const driverAmb = ambulances.find((a) => a.id === selectedAmbId) || null;
  const driverEligible = driverAmb ? isAmbulanceEligible(driverAmb) : false;

  const driverDistanceKm = useMemo(() => {
    if (!driverAmb || !targetIncident || targetIncident.latitude == null || targetIncident.longitude == null) {
      return null;
    }
    return haversineKm(
      targetIncident.latitude,
      targetIncident.longitude,
      driverAmb.latitude,
      driverAmb.longitude
    );
  }, [driverAmb, targetIncident]);

  const isLocal = driverDistanceKm != null && driverDistanceKm <= DEMO_AMBULANCE_RADIUS_KM;
  const noLocalFleetExists = !!targetIncident && localFleet.length === 0;
  const allLocalBusy = !!targetIncident && localFleet.length > 0 && eligibleLocalCandidates.length === 0;
  const incidentAlreadyAssigned = !!targetIncident?.assigned_ambulance_id;

  const canAssign =
    !!targetIncident &&
    !!driverAmb &&
    driverEligible &&
    isLocal &&
    !incidentAlreadyAssigned &&
    !assigning;

  // Show simulated route only for the actively assigned local vehicle on the selected incident.
  const activeRouteAmb = assignedForTarget && localFleet.some((a) => a.id === assignedForTarget.id)
    ? assignedForTarget
    : driverAmb && driverAmb.active_incident_id === targetIncident?.id && isLocal
      ? driverAmb
      : null;

  const mapRoute = activeRouteAmb?.route_coords && activeRouteAmb.route_coords.length > 1
    ? activeRouteAmb.route_coords
    : undefined;

  const handleInitLocalFleet = async () => {
    if (!targetIncident || targetIncident.latitude == null || targetIncident.longitude == null) return;
    setInitializing(true);
    try {
      const { data } = await api.post('/ambulances/init-local-demo-fleet', {
        latitude: targetIncident.latitude,
        longitude: targetIncident.longitude,
        region_label: targetIncident.location_name.replace(/^Android Live GPS.*/i, 'Local Area'),
        count: 4,
      });
      addToast(
        data.created ? 'Local Demo Fleet Initialised' : 'Local Demo Fleet Reused',
        data.message,
        'success'
      );
      setSelectedAmbId(null);
      await load();
    } catch (err: any) {
      addToast('Initialisation failed', err.message, 'error');
    } finally {
      setInitializing(false);
    }
  };

  const handleSimulateAssign = async () => {
    if (!canAssign || !targetIncident || !driverAmb) return;
    setAssigning(true);
    try {
      const { data } = await api.post('/ambulances/assign', {
        incident_id: targetIncident.id,
        ambulance_id: driverAmb.id,
      });
      addToast(
        'Demo Assignment Simulated',
        `${data.ambulance.vehicle_code} → ${targetIncident.incident_code} (~${formatETA(data.eta_minutes)})`,
        data.distance_warning ? 'warning' : 'success'
      );
      setSelectedAmbId(data.ambulance.id);
      await load();
    } catch (err: any) {
      addToast('Assignment failed', err.message, 'error');
    } finally {
      setAssigning(false);
    }
  };

  const handleAdvanceStatus = async (amb: Ambulance, nextStatus: string) => {
    stopAnimation();
    try {
      await api.patch(`/ambulances/${amb.id}/status`, { status: nextStatus });
      addToast('Status Updated (DEMO)', `${amb.vehicle_code} → ${nextStatus}`, 'success');
      await load();
    } catch (err: any) {
      addToast('Update failed', err.message, 'error');
    }
  };

  const handleTogglePlayRoute = () => {
    if (playing) {
      stopAnimation();
      return;
    }
    if (!activeRouteAmb || !activeRouteAmb.route_coords || activeRouteAmb.route_coords.length < 2) return;
    const coords = activeRouteAmb.route_coords;
    animIdxRef.current = 0;
    setPlaying(true);
    setAnimatedAmbPosition({ id: activeRouteAmb.id, position: coords[0] });

    animTimerRef.current = window.setInterval(async () => {
      animIdxRef.current += 1;
      if (animIdxRef.current >= coords.length) {
        const last = coords[coords.length - 1];
        stopAnimation();
        try {
          await api.patch(`/ambulances/${activeRouteAmb.id}/location`, {
            latitude: last[0],
            longitude: last[1],
          });
          await load();
        } catch {
          // ignore simulation end sync error
        }
        return;
      }
      setAnimatedAmbPosition({ id: activeRouteAmb.id, position: coords[animIdxRef.current] });
    }, 450);
  };

  const disableReason = !targetIncident
    ? 'No active incident with valid GPS.'
    : incidentAlreadyAssigned
      ? `Incident already assigned to ${assignedForTarget?.vehicle_code || 'a demo ambulance'}.`
      : noLocalFleetExists
        ? `No simulated demo ambulances exist within ${DEMO_AMBULANCE_RADIUS_KM} km of this incident.`
        : allLocalBusy
          ? `All ${localFleet.length} local demo ambulances are currently busy. Complete an active ride to free a unit.`
          : !driverAmb
            ? 'Select an available local demo ambulance.'
            : !driverEligible
              ? `${driverAmb.vehicle_code} is already ${driverAmb.status.toLowerCase()} and cannot be reassigned.`
              : null;

  return (
    <div className="space-y-5 max-w-6xl">
      {/* Header matching Reference #5 */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex flex-wrap items-center gap-4">
          <h1 className="text-2xl lg:text-3xl font-extrabold tracking-tight text-[#0B1835]">
            Ambulance coordination
          </h1>
          <div className="border-l border-[#CBD5E1] pl-4 leading-tight">
            <div className="text-xs font-extrabold text-[#FF7300] uppercase tracking-wider">DEMO MODE</div>
            <div className="text-xs text-[#475569]">Simulated ambulance fleet</div>
          </div>
        </div>

        {incidents.length > 0 && (
          <select
            value={targetIncident?.id || ''}
            onChange={(e) => {
              stopAnimation();
              const nextId = e.target.value;
              setSelectedIncidentId(nextId);
              setStoredIncidentId(nextId);
              setSearchParams({ id: nextId }, { replace: true });
              setSelectedAmbId(null);
            }}
            aria-label="Target incident"
            className="rounded-lg border border-[#CBD5E1] bg-white px-3 py-2 text-xs font-semibold text-[#0B1835]"
          >
            {incidents.map((inc) => (
              <option key={inc.id} value={inc.id}>
                {inc.incident_code} • {inc.location_name}{inc.assigned_ambulance_id ? ' (assigned)' : ''}
              </option>
            ))}
          </select>
        )}
      </div>

      {/* Main Split: Left Light Map centered on selected incident + local fleet | Right Recommendation & Actions */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-center">
        <div className="lg:col-span-8">
          <EmergencyMap
            incidents={targetIncident ? [targetIncident] : []}
            hospitals={[]}
            ambulances={localFleet}
            selectedIncidentId={targetIncident?.id}
            selectedAmbulanceId={selectedAmbId}
            onSelectAmbulance={(a) => setSelectedAmbId(a.id)}
            height="410px"
            zoomOverride={13}
            showDemoMarkers={true}
            routeOverride={mapRoute}
            routeIsApproximate={true}
            animatedAmbPosition={animatedAmbPosition}
            fitToNearby={true}
          />
        </div>

        <div className="lg:col-span-4 flex flex-col items-center text-center space-y-4">
          <div>
            <div className="text-sm font-semibold text-[#475569]">
              {driverAmb && driverEligible && isLocal
                ? 'Nearest available demo unit'
                : incidentAlreadyAssigned
                  ? 'Assigned demo unit'
                  : 'Local demo fleet'}
            </div>
            <div className="text-3xl font-extrabold text-[#0B1835] mt-1 font-mono">
              {driverAmb?.vehicle_code || (noLocalFleetExists ? 'Not initialised' : '—')}
            </div>
            {driverAmb && (
              <div className="text-xs text-[#475569] mt-1">
                {driverAmb.status} • {driverAmb.ambulance_type}
                {driverDistanceKm != null && ` • ${driverDistanceKm.toFixed(1)} km`}
              </div>
            )}
            {driverAmb?.eta_minutes != null && (
              <div className="text-xs font-semibold text-[#FF7300] mt-0.5">
                ETA ~{formatETA(driverAmb.eta_minutes)} approx. (simulated)
              </div>
            )}
          </div>

          {/* Crisp Vector Ambulance Illustration */}
          <svg viewBox="0 0 220 120" className="w-48 h-24" xmlns="http://www.w3.org/2000/svg">
            <rect x="114" y="14" width="16" height="10" rx="4" fill="#FF7300" />
            <line x1="122" y1="4" x2="122" y2="10" stroke="#FF7300" strokeWidth="3" strokeLinecap="round" />
            <line x1="108" y1="8" x2="112" y2="13" stroke="#FF7300" strokeWidth="3" strokeLinecap="round" />
            <line x1="136" y1="8" x2="132" y2="13" stroke="#FF7300" strokeWidth="3" strokeLinecap="round" />
            <path d="M22 30 H128 L156 58 H186 Q198 58 198 70 V92 H22 Z" fill="#FFFFFF" stroke="#081B3D" strokeWidth="4.5" strokeLinejoin="round" />
            <path d="M132 40 L152 60 H176 V58 H155 L138 40 Z" fill="#081B3D" opacity="0.18" />
            <path d="M132 38 H150 L166 58 H132 Z" fill="#E6ECF5" stroke="#081B3D" strokeWidth="3.5" strokeLinejoin="round" />
            <rect x="64" y="42" width="14" height="34" rx="2" fill="#FF7300" />
            <rect x="54" y="52" width="34" height="14" rx="2" fill="#FF7300" />
            <circle cx="62" cy="94" r="15" fill="#FFFFFF" stroke="#081B3D" strokeWidth="6" />
            <circle cx="62" cy="94" r="5" fill="#081B3D" />
            <circle cx="164" cy="94" r="15" fill="#FFFFFF" stroke="#081B3D" strokeWidth="6" />
            <circle cx="164" cy="94" r="5" fill="#081B3D" />
            <line x1="25" y1="82" x2="44" y2="82" stroke="#081B3D" strokeWidth="3" />
            <line x1="82" y1="82" x2="144" y2="82" stroke="#081B3D" strokeWidth="3" />
          </svg>

          {disableReason && !noLocalFleetExists && (
            <div className="w-full rounded-xl border border-[#FF7300]/30 bg-[#FFF0E5] px-3 py-2 text-left text-[11px] text-[#0B1835] flex items-start gap-2">
              <AlertTriangle className="h-4 w-4 text-[#FF7300] shrink-0 mt-0.5" />
              <span>{disableReason}</span>
            </div>
          )}

          {noLocalFleetExists ? (
            <button
              disabled={initializing}
              onClick={handleInitLocalFleet}
              className="w-full inline-flex items-center justify-center gap-2 rounded-xl bg-[#FF7300] hover:bg-[#e56700] py-3.5 px-6 text-sm font-bold text-white transition-colors disabled:opacity-50"
            >
              <PlusCircle className="h-4 w-4" />
              {initializing ? 'Initialising...' : 'Initialise Local Demo Fleet'}
            </button>
          ) : (
            <div className="w-full space-y-2">
              <button
                disabled={!canAssign}
                onClick={handleSimulateAssign}
                className="w-full rounded-xl bg-[#081B3D] hover:bg-[#0B2450] py-3.5 px-6 text-sm font-bold text-white transition-colors disabled:opacity-45 disabled:cursor-not-allowed"
              >
                {assigning ? 'Simulating...' : 'Simulate assignment'}
              </button>

              {mapRoute && activeRouteAmb && (
                <button
                  onClick={handleTogglePlayRoute}
                  className="w-full inline-flex items-center justify-center gap-2 rounded-xl border border-[#FF7300] py-2.5 px-4 text-xs font-bold text-[#FF7300] hover:bg-[#FFF0E5]"
                >
                  {playing ? <Pause className="h-3.5 w-3.5" /> : <Play className="h-3.5 w-3.5" />}
                  {playing ? 'Pause simulated movement' : 'Animate simulated route'}
                </button>
              )}
            </div>
          )}

          {!driverEligible && nearestEligible && (
            <button
              onClick={() => setSelectedAmbId(nearestEligible.ambulance.id)}
              className="text-xs font-bold text-[#FF7300] hover:underline"
            >
              Select nearest available ({nearestEligible.ambulance.vehicle_code})
            </button>
          )}

          <p className="text-[11px] text-[#64748B]">
            DEMO MODE — Simulated ambulance fleet ({eligibleLocalCandidates.length}/{localFleet.length} local available). Never contacts real emergency services.
          </p>
        </div>
      </div>

      {/* Expandable Local Fleet Table & 7-Stage Lifecycle Controls */}
      <div className="rounded-2xl border border-[#E2E8F0] bg-white overflow-hidden">
        <button
          onClick={() => setFleetExpanded((v) => !v)}
          className="w-full px-5 py-3.5 flex items-center justify-between text-sm font-bold text-[#0B1835] hover:bg-[#F5F7FA]"
        >
          <span>Local demo fleet ({localFleet.length}) &amp; lifecycle controls</span>
          <ChevronDown className={`h-4 w-4 text-[#475569] transition-transform ${fleetExpanded ? 'rotate-180' : ''}`} />
        </button>

        {fleetExpanded && (
          <div className="border-t border-[#E2E8F0] p-5 grid lg:grid-cols-12 gap-5 text-xs">
            <div className="lg:col-span-8 overflow-x-auto">
              <table className="w-full">
                <thead>
                  <tr className="border-b border-[#E2E8F0] text-left text-[11px] font-bold uppercase text-[#475569]">
                    <th className="pb-2">Unit</th>
                    <th className="pb-2">Type</th>
                    <th className="pb-2">Station (DEMO)</th>
                    <th className="pb-2">Distance</th>
                    <th className="pb-2">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]">
                  {localFleet.map((a) => {
                    const eligible = isAmbulanceEligible(a);
                    const dist = targetIncident && targetIncident.latitude != null && targetIncident.longitude != null
                      ? haversineKm(targetIncident.latitude, targetIncident.longitude, a.latitude, a.longitude)
                      : null;
                    return (
                      <tr
                        key={a.id}
                        onClick={() => setSelectedAmbId(a.id)}
                        className={`cursor-pointer hover:bg-[#F5F7FA] ${selectedAmbId === a.id ? 'bg-[#FFF0E5]/60' : ''}`}
                      >
                        <td className="py-2 font-mono font-bold text-[#0B1835]">{a.vehicle_code}</td>
                        <td className="py-2 text-[#475569]">{a.ambulance_type}</td>
                        <td className="py-2 text-[#475569]">{a.station_name}</td>
                        <td className="py-2 font-mono text-[#0B1835]">{dist != null ? `${dist.toFixed(1)} km` : '—'}</td>
                        <td className={`py-2 font-semibold ${eligible ? 'text-[#009D83]' : 'text-[#FF7300]'}`}>
                          {a.status}
                        </td>
                      </tr>
                    );
                  })}
                  {localFleet.length === 0 && (
                    <tr>
                      <td colSpan={5} className="py-6 text-center text-[#64748B]">
                        No local demo units initialised yet for this region.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>

            {driverAmb && (
              <div className="lg:col-span-4 space-y-2">
                <div className="font-bold text-[#0B1835]">{driverAmb.vehicle_code} lifecycle (Demo)</div>
                <div className="grid gap-1">
                  {LIFECYCLE.map(({ label, backendStatus }) => (
                    <button
                      key={backendStatus}
                      onClick={() => handleAdvanceStatus(driverAmb, backendStatus)}
                      className={`rounded-lg border px-3 py-1.5 text-left font-medium ${
                        driverAmb.status === backendStatus
                          ? 'border-[#081B3D] bg-[#081B3D] text-white'
                          : 'border-[#E2E8F0] bg-[#F5F7FA] text-[#475569] hover:text-[#0B1835]'
                      }`}
                    >
                      {label}
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
};
