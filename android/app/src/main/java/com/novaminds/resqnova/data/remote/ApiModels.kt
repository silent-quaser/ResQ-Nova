package com.novaminds.resqnova.data.remote

import com.google.gson.annotations.SerializedName
import com.novaminds.resqnova.relay.SensorPayloadDto

data class HealthResponse(
    @SerializedName("status") val status: String,
    @SerializedName("service") val service: String? = null,
    @SerializedName("version") val version: String? = null,
    @SerializedName("demo_mode") val demoMode: Boolean? = null
)

data class PublicKeyResponse(
    @SerializedName("key_id") val keyId: String,
    @SerializedName("scheme") val scheme: String,
    @SerializedName("public_key_pem") val publicKeyPem: String,
    @SerializedName("public_key_spki_b64") val publicKeySpkiB64: String
)

data class IncidentCreateBody(
    @SerializedName("title") val title: String? = null,
    @SerializedName("description") val description: String = "",
    @SerializedName("location_name") val locationName: String,
    @SerializedName("corridor") val corridor: String = "Android Field Demo",
    @SerializedName("latitude") val latitude: Double? = null,
    @SerializedName("longitude") val longitude: Double? = null,
    @SerializedName("severity") val severity: String? = null,
    @SerializedName("alert_source") val alertSource: String,
    @SerializedName("transmission_method") val transmissionMethod: String = "Internet (FastAPI/MQTT)",
    @SerializedName("relay_hops") val relayHops: Int = 0,
    @SerializedName("idempotency_key") val idempotencyKey: String,
    @SerializedName("packet_id") val packetId: String,
    @SerializedName("location_accuracy_m") val locationAccuracyM: Double? = null,
    @SerializedName("location_status") val locationStatus: String = "pending",
    @SerializedName("client_timestamp") val clientTimestamp: String? = null,
    @SerializedName("is_real_relay") val isRealRelay: Boolean = false,
    @SerializedName("relay_node_path") val relayNodePath: List<String>? = null,
    @SerializedName("inference_source") val inferenceSource: String? = null,
    @SerializedName("rider_label") val riderLabel: String? = null,
    @SerializedName("device_label") val deviceLabel: String? = null,
    @SerializedName("alert_type") val alertType: String? = null,
    @SerializedName("internet_available") val internetAvailable: Boolean = true,
    @SerializedName("sms_available") val smsAvailable: Boolean = false,
    @SerializedName("sensor_data") val sensorData: SensorPayloadDto? = null
)

data class IncidentLocationUpdateBody(
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("location_accuracy_m") val locationAccuracyM: Double? = null,
    @SerializedName("location_name") val locationName: String? = null,
    @SerializedName("location_status") val locationStatus: String = "locked"
)

data class IncidentDto(
    @SerializedName("id") val id: String,
    @SerializedName("incident_code") val incidentCode: String,
    @SerializedName("status") val status: String,
    @SerializedName("severity") val severity: String,
    @SerializedName("transmission_method") val transmissionMethod: String? = null
)

data class IncidentCreateResponse(
    @SerializedName("duplicate") val duplicate: Boolean = false,
    @SerializedName("packet_id") val packetId: String? = null,
    @SerializedName("server_ack_id") val serverAckId: String? = null,
    @SerializedName("acknowledged_at") val acknowledgedAt: String? = null,
    @SerializedName("delivery_status") val deliveryStatus: String? = null,
    @SerializedName("incident") val incident: IncidentDto? = null
)

data class EnvelopeUploadResponse(
    @SerializedName("duplicate") val duplicate: Boolean = false,
    @SerializedName("status") val status: String,
    @SerializedName("packet_id") val packetId: String,
    @SerializedName("server_ack_id") val serverAckId: String? = null,
    @SerializedName("incident_id") val incidentId: String? = null,
    @SerializedName("incident_code") val incidentCode: String? = null,
    @SerializedName("acknowledged_at") val acknowledgedAt: String? = null,
    @SerializedName("hop_count") val hopCount: Int = 0,
    @SerializedName("channel") val channel: String? = null
)

data class RelayStatusResponse(
    @SerializedName("found") val found: Boolean = false,
    @SerializedName("packet_id") val packetId: String,
    @SerializedName("delivery_status") val deliveryStatus: String,
    @SerializedName("server_ack_id") val serverAckId: String? = null,
    @SerializedName("incident_id") val incidentId: String? = null,
    @SerializedName("incident_code") val incidentCode: String? = null,
    @SerializedName("hop_count") val hopCount: Int? = null,
    @SerializedName("acknowledged_at") val acknowledgedAt: String? = null
)
