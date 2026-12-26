package com.novaminds.resqnova.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Persistent alert queue entry surviving app restarts and dead-zone travel.
 *
 * `role`:
 * - "origin" -> created on this device (Phone A)
 * - "relay"  -> received encrypted from another phone (Phone B) via Nearby Connections;
 *               holds ONLY opaque envelope JSON so Phone B cannot read rider data.
 *
 * `status`:
 * - "pending"          -> stored locally, waiting for relay or internet
 * - "forwarded"        -> transferred to a nearby volunteer relay peer (NOT yet backend-ACKed!)
 * - "stored_on_relay"  -> Phone B received encrypted envelope and holds it for upload
 * - "acknowledged"     -> genuinely confirmed & stored by FastAPI backend (`serverAckId != null`)
 * - "expired"          -> TTL elapsed before upload
 * - "cancelled_safe"   -> rider tapped "I Am Safe"
 * - "failed"           -> max retries exceeded or rejected by backend
 */
@Entity(tableName = "queued_emergency_alerts")
data class QueuedEmergencyAlert(
    @PrimaryKey val packetId: String,
    val role: String, // "origin" | "relay"
    val incidentCode: String? = null,
    val serverAckId: String? = null,
    val clientTimestamp: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val expiresAtMillis: Long = System.currentTimeMillis() + 3600_000L,
    val ttlSeconds: Int = 3600,
    val hopCount: Int = 0,
    val maxHops: Int = 5,
    val retryCount: Int = 0,
    val nextRetryAtMillis: Long = 0L,
    val status: String = "pending",
    val transmissionMode: String = "pending_offline",
    val lastError: String? = null,
    val acknowledgedAt: String? = null,
    // Origin-only local display metadata (never placed in plaintext on relay devices!)
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationAccuracyM: Double? = null,
    val locationName: String? = null,
    val estimatedSeverity: String? = null,
    val predictedClass: String? = null,
    val inferenceSource: String? = null,
    val sensorJson: String? = null,
    val alertSource: String? = null,
    // Opaque public-key sealed envelope JSON (safe for relay transport)
    val envelopeJson: String? = null,
    val relayNodePathCsv: String = ""
)

@Entity(tableName = "ride_records")
data class RideRecord(
    @PrimaryKey val rideId: String,
    val startedAtMillis: Long,
    val endedAtMillis: Long? = null,
    val durationSec: Long = 0L,
    val distanceMeters: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val peakImpactG: Double = 0.0,
    val status: String = "active", // "active" | "completed" | "incident_triggered"
    val notes: String = ""
)

@Entity(tableName = "relay_log_entries")
data class RelayLogEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packetId: String,
    val eventType: String, // "created" | "advertised" | "discovered" | "connected" | "sent" | "received" | "uploaded" | "ack_received" | "duplicate_dropped" | "expired" | "error"
    val peerName: String = "",
    val detail: String,
    val timestampMillis: Long = System.currentTimeMillis()
)
