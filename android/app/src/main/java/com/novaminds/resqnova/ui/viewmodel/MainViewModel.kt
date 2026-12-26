package com.novaminds.resqnova.ui.viewmodel

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.gson.Gson
import com.novaminds.resqnova.ResQNovaApplication
import com.novaminds.resqnova.crypto.EnvelopeCrypto
import com.novaminds.resqnova.data.local.QueuedEmergencyAlert
import com.novaminds.resqnova.data.local.RelayLogEntry
import com.novaminds.resqnova.data.local.RideRecord
import com.novaminds.resqnova.data.remote.ApiClient
import com.novaminds.resqnova.data.remote.IncidentLocationUpdateBody
import com.novaminds.resqnova.ml.ClassificationResult
import com.novaminds.resqnova.ml.InferenceSource
import com.novaminds.resqnova.relay.AlertUploadWorker
import com.novaminds.resqnova.relay.InnerEmergencyPayload
import com.novaminds.resqnova.relay.RelayRadioState
import com.novaminds.resqnova.relay.SensorPayloadDto
import com.novaminds.resqnova.service.CrashMonitoringService
import com.novaminds.resqnova.service.SensorTelemetry
import com.novaminds.resqnova.service.TelemetryBus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

data class ConfirmationState(
    val active: Boolean = false,
    val secondsLeft: Int = 20,
    val severityEstimate: String = "Severe",
    val predictedClass: String = "Potential Severe Crash",
    val inferenceSource: InferenceSource = InferenceSource.MANUAL_SOS,
    val triggerReason: String = "Manual SOS Demo",
    val submissionLocked: Boolean = false,
    val lastResultNote: String? = null
)

data class BackendCheckState(
    val checking: Boolean = false,
    val reachable: Boolean? = null,
    val message: String = "Not tested yet",
    val keyId: String? = null
)

data class SettingsUiState(
    val baseUrl: String = "",
    val riderLabel: String = "Demo Rider",
    val deviceLabel: String = "Android Phone",
    val volunteerRelayEnabled: Boolean = false,
    val maxHops: Int = 5,
    val ttlSeconds: Int = 3600,
    val publicKeyId: String? = null,
    val modelLoaded: Boolean = false,
    val modelName: String = ""
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ResQNovaApplication
    private val dao = app.database.dao()
    private val settings = app.settings
    private val gson = Gson()

    val telemetry: StateFlow<SensorTelemetry> = TelemetryBus.telemetry
    val isOnline: StateFlow<Boolean> = app.connectivityMonitor.isOnline
    val relayState: StateFlow<RelayRadioState> = app.relayManager.state

    val alerts: StateFlow<List<QueuedEmergencyAlert>> = dao.observeAllAlerts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingCount: StateFlow<Int> = dao.observePendingCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val rides: StateFlow<List<RideRecord>> = dao.observeRecentRides()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val relayLogs: StateFlow<List<RelayLogEntry>> = dao.observeRelayLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _confirmation = MutableStateFlow(ConfirmationState())
    val confirmation: StateFlow<ConfirmationState> = _confirmation.asStateFlow()

    private val _backendCheck = MutableStateFlow(BackendCheckState())
    val backendCheck: StateFlow<BackendCheckState> = _backendCheck.asStateFlow()

    private val _settingsState = MutableStateFlow(buildSettingsState())
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var countdownJob: Job? = null
    private var activeRideId: String? = null
    private var toneGenerator: ToneGenerator? = null

    init {
        // Recover pending uploads & mark expired packets on app start
        viewModelScope.launch {
            dao.markExpired(System.currentTimeMillis())
            if (isOnline.value) {
                fetchServerPublicKeySilently()
                AlertUploadWorker.enqueueImmediate(app)
            }
        }
        // Listen for live crash events emitted by CrashMonitoringService
        viewModelScope.launch {
            TelemetryBus.crashDetectedEvents.collect { result ->
                if (!_confirmation.value.active) {
                    openConfirmation(
                        severity = result.estimatedSeverity.takeIf { it != "None" } ?: "Severe",
                        predictedClass = result.predictedClass,
                        source = result.source,
                        reason = "Live Sensor Detection (${(result.confidence * 100).toInt()}% confidence)"
                    )
                }
            }
        }
    }

    private fun buildSettingsState(): SettingsUiState = SettingsUiState(
        baseUrl = settings.baseUrl,
        riderLabel = settings.riderLabel,
        deviceLabel = settings.deviceLabel,
        volunteerRelayEnabled = settings.volunteerRelayEnabled,
        maxHops = settings.maxHops,
        ttlSeconds = settings.ttlSeconds,
        publicKeyId = settings.getPublicKeyBundle()?.keyId,
        modelLoaded = app.crashClassifier.isModelLoaded,
        modelName = app.crashClassifier.modelName
    )

    // --- Ride Controls ---
    fun startRide() {
        val rideId = "RIDE-${UUID.randomUUID().toString().take(8).uppercase()}"
        activeRideId = rideId
        viewModelScope.launch {
            dao.upsertRide(
                RideRecord(
                    rideId = rideId,
                    startedAtMillis = System.currentTimeMillis(),
                    status = "active",
                    notes = "On-device sensor monitoring started (DEMO MODE)"
                )
            )
        }
        CrashMonitoringService.start(app)
        showToast("Ride monitoring started (Foreground Service)")
    }

    fun pauseOrResumeRide() {
        val cur = telemetry.value
        if (!cur.isMonitoring) return
        if (cur.isPaused) {
            CrashMonitoringService.resume(app)
            showToast("Ride monitoring resumed")
        } else {
            CrashMonitoringService.pause(app)
            showToast("Ride monitoring paused")
        }
    }

    fun endRide() {
        val cur = telemetry.value
        val id = activeRideId
        if (id != null && cur.rideStartMillis != null) {
            val durSec = ((System.currentTimeMillis() - cur.rideStartMillis) / 1000L).coerceAtLeast(1L)
            viewModelScope.launch {
                dao.upsertRide(
                    RideRecord(
                        rideId = id,
                        startedAtMillis = cur.rideStartMillis,
                        endedAtMillis = System.currentTimeMillis(),
                        durationSec = durSec,
                        distanceMeters = cur.rideDistanceMeters,
                        maxSpeedKmh = cur.maxSpeedKmh,
                        peakImpactG = cur.peakImpactG,
                        status = "completed",
                        notes = "Ended safely by rider"
                    )
                )
            }
        }
        activeRideId = null
        CrashMonitoringService.stop(app)
        showToast("Ride ended and saved to history")
    }

    // --- Crash Simulation & Confirmation Countdown ---
    fun triggerManualSosDemo() {
        openConfirmation(
            severity = "Critical",
            predictedClass = "Manual SOS Demonstration",
            source = InferenceSource.MANUAL_SOS,
            reason = "Manual SOS Button (Demo)"
        )
    }

    fun triggerSimulatedCrash(severity: String) {
        // Replay a deterministic synthetic sample through the REAL Kotlin JSON MLP classifier!
        val sampleVec = when (severity) {
            "Minor" -> doubleArrayOf(22.0, -16.0, 21.0, 92.0, -110.0, 45.0, 34.37, 12.5, 3.504, 34.0, 26.0, 58.0, 52.0, 7.5)
            "Moderate" -> doubleArrayOf(31.0, -26.0, 29.5, 145.0, -175.0, 80.0, 50.08, 20.0, 5.105, 52.0, 42.0, 94.0, 66.0, 15.0)
            "Critical" -> doubleArrayOf(58.0, -44.0, 56.0, 290.0, -320.0, 180.0, 91.85, 38.0, 9.363, 88.0, 78.0, 156.0, 85.0, 42.0)
            else -> doubleArrayOf(42.1, -28.4, 38.0, 165.0, -210.0, 95.0, 63.35, 29.0, 6.458, 72.0, 58.0, 128.0, 78.0, 26.0)
        }
        val result: ClassificationResult = app.crashClassifier.classify(
            sampleVec,
            sourceIfModelUsed = InferenceSource.TRAINED_JSON_MODEL_REPLAYED_SAMPLE
        )
        TelemetryBus.update { it.copy(lastClassification = result) }
        openConfirmation(
            severity = result.estimatedSeverity.takeIf { it != "None" } ?: severity,
            predictedClass = result.predictedClass,
            source = result.source,
            reason = "Simulated Crash Demo (replayed synthetic vector through Kotlin MLP)"
        )
    }

    private fun openConfirmation(
        severity: String,
        predictedClass: String,
        source: InferenceSource,
        reason: String
    ) {
        countdownJob?.cancel()
        _confirmation.value = ConfirmationState(
            active = true,
            secondsLeft = 20,
            severityEstimate = severity,
            predictedClass = predictedClass,
            inferenceSource = source,
            triggerReason = reason,
            submissionLocked = false
        )
        startAlertFeedback()
        countdownJob = viewModelScope.launch {
            var left = 20
            while (left > 0) {
                delay(1000L)
                left -= 1
                _confirmation.value = _confirmation.value.copy(secondsLeft = left)
                if (left in listOf(15, 10, 5, 3, 2, 1)) playBeep()
            }
            submitEmergencyAlert(triggerMode = "Auto-Send (20s Countdown Expired)")
        }
    }

    fun cancelIAmSafe() {
        countdownJob?.cancel()
        stopAlertFeedback()
        _confirmation.value = ConfirmationState(
            active = false,
            lastResultNote = "Cancelled safely by rider (I AM SAFE). No SOS sent."
        )
        showToast("Alert cancelled — marked safe")
    }

    fun confirmSendSosNow() {
        if (_confirmation.value.submissionLocked) return
        countdownJob?.cancel()
        stopAlertFeedback()
        submitEmergencyAlert(triggerMode = "Manual SEND SOS NOW")
    }

    private fun submitEmergencyAlert(triggerMode: String) {
        val snap = _confirmation.value
        if (snap.submissionLocked) return // Prevent duplicate submissions!
        _confirmation.value = snap.copy(active = false, submissionLocked = true)
        stopAlertFeedback()

        val tel = telemetry.value
        val online = app.connectivityMonitor.refresh()
        val pktId = "PKT-AND-${UUID.randomUUID().toString().take(8).uppercase()}"
        val nowMs = System.currentTimeMillis()
        val isoNow = Instant.ofEpochMilli(nowMs).toString()

        // Use real GPS coordinates when available — NEVER silently substitute IIT Madras coords!
        val hasRealGps = tel.latitude != null && tel.longitude != null
        val lat: Double? = if (hasRealGps) tel.latitude else null
        val lng: Double? = if (hasRealGps) tel.longitude else null
        val locStatus = if (hasRealGps) "locked" else "pending"
        val locName = if (hasRealGps && lat != null && lng != null) {
            "Android Live GPS (${String.format("%.5f", lat)}, ${String.format("%.5f", lng)})"
        } else {
            "Location Pending"
        }

        val alertType = when (snap.inferenceSource) {
            InferenceSource.MANUAL_SOS -> "manual_sos"
            InferenceSource.TRAINED_JSON_MODEL_REPLAYED_SAMPLE -> "synthetic_replay"
            InferenceSource.HEURISTIC_FALLBACK -> "heuristic_fallback"
            InferenceSource.TRAINED_JSON_MODEL_LIVE_SENSORS -> "auto_sensor_ml"
        }

        val sensorDto = if (tel.accelX != null && tel.accelY != null && tel.accelZ != null) {
            val mag = tel.motionMagnitudeMs2?.toDouble() ?: 0.0
            SensorPayloadDto(
                accelX = tel.accelX.toDouble(),
                accelY = tel.accelY.toDouble(),
                accelZ = tel.accelZ.toDouble(),
                gyroX = tel.gyroXDeg?.toDouble() ?: 0.0,
                gyroY = tel.gyroYDeg?.toDouble() ?: 0.0,
                gyroZ = tel.gyroZDeg?.toDouble() ?: 0.0,
                accelMagnitude = mag,
                suddenDeceleration = (tel.speedVariationKmh?.toDouble() ?: 0.0) * 0.48,
                impactMagnitudeG = tel.impactG?.toDouble() ?: (mag / 9.81),
                gpsSpeedKmh = tel.gpsSpeedKmh?.toDouble() ?: 0.0,
                speedVariation = tel.speedVariationKmh?.toDouble() ?: 0.0,
                orientationChangeDeg = tel.orientationChangeDeg?.toDouble() ?: 0.0,
                deviceTiltDeg = tel.deviceTiltDeg?.toDouble() ?: 0.0,
                postImpactInactivitySec = tel.postImpactInactivitySec.toDouble()
            )
        } else null

        val inner = InnerEmergencyPayload(
            riderLabel = settings.riderLabel,
            deviceLabel = settings.deviceLabel,
            alertType = alertType,
            locationName = locName,
            corridor = "Android Field Demo",
            latitude = lat,
            longitude = lng,
            locationAccuracyM = tel.locationAccuracyM?.toDouble(),
            locationStatus = locStatus,
            severity = if (alertType == "manual_sos") "Critical" else snap.severityEstimate,
            alertSource = "${snap.triggerReason} · $triggerMode",
            inferenceSource = snap.inferenceSource.label,
            clientTimestamp = isoNow,
            sensorData = sensorDto
        )

        // Seal into public-key E2EE envelope for offline Nearby Connections relay
        val keyBundle = settings.getPublicKeyBundle()
        val envelopeJson = if (keyBundle != null) {
            try {
                EnvelopeCrypto.sealEnvelope(
                    packetId = pktId,
                    inner = inner,
                    publicKeyBundle = keyBundle,
                    maxHops = settings.maxHops,
                    ttlSeconds = settings.ttlSeconds,
                    createdAtMs = nowMs,
                    originDeviceLabel = "Phone A (${settings.deviceLabel})",
                    isSimulated = false
                ).toJson()
            } catch (_: Exception) {
                null
            }
        } else null

        val alertRow = QueuedEmergencyAlert(
            packetId = pktId,
            role = "origin",
            clientTimestamp = isoNow,
            createdAtMillis = nowMs,
            expiresAtMillis = nowMs + settings.ttlSeconds * 1000L,
            ttlSeconds = settings.ttlSeconds,
            hopCount = 0,
            maxHops = settings.maxHops,
            status = "pending",
            transmissionMode = if (online) "queued_direct_upload" else "queued_offline_nearby",
            latitude = lat,
            longitude = lng,
            locationAccuracyM = tel.locationAccuracyM?.toDouble(),
            locationName = locName,
            estimatedSeverity = snap.severityEstimate,
            predictedClass = snap.predictedClass,
            inferenceSource = snap.inferenceSource.label,
            sensorJson = sensorDto?.let { gson.toJson(it) },
            alertSource = "${snap.triggerReason} · $triggerMode",
            envelopeJson = envelopeJson,
            relayNodePathCsv = "Phone A (${settings.deviceLabel})"
        )

        viewModelScope.launch {
            dao.insertAlertIgnore(alertRow)
            dao.insertRelayLog(
                RelayLogEntry(
                    packetId = pktId,
                    eventType = "created",
                    detail = if (envelopeJson != null) {
                        "Alert queued in Room & sealed with ${EnvelopeCrypto.SCHEME_NAME} (${keyBundle?.keyId})."
                    } else {
                        "Alert queued in Room (no server public key cached yet — direct upload only)."
                    }
                )
            )
            if (online) {
                AlertUploadWorker.enqueueImmediate(app)
                showToast(
                    if (hasRealGps) "Alert $pktId queued — uploading to backend..."
                    else "Alert $pktId sent immediately — attempting live GPS fix..."
                )
            } else {
                if (envelopeJson != null) {
                    app.relayManager.queuePacketForRelayBroadcast(pktId)
                    showToast("Offline! Alert $pktId stored & broadcasting via Nearby P2P")
                } else {
                    showToast("Offline! Alert $pktId stored locally (fetch public key in Settings for E2EE relay)")
                }
            }

            // Non-blocking one-shot GPS fetch if Start Ride wasn't active yet
            if (!hasRealGps) {
                fetchOneShotGpsAndUpdateSameIncident(pktId)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchOneShotGpsAndUpdateSameIncident(packetId: String) {
        try {
            val fused = LocationServices.getFusedLocationProviderClient(app)
            val cts = CancellationTokenSource()
            fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        applyDelayedLocationToPacket(packetId, loc.latitude, loc.longitude, if (loc.hasAccuracy()) loc.accuracy.toDouble() else null)
                    } else {
                        fused.lastLocation.addOnSuccessListener { last ->
                            if (last != null) {
                                applyDelayedLocationToPacket(packetId, last.latitude, last.longitude, if (last.hasAccuracy()) last.accuracy.toDouble() else null)
                            }
                        }
                    }
                }
        } catch (_: SecurityException) {
            // Permission denied — leave incident cleanly marked Location Pending
        } catch (_: Exception) {
            // Location unavailable — never crash or duplicate incident
        }
    }

    private fun applyDelayedLocationToPacket(packetId: String, lat: Double, lng: Double, accuracyM: Double?) {
        TelemetryBus.update {
            it.copy(
                hasGpsLocation = true,
                latitude = lat,
                longitude = lng,
                locationAccuracyM = accuracyM?.toFloat()
            )
        }
        viewModelScope.launch {
            val locName = "Android Live GPS (${String.format("%.5f", lat)}, ${String.format("%.5f", lng)})"
            val existing = dao.getAlertByPacketId(packetId)
            if (existing != null) {
                // Update SAME existing backend incident if already acknowledged
                val ref = existing.incidentCode
                if (!ref.isNullOrBlank() && app.connectivityMonitor.refresh()) {
                    try {
                        val resp = ApiClient.create(settings.baseUrl).updateIncidentLocation(
                            ref,
                            IncidentLocationUpdateBody(
                                latitude = lat,
                                longitude = lng,
                                locationAccuracyM = accuracyM,
                                locationName = locName,
                                locationStatus = "locked"
                            )
                        )
                        if (resp.isSuccessful) {
                            showToast("Updated GPS location on $ref")
                        }
                    } catch (_: Exception) {
                        // Non-fatal; user still has alert saved
                    }
                } else {
                    // Still pending locally before upload — update Room record in place
                    dao.deleteAlert(packetId)
                    dao.insertAlertIgnore(
                        existing.copy(
                            latitude = lat,
                            longitude = lng,
                            locationAccuracyM = accuracyM,
                            locationName = locName
                        )
                    )
                    if (app.connectivityMonitor.refresh()) {
                        AlertUploadWorker.enqueueImmediate(app)
                    }
                }
            }
        }
    }

    // --- Relay Actions ---
    fun toggleVolunteerRelay(enabled: Boolean) {
        settings.volunteerRelayEnabled = enabled
        _settingsState.value = buildSettingsState()
        if (enabled) {
            app.relayManager.startAdvertising("RELAY")
            app.relayManager.startDiscovery()
            showToast("Volunteer Relay Mode ENABLED (Phone B)")
        } else {
            app.relayManager.stopAll()
            showToast("Volunteer Relay Mode disabled")
        }
    }

    fun startNearbyBroadcastForPacket(packetId: String) {
        app.relayManager.queuePacketForRelayBroadcast(packetId)
        showToast("Broadcasting $packetId over Nearby Connections")
    }

    fun sendPacketToConnectedPeer(packetId: String) {
        app.relayManager.sendPacketToAllConnected(packetId)
    }

    fun startNearbyScan() = app.relayManager.startDiscovery()
    fun connectToPeer(endpointId: String, endpointName: String) = app.relayManager.requestConnection(endpointId, endpointName)
    fun acceptPendingConnection() = app.relayManager.acceptPendingConnection()
    fun rejectPendingConnection() = app.relayManager.rejectPendingConnection()
    fun stopNearby() = app.relayManager.stopAll()

    fun retryQueueUpload() {
        viewModelScope.launch {
            dao.markExpired(System.currentTimeMillis())
            if (app.connectivityMonitor.refresh()) {
                AlertUploadWorker.enqueueImmediate(app)
                showToast("Retrying pending alert uploads...")
            } else {
                showToast("Still offline — alerts remain safely queued in Room.")
            }
        }
    }

    fun checkPacketStatusOnBackend(packetId: String) {
        viewModelScope.launch {
            try {
                val resp = ApiClient.create(settings.baseUrl).getRelayStatus(packetId)
                val body = resp.body()
                if (resp.isSuccessful && body != null && body.found && body.deliveryStatus == "acknowledged") {
                    dao.markAcknowledged(
                        packetId = packetId,
                        incidentCode = body.incidentCode,
                        serverAckId = body.serverAckId,
                        acknowledgedAt = body.acknowledgedAt,
                        mode = "verified_by_status_check",
                        hopCount = body.hopCount ?: 0
                    )
                    showToast("Verified ACK: ${body.incidentCode}")
                } else {
                    showToast("Backend status: ${body?.deliveryStatus ?: "unreachable"}")
                }
            } catch (e: Exception) {
                showToast("Status check failed: ${e.message}")
            }
        }
    }

    // --- Settings & Backend Testing ---
    fun updateBackendUrl(url: String) {
        settings.baseUrl = url
        _settingsState.value = buildSettingsState()
    }

    fun updateProfile(riderLabel: String, deviceLabel: String) {
        settings.riderLabel = riderLabel
        settings.deviceLabel = deviceLabel
        _settingsState.value = buildSettingsState()
        showToast("Profile updated")
    }

    fun testBackendConnection() {
        viewModelScope.launch {
            _backendCheck.value = BackendCheckState(checking = true, message = "Testing ${settings.baseUrl}...")
            try {
                val api = ApiClient.create(settings.baseUrl)
                val healthResp = api.health()
                if (!healthResp.isSuccessful) {
                    _backendCheck.value = BackendCheckState(
                        reachable = false,
                        message = "HTTP ${healthResp.code()} from /health"
                    )
                    return@launch
                }
                val keyResp = api.getRelayPublicKey()
                var keyId: String? = settings.getPublicKeyBundle()?.keyId
                if (keyResp.isSuccessful && keyResp.body() != null) {
                    val kb = keyResp.body()!!
                    settings.savePublicKey(
                        EnvelopeCrypto.PublicKeyBundle(
                            keyId = kb.keyId,
                            scheme = kb.scheme,
                            spkiBase64 = kb.publicKeySpkiB64,
                            pem = kb.publicKeyPem
                        )
                    )
                    keyId = kb.keyId
                    _settingsState.value = buildSettingsState()
                }
                _backendCheck.value = BackendCheckState(
                    reachable = true,
                    keyId = keyId,
                    message = "Connected! Backend OK (v${healthResp.body()?.version ?: "?"}), public key $keyId ready."
                )
            } catch (e: Exception) {
                _backendCheck.value = BackendCheckState(
                    reachable = false,
                    message = "Unreachable: ${e.message}"
                )
            }
        }
    }

    private suspend fun fetchServerPublicKeySilently() {
        try {
            val resp = ApiClient.create(settings.baseUrl).getRelayPublicKey()
            val kb = resp.body()
            if (resp.isSuccessful && kb != null) {
                settings.savePublicKey(
                    EnvelopeCrypto.PublicKeyBundle(kb.keyId, kb.scheme, kb.publicKeySpkiB64, kb.publicKeyPem)
                )
                _settingsState.value = buildSettingsState()
            }
        } catch (_: Exception) {
            // Keep bundled/cached public key when offline
        }
    }

    // --- Vibration & Audible Alert ---
    private fun startAlertFeedback() {
        playBeep()
        try {
            val pattern = longArrayOf(0, 400, 250, 400, 250, 400)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                val v = app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.vibrate(VibrationEffect.createWaveform(pattern, 0))
            }
        } catch (_: Exception) {
            // vibration optional on devices without motor
        }
    }

    private fun stopAlertFeedback() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator.cancel()
            } else {
                @Suppress("DEPRECATION")
                (app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).cancel()
            }
        } catch (_: Exception) {}
        try {
            toneGenerator?.release()
            toneGenerator = null
        } catch (_: Exception) {}
    }

    private fun playBeep() {
        try {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 80)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 220)
        } catch (_: Exception) {
            // audio optional
        }
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
        viewModelScope.launch {
            delay(3200L)
            if (_toastMessage.value == msg) _toastMessage.value = null
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    override fun onCleared() {
        stopAlertFeedback()
        super.onCleared()
    }
}
