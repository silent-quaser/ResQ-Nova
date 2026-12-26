package com.novaminds.resqnova.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.data.local.QueuedEmergencyAlert
import com.novaminds.resqnova.data.local.RelayLogEntry
import com.novaminds.resqnova.relay.RelayRadioState
import com.novaminds.resqnova.ui.components.CheckCircleBadge
import com.novaminds.resqnova.ui.components.CrossCircleBadge
import com.novaminds.resqnova.ui.components.ExpandableSection
import com.novaminds.resqnova.ui.components.KeyValueRow
import com.novaminds.resqnova.ui.components.LockSmallIcon
import com.novaminds.resqnova.ui.theme.BgSecondary
import com.novaminds.resqnova.ui.theme.BgWhite
import com.novaminds.resqnova.ui.theme.BorderLight
import com.novaminds.resqnova.ui.theme.DisabledGray
import com.novaminds.resqnova.ui.theme.DividerGray
import com.novaminds.resqnova.ui.theme.EmergencyOrange
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.OrangeSoftBg
import com.novaminds.resqnova.ui.theme.SuccessTeal
import com.novaminds.resqnova.ui.theme.TealSoftBg
import com.novaminds.resqnova.ui.theme.TextMuted
import com.novaminds.resqnova.ui.theme.TextPrimary
import com.novaminds.resqnova.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class StepState { PENDING, ACTIVE, DONE, ERROR }

@Composable
fun RelayScreen(
    isOnline: Boolean,
    volunteerRelayEnabled: Boolean,
    relayState: RelayRadioState,
    alerts: List<QueuedEmergencyAlert>,
    relayLogs: List<RelayLogEntry>,
    onToggleVolunteerRelay: (Boolean) -> Unit,
    onStartScan: () -> Unit,
    onStopRadio: () -> Unit,
    onConnectPeer: (String, String) -> Unit,
    onAcceptConnection: () -> Unit,
    onRejectConnection: () -> Unit,
    onBroadcastPacket: (String) -> Unit,
    onSendToConnected: (String) -> Unit,
    onRetryUpload: () -> Unit
) {
    var diagnosticsExpanded by remember { mutableStateOf(false) }

    // Derive strictly real state from actual Room queue + Nearby radio state
    val latestOriginAlert = alerts.firstOrNull { it.role == "origin" }
    val latestRelayAlert = alerts.firstOrNull { it.role == "relay" }
    val activeAlert = if (volunteerRelayEnabled && latestRelayAlert != null) latestRelayAlert else (latestOriginAlert ?: latestRelayAlert)

    val hasError = !relayState.lastError.isNullOrBlank() || activeAlert?.status in listOf("expired", "failed")
    val isRetrying = (activeAlert?.retryCount ?: 0) > 0 && activeAlert?.status != "acknowledged" && activeAlert?.status != "expired"
    val isAcknowledged = activeAlert?.status == "acknowledged" && !activeAlert.incidentCode.isNullOrBlank()
    val isForwarded = activeAlert?.status in listOf("forwarded", "stored_on_relay")
    val isQueued = activeAlert?.status == "pending"
    val isPeerConnected = relayState.connectedEndpoints.isNotEmpty()
    val isAwaitingConsent = relayState.pendingConnection != null
    val isPeerFound = relayState.discoveredPeers.isNotEmpty()
    val isScanning = relayState.isAdvertising || relayState.isDiscovering

    val (headline, subtitle, headerState) = when {
        isAcknowledged -> Triple(
            "SOS delivered",
            if (isOnline) "Server confirmed receipt" else "Your phone is still offline",
            StepState.DONE
        )
        hasError -> Triple(
            if (activeAlert?.status == "expired") "Packet expired" else "Delivery failed",
            relayState.lastError ?: activeAlert?.lastError ?: "Check radio permissions and retry",
            StepState.ERROR
        )
        isAwaitingConsent -> Triple(
            "Verify connection",
            "Confirm the 4-digit code matches the other phone",
            StepState.ACTIVE
        )
        isForwarded -> Triple(
            if (volunteerRelayEnabled) "Encrypted packet stored" else "Waiting for server confirmation",
            if (volunteerRelayEnabled) "Ready to upload when internet is available" else "Sent to nearby volunteer phone",
            StepState.ACTIVE
        )
        isRetrying -> Triple(
            "Retrying delivery",
            "Attempt #${activeAlert?.retryCount ?: 1} pending connection",
            StepState.ACTIVE
        )
        isPeerConnected -> Triple(
            "Volunteer connected",
            "${relayState.connectedEndpoints.size} nearby peer connected",
            StepState.DONE
        )
        isPeerFound -> Triple(
            "Volunteer discovered",
            "Tap Connect to verify & transfer",
            StepState.ACTIVE
        )
        isQueued -> Triple(
            "SOS queued offline",
            "Saved locally — waiting for nearby volunteer or internet",
            StepState.ACTIVE
        )
        isScanning -> Triple(
            "Searching for volunteers",
            if (volunteerRelayEnabled) "Volunteer mode active — listening for SOS" else "Scanning nearby Bluetooth & Wi-Fi",
            StepState.ACTIVE
        )
        volunteerRelayEnabled -> Triple(
            "Volunteer mode ready",
            "Ready to receive encrypted nearby alerts",
            StepState.ACTIVE
        )
        else -> Triple(
            "Waiting for an emergency",
            if (isOnline) "Internet connected • Relay standby" else "Your phone is offline • Relay standby",
            StepState.PENDING
        )
    }

    // Real milestone states (Rider vs Volunteer role)
    val step1 = when {
        volunteerRelayEnabled && activeAlert?.role == "relay" ->
            Triple("Volunteer mode active", null, StepState.DONE)
        activeAlert?.envelopeJson != null ->
            Triple("SOS encrypted", null, StepState.DONE)
        isQueued ->
            Triple("SOS queued locally", null, StepState.ACTIVE)
        volunteerRelayEnabled ->
            Triple("Volunteer mode active", null, if (isScanning) StepState.ACTIVE else StepState.PENDING)
        else ->
            Triple("SOS encrypted", "No active packet yet", StepState.PENDING)
    }

    val step2 = when {
        isAcknowledged || isForwarded ->
            Triple(
                if (volunteerRelayEnabled && activeAlert?.role == "relay") "Encrypted packet stored" else "Volunteer connected",
                if (volunteerRelayEnabled && activeAlert?.role == "relay") "Payload unreadable on this device" else null,
                StepState.DONE
            )
        isPeerConnected ->
            Triple("Volunteer connected", "${relayState.connectedEndpoints.size} peer ready", StepState.DONE)
        isAwaitingConsent || isPeerFound || isScanning ->
            Triple(
                if (isAwaitingConsent) "Awaiting verification" else "Searching for volunteers",
                null,
                StepState.ACTIVE
            )
        hasError ->
            Triple("Relay connection error", relayState.lastError, StepState.ERROR)
        else ->
            Triple(
                if (volunteerRelayEnabled) "Waiting for encrypted SOS" else "Volunteer connected",
                null,
                StepState.PENDING
            )
    }

    val step3 = when {
        isAcknowledged ->
            Triple("Server confirmed", activeAlert?.incidentCode, StepState.DONE)
        activeAlert?.status in listOf("expired", "failed") ->
            Triple("Server confirmation failed", activeAlert?.lastError, StepState.ERROR)
        isForwarded || isRetrying ->
            Triple("Waiting for server confirmation", "No ambulance dispatched.", StepState.ACTIVE)
        else ->
            Triple("Server confirmed", null, StepState.PENDING)
    }

    // Link animation activates ONLY during genuine active transfer/scanning
    val link1Active = !isAcknowledged && (isScanning || isPeerFound || isAwaitingConsent || isPeerConnected)
    val link1Done = isForwarded || isAcknowledged || isPeerConnected
    val link2Active = !isAcknowledged && (isForwarded || isRetrying)
    val link2Done = isAcknowledged

    val pendingQueue = alerts.filter { it.status in listOf("pending", "stored_on_relay", "forwarded") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgWhite)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Offline relay",
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextPrimary,
            letterSpacing = (-0.5).sp
        )

        // Dynamic Status Header Row
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusGlyph(headerState, size = 34.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = headline,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = when (headerState) {
                        StepState.DONE -> SuccessTeal
                        StepState.ERROR -> EmergencyRed
                        StepState.ACTIVE -> EmergencyOrange
                        StepState.PENDING -> TextPrimary
                    }
                )
                Text(text = subtitle, fontSize = 13.sp, color = TextSecondary)
            }
        }

        // Visual 3-Entity Transmission Diagram (Rider Phone -> Volunteer Phone -> Server)
        RelayFlowDiagram(
            isOffline = !isOnline,
            volunteerConnected = isPeerConnected || isForwarded || isAcknowledged || volunteerRelayEnabled,
            serverConfirmed = isAcknowledged,
            serverError = activeAlert?.status in listOf("expired", "failed"),
            link1Active = link1Active,
            link1Done = link1Done,
            link2Active = link2Active,
            link2Done = link2Done
        )

        // Explicit 4-Digit Consent Verification Card
        relayState.pendingConnection?.let { pending ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = OrangeSoftBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, EmergencyOrange.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Verify nearby connection", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("Peer: ${pending.endpointName}", fontSize = 13.sp, color = TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = pending.authDigits,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        color = EmergencyOrange,
                        letterSpacing = 4.sp
                    )
                    Text("Confirm this code matches the other phone before accepting.", fontSize = 12.sp, color = TextSecondary)
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onAcceptConnection,
                            modifier = Modifier.weight(1f).height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SuccessTeal),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Accept", fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = onRejectConnection,
                            modifier = Modifier.weight(1f).height(46.dp),
                            border = BorderStroke(1.dp, EmergencyRed),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Decline", color = EmergencyRed, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        // Vertical Milestone Timeline
        Column(modifier = Modifier.padding(start = 4.dp)) {
            listOf(step1, step2, step3).forEachIndexed { idx, (label, detail, state) ->
                RelayTimelineRow(
                    title = label,
                    subtitle = detail,
                    state = state,
                    showConnector = idx < 2,
                    connectorColor = if (state == StepState.DONE) SuccessTeal else DisabledGray
                )
            }
        }

        // Privacy & Encryption Indicator Bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = BgSecondary,
            shape = RoundedCornerShape(10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LockSmallIcon(color = TextSecondary, size = 18.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (volunteerRelayEnabled && activeAlert?.role == "relay")
                        "Encrypted envelope — rider data is hidden"
                    else
                        "Only the server can read your SOS",
                    fontSize = 14.sp,
                    color = TextSecondary,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        HorizontalDivider(color = DividerGray)

        // Volunteer Mode Toggle Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Volunteer mode", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(
                    text = if (volunteerRelayEnabled) "Listening for encrypted alerts nearby." else "No ambulance dispatched.",
                    fontSize = 13.sp,
                    color = TextSecondary
                )
            }
            Switch(
                checked = volunteerRelayEnabled,
                onCheckedChange = onToggleVolunteerRelay,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = SuccessTeal,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = DisabledGray
                )
            )
        }

        // Quick Nearby Radio Actions
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onStartScan,
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Scan peers", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = onStopRadio,
                modifier = Modifier.weight(1f).height(48.dp),
                border = BorderStroke(1.dp, BorderLight),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Stop radio", color = TextPrimary, fontWeight = FontWeight.SemiBold) }
        }

        // Discovered Peers
        if (relayState.discoveredPeers.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = BgWhite,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, BorderLight)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Nearby volunteers found", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    relayState.discoveredPeers.forEach { peer ->
                        val connected = relayState.connectedEndpoints.containsKey(peer.endpointId)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(peer.endpointName, fontSize = 14.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
                            if (connected) {
                                Text("Connected", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SuccessTeal)
                            } else {
                                OutlinedButton(
                                    onClick = { onConnectPeer(peer.endpointId, peer.endpointName) },
                                    shape = RoundedCornerShape(10.dp)
                                ) { Text("Connect", fontSize = 12.sp, color = NavyPrimary) }
                            }
                        }
                    }
                }
            }
        }

        // Offline Packet Queue (only shown when packets exist)
        if (pendingQueue.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = BgSecondary,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, BorderLight)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Offline queue (${pendingQueue.size})", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    pendingQueue.forEach { pkt ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            KeyValueRow("Packet", pkt.packetId, NavyPrimary)
                            KeyValueRow("Hops", "${pkt.hopCount}/${pkt.maxHops}")
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onBroadcastPacket(pkt.packetId) },
                                    enabled = pkt.envelopeJson != null,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) { Text("Broadcast", fontSize = 12.sp) }
                                Button(
                                    onClick = { onSendToConnected(pkt.packetId) },
                                    enabled = pkt.envelopeJson != null && isPeerConnected,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmergencyOrange),
                                    shape = RoundedCornerShape(10.dp)
                                ) { Text("Send now", fontSize = 12.sp) }
                            }
                        }
                    }
                    Button(
                        onClick = onRetryUpload,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Retry server upload", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }

        // Expandable Technical Radio Diagnostics
        ExpandableSection(
            title = "Radio diagnostics",
            subtitle = "Peer count, advertising/scan state & event log",
            expanded = diagnosticsExpanded,
            onToggle = { diagnosticsExpanded = !diagnosticsExpanded }
        ) {
            KeyValueRow("Internet", if (isOnline) "ONLINE" else "OFFLINE", if (isOnline) SuccessTeal else EmergencyRed)
            KeyValueRow("Advertising", if (relayState.isAdvertising) "ACTIVE" else "OFF")
            KeyValueRow("Scanning", if (relayState.isDiscovering) "ACTIVE" else "OFF")
            KeyValueRow("Connected peers", relayState.connectedEndpoints.size.toString())
            Spacer(Modifier.height(4.dp))
            Text(relayState.lastStatusMessage, fontSize = 12.sp, color = TextSecondary)
            relayState.lastError?.let {
                Text("Error: $it", fontSize = 12.sp, color = EmergencyRed, fontWeight = FontWeight.SemiBold)
            }
            if (relayLogs.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = DividerGray)
                Spacer(Modifier.height(6.dp))
                val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                relayLogs.take(12).forEach { log ->
                    Text(
                        "${fmt.format(Date(log.timestampMillis))} • ${log.eventType.uppercase()}: ${log.detail}",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RelayFlowDiagram(
    isOffline: Boolean,
    volunteerConnected: Boolean,
    serverConfirmed: Boolean,
    serverError: Boolean,
    link1Active: Boolean,
    link1Done: Boolean,
    link2Active: Boolean,
    link2Done: Boolean
) {
    val dashTransition = rememberInfiniteTransition(label = "relayFlow")
    val phase by dashTransition.animateFloat(
        initialValue = 0f,
        targetValue = 28f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "dashPhase"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Entity 1: Rider Phone
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(84.dp)) {
            RiderPhoneVector(isOffline = isOffline)
            Spacer(Modifier.height(8.dp))
            Text("You", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        }

        // Animated Arrow 1
        RelayArrowConnector(
            active = link1Active,
            done = link1Done,
            dotted = !link1Done,
            phase = if (link1Active) phase else 0f,
            modifier = Modifier.weight(1f)
        )

        // Entity 2: Volunteer Phone
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(84.dp)) {
            VolunteerPhoneVector(active = volunteerConnected)
            Spacer(Modifier.height(8.dp))
            Text("Volunteer", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        }

        // Animated Arrow 2
        RelayArrowConnector(
            active = link2Active,
            done = link2Done,
            dotted = link2Active && !link2Done,
            phase = if (link2Active) phase else 0f,
            modifier = Modifier.weight(1f)
        )

        // Entity 3: Emergency Server
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(84.dp)) {
            ServerEntityVector(confirmed = serverConfirmed, error = serverError)
            Spacer(Modifier.height(8.dp))
            Text("Server", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        }
    }
}

@Composable
private fun RelayArrowConnector(
    active: Boolean,
    done: Boolean,
    dotted: Boolean,
    phase: Float,
    modifier: Modifier = Modifier
) {
    val color = when {
        done || active -> EmergencyOrange
        else -> DisabledGray
    }
    Canvas(modifier = modifier.height(24.dp).padding(bottom = 14.dp)) {
        val y = size.height / 2f
        val endX = size.width - 6f
        val effect = if (dotted) PathEffect.dashPathEffect(floatArrayOf(10f, 10f), -phase) else null
        drawLine(
            color = color,
            start = Offset(4f, y),
            end = Offset(endX - 6f, y),
            strokeWidth = 6f,
            cap = StrokeCap.Round,
            pathEffect = effect
        )
        val head = Path().apply {
            moveTo(endX - 16f, y - 9f)
            lineTo(endX, y)
            lineTo(endX - 16f, y + 9f)
            close()
        }
        drawPath(head, color = color)
    }
}

@Composable
private fun RiderPhoneVector(isOffline: Boolean) {
    Canvas(modifier = Modifier.size(width = 58.dp, height = 74.dp)) {
        val w = size.width; val h = size.height
        val stroke = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(NavyPrimary, Offset(6f, 4f), Size(w - 12f, h - 8f), CornerRadius(12f), style = stroke)
        drawLine(NavyPrimary, Offset(w * 0.40f, 12f), Offset(w * 0.60f, 12f), strokeWidth = 3.5f, cap = StrokeCap.Round)
        // Wi-Fi symbol inside screen
        val wifiColor = if (isOffline) NavyPrimary else SuccessTeal
        val cx = w / 2f; val cy = h * 0.56f
        drawArc(wifiColor, -140f, 100f, false, Offset(cx - 18f, cy - 22f), Size(36f, 36f), style = Stroke(3.8f, cap = StrokeCap.Round))
        drawArc(wifiColor, -140f, 100f, false, Offset(cx - 11f, cy - 13f), Size(22f, 22f), style = Stroke(3.8f, cap = StrokeCap.Round))
        drawCircle(wifiColor, radius = 3.2f, center = Offset(cx, cy - 1f))
        if (isOffline) {
            drawLine(EmergencyOrange, Offset(cx - 18f, cy + 4f), Offset(cx + 18f, cy - 24f), strokeWidth = 4.5f, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun VolunteerPhoneVector(active: Boolean) {
    Canvas(modifier = Modifier.size(width = 58.dp, height = 74.dp)) {
        val w = size.width; val h = size.height
        val stroke = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(NavyPrimary, Offset(6f, 4f), Size(w - 12f, h - 8f), CornerRadius(12f), style = stroke)
        drawLine(NavyPrimary, Offset(w * 0.40f, 12f), Offset(w * 0.60f, 12f), strokeWidth = 3.5f, cap = StrokeCap.Round)
        // Teal people silhouette inside phone
        val pColor = if (active) SuccessTeal else DisabledGray
        drawCircle(pColor, radius = 6.5f, center = Offset(w * 0.43f, h * 0.43f))
        drawArc(pColor, 180f, 180f, true, Offset(w * 0.25f, h * 0.51f), Size(w * 0.36f, h * 0.24f))
        drawCircle(pColor, radius = 5.2f, center = Offset(w * 0.66f, h * 0.45f))
        drawArc(pColor, 180f, 180f, true, Offset(w * 0.52f, h * 0.53f), Size(w * 0.28f, h * 0.20f))
    }
}

@Composable
private fun ServerEntityVector(confirmed: Boolean, error: Boolean) {
    Box(modifier = Modifier.size(width = 76.dp, height = 74.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(width = 66.dp, height = 68.dp)) {
            val w = size.width; val h = size.height
            val stroke = Stroke(width = 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val slotH = h * 0.25f
            for (i in 0..2) {
                val top = 4f + i * (slotH + 6f)
                drawRoundRect(NavyPrimary, Offset(3f, top), Size(w - 6f, slotH), CornerRadius(8f), style = stroke)
                drawCircle(NavyPrimary, radius = 3.2f, center = Offset(16f, top + slotH / 2f))
                drawCircle(NavyPrimary, radius = 3.2f, center = Offset(28f, top + slotH / 2f))
            }
        }
        if (confirmed) {
            Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                CheckCircleBadge(bg = SuccessTeal, size = 26.dp)
            }
        } else if (error) {
            Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                CrossCircleBadge(bg = EmergencyRed, size = 26.dp)
            }
        }
    }
}

@Composable
private fun StatusGlyph(state: StepState, size: androidx.compose.ui.unit.Dp) {
    when (state) {
        StepState.DONE -> CheckCircleBadge(bg = SuccessTeal, size = size)
        StepState.ERROR -> CrossCircleBadge(bg = EmergencyRed, size = size)
        StepState.ACTIVE -> CircularProgressIndicator(
            modifier = Modifier.size(size - 4.dp),
            color = EmergencyOrange,
            trackColor = OrangeSoftBg,
            strokeWidth = 3.5.dp
        )
        StepState.PENDING -> Box(
            modifier = Modifier
                .size(size - 6.dp)
                .background(DisabledGray.copy(alpha = 0.45f), CircleShape)
        )
    }
}

@Composable
private fun RelayTimelineRow(
    title: String,
    subtitle: String?,
    state: StepState,
    showConnector: Boolean,
    connectorColor: Color
) {
    Row(verticalAlignment = Alignment.Top) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(30.dp)) {
            StatusGlyph(state, size = 26.dp)
            if (showConnector) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(34.dp)
                        .background(connectorColor)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.padding(top = 2.dp, bottom = 14.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (state == StepState.PENDING) TextMuted else TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = if (state == StepState.ERROR) EmergencyRed else TextSecondary
                )
            }
        }
    }
}
