package com.novaminds.resqnova.relay

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.gson.Gson
import com.novaminds.resqnova.ResQNovaApplication
import com.novaminds.resqnova.data.local.QueuedEmergencyAlert
import com.novaminds.resqnova.data.local.RelayLogEntry
import com.novaminds.resqnova.data.remote.ApiClient
import com.novaminds.resqnova.data.remote.IncidentCreateBody
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Persistent WorkManager uploader with exponential backoff.
 * Survives app restarts, background kills, and dead-zone transitions.
 *
 * Strictly marks an alert "acknowledged" ONLY after the FastAPI backend returns HTTP 2xx
 * with an actual server acknowledgement ID.
 */
class AlertUploadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val gson = Gson()

    override suspend fun doWork(): Result {
        val app = applicationContext as ResQNovaApplication
        val dao = app.database.dao()
        val settings = app.settings
        val api = ApiClient.create(settings.baseUrl)

        val now = System.currentTimeMillis()
        val expiredCount = dao.markExpired(now)
        if (expiredCount > 0) {
            dao.insertRelayLog(
                RelayLogEntry(
                    packetId = "system",
                    eventType = "expired",
                    detail = "Marked $expiredCount queued packet(s) as expired (TTL elapsed)."
                )
            )
        }

        val candidates = dao.getUploadCandidates()
        if (candidates.isEmpty()) return Result.success()

        var anyRetryNeeded = false

        for (alert in candidates) {
            if (alert.expiresAtMillis < System.currentTimeMillis()) {
                dao.markExpired(System.currentTimeMillis())
                continue
            }
            val success = if (alert.role == "relay" && alert.envelopeJson != null) {
                uploadRelayEnvelope(api, alert, app)
            } else {
                uploadOriginAlert(api, alert, app)
            }
            if (!success) anyRetryNeeded = true
        }

        return if (anyRetryNeeded) Result.retry() else Result.success()
    }

    private suspend fun uploadRelayEnvelope(
        api: com.novaminds.resqnova.data.remote.ResQNovaApi,
        alert: QueuedEmergencyAlert,
        app: ResQNovaApplication
    ): Boolean {
        val dao = app.database.dao()
        val env = RelayEnvelope.fromJson(alert.envelopeJson ?: return false) ?: return false

        return try {
            val resp = api.uploadEncryptedEnvelope(env)
            val body = resp.body()
            if (resp.isSuccessful && body != null && body.status == "acknowledged") {
                dao.markAcknowledged(
                    packetId = alert.packetId,
                    incidentCode = body.incidentCode,
                    serverAckId = body.serverAckId,
                    acknowledgedAt = body.acknowledgedAt,
                    mode = "nearby_p2p_acknowledged",
                    hopCount = body.hopCount
                )
                dao.insertRelayLog(
                    RelayLogEntry(
                        packetId = alert.packetId,
                        eventType = "uploaded",
                        detail = if (body.duplicate) {
                            "Duplicate suppressed; received existing ACK (${body.incidentCode})."
                        } else {
                            "Uploaded E2EE envelope to backend! Incident ${body.incidentCode} acknowledged."
                        }
                    )
                )
                // Best-effort return of verified backend ACK to Phone A if still connected
                app.relayManager.sendAckToConnectedPeers(
                    RelayAckFrame(
                        packetId = alert.packetId,
                        status = "acknowledged",
                        incidentCode = body.incidentCode,
                        serverAckId = body.serverAckId,
                        acknowledgedAt = body.acknowledgedAt,
                        relayedBy = app.settings.deviceLabel
                    )
                )
                true
            } else if (resp.code() == 410) {
                dao.markExpired(System.currentTimeMillis() + 1L)
                dao.insertRelayLog(
                    RelayLogEntry(
                        packetId = alert.packetId,
                        eventType = "expired",
                        detail = "Backend rejected packet as expired (HTTP 410)."
                    )
                )
                true
            } else {
                val err = "HTTP ${resp.code()}: ${resp.errorBody()?.string()?.take(160) ?: resp.message()}"
                scheduleFailure(dao, alert, err)
                false
            }
        } catch (exc: Exception) {
            scheduleFailure(dao, alert, exc.message ?: "Network unreachable")
            false
        }
    }

    private suspend fun uploadOriginAlert(
        api: com.novaminds.resqnova.data.remote.ResQNovaApi,
        alert: QueuedEmergencyAlert,
        app: ResQNovaApplication
    ): Boolean {
        val dao = app.database.dao()
        val sensorDto = alert.sensorJson?.let {
            try { gson.fromJson(it, SensorPayloadDto::class.java) } catch (_: Exception) { null }
        }
        val hasCoords = alert.latitude != null && alert.longitude != null
        val locStatus = if (hasCoords) "locked" else "pending"
        val locName = if (hasCoords) {
            alert.locationName ?: "Android GPS (${String.format("%.5f", alert.latitude)}, ${String.format("%.5f", alert.longitude)})"
        } else {
            alert.locationName ?: "Location Pending"
        }
        val infSrc = alert.inferenceSource ?: ""
        val alertType = when {
            infSrc.contains("Manual", ignoreCase = true) || (alert.alertSource ?: "").contains("Manual SOS", ignoreCase = true) -> "manual_sos"
            infSrc.contains("Replayed", ignoreCase = true) -> "synthetic_replay"
            infSrc.contains("Fallback", ignoreCase = true) -> "heuristic_fallback"
            (alert.alertSource ?: "").contains("Simulated Crash", ignoreCase = true) -> "simulated_crash"
            else -> "auto_sensor_ml"
        }
        val body = IncidentCreateBody(
            locationName = locName,
            corridor = "Android Field Demo",
            latitude = alert.latitude,
            longitude = alert.longitude,
            severity = if (alertType == "manual_sos") null else (alert.estimatedSeverity ?: "Severe"),
            alertSource = alert.alertSource ?: "Android App (Demo SOS)",
            transmissionMethod = "Internet (Android Direct)",
            relayHops = alert.hopCount,
            idempotencyKey = "pkt-${alert.packetId}",
            packetId = alert.packetId,
            locationAccuracyM = alert.locationAccuracyM,
            locationStatus = locStatus,
            clientTimestamp = alert.clientTimestamp,
            isRealRelay = false,
            inferenceSource = alert.inferenceSource,
            riderLabel = app.settings.riderLabel,
            deviceLabel = app.settings.deviceLabel,
            alertType = alertType,
            internetAvailable = true,
            smsAvailable = false,
            sensorData = if (alertType == "manual_sos") sensorDto else sensorDto
        )

        return try {
            val resp = api.createIncident(body)
            val res = resp.body()
            if (resp.isSuccessful && res != null && res.deliveryStatus == "acknowledged") {
                dao.markAcknowledged(
                    packetId = alert.packetId,
                    incidentCode = res.incident?.incidentCode,
                    serverAckId = res.serverAckId,
                    acknowledgedAt = res.acknowledgedAt,
                    mode = "internet_direct_acknowledged",
                    hopCount = 0
                )
                dao.insertRelayLog(
                    RelayLogEntry(
                        packetId = alert.packetId,
                        eventType = "uploaded",
                        detail = if (res.duplicate) {
                            "Duplicate suppressed by backend; verified ACK (${res.incident?.incidentCode})."
                        } else {
                            "Direct upload acknowledged: ${res.incident?.incidentCode} (ACK ${res.serverAckId?.take(8)})."
                        }
                    )
                )
                true
            } else {
                val err = "HTTP ${resp.code()}: ${resp.errorBody()?.string()?.take(160) ?: resp.message()}"
                scheduleFailure(dao, alert, err)
                false
            }
        } catch (exc: Exception) {
            scheduleFailure(dao, alert, exc.message ?: "Backend temporarily unavailable")
            false
        }
    }

    private suspend fun scheduleFailure(
        dao: com.novaminds.resqnova.data.local.ResQNovaDao,
        alert: QueuedEmergencyAlert,
        error: String
    ) {
        val nextRetry = alert.retryCount + 1
        val backoffSec = min(300L, (1L shl min(nextRetry, 8)) * 5L)
        dao.updateDeliveryProgress(
            packetId = alert.packetId,
            status = alert.status,
            mode = alert.transmissionMode,
            error = error,
            retryCount = nextRetry,
            nextRetryAtMillis = System.currentTimeMillis() + backoffSec * 1000L
        )
        dao.insertRelayLog(
            RelayLogEntry(
                packetId = alert.packetId,
                eventType = "error",
                detail = "Upload attempt #$nextRetry failed ($error). Next retry ~${backoffSec}s."
            )
        )
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "resqnova_alert_upload_queue"

        fun enqueueImmediate(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<AlertUploadWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }
    }
}
