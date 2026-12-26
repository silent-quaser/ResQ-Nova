import { describe, it, expect } from 'vitest';
import {
  clusterIncidents,
  getEligibleAmbulances,
  isAmbulanceEligible,
  polylineLengthKm,
} from '@/utils/dispatch';
import type { Ambulance, Incident } from '@/types';

function makeAmb(overrides: Partial<Ambulance>): Ambulance {
  return {
    id: 'a1',
    vehicle_code: 'AMB-01',
    registration_number: 'TN01',
    ambulance_type: 'ALS',
    driver_name: 'Demo Driver',
    driver_phone: '',
    station_name: 'Chennai',
    latitude: 12.95,
    longitude: 80.14,
    status: 'Available',
    equipment_list: [],
    active_incident_id: null,
    ...overrides,
  };
}

function makeInc(overrides: Partial<Incident>): Incident {
  return {
    id: 'i1',
    incident_code: 'INC-1',
    title: 'Test',
    description: '',
    location_name: 'Test Loc',
    corridor: 'Android Field Demo',
    latitude: 11.5073,
    longitude: 78.0968,
    location_accuracy_m: 10,
    severity: 'Minor',
    severity_score: 0.3,
    status: 'alerted',
    is_active: true,
    alert_source: 'Manual SOS',
    transmission_method: 'Internet (Android Direct)',
    relay_hops: 0,
    is_synthetic_timing: false,
    ...overrides,
  };
}

describe('ambulance eligibility & dispatch guards', () => {
  it('excludes already assigned or non-available ambulances', () => {
    const busy = makeAmb({ id: 'busy', vehicle_code: 'AMB-15', status: 'Assigned', active_incident_id: 'inc-x' });
    const enRoute = makeAmb({ id: 'er', vehicle_code: 'AMB-02', status: 'En Route' });
    const avail = makeAmb({ id: 'ok', vehicle_code: 'AMB-03', status: 'Available', active_incident_id: null });

    expect(isAmbulanceEligible(busy)).toBe(false);
    expect(isAmbulanceEligible(enRoute)).toBe(false);
    expect(isAmbulanceEligible(avail)).toBe(true);

    const ranked = getEligibleAmbulances([busy, enRoute, avail], makeInc({ latitude: 12.95, longitude: 80.14 }));
    expect(ranked).toHaveLength(1);
    expect(ranked[0].ambulance.vehicle_code).toBe('AMB-03');
    expect(ranked[0].isLocal).toBe(true);
  });

  it('sorts eligible ambulances nearest-first and flags cross-region Chennai units for Salem', () => {
    const far = makeAmb({ id: 'far', vehicle_code: 'AMB-FAR', latitude: 13.08, longitude: 80.27 });
    const nearer = makeAmb({ id: 'near', vehicle_code: 'AMB-NEAR', latitude: 12.894, longitude: 79.795 });
    const salemInc = makeInc({ latitude: 11.50737, longitude: 78.096802 });

    const ranked = getEligibleAmbulances([far, nearer], salemInc);
    expect(ranked.map((r) => r.ambulance.vehicle_code)).toEqual(['AMB-NEAR', 'AMB-FAR']);
    expect(ranked[0].isLocal).toBe(false);
    expect(ranked[0].distanceKm).toBeGreaterThan(200);
  });
});

describe('map clustering & route length helpers', () => {
  it('clusters overlapping Salem SOS markers into one group', () => {
    const i1 = makeInc({ id: '1', latitude: 11.5073803, longitude: 78.0967856, location_accuracy_m: 3 });
    const i2 = makeInc({ id: '2', latitude: 11.5073202, longitude: 78.0968472, location_accuracy_m: 3 });
    const i3 = makeInc({ id: '3', latitude: 12.95, longitude: 80.14, location_accuracy_m: 50 });

    const clusters = clusterIncidents([i1, i2, i3]);
    expect(clusters).toHaveLength(2);
    expect(clusters[0].incidents).toHaveLength(2);
    expect(clusters[1].incidents).toHaveLength(1);
  });

  it('measures long cross-region polylines accurately so they are suppressed', () => {
    const km = polylineLengthKm([
      [12.894, 79.795],
      [11.50737, 78.096802],
    ]);
    expect(km).toBeGreaterThan(200);
  });
});
