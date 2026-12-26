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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.data.local.QueuedEmergencyAlert
import com.novaminds.resqnova.data.local.RideRecord
import com.novaminds.resqnova.ui.components.KeyValueRow
import com.novaminds.resqnova.ui.components.SectionCard
import com.novaminds.resqnova.ui.components.formatAlertStatusLabel
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.SafeGreen
import com.novaminds.resqnova.ui.theme.TextMuted
import com.novaminds.resqnova.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    alerts: List<QueuedEmergencyAlert>,
    rides: List<RideRecord>,
    onRetryUpload: () -> Unit,
    onCheckStatus: (String) -> Unit
) {
    val timeFmt = SimpleDateFormat("dd MMM, HH:mm:ss", Locale.getDefault())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Emergency Alerts & History", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = NavyPrimary)
        Text(
            "An alert is shown as ACK BY BACKEND only after FastAPI confirms storage with a server acknowledgement ID.",
            fontSize = 12.sp,
            color = TextSecondary
        )

        Button(
            onClick = onRetryUpload,
            modifier = Modifier.fillMaxWidth().height(46.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("Sync / Retry Pending Alerts", fontWeight = FontWeight.Bold)
        }

        if (alerts.isEmpty()) {
            SectionCard(title = "Emergency Alerts") {
                Text("No alerts generated yet. Use Manual SOS or Simulate Crash to test.", fontSize = 12.sp, color = TextMuted)
            }
        } else {
            alerts.forEach { a ->
                val (statusLabel, statusColor) = formatAlertStatusLabel(a.status)
                SectionCard(title = "Packet ${a.packetId} · ${a.role.uppercase()}") {
                    KeyValueRow("Delivery State", statusLabel, statusColor)
                    KeyValueRow("Incident ID", a.incidentCode ?: "Not yet assigned by backend")
                    KeyValueRow("Server ACK ID", a.serverAckId?.take(14) ?: "Awaiting backend ACK", if (a.serverAckId != null) SafeGreen else TextMuted)
                    KeyValueRow("Created", timeFmt.format(Date(a.createdAtMillis)))
                    KeyValueRow("Transmission Mode", a.transmissionMode)
                    KeyValueRow("Relay Hops", "${a.hopCount} / ${a.maxHops}")
                    KeyValueRow("Retries", a.retryCount.toString())
                    if (a.role == "origin") {
                        KeyValueRow(
                            "GPS Location",
                            if (a.latitude != null && a.longitude != null)
                                "${String.format("%.5f", a.latitude)}, ${String.format("%.5f", a.longitude)}" +
                                    (a.locationAccuracyM?.let { " (±${it.toInt()}m)" } ?: "")
                            else "Unavailable"
                        )
                        KeyValueRow("Severity Estimate", a.estimatedSeverity ?: "—")
                        KeyValueRow("Classification", a.predictedClass ?: "—")
                        KeyValueRow("Source", a.inferenceSource ?: "—")
                    } else {
                        Text(
                            "Privacy enforced: Rider identity, GPS, and sensor data are encrypted inside this envelope and unreadable on this relay phone.",
                            fontSize = 11.sp,
                            color = SafeGreen
                        )
                    }
                    if (a.relayNodePathCsv.isNotBlank()) {
                        KeyValueRow("Path", a.relayNodePathCsv)
                    }
                    a.lastError?.let {
                        Spacer(Modifier.height(4.dp))
                        Text("Last Error: $it", fontSize = 11.sp, color = EmergencyRed)
                    }
                    if (a.status != "acknowledged" && a.status != "expired") {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onCheckStatus(a.packetId) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) { Text("Verify ACK Status on Backend", fontSize = 12.sp) }
                    }
                }
            }
        }

        SectionCard(title = "SMS Fallback Notice") {
            Text(
                "SIMULATED ONLY: This prototype does NOT transmit live SMS messages or call 112/108 emergency services.",
                fontSize = 12.sp,
                color = TextSecondary
            )
        }

        SectionCard(title = "Recent Ride Log (${rides.size})") {
            if (rides.isEmpty()) {
                Text("No rides recorded yet.", fontSize = 12.sp, color = TextMuted)
            } else {
                rides.take(10).forEach { r ->
                    KeyValueRow(
                        "${timeFmt.format(Date(r.startedAtMillis))} (${r.status})",
                        "${r.durationSec}s · ${String.format("%.2f", r.distanceMeters / 1000.0)}km · ${String.format("%.1f", r.peakImpactG)}g"
                    )
                }
            }
        }
    }
}
