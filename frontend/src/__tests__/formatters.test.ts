import { describe, it, expect, vi, afterEach } from 'vitest';
import {
  formatETA,
  formatIST,
  formatRelativeTime,
  formatSensor,
  parseUtcDate,
  formatAlertTypeLabel,
} from '@/services/api';

describe('timestamp & number formatters', () => {
  afterEach(() => {
    vi.useRealTimers();
  });

  it('parses naive SQLite UTC timestamps as UTC (no +5h30m drift)', () => {
    const d1 = parseUtcDate('2026-12-26 08:32:14');
    const d2 = parseUtcDate('2026-12-26T08:32:14+00:00');
    expect(d1?.getTime()).toBe(d2?.getTime());
    expect(formatIST('2026-12-26 03:03:00')).toContain('08:33 AM IST');
    expect(formatIST('2026-12-26T03:03:00+00:00')).toContain('26 Dec 2026');
  });

  it('formats elapsed relative time cleanly', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-26T09:00:00Z'));
    expect(formatRelativeTime('2026-12-26T08:59:58Z')).toBe('Just now');
    expect(formatRelativeTime('2026-12-26T08:59:45Z')).toBe('15 seconds ago');
    expect(formatRelativeTime('2026-12-26T08:58:00Z')).toBe('2 minutes ago');
    // Naive UTC timestamp 10 seconds ago must NOT show "5h ago"
    expect(formatRelativeTime('2026-12-26 08:59:50')).toBe('10 seconds ago');
  });

  it('formats long ETAs in hours and minutes', () => {
    expect(formatETA(14)).toBe('14 min');
    expect(formatETA(60)).toBe('1h');
    expect(formatETA(511)).toBe('8h 31m');
    expect(formatETA(null)).toBe('—');
  });

  it('formats sensor readings cleanly without float noise', () => {
    expect(formatSensor(1.1234, 2, 'g')).toBe('1.12 g');
    expect(formatSensor(0.0, 0, 'km/h')).toBe('0 km/h');
    expect(formatSensor(33.5678825378418, 2)).toBe('33.57');
    expect(formatSensor(0.05700000002980232, 2, 's')).toBe('0.06 s');
    expect(formatAlertTypeLabel('manual_sos')).toBe('Manual SOS');
    expect(formatAlertTypeLabel('auto_sensor_ml')).toBe('Automatic crash detection');
  });
});
