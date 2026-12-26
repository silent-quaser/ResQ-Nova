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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.data.local.RideRecord
import com.novaminds.resqnova.relay.RelayRadioState
import com.novaminds.resqnova.service.SensorTelemetry
import com.novaminds.resqnova.ui.components.KeyValueRow
import com.novaminds.resqnova.ui.components.SectionCard
import com.novaminds.resqnova.ui.components.StatusBadge
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.SafeGreen
import com.novaminds.resqnova.ui.theme.TextMuted
import com.novaminds.resqnova.ui.theme.TextPrimary
import com.novaminds.resqnova.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    telemetry: SensorTelemetry,
    isOnline: Boolean,
    relayState: RelayRadioState,
    volunteerRelayEnabled: Boolean,
    pendingAlerts: Int,
    rides: List<RideRecord>,
    onStartRide: () -> Unit,
    onManualSos: () -> Unit,
    onOpenRelay: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text(
                text = "ResQ-Nova Rider Safety",
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = NavyPrimary
            )
            Text(
                text = "Offline-first crash detection & peer-to-peer emergency relay. Prototype only — never dials real 112/108.",
                fontSize = 12.sp,
                color = TextSecondary
            )
        }

        // Protection Status
        SectionCard(title = "Rider Protection Status") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (telemetry.isMonitoring && !telemetry.isPaused) "ACTIVE"
                    else if (telemetry.isPaused) "PAUSED"
                    else "STANDBY",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (telemetry.isMonitoring && !telemetry.isPaused) SafeGreen else NavyPrimary
                )
                StatusBadge(
                    label = if (pendingAlerts > 0) "$pendingAlerts PENDING" else "QUEUE CLEAR",
                    isOk = pendingAlerts == 0,
                    warn = pendingAlerts > 0
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(telemetry.serviceMessage, fontSize = 12.sp, color = TextMuted)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onStartRide,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                ) {
                    Text(
                        if (telemetry.isMonitoring) "View Ride" else "Start Ride",
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = onOpenRelay,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(if (volunteerRelayEnabled) "Relay ON" else "Nearby Relay", color = NavyPrimary)
                }
            }
        }

        // Manual SOS Demo Action
        Button(
            onClick = onManualSos,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed)
        ) {
            Text(
                "MANUAL SOS (DEMO)",
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                letterSpacing = 0.6.sp
            )
        }

        // System Availability
        SectionCard(title = "Device & Link Readiness") {
            KeyValueRow(
                "Internet Connectivity",
                if (isOnline) "ONLINE" else "OFFLINE (Relay Ready)",
                if (isOnline) SafeGreen else EmergencyRed
            )
            KeyValueRow(
                "GPS Availability",
                if (telemetry.hasGpsLocation) "LOCKED (±${telemetry.locationAccuracyM?.toInt() ?: 0}m)" else "WAITING / DENIED",
                if (telemetry.hasGpsLocation) SafeGreen else TextMuted
            )
            KeyValueRow(
                "Accelerometer / Gyro",
                "${if (telemetry.hasAccelerometer) "Accel OK" else "Accel N/A"} · ${if (telemetry.hasGyroscope) "Gyro OK" else "Gyro N/A"}",
                if (telemetry.hasAccelerometer) SafeGreen else TextMuted
            )
            KeyValueRow(
                "Nearby P2P Relay",
                when {
                    relayState.connectedEndpoints.isNotEmpty() -> "${relayState.connectedEndpoints.size} Peer(s) Connected"
                    relayState.isAdvertising || relayState.isDiscovering -> "Scanning / Advertising"
                    volunteerRelayEnabled -> "Volunteer Mode Ready"
                    else -> "Standby"
                },
                if (relayState.connectedEndpoints.isNotEmpty()) SafeGreen else TextPrimary
            )
            KeyValueRow(
                "Pending Emergency Alerts",
                pendingAlerts.toString(),
                if (pendingAlerts > 0) EmergencyRed else SafeGreen
            )
        }

        // Recent Ride History
        SectionCard(title = "Recent Ride History") {
            if (rides.isEmpty()) {
                Text("No rides recorded yet. Tap Start Ride to acquire real IMU & GPS telemetry.", fontSize = 12.sp, color = TextMuted)
            } else {
                val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
                rides.take(5).forEach { ride ->
                    KeyValueRow(
                        "${fmt.format(Date(ride.startedAtMillis))} · ${ride.status.uppercase()}",
                        "${ride.durationSec}s · ${String.format("%.2f", ride.distanceMeters / 1000.0)} km"
                    )
                }
            }
        }
    }
}
