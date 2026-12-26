package com.novaminds.resqnova.relay

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

/**
 * Sensitive emergency payload encrypted INSIDE the public-key envelope.
 * Relay phones (Phone B) CANNOT read any field in this class.
 */
data class InnerEmergencyPayload(
    @SerializedName("rider_label") val riderLabel: String,
    @SerializedName("device_label") val deviceLabel: String? = null,
    @SerializedName("alert_type") val alertType: String = "manual_sos",
    @SerializedName("location_name") val locationName: String,
    @SerializedName("corridor") val corridor: String,
    @SerializedName("latitude") val latitude: Double?,
    @SerializedName("longitude") val longitude: Double?,
    @SerializedName("location_accuracy_m") val locationAccuracyM: Double?,
    @SerializedName("location_status") val locationStatus: String = "pending",
    @SerializedName("severity") val severity: String,
    @SerializedName("alert_source") val alertSource: String,
    @SerializedName("inference_source") val inferenceSource: String,
    @SerializedName("client_timestamp") val clientTimestamp: String,
    @SerializedName("sensor_data") val sensorData: SensorPayloadDto? = null
)

data class SensorPayloadDto(
    @SerializedName("accel_x") val accelX: Double,
    @SerializedName("accel_y") val accelY: Double,
    @SerializedName("accel_z") val accelZ: Double,
    @SerializedName("gyro_x") val gyroX: Double,
    @SerializedName("gyro_y") val gyroY: Double,
    @SerializedName("gyro_z") val gyroZ: Double,
    @SerializedName("accel_magnitude") val accelMagnitude: Double,
    @SerializedName("sudden_deceleration") val suddenDeceleration: Double,
    @SerializedName("impact_magnitude_g") val impactMagnitudeG: Double,
    @SerializedName("gps_speed_kmh") val gpsSpeedKmh: Double,
    @SerializedName("speed_variation") val speedVariation: Double,
    @SerializedName("orientation_change_deg") val orientationChangeDeg: Double,
    @SerializedName("device_tilt_deg") val deviceTiltDeg: Double,
    @SerializedName("post_impact_inactivity_sec") val postImpactInactivitySec: Double
)

/**
 * Outer wire envelope transmitted over Google Nearby Connections and uploaded to
 * `POST /api/relay/upload-envelope`.
 *
 * Only routing metadata and opaque ciphertext are visible to relay peers.
 */
data class RelayEnvelope(
    @SerializedName("packet_id") val packetId: String,
    @SerializedName("scheme") val scheme: String,
    @SerializedName("key_id") val keyId: String,
    @SerializedName("encrypted_key_b64") val encryptedKeyB64: String,
    @SerializedName("iv_b64") val ivB64: String,
    @SerializedName("ciphertext_b64") val ciphertextB64: String,
    @SerializedName("hop_count") val hopCount: Int,
    @SerializedName("max_hops") val maxHops: Int,
    @SerializedName("ttl_seconds") val ttlSeconds: Int,
    @SerializedName("created_at_ms") val createdAtMs: Long,
    @SerializedName("expires_at_ms") val expiresAtMs: Long,
    @SerializedName("relay_node_path") val relayNodePath: List<String>,
    @SerializedName("transport") val transport: String = "Google Nearby Connections (P2P)",
    @SerializedName("is_simulated") val isSimulated: Boolean = false
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs > expiresAtMs

    fun canForward(nowMs: Long = System.currentTimeMillis()): Boolean =
        !isExpired(nowMs) && hopCount < maxHops

    fun withAddedHop(relayNodeName: String): RelayEnvelope {
        val nextPath = if (relayNodePath.lastOrNull() == relayNodeName) {
            relayNodePath
        } else {
            relayNodePath + relayNodeName
        }
        return copy(
            hopCount = hopCount + 1,
            relayNodePath = nextPath
        )
    }

    fun hasVisited(nodeName: String): Boolean = nodeName in relayNodePath

    fun toJson(): String = gson.toJson(this)

    companion object {
        private val gson = Gson()
        fun fromJson(json: String): RelayEnvelope? = try {
            val env = gson.fromJson(json, RelayEnvelope::class.java)
            if (env != null && env.packetId.isNotBlank() && env.ciphertextB64.isNotBlank() &&
                env.encryptedKeyB64.isNotBlank() && env.ivB64.isNotBlank() && env.maxHops in 1..10
            ) env else null
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Wire wrapper sent over Nearby Connections distinguishing emergency envelopes from delivery ACKs.
 */
data class NearbyWireFrame(
    @SerializedName("type") val type: String, // "ENVELOPE" | "ACK"
    @SerializedName("envelope") val envelope: RelayEnvelope? = null,
    @SerializedName("ack") val ack: RelayAckFrame? = null
) {
    fun toJson(): String = gson.toJson(this)

    companion object {
        private val gson = Gson()
        const val TYPE_ENVELOPE = "ENVELOPE"
        const val TYPE_ACK = "ACK"

        fun ofEnvelope(envelope: RelayEnvelope): NearbyWireFrame =
            NearbyWireFrame(type = TYPE_ENVELOPE, envelope = envelope)

        fun ofAck(ack: RelayAckFrame): NearbyWireFrame =
            NearbyWireFrame(type = TYPE_ACK, ack = ack)

        fun fromJson(json: String): NearbyWireFrame? = try {
            gson.fromJson(json, NearbyWireFrame::class.java)
        } catch (_: Exception) {
            null
        }
    }
}

data class RelayAckFrame(
    @SerializedName("packet_id") val packetId: String,
    @SerializedName("status") val status: String, // "stored_on_relay" | "acknowledged"
    @SerializedName("incident_code") val incidentCode: String? = null,
    @SerializedName("server_ack_id") val serverAckId: String? = null,
    @SerializedName("acknowledged_at") val acknowledgedAt: String? = null,
    @SerializedName("relayed_by") val relayedBy: String = ""
)
