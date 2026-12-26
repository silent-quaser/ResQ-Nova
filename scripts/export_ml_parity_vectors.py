"""Export deterministic Python ML inference reference vectors for Android Kotlin parity tests."""
from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "backend"))

from app.services.ml_service import FEATURE_ORDER, ml_service

TEST_SAMPLES = [
    {
        "name": "normal_cruising",
        "features": {
            "accel_x": 0.4, "accel_y": -0.3, "accel_z": 9.81,
            "gyro_x": 2.1, "gyro_y": -1.5, "gyro_z": 0.8,
            "accel_magnitude": 9.823, "sudden_deceleration": 1.2,
            "impact_magnitude_g": 1.001, "gps_speed_kmh": 48.0,
            "speed_variation": 5.0, "orientation_change_deg": 8.0,
            "device_tilt_deg": 6.0, "post_impact_inactivity_sec": 0.0,
        },
    },
    {
        "name": "pothole_hard_negative",
        "features": {
            "accel_x": 8.5, "accel_y": -6.2, "accel_z": 24.5,
            "gyro_x": 35.0, "gyro_y": -28.0, "gyro_z": 18.0,
            "accel_magnitude": 26.66, "sudden_deceleration": 4.8,
            "impact_magnitude_g": 2.718, "gps_speed_kmh": 36.0,
            "speed_variation": 9.0, "orientation_change_deg": 18.0,
            "device_tilt_deg": 14.0, "post_impact_inactivity_sec": 0.2,
        },
    },
    {
        "name": "minor_crash_sample",
        "features": {
            "accel_x": 22.0, "accel_y": -16.0, "accel_z": 21.0,
            "gyro_x": 92.0, "gyro_y": -110.0, "gyro_z": 45.0,
            "accel_magnitude": 34.37, "sudden_deceleration": 12.5,
            "impact_magnitude_g": 3.504, "gps_speed_kmh": 34.0,
            "speed_variation": 26.0, "orientation_change_deg": 58.0,
            "device_tilt_deg": 52.0, "post_impact_inactivity_sec": 7.5,
        },
    },
    {
        "name": "moderate_crash_sample",
        "features": {
            "accel_x": 31.0, "accel_y": -26.0, "accel_z": 29.5,
            "gyro_x": 145.0, "gyro_y": -175.0, "gyro_z": 80.0,
            "accel_magnitude": 50.08, "sudden_deceleration": 20.0,
            "impact_magnitude_g": 5.105, "gps_speed_kmh": 52.0,
            "speed_variation": 42.0, "orientation_change_deg": 94.0,
            "device_tilt_deg": 66.0, "post_impact_inactivity_sec": 15.0,
        },
    },
    {
        "name": "severe_crash_sample",
        "features": {
            "accel_x": 42.1, "accel_y": -28.4, "accel_z": 38.0,
            "gyro_x": 165.0, "gyro_y": -210.0, "gyro_z": 95.0,
            "accel_magnitude": 63.35, "sudden_deceleration": 29.0,
            "impact_magnitude_g": 6.458, "gps_speed_kmh": 72.0,
            "speed_variation": 58.0, "orientation_change_deg": 128.0,
            "device_tilt_deg": 78.0, "post_impact_inactivity_sec": 26.0,
        },
    },
    {
        "name": "critical_crash_sample",
        "features": {
            "accel_x": 58.0, "accel_y": -44.0, "accel_z": 56.0,
            "gyro_x": 290.0, "gyro_y": -320.0, "gyro_z": 180.0,
            "accel_magnitude": 91.85, "sudden_deceleration": 38.0,
            "impact_magnitude_g": 9.363, "gps_speed_kmh": 88.0,
            "speed_variation": 78.0, "orientation_change_deg": 156.0,
            "device_tilt_deg": 85.0, "post_impact_inactivity_sec": 42.0,
        },
    },
]


def main() -> None:
    out_path = ROOT / "android" / "app" / "src" / "test" / "resources" / "ml_parity_vectors.json"
    out_path.parent.mkdir(parents=True, exist_ok=True)
    vectors = []
    for sample in TEST_SAMPLES:
        f = sample["features"]
        pred = ml_service.predict(f)
        vectors.append({
            "name": sample["name"],
            "feature_order": FEATURE_ORDER,
            "feature_vector": [float(f[k]) for k in FEATURE_ORDER],
            "expected_class": pred["predicted_class"],
            "expected_severity": pred["estimated_severity"],
            "expected_confidence": pred["confidence"],
            "expected_probabilities": pred["class_probabilities"],
        })
    out_path.write_text(json.dumps({"model_name": ml_service.get_info()["active_model"], "vectors": vectors}, indent=2), encoding="utf-8")
    print(f"Wrote {len(vectors)} parity vectors to {out_path}")


if __name__ == "__main__":
    main()
