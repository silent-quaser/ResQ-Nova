package com.novaminds.resqnova.ml

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Snapshot of raw real smartphone sensor readings with explicit availability flags.
 *
 * Units match `machine-learning/training/train_models.py` and `backend/app/services/ml_service.py`:
 * - Accelerometer: m/s^2 (Android Sensor.TYPE_ACCELEROMETER native unit)
 * - Gyroscope: deg/s (converted from Android rad/s via * 180 / PI)
 * - GPS speed: km/h (converted from Android m/s via * 3.6)
 * - Angles: degrees
 * - Inactivity: seconds
 */
data class RawSensorSnapshot(
    val accelX: Double? = null,
    val accelY: Double? = null,
    val accelZ: Double? = null,
    val gyroXDegPerSec: Double? = null,
    val gyroYDegPerSec: Double? = null,
    val gyroZDegPerSec: Double? = null,
    val gpsSpeedKmh: Double? = null,
    val speedVariationKmh: Double? = null,
    val suddenDeceleration: Double? = null,
    val orientationChangeDeg: Double? = null,
    val deviceTiltDeg: Double? = null,
    val postImpactInactivitySec: Double? = null
) {
    fun missingFeatures(): List<String> {
        val missing = mutableListOf<String>()
        if (accelX == null || accelY == null || accelZ == null) missing.add("accelerometer")
        if (gyroXDegPerSec == null || gyroYDegPerSec == null || gyroZDegPerSec == null) missing.add("gyroscope")
        if (gpsSpeedKmh == null) missing.add("gps_speed")
        if (speedVariationKmh == null) missing.add("speed_variation")
        if (suddenDeceleration == null) missing.add("sudden_deceleration")
        if (orientationChangeDeg == null) missing.add("orientation_change_deg")
        if (deviceTiltDeg == null) missing.add("device_tilt_deg")
        if (postImpactInactivitySec == null) missing.add("post_impact_inactivity_sec")
        return missing
    }

    /**
     * Build the exact 14-element feature vector ONLY when every required measurement is real & present.
     * Returns null if any measurement is missing — never invents fake defaults.
     */
    fun toFeatureVectorOrNull(): DoubleArray? {
        val ax = accelX ?: return null
        val ay = accelY ?: return null
        val az = accelZ ?: return null
        val gx = gyroXDegPerSec ?: return null
        val gy = gyroYDegPerSec ?: return null
        val gz = gyroZDegPerSec ?: return null
        val speed = gpsSpeedKmh ?: return null
        val speedVar = speedVariationKmh ?: return null
        val decel = suddenDeceleration ?: return null
        val orient = orientationChangeDeg ?: return null
        val tilt = deviceTiltDeg ?: return null
        val inact = postImpactInactivitySec ?: return null

        val mag = sqrt(ax * ax + ay * ay + az * az)
        val impactG = mag / GRAVITY_EARTH
        return doubleArrayOf(
            ax, ay, az,
            gx, gy, gz,
            mag,
            decel,
            impactG,
            speed,
            speedVar,
            orient,
            tilt,
            inact
        )
    }

    companion object {
        const val GRAVITY_EARTH = 9.81
        const val RAD_TO_DEG = 180.0 / PI

        fun computeMagnitude(ax: Double, ay: Double, az: Double): Double =
            sqrt(ax * ax + ay * ay + az * az)

        fun computeTiltFromGravityDeg(ax: Double, ay: Double, az: Double): Double {
            val mag = computeMagnitude(ax, ay, az)
            if (mag < 1e-6) return 0.0
            val cosTheta = (abs(az) / mag).coerceIn(-1.0, 1.0)
            return acos(cosTheta) * RAD_TO_DEG
        }

        fun computeVectorAngleDeg(
            x1: Double, y1: Double, z1: Double,
            x2: Double, y2: Double, z2: Double
        ): Double {
            val m1 = computeMagnitude(x1, y1, z1)
            val m2 = computeMagnitude(x2, y2, z2)
            if (m1 < 1e-6 || m2 < 1e-6) return 0.0
            val dot = (x1 * x2 + y1 * y2 + z1 * z2) / (m1 * m2)
            return acos(dot.coerceIn(-1.0, 1.0)) * RAD_TO_DEG
        }

        fun radPerSecToDegPerSec(rad: Double): Double = rad * RAD_TO_DEG
        fun metersPerSecToKmh(mps: Double): Double = max(0.0, mps * 3.6)
    }
}
