package com.novaminds.resqnova.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.data.local.RideRecord
import com.novaminds.resqnova.relay.RelayRadioState
import com.novaminds.resqnova.service.SensorTelemetry
import com.novaminds.resqnova.ui.components.ContourBackground
import com.novaminds.resqnova.ui.components.NavMotorcycleIcon
import com.novaminds.resqnova.ui.components.PinIcon
import com.novaminds.resqnova.ui.components.RadioWaveIcon
import com.novaminds.resqnova.ui.theme.BgWhite
import com.novaminds.resqnova.ui.theme.EmergencyOrange
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.EmergencyRedDark
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.SuccessTeal
import com.novaminds.resqnova.ui.theme.TextPrimary
import com.novaminds.resqnova.ui.theme.TextSecondary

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
    val pulseTransition = rememberInfiniteTransition(label = "sosPulse")
    val outerScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "outerRing"
    )
    val midScale by pulseTransition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "midRing"
    )

    val heading = when {
        telemetry.isMonitoring && !telemetry.isPaused -> "Ride in progress"
        telemetry.isPaused -> "Ride paused"
        else -> "Ready to ride"
    }

    val (gpsLabel, gpsColor) = when {
        telemetry.hasGpsLocation -> "GPS connected" to SuccessTeal
        telemetry.isMonitoring -> "Searching for GPS" to EmergencyOrange
        else -> "GPS ready on ride or SOS" to TextSecondary
    }

    val (linkLabel, linkColor) = when {
        isOnline && relayState.connectedEndpoints.isNotEmpty() ->
            "Internet on • ${relayState.connectedEndpoints.size} relay connected" to SuccessTeal
        isOnline && pendingAlerts > 0 ->
            "Internet on • Syncing $pendingAlerts alert(s)" to EmergencyOrange
        isOnline ->
            "Internet connected • Direct upload ready" to SuccessTeal
        relayState.connectedEndpoints.isNotEmpty() ->
            "No internet • Relay connected" to SuccessTeal
        volunteerRelayEnabled || relayState.isAdvertising || relayState.isDiscovering ->
            "No internet • Relay available" to EmergencyOrange
        else ->
            "No internet • Relay available" to EmergencyOrange
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgWhite)
    ) {
        ContourBackground(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Heading + live GPS status
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = heading,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary,
                    letterSpacing = (-0.6).sp
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PinIcon(color = gpsColor, size = 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = gpsLabel,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextSecondary
                    )
                    if (pendingAlerts > 0) {
                        Spacer(Modifier.width(10.dp))
                        Surface(color = Color(0xFFFFF0E5), shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = "$pendingAlerts pending",
                                color = EmergencyOrange,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f, fill = true).height(26.dp))

            // Large circular SOS button with concentric pulse rings
            Box(
                modifier = Modifier.size(280.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(274.dp)
                        .scale(outerScale)
                        .background(EmergencyRed.copy(alpha = 0.08f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(226.dp)
                        .scale(midScale)
                        .background(EmergencyRed.copy(alpha = 0.14f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(176.dp)
                        .shadow(14.dp, CircleShape, ambientColor = EmergencyRed, spotColor = EmergencyRed)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFFEF232C), EmergencyRed, EmergencyRedDark)
                            )
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onManualSos
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "SOS",
                        color = Color.White,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.5.sp
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "Tap to send a demo alert",
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.weight(1f, fill = true).height(28.dp))

            // Full-width navy Start Ride button with motorcycle icon
            Button(
                onClick = onStartRide,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
            ) {
                NavMotorcycleIcon(color = Color.White, size = 24.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = if (telemetry.isMonitoring) "View active ride" else "Start ride",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(Modifier.height(18.dp))

            // Dynamic internet & relay availability line
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenRelay() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                RadioWaveIcon(color = linkColor, size = 20.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = linkLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
