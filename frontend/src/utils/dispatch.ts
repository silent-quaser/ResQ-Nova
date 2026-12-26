import type { Ambulance, Incident } from '@/types';

/** Max distance (km) within which synthetic Chennai demo ambulances are considered local. */
export const DEMO_AMBULANCE_RADIUS_KM = 60;

/** Reference centre for the synthetic Chennai demo corridor. */
export const CHENNAI_DEMO_CENTER: [number, number] = [12.95, 80.14];

/** Cluster threshold in degrees (~90 m) to prevent overlapping SOS markers. */
export const SOS_CLUSTER_THRESHOLD_DEG = 0.0008;

export function haversineKm(lat1: number, lng1: number, lat2: number, lng2: number): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const r = 6371;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
  return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

export function polylineLengthKm(coords?: [number, number][]): number {
  if (!coords || coords.length < 2) return 0;
  let total = 0;
  for (let i = 1; i < coords.length; i += 1) {
    total += haversineKm(coords[i - 1][0], coords[i - 1][1], coords[i][0], coords[i][1]);
  }
  return total;
}

export function isAmbulanceEligible(amb: Ambulance): boolean {
  return amb.status === 'Available' && !amb.active_incident_id;
}

export interface AmbulanceCandidate {
  ambulance: Ambulance;
  distanceKm: number | null;
  isLocal: boolean;
}

/**
 * Return eligible unassigned ambulances sorted nearest-first to the target incident.
 * When no valid target coordinates exist, eligible units are returned without distances.
 */
export function getEligibleAmbulances(
  ambulances: Ambulance[],
  targetIncident?: Pick<Incident, 'latitude' | 'longitude' | 'has_valid_location'> | null
): AmbulanceCandidate[] {
  const hasCoords =
    targetIncident != null &&
    targetIncident.has_valid_location !== false &&
    targetIncident.latitude != null &&
    targetIncident.longitude != null;

  const eligible = ambulances.filter(isAmbulanceEligible);
  const ranked: AmbulanceCandidate[] = eligible.map((ambulance) => {
    if (!hasCoords) {
      return { ambulance, distanceKm: null, isLocal: false };
    }
    const distanceKm = haversineKm(
      targetIncident!.latitude as number,
      targetIncident!.longitude as number,
      ambulance.latitude,
      ambulance.longitude
    );
    return {
      ambulance,
      distanceKm,
      isLocal: distanceKm <= DEMO_AMBULANCE_RADIUS_KM,
    };
  });

  if (hasCoords) {
    ranked.sort((a, b) => (a.distanceKm ?? Infinity) - (b.distanceKm ?? Infinity));
  }
  return ranked;
}

export interface IncidentCluster {
  key: string;
  latitude: number;
  longitude: number;
  incidents: Incident[];
  maxAccuracyM: number;
}

/**
 * Group incidents with nearby coordinates so SOS markers do not stack on top of each other.
 */
export function clusterIncidents(
  incidents: Incident[],
  thresholdDeg = SOS_CLUSTER_THRESHOLD_DEG
): IncidentCluster[] {
  const clusters: IncidentCluster[] = [];

  for (const inc of incidents) {
    if (inc.has_valid_location === false || inc.latitude === null || inc.longitude === null) {
      continue;
    }
    const lat = inc.latitude;
    const lng = inc.longitude;
    const acc = Math.max(80, inc.location_accuracy_m ?? 120);

    let matched: IncidentCluster | null = null;
    for (const c of clusters) {
      if (Math.abs(c.latitude - lat) <= thresholdDeg && Math.abs(c.longitude - lng) <= thresholdDeg) {
        matched = c;
        break;
      }
    }

    if (matched) {
      const n = matched.incidents.length;
      matched.latitude = (matched.latitude * n + lat) / (n + 1);
      matched.longitude = (matched.longitude * n + lng) / (n + 1);
      matched.incidents.push(inc);
      matched.maxAccuracyM = Math.max(matched.maxAccuracyM, acc);
    } else {
      clusters.push({
        key: inc.id,
        latitude: lat,
        longitude: lng,
        incidents: [inc],
        maxAccuracyM: acc,
      });
    }
  }

  return clusters;
}
