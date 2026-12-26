import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { AlertTriangle, ChevronDown } from 'lucide-react';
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

const WORKFLOW = [
  'Available',
  'Assigned',
  'En Route',
  'Reached Accident Location',
  'Patient Picked Up',
  'En Route to Hospital',
  'Reached Hospital',
  'Completed',
];

export const AmbulancesPage: React.FC = () => {
  const [ambulances, setAmbulances] = useState<Ambulance[]>([]);
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [selectedIncidentId, setSelectedIncidentId] = useState<string | null>(null);
  const [fleetExpanded, setFleetExpanded] = useState(false);
  const [assigning, setAssigning] = useState(false);
  const { addToast } = useAppStore();

  const load = useCallback(async () => {
    try {
      const [aRes, iRes] = await Promise.all([
        api.get('/ambulances'),
        api.get('/incidents?active_only=true&limit=25'),
      ]);
      const items: Ambulance[] = aRes.data.items || [];
      const incItems: Incident[] = (iRes.data.items || []).filter(
        (i: Incident) => i.has_valid_location !== false && i.latitude !== null && i.longitude !== null
      );
      setAmbulances(items);
      setIncidents(incItems);
      setSelectedIncidentId((prev) => {
        if (prev && incItems.some((i) => i.id === prev)) return prev;
        return incItems.find((i) => !i.assigned_ambulance_id)?.id || incItems[0]?.id || null;
      });
    } catch (err: any) {
      addToast('Failed to load ambulances', err.message, 'error');
    }
  }, [addToast]);

  useEffect(() => {
    load();
  }, [load]);

  const targetIncident = useMemo(
    () => incidents.find((i) => i.id === selectedIncidentId) || incidents[0] || null,
    [incidents, selectedIncidentId]
  );

  // Only eligible (Available & unassigned) demo ambulances ranked nearest-first to the target incident.
  const eligibleCandidates = useMemo(
    () => getEligibleAmbulances(ambulances, targetIncident),
    [ambulances, targetIncident]
  );

  const nearestEligible = eligibleCandidates[0] || null;

  // Never auto-select an already assigned ambulance.
  useEffect(() => {
    if (!selectedId) {
      if (nearestEligible) setSelectedId(nearestEligible.ambulance.id);
      return;
    }
    const current = ambulances.find((a) => a.id === selectedId);
    if (!current || !isAmbulanceEligible(current)) {
      if (nearestEligible && !fleetExpanded) {
        setSelectedId(nearestEligible.ambulance.id);
      }
    }
  }, [selectedId, ambulances, nearestEligible, fleetExpanded]);

  const driverAmb = ambulances.find((a) => a.id === selectedId) || nearestEligible?.ambulance || null;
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

  const isCrossRegion = driverDistanceKm != null && driverDistanceKm > DEMO_AMBULANCE_RADIUS_KM;
  const incidentAlreadyAssigned = !!targetIncident?.assigned_ambulance_id;
  const canAssign =
    !!targetIncident &&
    !!driverAmb &&
    driverEligible &&
    !incidentAlreadyAssigned &&
    !isCrossRegion &&
    !assigning;

  // Only draw a simulated route when the unit is actively assigned to the target incident and within local range.
  const mapRoute = useMemo<[number, number][] | undefined>(() => {
    if (!driverAmb || !targetIncident) return undefined;
    if (driverAmb.active_incident_id !== targetIncident.id) return undefined;
    if (isCrossRegion) return undefined;
    return driverAmb.route_coords;
  }, [driverAmb, targetIncident, isCrossRegion]);

  // Avoid placing distant Chennai units on the same zoomed view as a Salem incident.
  const mapAmbulances = useMemo(() => {
    if (!driverAmb) return [];
    if (isCrossRegion) return [];
    return [driverAmb];
  }, [driverAmb, isCrossRegion]);

  const handleSimulateAssign = async () => {
    if (!canAssign || !targetIncident || !driverAmb) {
      return;
    }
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
      await load();
    } catch (err: any) {
      addToast('Assignment failed', err.message, 'error');
    } finally {
      setAssigning(false);
    }
  };

  const handleAdvanceStatus = async (amb: Ambulance, nextStatus: string) => {
    try {
      await api.patch(`/ambulances/${amb.id}/status`, { status: nextStatus });
      addToast('Status Updated (DEMO)', `${amb.vehicle_code} → ${nextStatus}`, 'success');
      await load();
    } catch (err: any) {
      addToast('Update failed', err.message, 'error');
    }
  };

  const handleStepMove = async (amb: Ambulance) => {
    if (!amb.route_coords || amb.route_coords.length < 2) return;
    const mid = amb.route_coords[Math.floor(amb.route_coords.length / 2)];
    try {
      await api.patch(`/ambulances/${amb.id}/location`, { latitude: mid[0], longitude: mid[1] });
      addToast('Demo GPS Moved', amb.vehicle_code, 'info');
      await load();
    } catch (err: any) {
      addToast('Move failed', err.message, 'error');
    }
  };

  const disableReason = !targetIncident
    ? 'No active incident with valid GPS.'
    : incidentAlreadyAssigned
      ? 'This incident already has an assigned demo ambulance.'
      : !driverAmb
        ? 'No eligible available demo ambulance.'
        : !driverEligible
          ? `${driverAmb.vehicle_code} is already ${driverAmb.status.toLowerCase()} and cannot be reassigned.`
          : isCrossRegion
            ? `No local demo ambulance within ${DEMO_AMBULANCE_RADIUS_KM} km (nearest Chennai demo unit is ${driverDistanceKm?.toFixed(0)} km away).`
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
            <div className="text-xs text-[#475569]">Simulated dispatch only</div>
          </div>
        </div>

        {incidents.length > 0 && (
          <select
            value={targetIncident?.id || ''}
            onChange={(e) => {
              const nextId = e.target.value;
              setSelectedIncidentId(nextId);
              const nextInc = incidents.find((i) => i.id === nextId);
              const ranked = getEligibleAmbulances(ambulances, nextInc);
              if (ranked[0]) setSelectedId(ranked[0].ambulance.id);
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

      {/* Main Split: Left Light Map | Right Demo Ambulance Illustration & CTA */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-center">
        <div className="lg:col-span-8">
          <EmergencyMap
            incidents={targetIncident ? [targetIncident] : []}
            hospitals={[]}
            ambulances={mapAmbulances}
            selectedIncidentId={targetIncident?.id}
            height="390px"
            zoomOverride={isCrossRegion ? 12 : 11}
            showDemoMarkers={!isCrossRegion}
            routeOverride={mapRoute}
          />
        </div>

        <div className="lg:col-span-4 flex flex-col items-center text-center space-y-4">
          <div>
            <div className="text-sm font-semibold text-[#475569]">
              {driverEligible && !isCrossRegion ? 'Nearest available demo ambulance' : 'Demo ambulance'}
            </div>
            <div className="text-3xl font-extrabold text-[#0B1835] mt-1 font-mono">
              {driverAmb?.vehicle_code || 'None'}
            </div>
            {driverAmb && (
              <div className="text-xs text-[#475569] mt-1">
                {driverAmb.status} • {driverAmb.station_name}
                {driverDistanceKm != null && (
                  <span className={isCrossRegion ? ' text-[#FF7300] font-semibold' : ''}>
                    {' '}• {driverDistanceKm.toFixed(isCrossRegion ? 0 : 1)} km
                  </span>
                )}
              </div>
            )}
          </div>

          {/* Crisp Vector Ambulance Illustration */}
          <svg viewBox="0 0 220 120" className="w-52 h-28" xmlns="http://www.w3.org/2000/svg">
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

          {disableReason && (
            <div className="w-full rounded-xl border border-[#FF7300]/30 bg-[#FFF0E5] px-3 py-2 text-left text-[11px] text-[#0B1835] flex items-start gap-2">
              <AlertTriangle className="h-4 w-4 text-[#FF7300] shrink-0 mt-0.5" />
              <span>{disableReason}</span>
            </div>
          )}

          <button
            disabled={!canAssign}
            onClick={handleSimulateAssign}
            className="w-full rounded-xl bg-[#081B3D] hover:bg-[#0B2450] py-3.5 px-6 text-sm font-bold text-white transition-colors disabled:opacity-45 disabled:cursor-not-allowed"
          >
            {assigning ? 'Simulating...' : 'Simulate assignment'}
          </button>

          {!driverEligible && nearestEligible && (
            <button
              onClick={() => setSelectedId(nearestEligible.ambulance.id)}
              className="text-xs font-bold text-[#FF7300] hover:underline"
            >
              Select nearest available ({nearestEligible.ambulance.vehicle_code})
            </button>
          )}

          <p className="text-[11px] text-[#64748B]">
            Synthetic Chennai demo vehicles only ({eligibleCandidates.length} available) — never dispatches real ambulances.
          </p>
        </div>
      </div>

      {/* Expandable Fleet Table & 8-Stage Driver Workflow */}
      <div className="rounded-2xl border border-[#E2E8F0] bg-white overflow-hidden">
        <button
          onClick={() => setFleetExpanded((v) => !v)}
          className="w-full px-5 py-3.5 flex items-center justify-between text-sm font-bold text-[#0B1835] hover:bg-[#F5F7FA]"
        >
          <span>Demo fleet ({ambulances.length}) &amp; 8-stage driver workflow</span>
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
                    <th className="pb-2">Driver</th>
                    <th className="pb-2">Status</th>
                    <th className="pb-2">Incident</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#E2E8F0]">
                  {ambulances.map((a) => {
                    const eligible = isAmbulanceEligible(a);
                    return (
                      <tr
                        key={a.id}
                        onClick={() => setSelectedId(a.id)}
                        className={`cursor-pointer hover:bg-[#F5F7FA] ${selectedId === a.id ? 'bg-[#FFF0E5]/60' : ''}`}
                      >
                        <td className="py-2 font-mono font-bold text-[#0B1835]">{a.vehicle_code}</td>
                        <td className="py-2 text-[#475569]">{a.ambulance_type}</td>
                        <td className="py-2 text-[#0B1835]">{a.driver_name}</td>
                        <td className={`py-2 font-semibold ${eligible ? 'text-[#009D83]' : 'text-[#FF7300]'}`}>
                          {a.status}
                        </td>
                        <td className="py-2 font-mono text-[#FF7300]">{a.active_incident_code || '—'}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>

            {driverAmb && (
              <div className="lg:col-span-4 space-y-2">
                <div className="font-bold text-[#0B1835]">{driverAmb.vehicle_code} workflow (Demo)</div>
                {driverAmb.route_coords && driverAmb.route_coords.length > 1 && !isCrossRegion && (
                  <button
                    onClick={() => handleStepMove(driverAmb)}
                    className="w-full rounded-lg bg-[#FF7300] py-2 font-bold text-white"
                  >
                    Simulate GPS step
                  </button>
                )}
                <div className="grid gap-1">
                  {WORKFLOW.map((stage) => (
                    <button
                      key={stage}
                      onClick={() => handleAdvanceStatus(driverAmb, stage)}
                      className={`rounded-lg border px-3 py-1.5 text-left font-medium ${
                        driverAmb.status === stage
                          ? 'border-[#081B3D] bg-[#081B3D] text-white'
                          : 'border-[#E2E8F0] bg-[#F5F7FA] text-[#475569] hover:text-[#0B1835]'
                      }`}
                    >
                      {stage}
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
