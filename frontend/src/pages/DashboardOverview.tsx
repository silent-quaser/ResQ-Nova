import React, { useEffect, useState, useCallback, useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  ArrowRight,
  ChevronDown,
  FlaskConical,
  MapPin,
  RefreshCw,
} from 'lucide-react';
import { EmergencyMap } from '@/components/EmergencyMap';
import { api, formatAlertTypeLabel, formatIST, formatRelativeTime } from '@/services/api';
import { useAppStore } from '@/store/useAppStore';
import type { Ambulance as AmbType, DashboardAnalytics, Hospital as HospType, Incident, NearbyUnverifiedFacility } from '@/types';

function isLiveAndroidIncident(inc: Incident): boolean {
  const ch = (inc.transmission_method || '').toLowerCase();
  const src = (inc.alert_source || '').toLowerCase();
  return (
    ch.includes('android') ||
    ch.includes('p2p') ||
    src.includes('android') ||
    src.includes('manual sos button') ||
    src.includes('manual send sos') ||
    src.includes('live sensor') ||
    inc.corridor === 'Android Field Demo'
  );
}

function transmissionShortLabel(method: string): string {
  const m = (method || '').toLowerCase();
  if (m.includes('p2p') || m.includes('nearby') || m.includes('relay')) return 'Nearby relay';
  if (m.includes('sms')) return 'SMS (Simulated)';
  return 'Direct';
}

export const DashboardOverview: React.FC = () => {
  const [analytics, setAnalytics] = useState<DashboardAnalytics | null>(null);
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [hospitals, setHospitals] = useState<HospType[]>([]);
  const [nearbyFacilities, setNearbyFacilities] = useState<NearbyUnverifiedFacility[]>([]);
  const [ambulances, setAmbulances] = useState<AmbType[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [mode, setMode] = useState<'live' | 'demo'>('live');
  const [moreOpen, setMoreOpen] = useState(false);
  const navigate = useNavigate();
  const { addToast, selectedIncidentId: storedIncidentId, setSelectedIncidentId: setStoredIncidentId } = useAppStore();

  const selectIncident = useCallback(
    (id: string | null) => {
      setSelectedId(id);
      setStoredIncidentId(id);
    },
    [setStoredIncidentId]
  );

  const loadAll = useCallback(async () => {
    try {
      const [aRes, iRes, hRes, mRes] = await Promise.all([
        api.get('/analytics/dashboard?days=30'),
        api.get('/incidents?limit=80'),
        api.get('/hospitals'),
        api.get('/ambulances'),
      ]);
      setAnalytics(aRes.data);
      setIncidents(iRes.data.items || []);
      setHospitals(hRes.data.items || []);
      setAmbulances(mRes.data.items || []);
    } catch (err: any) {
      addToast('Failed to load dashboard', err.message, 'error');
    }
  }, [addToast]);

  useEffect(() => {
    loadAll();
    const id = setInterval(loadAll, 8000);
    return () => clearInterval(id);
  }, [loadAll]);

  const liveIncidents = useMemo(() => incidents.filter(isLiveAndroidIncident), [incidents]);
  const demoIncidents = useMemo(() => incidents.filter((i) => !isLiveAndroidIncident(i)), [incidents]);

  const visibleIncidents = useMemo(() => {
    const pool = mode === 'live' ? liveIncidents : demoIncidents;
    const active = pool.filter((i) => i.is_active);
    return active.length > 0 ? active : pool.slice(0, 12);
  }, [mode, liveIncidents, demoIncidents]);

  useEffect(() => {
    if (!selectedId || !visibleIncidents.some((i) => i.id === selectedId)) {
      const fromStore = storedIncidentId ? visibleIncidents.find((i) => i.id === storedIncidentId) : undefined;
      const firstValid = fromStore || visibleIncidents.find((i) => i.has_valid_location !== false && i.latitude !== null);
      const nextId = firstValid?.id || visibleIncidents[0]?.id || null;
      if (nextId) {
        setSelectedId(nextId);
        setStoredIncidentId(nextId);
      }
    }
  }, [visibleIncidents, selectedId, storedIncidentId, setStoredIncidentId]);

  useEffect(() => {
    const sel = visibleIncidents.find((i) => i.id === selectedId);
    if (!sel || sel.has_valid_location === false || sel.latitude === null || sel.longitude === null) {
      setNearbyFacilities([]);
      return;
    }
    const approxChennaiDist = Math.hypot(sel.latitude - 12.95, sel.longitude - 80.14) * 111;
    if (approxChennaiDist <= 60) {
      setNearbyFacilities([]);
      return;
    }
    let cancelled = false;
    api
      .get(`/hospitals/nearby?latitude=${sel.latitude}&longitude=${sel.longitude}&limit=10`)
      .then((res) => {
        if (!cancelled) setNearbyFacilities(res.data?.facilities || []);
      })
      .catch(() => {
        if (!cancelled) setNearbyFacilities([]);
      });
    return () => {
      cancelled = true;
    };
  }, [selectedId, visibleIncidents]);

  const kpis = analytics?.kpis;

  return (
    <div className="space-y-4">
      {/* Header Row with Live | Demo Toggle */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-4">
          <h1 className="text-2xl lg:text-3xl font-extrabold tracking-tight text-[#0B1835]">
            Command Centre
          </h1>
          <div className="inline-flex rounded-lg border border-[#E2E8F0] bg-[#F5F7FA] p-0.5 text-xs font-bold">
            <button
              onClick={() => setMode('live')}
              className={`rounded-md px-3.5 py-1.5 transition-colors ${
                mode === 'live' ? 'bg-[#081B3D] text-white' : 'text-[#475569] hover:text-[#0B1835]'
              }`}
            >
              Live{liveIncidents.length > 0 ? ` (${liveIncidents.length})` : ''}
            </button>
            <button
              onClick={() => setMode('demo')}
              className={`rounded-md px-3.5 py-1.5 transition-colors ${
                mode === 'demo' ? 'bg-[#081B3D] text-white' : 'text-[#475569] hover:text-[#0B1835]'
              }`}
            >
              Demo{demoIncidents.length > 0 ? ` (${demoIncidents.length})` : ''}
            </button>
          </div>
        </div>

        <button
          onClick={loadAll}
          className="inline-flex items-center gap-1.5 rounded-lg border border-[#E2E8F0] bg-white px-3 py-1.5 text-xs font-semibold text-[#475569] hover:text-[#0B1835]"
        >
          <RefreshCw className="h-3.5 w-3.5" /> Refresh
        </button>
      </div>

      {/* Main Map-First Split Layout (~70% Map / ~30% Incoming Alerts) */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-start">
        <div className="xl:col-span-8 min-w-0">
          <EmergencyMap
            incidents={visibleIncidents}
            hospitals={hospitals}
            nearbyFacilities={nearbyFacilities}
            ambulances={ambulances}
            selectedIncidentId={selectedId}
            onSelectIncident={(inc) => selectIncident(inc.id)}
            height="520px"
            showDemoMarkers={mode === 'demo'}
          />
        </div>

        {/* Incoming Alerts Column */}
        <div className="xl:col-span-4 flex flex-col gap-3 max-h-[520px] overflow-y-auto pr-1">
          <h2 className="text-xl font-extrabold text-[#0B1835]">Incoming alerts</h2>

          {visibleIncidents.length === 0 ? (
            <div className="rounded-2xl border border-[#E2E8F0] bg-[#F5F7FA] p-6 text-center space-y-2">
              <div className="text-sm font-bold text-[#0B1835]">
                {mode === 'live' ? 'No live Android alerts yet' : 'No demo alerts found'}
              </div>
              <p className="text-xs text-[#475569]">
                {mode === 'live'
                  ? 'Send a Manual SOS from the Android app or switch to Demo to view synthetic records.'
                  : 'Use the Demo Walkthrough to generate a simulated emergency.'}
              </p>
              {mode === 'live' && (
                <button
                  onClick={() => setMode('demo')}
                  className="mt-1 inline-flex items-center gap-1 rounded-lg bg-[#081B3D] px-3 py-1.5 text-xs font-semibold text-white"
                >
                  View demo records
                </button>
              )}
            </div>
          ) : (
            visibleIncidents.slice(0, 6).map((inc) => {
              const isSelected = selectedId === inc.id;
              return (
                <div
                  key={inc.id}
                  onClick={() => selectIncident(inc.id)}
                  className={`rounded-2xl border p-4 cursor-pointer transition-colors bg-white ${
                    isSelected ? 'border-[#081B3D]' : 'border-[#E2E8F0] hover:border-[#CBD5E1]'
                  }`}
                >
                  <div className="flex items-start gap-3">
                    <div className="h-11 w-11 shrink-0 rounded-full bg-[#DC1019] text-white flex items-center justify-center font-extrabold text-xs">
                      SOS
                    </div>
                    <div className="flex-1 min-w-0">
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-bold text-sm text-[#0B1835] truncate">
                          {inc.rider_label || 'Demo Rider'}
                        </span>
                        <span className="text-[11px] text-[#475569] shrink-0">
                          {formatRelativeTime(inc.detected_at)}
                        </span>
                      </div>
                      <div className="text-xs text-[#475569] mt-0.5">
                        {formatAlertTypeLabel(inc.alert_type)}
                      </div>
                      <div className="mt-1 inline-flex items-center gap-1 text-xs text-[#475569]">
                        <MapPin className="h-3.5 w-3.5 text-[#475569]" />
                        <span>{transmissionShortLabel(inc.transmission_method)}</span>
                        {inc.relay_hops > 0 && (
                          <span className="text-[#FF7300] font-semibold">• {inc.relay_hops} hop</span>
                        )}
                      </div>
                      <div className="text-[10px] text-[#64748B] mt-0.5">
                        {formatIST(inc.detected_at)}
                      </div>
                    </div>
                  </div>
                  <div className="mt-3 flex justify-end">
                    <button
                      onClick={(e) => {
                        e.stopPropagation();
                        selectIncident(inc.id);
                        navigate(`/app/incidents?id=${inc.id}`);
                      }}
                      className="inline-flex items-center gap-1.5 rounded-lg bg-[#FF7300] hover:bg-[#e56700] px-4 py-2 text-xs font-bold text-white transition-colors"
                    >
                      View details <ArrowRight className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              );
            })
          )}
        </div>
      </div>

      {/* Expandable Summary Metrics & Demo Walkthrough Controls */}
      <div className="rounded-xl border border-[#E2E8F0] bg-white overflow-hidden">
        <button
          onClick={() => setMoreOpen((v) => !v)}
          className="w-full px-4 py-3 flex items-center justify-between text-xs font-bold text-[#0B1835] hover:bg-[#F5F7FA]"
        >
          <span>System summary &amp; demo controls</span>
          <ChevronDown className={`h-4 w-4 text-[#475569] transition-transform ${moreOpen ? 'rotate-180' : ''}`} />
        </button>
        {moreOpen && (
          <div className="border-t border-[#E2E8F0] p-4 space-y-4">
            <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-3 text-xs">
              <StatTile label="Active" value={kpis?.active_emergencies ?? 0} />
              <StatTile label="Critical" value={kpis?.critical_incidents ?? 0} />
              <StatTile label="Demo Amb." value={`${kpis?.available_ambulances ?? 0}/${kpis?.total_ambulances ?? 0}`} />
              <StatTile label="Demo Hosp." value={`${kpis?.trauma_ready_hospitals ?? 0}/${kpis?.total_hospitals ?? 0}`} />
              <StatTile label="Avg Dispatch" value={`${kpis?.avg_dispatch_seconds ?? 0}s`} />
              <StatTile label="Resolved" value={kpis?.resolved_incidents ?? 0} />
            </div>
            <div className="flex flex-wrap gap-2">
              <button
                onClick={() => navigate('/app/simulator')}
                className="inline-flex items-center gap-1.5 rounded-lg bg-[#081B3D] px-3.5 py-2 text-xs font-bold text-white"
              >
                <FlaskConical className="h-3.5 w-3.5" /> Run Complete Emergency Demo
              </button>
              <button
                onClick={() => navigate('/app/analytics')}
                className="rounded-lg border border-[#E2E8F0] px-3.5 py-2 text-xs font-semibold text-[#0B1835] hover:bg-[#F5F7FA]"
              >
                Open Analytics
              </button>
              <button
                onClick={() => navigate('/app/relay')}
                className="rounded-lg border border-[#E2E8F0] px-3.5 py-2 text-xs font-semibold text-[#0B1835] hover:bg-[#F5F7FA]"
              >
                Open Relay Visualizer
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
};

const StatTile: React.FC<{ label: string; value: string | number }> = ({ label, value }) => (
  <div className="rounded-xl bg-[#F5F7FA] px-3 py-2.5 border border-[#E2E8F0]">
    <div className="text-[10px] font-semibold uppercase text-[#475569]">{label}</div>
    <div className="text-lg font-extrabold text-[#0B1835] mt-0.5 tabular-nums">{value}</div>
  </div>
);
