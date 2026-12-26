package com.novaminds.resqnova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.data.local.QueuedEmergencyAlert
import com.novaminds.resqnova.data.local.RideRecord
import com.novaminds.resqnova.ui.components.CheckCircleBadge
import com.novaminds.resqnova.ui.components.ChevronIcon
import com.novaminds.resqnova.ui.components.CrossCircleBadge
import com.novaminds.resqnova.ui.components.ExpandableSection
import com.novaminds.resqnova.ui.components.KeyValueRow
import com.novaminds.resqnova.ui.theme.BgSecondary
import com.novaminds.resqnova.ui.theme.BgWhite
import com.novaminds.resqnova.ui.theme.DisabledGray
import com.novaminds.resqnova.ui.theme.DividerGray
import com.novaminds.resqnova.ui.theme.EmergencyOrange
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.EmergencyRedBg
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

@Composable
fun HistoryScreen(
    alerts: List<QueuedEmergencyAlert>,
    rides: List<RideRecord>,
    onRetryUpload: () -> Unit,
    onCheckStatus: (String) -> Unit
) {
    val dateHeaderFmt = remember { SimpleDateFormat("d MMMM yyyy", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    var expandedPacketId by remember { mutableStateOf<String?>(alerts.firstOrNull()?.packetId) }
    var ridesExpanded by remember { mutableStateOf(false) }

    val grouped = remember(alerts) {
        alerts.groupBy { dateHeaderFmt.format(Date(it.createdAtMillis)) }
    }
    val hasPending = alerts.any { it.status in listOf("pending", "stored_on_relay", "forwarded") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgWhite)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Alert history",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
                letterSpacing = (-0.5).sp
            )
            if (hasPending) {
                Button(
                    onClick = onRetryUpload,
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("Sync", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }

        if (alerts.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = BgSecondary,
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("No alerts yet", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Send a demo Manual SOS or run a simulated crash from Ride to see delivery timelines here.",
                        fontSize = 13.sp,
                        color = TextSecondary
                    )
                }
            }
        } else {
            grouped.forEach { (dateLabel, items) ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = dateLabel,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    HorizontalDivider(color = DividerGray)

                    items.forEach { alert ->
                        val isExpanded = expandedPacketId == alert.packetId
                        HistoryAlertCard(
                            alert = alert,
                            timeLabel = timeFmt.format(Date(alert.createdAtMillis)),
                            expanded = isExpanded,
                            onToggle = {
                                expandedPacketId = if (isExpanded) null else alert.packetId
                            },
                            onRetry = onRetryUpload,
                            onCheckStatus = { onCheckStatus(alert.packetId) }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        ExpandableSection(
            title = "Ride history (${rides.size})",
            subtitle = "Recorded monitoring sessions",
            expanded = ridesExpanded,
            onToggle = { ridesExpanded = !ridesExpanded }
        ) {
            if (rides.isEmpty()) {
                Text("No rides recorded yet.", fontSize = 13.sp, color = TextMuted)
            } else {
                rides.take(10).forEach { r ->
                    KeyValueRow(
                        "${timeFmt.format(Date(r.startedAtMillis))} • ${r.status.replaceFirstChar { it.uppercase() }}",
                        "${r.durationSec}s • ${String.format("%.2f", r.distanceMeters / 1000.0)} km"
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryAlertCard(
    alert: QueuedEmergencyAlert,
    timeLabel: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRetry: () -> Unit,
    onCheckStatus: () -> Unit
) {
    val isAck = alert.status == "acknowledged"
    val isFailed = alert.status in listOf("expired", "failed")
    val isRelay = alert.role == "relay" || alert.hopCount > 0 || alert.transmissionMode.contains("nearby", ignoreCase = true)

    val title = when {
        alert.role == "relay" -> "Relayed alert"
        (alert.alertSource ?: "").contains("Manual SOS", ignoreCase = true) -> "Manual SOS"
        (alert.inferenceSource ?: "").contains("Replayed", ignoreCase = true) -> "Simulated crash"
        else -> "Auto detection"
    }
    val modeLabel = if (isRelay) "Via nearby volunteer" else "Direct connection"
    val displayId = alert.incidentCode ?: alert.packetId

    val expandedBg = when {
        isAck -> TealSoftBg
        isFailed -> EmergencyRedBg
        else -> OrangeSoftBg
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (expanded) expandedBg else BgWhite)
            .clickable { onToggle() }
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                isAck -> CheckCircleBadge(bg = SuccessTeal, size = 28.dp)
                isFailed -> CrossCircleBadge(bg = EmergencyRed, size = 28.dp)
                else -> CheckCircleBadge(bg = EmergencyOrange, size = 28.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(modeLabel, fontSize = 13.sp, color = TextSecondary)
                Text(displayId, fontSize = 12.sp, color = TextMuted)
            }
            Text(timeLabel, fontSize = 13.sp, color = TextSecondary)
            Spacer(Modifier.width(8.dp))
            ChevronIcon(color = TextSecondary, expanded = expanded, size = 18.dp)
        }

        if (expanded) {
            Spacer(Modifier.height(14.dp))
            // Vertical delivery timeline using REAL packet status
            val sentDone = isAck || alert.status in listOf("forwarded", "stored_on_relay")
            val serverDone = isAck
            val steps = if (isRelay) {
                listOf(
                    Triple("Sent to volunteer", sentDone, isFailed && !sentDone),
                    Triple("Received by server", serverDone, isFailed && sentDone),
                    Triple("Receipt returned", serverDone, false)
                )
            } else {
                listOf(
                    Triple("Alert queued", true, false),
                    Triple("Received by server", serverDone, isFailed),
                    Triple("Server confirmed", serverDone, false)
                )
            }

            Column(modifier = Modifier.padding(start = 18.dp)) {
                steps.forEachIndexed { idx, (label, done, err) ->
                    Row(verticalAlignment = Alignment.Top) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(24.dp)) {
                            when {
                                done -> CheckCircleBadge(bg = SuccessTeal, size = 22.dp)
                                err -> CrossCircleBadge(bg = EmergencyRed, size = 22.dp)
                                else -> Box(
                                    modifier = Modifier
                                        .padding(top = 3.dp)
                                        .width(14.dp)
                                        .height(14.dp)
                                        .background(DisabledGray, RoundedCornerShape(7.dp))
                                )
                            }
                            if (idx < steps.size - 1) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .height(22.dp)
                                        .background(if (done) SuccessTeal else DisabledGray)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = label,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (done || err) TextPrimary else TextMuted,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }
                }
            }

            if (alert.role == "relay") {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Encrypted relay packet — rider identity and location are hidden on this device.",
                    fontSize = 12.sp,
                    color = SuccessTeal
                )
            } else if (!alert.lastError.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text("Error: ${alert.lastError}", fontSize = 12.sp, color = EmergencyRed)
            }

            if (!isAck && !isFailed) {
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onCheckStatus,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Check ACK", fontSize = 12.sp, color = NavyPrimary) }
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Retry upload", fontSize = 12.sp) }
                }
            }
        }
    }
    if (!expanded) {
        HorizontalDivider(color = DividerGray, modifier = Modifier.padding(top = 4.dp))
    }
}
