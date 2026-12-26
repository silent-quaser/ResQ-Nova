package com.novaminds.resqnova.service

import com.novaminds.resqnova.ml.ClassificationResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class SensorTelemetry(
    val isMonitoring: Boolean = false,
    val isPaused: Boolean = false,
    val hasAccelerometer: Boolean = false,
    val hasGyroscope: Boolean = false,
    val hasGpsLocation: Boolean = false,
    val accelX: Float? = null,
    val accelY: Float? = null,
    val accelZ: Float? = null,
    val gyroXDeg: Float? = null,
    val gyroYDeg: Float? = null,
    val gyroZDeg: Float? = null,
    val motionMagnitudeMs2: Float? = null,
    val impactG: Float? = null,
    val deviceTiltDeg: Float? = null,
    val orientationChangeDeg: Float? = null,
    val postImpactInactivitySec: Float = 0f,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationAccuracyM: Float? = null,
    val gpsSpeedKmh: Float? = null,
    val speedVariationKmh: Float? = null,
    val waveformG: List<Float> = emptyList(),
    val waveformAccelDeltaMs2: List<Float> = emptyList(),
    val waveformGyroDegPerSec: List<Float> = emptyList(),
    val accelRangeMs2: Float = 0f,
    val gyroRangeDegPerSec: Float = 0f,
    val lastClassification: ClassificationResult? = null,
    val serviceMessage: String = "Monitoring stopped.",
    val peakImpactG: Double = 0.0,
    val rideStartMillis: Long? = null,
    val rideDistanceMeters: Double = 0.0,
    val maxSpeedKmh: Double = 0.0
)

/**
 * Shared in-process state bus between `CrashMonitoringService` and `MainViewModel`.
 */
object TelemetryBus {
    private val _telemetry = MutableStateFlow(SensorTelemetry())
    val telemetry: StateFlow<SensorTelemetry> = _telemetry.asStateFlow()

    private val _crashDetectedEvents = MutableSharedFlow<ClassificationResult>(extraBufferCapacity = 4)
    val crashDetectedEvents: SharedFlow<ClassificationResult> = _crashDetectedEvents.asSharedFlow()

    fun update(transform: (SensorTelemetry) -> SensorTelemetry) {
        _telemetry.value = transform(_telemetry.value)
    }

    fun emitCrashDetected(result: ClassificationResult) {
        _crashDetectedEvents.tryEmit(result)
    }
}
