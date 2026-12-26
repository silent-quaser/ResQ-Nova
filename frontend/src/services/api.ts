import axios from 'axios';

const API_BASE = (import.meta as any).env?.VITE_API_BASE_URL || '/api';

export const api = axios.create({
  baseURL: API_BASE,
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('rn_access_token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (r) => r,
  (err) => {
    const msg = err?.response?.data?.detail || err.message || 'Request failed';
    return Promise.reject(new Error(typeof msg === 'string' ? msg : JSON.stringify(msg)));
  }
);

export function getWsUrl(): string {
  const configured = (import.meta as any).env?.VITE_WS_URL;
  if (configured) return configured;
  const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  return `${proto}//${window.location.host}/ws`;
}

/**
 * Parse ISO 8601 timestamps reliably as UTC.
 * If a legacy SQLite row omits the timezone offset (e.g. "2026-12-26T08:32:14"),
 * append "Z" so JS does not treat UTC time as local IST (+5h 30m shift).
 */
export function parseUtcDate(iso?: string | null): Date | null {
  if (!iso) return null;
  let normalized = String(iso).trim();
  if (!normalized) return null;
  if (normalized.includes(' ') && !normalized.includes('T')) {
    normalized = normalized.replace(' ', 'T');
  }
  const hasTz = /(Z|[+-]\d{2}:?\d{2})$/i.test(normalized);
  if (!hasTz) normalized += 'Z';
  const d = new Date(normalized);
  return Number.isNaN(d.getTime()) ? null : d;
}

export function formatIST(iso?: string | null): string {
  const d = parseUtcDate(iso);
  if (!d) return '—';
  try {
    const datePart = new Intl.DateTimeFormat('en-GB', {
      timeZone: 'Asia/Kolkata',
      day: '2-digit',
      month: 'short',
      year: 'numeric',
    }).format(d);
    const timePart = new Intl.DateTimeFormat('en-IN', {
      timeZone: 'Asia/Kolkata',
      hour: '2-digit',
      minute: '2-digit',
      hour12: true,
    })
      .format(d)
      .toUpperCase();
    return `${datePart}, ${timePart} IST`;
  } catch {
    return iso || '—';
  }
}

export function formatRelativeTime(iso?: string | null): string {
  const d = parseUtcDate(iso);
  if (!d) return '—';
  const diffSec = Math.floor((Date.now() - d.getTime()) / 1000);
  if (diffSec < 5) return 'Just now';
  if (diffSec < 60) return `${diffSec} seconds ago`;
  const mins = Math.floor(diffSec / 60);
  if (mins === 1) return '1 minute ago';
  if (mins < 60) return `${mins} minutes ago`;
  const hrs = Math.floor(mins / 60);
  if (hrs === 1) return '1 hour ago';
  if (hrs < 24) return `${hrs} hours ago`;
  const days = Math.floor(hrs / 24);
  return days === 1 ? '1 day ago' : `${days} days ago`;
}

export function formatETA(minutes?: number | null): string {
  if (minutes === null || minutes === undefined || !Number.isFinite(minutes)) return '—';
  const rounded = Math.max(1, Math.round(minutes));
  if (rounded < 60) return `${rounded} min`;
  const hrs = Math.floor(rounded / 60);
  const rem = rounded % 60;
  return rem === 0 ? `${hrs}h` : `${hrs}h ${rem}m`;
}

export function formatSensor(value?: number | null, decimals = 2, unit = ''): string {
  if (value === null || value === undefined || !Number.isFinite(value)) return '—';
  const num = Number(value);
  const formatted = decimals === 0 ? String(Math.round(num)) : num.toFixed(decimals);
  return unit ? `${formatted} ${unit}` : formatted;
}

export function formatAlertTypeLabel(alertType?: string | null): string {
  switch (alertType) {
    case 'manual_sos':
      return 'Manual SOS';
    case 'simulated_crash':
      return 'Simulated Crash';
    case 'synthetic_replay':
      return 'Synthetic Replay';
    case 'heuristic_fallback':
      return 'Heuristic Fallback';
    case 'auto_sensor_ml':
      return 'Automatic crash detection';
    default:
      return 'Emergency Alert';
  }
}
