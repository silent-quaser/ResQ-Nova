package com.novaminds.resqnova.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.novaminds.resqnova.MainActivity
import com.novaminds.resqnova.ResQNovaApplication
import com.novaminds.resqnova.ml.RawSensorSnapshot
import kotlin.math.abs
import kotlin.math.max

/**
 * Foreground Service collecting real smartphone IMU (Accelerometer + Gyroscope) and GPS data.
 *
 * - Converts Gyroscope from Android native rad/s -> deg/s to match `crash_severity_model.json`.
 * - Converts GPS speed from m/s -> km/h to match `crash_severity_model.json`.
 * - Computes motion magnitude, tilt, orientation change, and post-impact inactivity window.
 * - Handles missing sensors & denied location permission gracefully without inventing fake data.
 */
class CrashMonitoringService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private lateinit var fusedLocation: FusedLocationProviderClient
    private var paused = false

    private var lastAccel: Triple<Double, Double, Double>? = null
    private var baselineGravity: Triple<Double, Double, Double>? = null
    private var lastGyroDeg: Triple<Double, Double, Double>? = null
    private var lastLocation: Location? = null
    private var prevSpeedKmh: Double? = null
    private var lastMotionTimeMs: Long = System.currentTimeMillis()
    private var lastImpactTriggerMs: Long = 0L
    private var lastInferenceMs: Long = 0L
    private var lastUiUpdateMs: Long = 0L
    private val waveformBuffer = ArrayDeque<Float>(MAX_WAVEFORM_POINTS)
    private val accelDeltaBuffer = ArrayDeque<Float>(MAX_WAVEFORM_POINTS)
    private val gyroMagBuffer = ArrayDeque<Float>(MAX_WAVEFORM_POINTS)

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            handleLocation(loc)
        }
    }

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        fusedLocation = LocationServices.getFusedLocationProviderClient(this)
        startForegroundNotification()
        registerSensors()
        startLocationUpdates()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                paused = true
                TelemetryBus.update { it.copy(isPaused = true, serviceMessage = "Monitoring paused by rider.") }
            }
            ACTION_RESUME -> {
                paused = false
                TelemetryBus.update { it.copy(isPaused = false, serviceMessage = "Live monitoring resumed.") }
            }
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    private fun registerSensors() {
        val accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        accel?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gyro?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }

        val msg = buildString {
            append("Active: ")
            append(if (accel != null) "Accel" else "No Accel")
            append(", ")
            append(if (gyro != null) "Gyro" else "No Gyro")
        }

        TelemetryBus.update {
            it.copy(
                isMonitoring = true,
                isPaused = false,
                hasAccelerometer = accel != null,
                hasGyroscope = gyro != null,
                serviceMessage = msg,
                rideStartMillis = it.rideStartMillis ?: System.currentTimeMillis()
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        try {
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000L)
                .setMinUpdateIntervalMillis(1000L)
                .build()
            fusedLocation.requestLocationUpdates(req, locationCallback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            TelemetryBus.update {
                it.copy(
                    hasGpsLocation = false,
                    serviceMessage = "Location permission denied — IMU monitoring active without GPS."
                )
            }
        } catch (_: Exception) {
            TelemetryBus.update { it.copy(hasGpsLocation = false) }
        }
    }

    private fun handleLocation(loc: Location) {
        if (paused) return
        val speedKmh = if (loc.hasSpeed()) RawSensorSnapshot.metersPerSecToKmh(loc.speed.toDouble()) else 0.0
        val speedVar = prevSpeedKmh?.let { abs(it - speedKmh) } ?: 0.0
        val distInc = lastLocation?.distanceTo(loc)?.toDouble()?.takeIf { it in 0.5..500.0 } ?: 0.0

        prevSpeedKmh = speedKmh
        lastLocation = loc

        TelemetryBus.update {
            it.copy(
                hasGpsLocation = true,
                latitude = loc.latitude,
                longitude = loc.longitude,
                locationAccuracyM = if (loc.hasAccuracy()) loc.accuracy else null,
                gpsSpeedKmh = speedKmh.toFloat(),
                speedVariationKmh = speedVar.toFloat(),
                rideDistanceMeters = it.rideDistanceMeters + distInc,
                maxSpeedKmh = max(it.maxSpeedKmh, speedKmh)
            )
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        if (paused) return

        val now = System.currentTimeMillis()
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0].toDouble()
                val ay = event.values[1].toDouble()
                val az = event.values[2].toDouble()
                lastAccel = Triple(ax, ay, az)

                val mag = RawSensorSnapshot.computeMagnitude(ax, ay, az)
                val gForce = mag / RawSensorSnapshot.GRAVITY_EARTH

                // Track resting gravity baseline smoothly during calm motion
                if (gForce in 0.7..1.4) {
                    baselineGravity = baselineGravity?.let { (bx, by, bz) ->
                        Triple(bx * 0.92 + ax * 0.08, by * 0.92 + ay * 0.08, bz * 0.92 + az * 0.08)
                    } ?: Triple(ax, ay, az)
                }

                // Update inactivity clock if device moves noticeably
                if (abs(mag - RawSensorSnapshot.GRAVITY_EARTH) > 1.8) {
                    lastMotionTimeMs = now
                }
                val inactivitySec = ((now - lastMotionTimeMs) / 1000.0).coerceAtLeast(0.0)
                val tiltDeg = RawSensorSnapshot.computeTiltFromGravityDeg(ax, ay, az)
                val orientDeg = baselineGravity?.let { (bx, by, bz) ->
                    RawSensorSnapshot.computeVectorAngleDeg(bx, by, bz, ax, ay, az)
                } ?: 0.0

                // Push real sensor waveform samples (~12.5 Hz UI throttle, bounded 64 pts)
                if (now - lastUiUpdateMs >= 80L) {
                    lastUiUpdateMs = now
                    val accelDelta = (mag - RawSensorSnapshot.GRAVITY_EARTH).toFloat()
                    val gyroMag = lastGyroDeg?.let { (gx, gy, gz) ->
                        kotlin.math.sqrt(gx * gx + gy * gy + gz * gz).toFloat()
                    } ?: 0f

                    waveformBuffer.addLast(gForce.toFloat())
                    while (waveformBuffer.size > MAX_WAVEFORM_POINTS) waveformBuffer.removeFirst()

                    accelDeltaBuffer.addLast(accelDelta)
                    while (accelDeltaBuffer.size > MAX_WAVEFORM_POINTS) accelDeltaBuffer.removeFirst()

                    gyroMagBuffer.addLast(gyroMag)
                    while (gyroMagBuffer.size > MAX_WAVEFORM_POINTS) gyroMagBuffer.removeFirst()

                    val aRange = (accelDeltaBuffer.maxOfOrNull { abs(it) } ?: 0f).coerceAtLeast(0.5f)
                    val gRange = (gyroMagBuffer.maxOfOrNull { abs(it) } ?: 0f).coerceAtLeast(5f)

                    TelemetryBus.update { st ->
                        st.copy(
                            hasAccelerometer = true,
                            accelX = ax.toFloat(),
                            accelY = ay.toFloat(),
                            accelZ = az.toFloat(),
                            gyroXDeg = lastGyroDeg?.first?.toFloat(),
                            gyroYDeg = lastGyroDeg?.second?.toFloat(),
                            gyroZDeg = lastGyroDeg?.third?.toFloat(),
                            motionMagnitudeMs2 = mag.toFloat(),
                            impactG = gForce.toFloat(),
                            deviceTiltDeg = tiltDeg.toFloat(),
                            orientationChangeDeg = orientDeg.toFloat(),
                            postImpactInactivitySec = inactivitySec.toFloat(),
                            waveformG = waveformBuffer.toList(),
                            waveformAccelDeltaMs2 = accelDeltaBuffer.toList(),
                            waveformGyroDegPerSec = gyroMagBuffer.toList(),
                            accelRangeMs2 = aRange,
                            gyroRangeDegPerSec = gRange,
                            peakImpactG = max(st.peakImpactG, gForce)
                        )
                    }
                }

                // Run ML inference every 400ms OR immediately on strong spike (> 3.2g)
                if (now - lastInferenceMs >= 400L || gForce > 3.2) {
                    lastInferenceMs = now
                    runOnDeviceInference(now, ax, ay, az, tiltDeg, orientDeg, inactivitySec, gForce)
                }
            }

            Sensor.TYPE_GYROSCOPE -> {
                val gx = RawSensorSnapshot.radPerSecToDegPerSec(event.values[0].toDouble())
                val gy = RawSensorSnapshot.radPerSecToDegPerSec(event.values[1].toDouble())
                val gz = RawSensorSnapshot.radPerSecToDegPerSec(event.values[2].toDouble())
                lastGyroDeg = Triple(gx, gy, gz)
            }
        }
    }

    private fun runOnDeviceInference(
        now: Long,
        ax: Double,
        ay: Double,
        az: Double,
        tiltDeg: Double,
        orientDeg: Double,
        inactivitySec: Double,
        gForce: Double
    ) {
        val app = applicationContext as ResQNovaApplication
        val classifier = app.crashClassifier
        val cur = TelemetryBus.telemetry.value

        val snapshot = RawSensorSnapshot(
            accelX = ax,
            accelY = ay,
            accelZ = az,
            gyroXDegPerSec = lastGyroDeg?.first,
            gyroYDegPerSec = lastGyroDeg?.second,
            gyroZDegPerSec = lastGyroDeg?.third,
            gpsSpeedKmh = cur.gpsSpeedKmh?.toDouble(),
            speedVariationKmh = cur.speedVariationKmh?.toDouble(),
            suddenDeceleration = cur.speedVariationKmh?.let { it * 0.48 },
            orientationChangeDeg = orientDeg,
            deviceTiltDeg = tiltDeg,
            postImpactInactivitySec = inactivitySec
        )

        val features = snapshot.toFeatureVectorOrNull()
        val result = if (features != null && classifier.isModelLoaded) {
            classifier.classify(features)
        } else {
            // Do NOT invent missing sensor readings — explicitly mark conservative fallback!
            classifier.heuristicFallback(
                impactG = gForce,
                tiltDeg = tiltDeg,
                inactivitySec = inactivitySec,
                missingInputs = snapshot.missingFeatures()
            )
        }

        TelemetryBus.update { it.copy(lastClassification = result) }

        // Only auto-trigger confirmation on significant confidence + cooldown (prevents spam)
        val cooldownOk = (now - lastImpactTriggerMs) > 25_000L
        if (result.triggerConfirmation && result.confidence >= 0.72 && gForce >= 3.0 && cooldownOk) {
            lastImpactTriggerMs = now
            TelemetryBus.emitCrashDetected(result)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun startForegroundNotification() {
        val channelId = "resqnova_monitor"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                channelId,
                "ResQ-Nova Ride Safety Monitor",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION") Notification.Builder(this)
        }
        val notif = builder
            .setContentTitle("ResQ-Nova Ride Protection Active")
            .setContentText("DEMO MODE — On-device motion & GPS monitoring running.")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        startForeground(1001, notif)
    }

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        try { fusedLocation.removeLocationUpdates(locationCallback) } catch (_: Exception) {}
        TelemetryBus.update {
            it.copy(
                isMonitoring = false,
                isPaused = false,
                serviceMessage = "Monitoring stopped."
            )
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.novaminds.resqnova.ACTION_START"
        const val ACTION_PAUSE = "com.novaminds.resqnova.ACTION_PAUSE"
        const val ACTION_RESUME = "com.novaminds.resqnova.ACTION_RESUME"
        const val ACTION_STOP = "com.novaminds.resqnova.ACTION_STOP"
        private const val MAX_WAVEFORM_POINTS = 64

        fun start(context: Context) {
            val intent = Intent(context, CrashMonitoringService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun pause(context: Context) {
            context.startService(Intent(context, CrashMonitoringService::class.java).apply { action = ACTION_PAUSE })
        }

        fun resume(context: Context) {
            context.startService(Intent(context, CrashMonitoringService::class.java).apply { action = ACTION_RESUME })
        }

        fun stop(context: Context) {
            context.startService(Intent(context, CrashMonitoringService::class.java).apply { action = ACTION_STOP })
        }
    }
}
