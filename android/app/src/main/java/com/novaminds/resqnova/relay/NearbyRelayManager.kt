package com.novaminds.resqnova.relay

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.novaminds.resqnova.data.local.QueuedEmergencyAlert
import com.novaminds.resqnova.data.local.RelayLogEntry
import com.novaminds.resqnova.data.local.ResQNovaDao
import com.novaminds.resqnova.data.prefs.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.nio.charset.StandardCharsets
import java.time.Instant

data class DiscoveredPeer(
    val endpointId: String,
    val endpointName: String
)

data class PendingConnection(
    val endpointId: String,
    val endpointName: String,
    val authDigits: String,
    val isIncoming: Boolean
)

data class RelayRadioState(
    val isAdvertising: Boolean = false,
    val isDiscovering: Boolean = false,
    val discoveredPeers: List<DiscoveredPeer> = emptyList(),
    val connectedEndpoints: Map<String, String> = emptyMap(), // endpointId -> endpointName
    val pendingConnection: PendingConnection? = null,
    val lastStatusMessage: String = "Idle — enable Volunteer Relay or SOS Broadcast on physical devices.",
    val lastError: String? = null
)

/**
 * Real device-to-device offline emergency relay powered by Google Nearby Connections API.
 *
 * Protocol invariants:
 * - Strategy.P2P_CLUSTER (Bluetooth / BLE / Wi-Fi Direct — zero mobile internet needed).
 * - Explicit user consent & verification digits before accepting any connection.
 * - Transfers ONLY public-key-sealed `RelayEnvelope` objects (Phone B cannot read rider payload).
 * - Persists received envelopes in Room, deduplicates by `packetId`, enforces TTL & `maxHops`.
 * - Sends explicit `ACK` frames back to Phone A (both "stored_on_relay" and backend "acknowledged").
 * - Never substitutes a simulated transfer for a real Nearby Connections transfer.
 *
 * Requires 2+ physical Android devices for field verification.
 */
class NearbyRelayManager(
    private val context: Context,
    private val dao: ResQNovaDao,
    private val settings: SettingsStore,
    private val onEnvelopeReceivedFromPeer: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client by lazy { Nearby.getConnectionsClient(context) }

    private val _state = MutableStateFlow(RelayRadioState())
    val state: StateFlow<RelayRadioState> = _state.asStateFlow()

    private val serviceId = "com.novaminds.resqnova.relay"
    private val strategy = Strategy.P2P_CLUSTER

    // Pending envelopes to flush immediately once a peer connects
    private val pendingOutgoingPacketIds = mutableSetOf<String>()

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type != Payload.Type.BYTES) return
            val bytes = payload.asBytes() ?: return
            val json = String(bytes, StandardCharsets.UTF_8)
            val peerName = _state.value.connectedEndpoints[endpointId] ?: endpointId
            handleIncomingWireFrame(endpointId, peerName, json)
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.status == PayloadTransferUpdate.Status.FAILURE) {
                updateState { it.copy(lastError = "Payload transfer failed with endpoint $endpointId.") }
                log("system", "error", endpointId, "Nearby payload transfer failed.")
            }
        }
    }

    private val connectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // Require explicit consent + verification digits before exchanging data
            updateState {
                it.copy(
                    pendingConnection = PendingConnection(
                        endpointId = endpointId,
                        endpointName = info.endpointName,
                        authDigits = info.authenticationDigits,
                        isIncoming = info.isIncomingConnection
                    ),
                    lastStatusMessage = "Verify code ${info.authenticationDigits} with ${info.endpointName} to connect."
                )
            }
            log("system", "connected", info.endpointName, "Connection initiated (auth code: ${info.authenticationDigits}). Awaiting user consent.")
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            val pending = _state.value.pendingConnection
            val resolvedName = pending?.endpointName ?: endpointId
            updateState { it.copy(pendingConnection = null) }

            if (result.status.isSuccess) {
                updateState {
                    it.copy(
                        connectedEndpoints = it.connectedEndpoints + (endpointId to resolvedName),
                        lastStatusMessage = "Connected to $resolvedName via Nearby P2P.",
                        lastError = null
                    )
                }
                log("system", "connected", resolvedName, "Nearby P2P connection established.")
                flushPendingPacketsToEndpoint(endpointId, resolvedName)
            } else {
                val msg = "Connection rejected or failed (status ${result.status.statusCode})."
                updateState { it.copy(lastError = msg, lastStatusMessage = msg) }
                log("system", "error", resolvedName, msg)
            }
        }

        override fun onDisconnected(endpointId: String) {
            val name = _state.value.connectedEndpoints[endpointId] ?: endpointId
            updateState {
                it.copy(
                    connectedEndpoints = it.connectedEndpoints - endpointId,
                    lastStatusMessage = "Disconnected from $name."
                )
            }
            log("system", "disconnected", name, "Peer disconnected.")
        }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (info.serviceId != serviceId) return
            val peer = DiscoveredPeer(endpointId, info.endpointName)
            updateState { st ->
                val list = (st.discoveredPeers.filterNot { it.endpointId == endpointId } + peer)
                st.copy(
                    discoveredPeers = list,
                    lastStatusMessage = "Found nearby ResQ-Nova peer: ${info.endpointName}"
                )
            }
            log("system", "discovered", info.endpointName, "Discovered opted-in peer via Nearby Connections.")
        }

        override fun onEndpointLost(endpointId: String) {
            updateState { st ->
                st.copy(discoveredPeers = st.discoveredPeers.filterNot { it.endpointId == endpointId })
            }
        }
    }

    fun startAdvertising(roleTag: String) {
        val localName = "RQ-${roleTag}-${settings.deviceLabel.take(12)}"
        val options = AdvertisingOptions.Builder().setStrategy(strategy).build()
        client.startAdvertising(localName, serviceId, connectionCallback, options)
            .addOnSuccessListener {
                updateState {
                    it.copy(
                        isAdvertising = true,
                        lastStatusMessage = "Advertising as $localName (Nearby P2P).",
                        lastError = null
                    )
                }
                log("system", "advertised", localName, "Started Nearby advertising.")
            }
            .addOnFailureListener { exc ->
                val msg = "Nearby advertising failed: ${exc.message}"
                updateState { it.copy(isAdvertising = false, lastError = msg, lastStatusMessage = msg) }
                log("system", "error", localName, msg)
            }
    }

    fun startDiscovery() {
        val options = DiscoveryOptions.Builder().setStrategy(strategy).build()
        client.startDiscovery(serviceId, discoveryCallback, options)
            .addOnSuccessListener {
                updateState {
                    it.copy(
                        isDiscovering = true,
                        lastStatusMessage = "Scanning for nearby ResQ-Nova devices...",
                        lastError = null
                    )
                }
            }
            .addOnFailureListener { exc ->
                val msg = "Nearby discovery failed: ${exc.message}"
                updateState { it.copy(isDiscovering = false, lastError = msg, lastStatusMessage = msg) }
                log("system", "error", "scanner", msg)
            }
    }

    fun requestConnection(endpointId: String, endpointName: String) {
        val localName = "RQ-${settings.deviceLabel.take(14)}"
        client.requestConnection(localName, endpointId, connectionCallback)
            .addOnSuccessListener {
                updateState { it.copy(lastStatusMessage = "Connecting to $endpointName...") }
            }
            .addOnFailureListener { exc ->
                val msg = "Connect request to $endpointName failed: ${exc.message}"
                updateState { it.copy(lastError = msg, lastStatusMessage = msg) }
                log("system", "error", endpointName, msg)
            }
    }

    fun acceptPendingConnection() {
        val pending = _state.value.pendingConnection ?: return
        client.acceptConnection(pending.endpointId, payloadCallback)
            .addOnFailureListener { exc ->
                updateState { it.copy(lastError = "Accept failed: ${exc.message}", pendingConnection = null) }
            }
    }

    fun rejectPendingConnection() {
        val pending = _state.value.pendingConnection ?: return
        client.rejectConnection(pending.endpointId)
        updateState { it.copy(pendingConnection = null, lastStatusMessage = "Rejected connection from ${pending.endpointName}.") }
    }

    fun queuePacketForRelayBroadcast(packetId: String) {
        pendingOutgoingPacketIds.add(packetId)
        val connected = _state.value.connectedEndpoints
        if (connected.isNotEmpty()) {
            connected.forEach { (id, name) -> flushPendingPacketsToEndpoint(id, name) }
        }
        if (!_state.value.isAdvertising) startAdvertising("SOS")
        if (!_state.value.isDiscovering) startDiscovery()
    }

    fun sendPacketToAllConnected(packetId: String) {
        pendingOutgoingPacketIds.add(packetId)
        val connected = _state.value.connectedEndpoints
        if (connected.isEmpty()) {
            updateState { it.copy(lastStatusMessage = "No connected nearby peer yet. Start scanning or connect first.") }
            return
        }
        connected.forEach { (id, name) -> flushPendingPacketsToEndpoint(id, name) }
    }

    fun sendAckToConnectedPeers(ack: RelayAckFrame) {
        val bytes = NearbyWireFrame.ofAck(ack).toJson().toByteArray(StandardCharsets.UTF_8)
        _state.value.connectedEndpoints.forEach { (endpointId, peerName) ->
            client.sendPayload(endpointId, Payload.fromBytes(bytes))
                .addOnSuccessListener {
                    log(ack.packetId, "ack_sent", peerName, "Returned ACK (${ack.status}) to peer.")
                }
        }
    }

    private fun flushPendingPacketsToEndpoint(endpointId: String, peerName: String) {
        scope.launch {
            val idsToSend = if (pendingOutgoingPacketIds.isNotEmpty()) {
                pendingOutgoingPacketIds.toList()
            } else {
                dao.getUploadCandidates().filter { it.envelopeJson != null }.map { it.packetId }
            }
            for (pktId in idsToSend) {
                val alert = dao.getAlertByPacketId(pktId) ?: continue
                val envJson = alert.envelopeJson ?: continue
                val env = RelayEnvelope.fromJson(envJson) ?: continue
                if (!env.canForward()) {
                    if (env.isExpired()) {
                        dao.markExpired(System.currentTimeMillis())
                        log(pktId, "expired", peerName, "Packet expired before Nearby transfer.")
                    }
                    continue
                }
                val wireBytes = NearbyWireFrame.ofEnvelope(env).toJson().toByteArray(StandardCharsets.UTF_8)
                client.sendPayload(endpointId, Payload.fromBytes(wireBytes))
                    .addOnSuccessListener {
                        scope.launch {
                            val nextHop = env.hopCount + 1
                            val nextPath = (env.relayNodePath + peerName).joinToString(" → ")
                            dao.markForwarded(pktId, nextHop, nextPath)
                            pendingOutgoingPacketIds.remove(pktId)
                            updateState { st -> st.copy(lastStatusMessage = "Sent encrypted packet $pktId to $peerName.") }
                            log(pktId, "sent", peerName, "Transferred encrypted envelope over Nearby Connections (hop #$nextHop).")
                        }
                    }
                    .addOnFailureListener { exc ->
                        log(pktId, "error", peerName, "Send failed: ${exc.message}")
                    }
            }
        }
    }

    private fun handleIncomingWireFrame(endpointId: String, peerName: String, rawJson: String) {
        val frame = NearbyWireFrame.fromJson(rawJson)
        if (frame == null) {
            log("unknown", "error", peerName, "Malformed Nearby frame ignored.")
            return
        }
        when (frame.type) {
            NearbyWireFrame.TYPE_ENVELOPE -> {
                val env = frame.envelope ?: return
                handleIncomingEnvelope(endpointId, peerName, env)
            }
            NearbyWireFrame.TYPE_ACK -> {
                val ack = frame.ack ?: return
                handleIncomingAck(peerName, ack)
            }
        }
    }

    private fun handleIncomingEnvelope(endpointId: String, peerName: String, incoming: RelayEnvelope) {
        scope.launch {
            val now = System.currentTimeMillis()
            if (incoming.isExpired(now)) {
                log(incoming.packetId, "expired", peerName, "Rejected expired envelope (TTL elapsed).")
                return@launch
            }
            if (incoming.hopCount >= incoming.maxHops) {
                log(incoming.packetId, "error", peerName, "Rejected envelope exceeding max hops (${incoming.maxHops}).")
                return@launch
            }

            val existing = dao.getAlertByPacketId(incoming.packetId)
            if (existing != null) {
                log(incoming.packetId, "duplicate_dropped", peerName, "Duplicate packet ignored safely.")
                if (existing.status == "acknowledged") {
                    val ack = RelayAckFrame(
                        packetId = existing.packetId,
                        status = "acknowledged",
                        incidentCode = existing.incidentCode,
                        serverAckId = existing.serverAckId,
                        acknowledgedAt = existing.acknowledgedAt,
                        relayedBy = settings.deviceLabel
                    )
                    client.sendPayload(endpointId, Payload.fromBytes(NearbyWireFrame.ofAck(ack).toJson().toByteArray(StandardCharsets.UTF_8)))
                }
                return@launch
            }

            // Record hop without reading or storing ANY rider plaintext on Phone B!
            val updatedEnv = incoming.withAddedHop("Phone B (${settings.deviceLabel})")
            val row = QueuedEmergencyAlert(
                packetId = updatedEnv.packetId,
                role = "relay",
                clientTimestamp = Instant.ofEpochMilli(updatedEnv.createdAtMs).toString(),
                createdAtMillis = updatedEnv.createdAtMs,
                expiresAtMillis = updatedEnv.expiresAtMs,
                ttlSeconds = updatedEnv.ttlSeconds,
                hopCount = updatedEnv.hopCount,
                maxHops = updatedEnv.maxHops,
                status = "stored_on_relay",
                transmissionMode = "nearby_p2p_received",
                envelopeJson = updatedEnv.toJson(),
                relayNodePathCsv = updatedEnv.relayNodePath.joinToString(" → ")
            )
            dao.insertAlertIgnore(row)
            log(
                updatedEnv.packetId,
                "received",
                peerName,
                "Stored encrypted envelope (hop ${updatedEnv.hopCount}/${updatedEnv.maxHops}). Rider payload remains unreadable on this relay device."
            )
            updateState { it.copy(lastStatusMessage = "Received encrypted packet ${updatedEnv.packetId} from $peerName!") }

            // Return intermediate receipt ACK to Phone A (NOT a backend delivery ACK!)
            val receiptAck = RelayAckFrame(
                packetId = updatedEnv.packetId,
                status = "stored_on_relay",
                relayedBy = settings.deviceLabel
            )
            client.sendPayload(
                endpointId,
                Payload.fromBytes(NearbyWireFrame.ofAck(receiptAck).toJson().toByteArray(StandardCharsets.UTF_8))
            )

            // Trigger immediate upload attempt on Phone B if online
            onEnvelopeReceivedFromPeer(updatedEnv.packetId)
        }
    }

    private fun handleIncomingAck(peerName: String, ack: RelayAckFrame) {
        scope.launch {
            if (ack.status == "acknowledged" && !ack.serverAckId.isNullOrBlank()) {
                dao.markAcknowledged(
                    packetId = ack.packetId,
                    incidentCode = ack.incidentCode,
                    serverAckId = ack.serverAckId,
                    acknowledgedAt = ack.acknowledgedAt,
                    mode = "nearby_p2p_acknowledged",
                    hopCount = (dao.getAlertByPacketId(ack.packetId)?.hopCount ?: 1).coerceAtLeast(1)
                )
                updateState { it.copy(lastStatusMessage = "Backend ACK received via ${ack.relayedBy.ifBlank { peerName }}: ${ack.incidentCode ?: ack.packetId}!") }
                log(ack.packetId, "ack_received", peerName, "Verified backend ACK (${ack.incidentCode ?: ack.serverAckId}) returned from relay peer.")
            } else if (ack.status == "stored_on_relay") {
                val cur = dao.getAlertByPacketId(ack.packetId)
                if (cur != null && cur.status != "acknowledged") {
                    dao.markForwarded(ack.packetId, cur.hopCount.coerceAtLeast(1), cur.relayNodePathCsv)
                    log(ack.packetId, "forwarded", peerName, "Peer confirmed encrypted envelope is stored and awaiting internet upload.")
                }
            }
        }
    }

    fun stopAll() {
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        updateState {
            RelayRadioState(lastStatusMessage = "Nearby radio stopped.")
        }
    }

    private fun updateState(transform: (RelayRadioState) -> RelayRadioState) {
        _state.value = transform(_state.value)
    }

    private fun log(packetId: String, type: String, peer: String, detail: String) {
        scope.launch {
            dao.insertRelayLog(
                RelayLogEntry(
                    packetId = packetId,
                    eventType = type,
                    peerName = peer,
                    detail = detail
                )
            )
        }
    }
}
