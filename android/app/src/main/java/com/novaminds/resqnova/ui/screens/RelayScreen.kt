package com.novaminds.resqnova.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.data.local.QueuedEmergencyAlert
import com.novaminds.resqnova.data.local.RelayLogEntry
import com.novaminds.resqnova.relay.RelayRadioState
import com.novaminds.resqnova.ui.components.KeyValueRow
import com.novaminds.resqnova.ui.components.SectionCard
import com.novaminds.resqnova.ui.components.StatusBadge
import com.novaminds.resqnova.ui.components.formatAlertStatusLabel
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.OrangeHighlight
import com.novaminds.resqnova.ui.theme.SafeGreen
import com.novaminds.resqnova.ui.theme.TextMuted
import com.novaminds.resqnova.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Offline Emergency Relay (P2P)", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = NavyPrimary)
        Text(
            "Uses real Google Nearby Connections (Bluetooth / Wi-Fi Direct). Phone B only forwards opaque RSA-OAEP+AES-256-GCM ciphertext and cannot read rider details. Physical 2-device testing required.",
            fontSize = 12.sp,
            color = TextSecondary
        )

        // Pending Verification Consent Dialog Card
        relayState.pendingConnection?.let { pending ->
            SectionCard(title = "Verify Nearby Connection Consent") {
                Text("Peer: ${pending.endpointName}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Verification Code: ${pending.authDigits}",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    color = OrangeHighlight
                )
                Text("Confirm this 4-digit code matches the other phone before connecting.", fontSize = 12.sp, color = TextSecondary)
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onAcceptConnection,
                        modifier = Modifier.weight(1f).height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SafeGreen),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Accept", fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = onRejectConnection,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) { Text("Decline", color = EmergencyRed, fontWeight = FontWeight.Bold) }
                }
            }
        }

        // Phone B — Volunteer Relay Opt-in
        SectionCard(title = "Phone B: Volunteer Relay Mode") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Act as Offline Relay Helper", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
                    Text(
                        if (volunteerRelayEnabled) "Advertising & scanning for nearby emergency packets."
                        else "Disabled. Turn ON on Phone B to accept encrypted alerts.",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
                Switch(
                    checked = volunteerRelayEnabled,
                    onCheckedChange = onToggleVolunteerRelay,
                    colors = SwitchDefaults.colors(checkedTrackColor = SafeGreen)
                )
            }
        }

        // Radio Status & Peer Discovery
        SectionCard(title = "Nearby Radio & Peers") {
            KeyValueRow("Internet", if (isOnline) "ONLINE (Can upload)" else "OFFLINE", if (isOnline) SafeGreen else EmergencyRed)
            KeyValueRow("Advertising", if (relayState.isAdvertising) "ACTIVE" else "OFF", if (relayState.isAdvertising) SafeGreen else TextMuted)
            KeyValueRow("Scanning", if (relayState.isDiscovering) "ACTIVE" else "OFF", if (relayState.isDiscovering) SafeGreen else TextMuted)
            KeyValueRow("Connected Peers", relayState.connectedEndpoints.size.toString(), if (relayState.connectedEndpoints.isNotEmpty()) SafeGreen else TextMuted)
            Spacer(Modifier.height(6.dp))
            Text(relayState.lastStatusMessage, fontSize = 12.sp, color = TextSecondary)
            relayState.lastError?.let {
                Text("Error: $it", fontSize = 12.sp, color = EmergencyRed, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onStartScan,
                    modifier = Modifier.weight(1f).height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("Scan Peers", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = onStopRadio,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("Stop Radio", color = NavyPrimary) }
            }

            if (relayState.discoveredPeers.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("DISCOVERED PEERS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                relayState.discoveredPeers.forEach { peer ->
                    val alreadyConnected = relayState.connectedEndpoints.containsKey(peer.endpointId)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(peer.endpointName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = NavyPrimary)
                        if (alreadyConnected) {
                            StatusBadge("CONNECTED", isOk = true)
                        } else {
                            OutlinedButton(
                                onClick = { onConnectPeer(peer.endpointId, peer.endpointName) },
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("Connect", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }

        // Offline Queue (Encrypted Envelopes)
        val queue = alerts.filter { it.status in listOf("pending", "stored_on_relay", "forwarded") }
        SectionCard(title = "Offline Packet Queue (${queue.size})") {
            if (queue.isEmpty()) {
                Text("No queued alerts waiting for relay or upload.", fontSize = 12.sp, color = TextMuted)
            } else {
                queue.forEach { a ->
                    val (label, color) = formatAlertStatusLabel(a.status)
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        KeyValueRow("Packet", a.packetId, NavyPrimary)
                        KeyValueRow("Role / Hops", "${a.role.uppercase()} · ${a.hopCount}/${a.maxHops}")
                        KeyValueRow("Status", label, color)
                        KeyValueRow("Encrypted Envelope", if (a.envelopeJson != null) "E2EE SEALED" else "NONE (Direct Only)", if (a.envelopeJson != null) SafeGreen else EmergencyRed)
                        Spacer(Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onBroadcastPacket(a.packetId) },
                                modifier = Modifier.weight(1f),
                                enabled = a.envelopeJson != null,
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("Broadcast P2P", fontSize = 11.sp) }
                            Button(
                                onClick = { onSendToConnected(a.packetId) },
                                modifier = Modifier.weight(1f),
                                enabled = a.envelopeJson != null && relayState.connectedEndpoints.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = OrangeHighlight),
                                shape = RoundedCornerShape(8.dp)
                            ) { Text("Send Now", fontSize = 11.sp, color = Color.White) }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = onRetryUpload,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("Retry Backend Upload (If Online)", fontWeight = FontWeight.Bold) }
            }
        }

        // Honest Relay Activity Log
        SectionCard(title = "Relay Event Log") {
            if (relayLogs.isEmpty()) {
                Text("No relay events recorded yet.", fontSize = 12.sp, color = TextMuted)
            } else {
                val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                relayLogs.take(15).forEach { log ->
                    Column(modifier = Modifier.padding(vertical = 3.dp)) {
                        Text(
                            "${fmt.format(Date(log.timestampMillis))} · ${log.eventType.uppercase()} (${log.packetId.take(12)})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary
                        )
                        Text(log.detail, fontSize = 11.sp, color = TextSecondary)
                    }
                }
            }
        }
    }
}
