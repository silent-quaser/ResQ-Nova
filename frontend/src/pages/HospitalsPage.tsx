import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { CheckCircle2, ChevronDown, XCircle } from 'lucide-react';
import { EmergencyMap } from '@/components/EmergencyMap';
import { api, formatETA } from '@/services/api';
import { useAppStore } from '@/store/useAppStore';
import { CHENNAI_DEMO_CENTER } from '@/utils/dispatch';
import type { Hospital, HospitalRecommendation, Incident, NearbyUnverifiedFacility } from '@/types';

export const HospitalsPage: React.FC = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  const navigate = useNavigate();
  const { addToast, selectedIncidentId: storedIncidentId, setSelectedIncidentId } = useAppStore();
  const [hospitals, setHospitals] = useState<Hospital[]>([]);
  const [requests, setRequests] = useState<any[]>([]);
  const [recs, setRecs] = useState<HospitalRecommendation[]>([]);
  const [nearby, setNearby] = useState<NearbyUnverifiedFacility[]>([]);
  const [activeIncident, setActiveIncident] = useState<Incident | null>(null);
  const [refCoords, setRefCoords] = useState<{ lat: number; lng: number; label: string } | null>(null);
  const [showAll, setShowAll] = useState(false);
  const [manageExpanded, setManageExpanded] = useState(false);
  const [demoMode, setDemoMode] = useState(false);
  const [editing, setEditing] = useState<Hospital | null>(null);

  const load = useCallback(async () => {
    try {
      const [hRes, rRes, incRes] = await Promise.all([
        api.get('/hospitals'),
        api.get('/hospitals/requests'),
        api.get('/incidents?limit=60'),
      ]);
      setHospitals(hRes.data.items || []);
      setRequests(rRes.data.items || []);

      const incItems: Incident[] = incRes.data.items || [];
      const qId = searchParams.get('id');
      const qLat = Number(searchParams.get('lat'));
      const qLng = Number(searchParams.get('lng'));
      const hasQueryLatLng =
        Number.isFinite(qLat) && Number.isFinite(qLng) && qLat !== 0 && qLng !== 0;

      // Priority: ?id= > stored selectedIncidentId > latest live Android incident with valid GPS.
      // Never silently substitute Chennai coordinates when an incident exists.
      let picked: Incident | null = null;
      if (qId) {
        picked = incItems.find((i) => i.id === qId) || null;
        if (!picked) {
          try {
            const detailRes = await api.get(`/incidents/${qId}`);
            picked = detailRes.data || null;
          } catch {
            picked = null;
          }
        }
      }
      if (!picked && storedIncidentId) {
        picked = incItems.find((i) => i.id === storedIncidentId) || null;
      }
      if (!picked && !hasQueryLatLng) {
        picked =
          incItems.find(
            (i) =>
              i.has_valid_location !== false &&
              i.latitude !== null &&
              i.longitude !== null &&
              ((i.transmission_method || '').toLowerCase().includes('android') ||
                (i.transmission_method || '').toLowerCase().includes('p2p') ||
                i.corridor === 'Android Field Demo')
          ) ||
          incItems.find((i) => i.has_valid_location !== false && i.latitude !== null && i.longitude !== null) ||
          null;
      }

      if (picked) {
        setActiveIncident(picked);
        if (picked.id !== storedIncidentId) setSelectedIncidentId(picked.id);
        if (!qId) setSearchParams({ id: picked.id }, { replace: true });
      } else {
        setActiveIncident(null);
      }

      if (picked && picked.has_valid_location !== false && picked.latitude !== null && picked.longitude !== null) {
        const lat = picked.latitude;
        const lng = picked.longitude;
        setRefCoords({ lat, lng, label: `${picked.incident_code} • ${picked.location_name}` });
        const recRes = await api.post('/hospitals/recommend', {
          latitude: lat,
          longitude: lng,
          severity: picked.severity || 'Severe',
        });
        setRecs(recRes.data.recommendations || []);
        setNearby(recRes.data.nearby_unverified_facilities || []);
      } else if (hasQueryLatLng) {
        setRefCoords({ lat: qLat, lng: qLng, label: `Near ${qLat.toFixed(4)}, ${qLng.toFixed(4)}` });
        const recRes = await api.post('/hospitals/recommend', {
          latitude: qLat,
          longitude: qLng,
          severity: 'Severe',
        });
        setRecs(recRes.data.recommendations || []);
        setNearby(recRes.data.nearby_unverified_facilities || []);
      } else {
        // Explicit no-incident state: do NOT silently pretend incident is in Chennai.
        setRefCoords(null);
        setRecs([]);
        setNearby([]);
      }
    } catch (err: any) {
      addToast('Failed to load hospitals', err.message, 'error');
    }
  }, [searchParams, storedIncidentId, setSelectedIncidentId, setSearchParams, addToast]);

  useEffect(() => {
    load();
  }, [load]);

  const handleDecision = async (reqId: string, action: 'accept' | 'decline') => {
    try {
      const payload =
        action === 'decline'
          ? { request_id: reqId, rejection_reason: 'ICU trauma bay occupied (Demo).' }
          : { request_id: reqId };
      const { data } = await api.post(`/hospitals/${action}`, payload);
      addToast(
        action === 'accept' ? 'Pre-Alert Accepted' : 'Pre-Alert Declined',
        action === 'accept' ? 'Dispatcher notified.' : `${data.alternatives?.eligible_count ?? 0} alternatives available.`,
        action === 'accept' ? 'success' : 'warning'
      );
      await load();
    } catch (err: any) {
      addToast('Action failed', err.message, 'error');
    }
  };

  const handleSaveCapacity = async (h: Hospital) => {
    try {
      await api.patch(`/hospitals/${h.id}/availability`, {
        ed_status: h.ed_status,
        available_beds: h.available_beds,
        icu_available: h.icu_available,
        trauma_team_ready: h.trauma_team_ready,
      });
      addToast('Capacity Updated (DEMO)', h.name, 'success');
      setEditing(null);
      await load();
    } catch (err: any) {
      addToast('Save failed', err.message, 'error');
    }
  };

  const pendingReqs = requests.filter((r) => r.status === 'pending');

  // Show real nearby OSM facilities when available; fictional Chennai demo capacity ONLY in Demo Mode.
  const hasOsmNearby = nearby.length > 0;
  const showingDemoView = demoMode || (!hasOsmNearby && recs.length > 0);
  const demoList = recs.length > 0
    ? recs.map((r) => ({
        id: r.hospital_id,
        name: r.name.replace(' (Demo)', ''),
        distance: `${r.distance_km.toFixed(1)} km`,
        meta: `${r.trauma_level} • DEMO DATA`,
      }))
    : hospitals.map((h) => ({
        id: h.id,
        name: h.name.replace(' (Demo)', ''),
        distance: 'Chennai',
        meta: `${h.trauma_level} • Beds ${h.available_beds}/${h.total_beds} • DEMO DATA`,
      }));
  const displayedFacilities = showingDemoView
    ? (showAll ? demoList : demoList.slice(0, 3))
    : (showAll ? nearby : nearby.slice(0, 3)).map((f) => ({
        id: f.facility_id,
        name: f.name,
        distance: `${f.distance_km.toFixed(1)} km`,
        meta: `${f.address} • Capabilities unverified`,
      }));
  const totalCount = showingDemoView ? demoList.length : nearby.length;

  return (
    <div className="space-y-5 max-w-6xl">
      {/* Header matching Reference #4 */}
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="text-2xl lg:text-3xl font-extrabold tracking-tight text-[#0B1835]">
            Nearby facilities
          </h1>
          <p className="text-sm text-[#475569] mt-0.5">
            {demoMode
              ? 'Chennai demo corridor (synthetic)'
              : refCoords?.label || 'No incident with GPS selected yet'}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-3">
          {activeIncident && (
            <button
              onClick={() => navigate(`/app/incidents?id=${encodeURIComponent(activeIncident.id)}`)}
              className="rounded-lg border border-[#E2E8F0] px-3 py-1.5 text-xs font-semibold text-[#0B1835] hover:bg-[#F5F7FA]"
            >
              Back to {activeIncident.incident_code}
            </button>
          )}
          <div className="inline-flex rounded-lg border border-[#E2E8F0] bg-[#F5F7FA] p-0.5 text-xs font-bold">
            <button
              onClick={() => { setDemoMode(false); setShowAll(false); }}
              className={`rounded-md px-3 py-1 transition-colors ${
                !demoMode ? 'bg-[#081B3D] text-white' : 'text-[#475569] hover:text-[#0B1835]'
              }`}
            >
              Live nearby
            </button>
            <button
              onClick={() => { setDemoMode(true); setShowAll(false); }}
              className={`rounded-md px-3 py-1 transition-colors ${
                demoMode ? 'bg-[#081B3D] text-white' : 'text-[#475569] hover:text-[#0B1835]'
              }`}
            >
              Demo mode
            </button>
          </div>
          <span className="text-xs font-semibold text-[#475569]">
            {showingDemoView ? 'Demo mode • Fictional Chennai capacity' : 'Locations only • Capabilities unverified'}
          </span>
        </div>
      </div>

      {/* Main Split: Left Light Map centered on selected incident | Right Nearest 3 List */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
        <div className="lg:col-span-7">
          <EmergencyMap
            incidents={demoMode ? [] : activeIncident ? [activeIncident] : []}
            hospitals={showingDemoView ? hospitals : []}
            nearbyFacilities={showingDemoView ? [] : nearby}
            ambulances={[]}
            selectedIncidentId={demoMode ? null : activeIncident?.id}
            explicitCenter={demoMode ? CHENNAI_DEMO_CENTER : null}
            height="380px"
            zoomOverride={12}
            showDemoMarkers={showingDemoView}
            fitToNearby={true}
          />
        </div>

        <div className="lg:col-span-5 divide-y divide-[#E2E8F0]">
          {displayedFacilities.map((item) => (
            <div key={item.id} className="py-5 first:pt-2 flex items-start justify-between gap-4">
              <div className="min-w-0">
                <div className="text-base font-extrabold text-[#0B1835] leading-snug">{item.name}</div>
                <div className="text-xs text-[#475569] mt-0.5 truncate">{item.meta}</div>
              </div>
              <span className="text-sm font-semibold text-[#0B1835] whitespace-nowrap shrink-0">
                {item.distance}
              </span>
            </div>
          ))}

          {totalCount === 0 && (
            <div className="py-8 text-sm text-[#475569]">
              {showingDemoView
                ? 'No eligible Chennai demo hospitals matched this location.'
                : 'No nearby facilities loaded for this location yet.'}
            </div>
          )}

          {totalCount > 3 && (
            <div className="pt-4">
              <button
                onClick={() => setShowAll((v) => !v)}
                className="rounded-lg border border-[#081B3D] px-4 py-2 text-xs font-bold text-[#081B3D] hover:bg-[#F5F7FA]"
              >
                {showAll ? 'Show top 3' : `View all (${totalCount})`}
              </button>
            </div>
          )}
        </div>
      </div>

      {/* Fictional Hospital Capacity & Pre-Alerts: EXCLUSIVELY visible inside Demo Mode */}
      {showingDemoView && (
        <div className="rounded-2xl border border-[#E2E8F0] bg-white overflow-hidden">
          <button
            onClick={() => setManageExpanded((v) => !v)}
            className="w-full px-5 py-3.5 flex items-center justify-between text-sm font-bold text-[#0B1835] hover:bg-[#F5F7FA]"
          >
            <span>Demo pre-alerts ({pendingReqs.length}) &amp; synthetic capacity controls</span>
            <ChevronDown className={`h-4 w-4 text-[#475569] transition-transform ${manageExpanded ? 'rotate-180' : ''}`} />
          </button>

          {manageExpanded && (
            <div className="border-t border-[#E2E8F0] p-5 space-y-5 text-xs">
              <div className="space-y-2">
                <div className="font-bold text-[#0B1835]">Incoming pre-alerts (Demo)</div>
                {pendingReqs.length === 0 ? (
                  <div className="text-[#64748B]">No pending pre-alerts.</div>
                ) : (
                  <div className="grid sm:grid-cols-2 gap-3">
                    {pendingReqs.map((req) => (
                      <div key={req.id} className="rounded-xl border border-[#FF7300]/30 bg-[#FFF0E5]/50 p-3 space-y-2">
                        <div className="font-bold text-[#0B1835]">{req.patient_ref} • {req.hospital_name}</div>
                        <div className="text-[#475569]">ETA ~{formatETA(req.eta_minutes)} ({req.distance_km} km)</div>
                        <div className="flex gap-2">
                          <button
                            onClick={() => handleDecision(req.id, 'accept')}
                            className="flex-1 inline-flex items-center justify-center gap-1 rounded-lg bg-[#009D83] py-1.5 font-bold text-white"
                          >
                            <CheckCircle2 className="h-3.5 w-3.5" /> Accept
                          </button>
                          <button
                            onClick={() => handleDecision(req.id, 'decline')}
                            className="flex-1 inline-flex items-center justify-center gap-1 rounded-lg border border-[#DC1019]/40 text-[#DC1019] py-1.5 font-bold"
                          >
                            <XCircle className="h-3.5 w-3.5" /> Decline
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              <div className="grid sm:grid-cols-2 lg:grid-cols-3 gap-3">
                {hospitals.map((h) => {
                  const isEdit = editing?.id === h.id;
                  const current = isEdit ? editing : h;
                  return (
                    <div key={h.id} className="rounded-xl border border-[#E2E8F0] bg-[#F5F7FA] p-3 space-y-2">
                      <div className="font-bold text-[#0B1835]">{h.name}</div>
                      <div className="text-[#475569]">{h.trauma_level} • {h.ed_status}</div>
                      {isEdit ? (
                        <div className="space-y-2">
                          <div className="grid grid-cols-2 gap-2">
                            <input
                              type="number"
                              min={0}
                              value={current.available_beds}
                              onChange={(e) => setEditing({ ...current, available_beds: Number(e.target.value) })}
                              className="rounded border border-[#CBD5E1] bg-white px-2 py-1"
                              placeholder="Beds"
                            />
                            <input
                              type="number"
                              min={0}
                              value={current.icu_available}
                              onChange={(e) => setEditing({ ...current, icu_available: Number(e.target.value) })}
                              className="rounded border border-[#CBD5E1] bg-white px-2 py-1"
                              placeholder="ICU"
                            />
                          </div>
                          <div className="flex gap-2">
                            <button onClick={() => handleSaveCapacity(current)} className="flex-1 rounded-lg bg-[#009D83] py-1 font-bold text-white">Save</button>
                            <button onClick={() => setEditing(null)} className="flex-1 rounded-lg border border-[#CBD5E1] py-1">Cancel</button>
                          </div>
                        </div>
                      ) : (
                        <div className="flex items-center justify-between">
                          <span>Beds {h.available_beds}/{h.total_beds} • ICU {h.icu_available}/{h.icu_total}</span>
                          <button onClick={() => setEditing(h)} className="text-[#FF7300] font-bold hover:underline">Edit</button>
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
};
