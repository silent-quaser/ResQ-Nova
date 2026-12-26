package com.novaminds.resqnova.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.service.SensorTelemetry
import com.novaminds.resqnova.ui.components.ClockSmallIcon
import com.novaminds.resqnova.ui.components.ExpandableSection
import com.novaminds.resqnova.ui.components.KeyValueRow
import com.novaminds.resqnova.ui.components.NavMotorcycleIcon
import com.novaminds.resqnova.ui.components.PinIcon
import com.novaminds.resqnova.ui.components.RealTimeWaveform
import com.novaminds.resqnova.ui.theme.BgWhite
import com.novaminds.resqnova.ui.theme.DividerGray
import com.novaminds.resqnova.ui.theme.EmergencyOrange
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.SuccessTeal
import com.novaminds.resqnova.ui.theme.TextMuted
import com.novaminds.resqnova.ui.theme.TextPrimary
import com.novaminds.resqnova.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RideScreen(
    telemetry: SensorTelemetry,
    onStartRide: () -> Unit,
    onPauseResume: () -> Unit,
    onEndRide: () -> Unit,
    onSimulateCrash: (String) -> Unit
) {
    var advancedExpanded by remember { mutableStateOf(false) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(telemetry.isMonitoring, telemetry.isPaused) {
        while (telemetry.isMonitoring && !telemetry.isPaused) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val elapsedSec = telemetry.rideStartMillis?.let { ((nowMs - it) / 1000L).coerceAtLeast(0L) } ?: 0L
    val hh = elapsedSec / 3600
    val mm = (elapsedSec % 3600) / 60
    val ss = elapsedSec % 60
    val durationFormatted = String.format("%02d:%02d:%02d", hh, mm, ss)

    val speedKmh = telemetry.gpsSpeedKmh ?: 0f
    val maxGaugeSpeed = 120f
    val animatedSpeed by animateFloatAsState(
        targetValue = speedKmh.coerceIn(0f, maxGaugeSpeed),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "speedNeedle"
    )

    val statusDotColor = when {
        telemetry.isMonitoring && !telemetry.isPaused -> SuccessTeal
        telemetry.isPaused -> EmergencyOrange
        else -> Color(0xFF94A3B8)
    }
    val statusHeading = when {
        telemetry.isMonitoring && !telemetry.isPaused -> "Ride in progress"
        telemetry.isPaused -> "Ride paused"
        else -> "Ready to ride"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgWhite)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Heading
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(12.dp).background(statusDotColor, CircleShape))
            Spacer(Modifier.width(10.dp))
            Text(
                text = statusHeading,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary,
                letterSpacing = (-0.5).sp
            )
        }

        // Semicircular Speedometer Gauge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(width = 300.dp, height = 195.dp)) {
                val strokeWidth = 14f
                val arcSize = Size(size.width - 30f, (size.width - 30f))
                val topLeft = Offset(15f, 16f)
                val center = Offset(size.width / 2f, topLeft.y + arcSize.height / 2f)
                val outerRadius = arcSize.width / 2f

                // Outer Navy semicircle arc
                drawArc(
                    color = NavyPrimary,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )

                // Tick marks inside the arc
                val totalTicks = 24
                for (i in 0..totalTicks) {
                    val fraction = i.toFloat() / totalTicks
                    val angleDeg = 180.0 + fraction * 180.0
                    val rad = Math.toRadians(angleDeg)
                    val isMajor = i % 4 == 0
                    val innerR = outerRadius - if (isMajor) 34f else 24f
                    val outerR = outerRadius - 12f
                    val p1 = Offset(center.x + (innerR * cos(rad)).toFloat(), center.y + (innerR * sin(rad)).toFloat())
                    val p2 = Offset(center.x + (outerR * cos(rad)).toFloat(), center.y + (outerR * sin(rad)).toFloat())
                    drawLine(
                        color = if (isMajor) EmergencyOrange else EmergencyOrange.copy(alpha = 0.7f),
                        start = p1,
                        end = p2,
                        strokeWidth = if (isMajor) 5f else 3f,
                        cap = StrokeCap.Round
                    )
                }

                // Animated orange needle driven by REAL GPS speed
                val needleDeg = 180.0 + (animatedSpeed / maxGaugeSpeed) * 180.0
                val needleRad = Math.toRadians(needleDeg)
                val needleStartR = outerRadius - 78f
                val needleEndR = outerRadius - 16f
                val np1 = Offset(center.x + (needleStartR * cos(needleRad)).toFloat(), center.y + (needleStartR * sin(needleRad)).toFloat())
                val np2 = Offset(center.x + (needleEndR * cos(needleRad)).toFloat(), center.y + (needleEndR * sin(needleRad)).toFloat())
                drawLine(EmergencyOrange, np1, np2, strokeWidth = 10f, cap = StrokeCap.Round)
                drawCircle(EmergencyOrange, radius = 9f, center = np1)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 56.dp)
            ) {
                Text(
                    text = String.format("%.0f", animatedSpeed),
                    fontSize = 54.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary
                )
                Text(
                    text = "km/h",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary
                )
            }
        }

        // Duration | GPS Accuracy row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ClockSmallIcon(color = TextPrimary, size = 20.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = durationFormatted,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(DividerGray)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                PinIcon(color = if (telemetry.hasGpsLocation) TextPrimary else TextMuted, size = 20.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = telemetry.locationAccuracyM?.let { "GPS ±${it.toInt()} m" } ?: "GPS waiting",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (telemetry.hasGpsLocation) TextPrimary else TextSecondary
                )
            }
        }

        HorizontalDivider(color = DividerGray)

        // Live Motion Section (real hardware waveforms — zero fake noise)
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = "Live motion",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TextPrimary
            )

            // Acceleration waveform (teal)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.width(108.dp)) {
                    Text("Acceleration", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(
                        text = if (telemetry.hasAccelerometer)
                            String.format("±%.1f m/s²", telemetry.accelRangeMs2)
                        else "Unavailable",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                RealTimeWaveform(
                    samples = telemetry.waveformAccelDeltaMs2,
                    maxAbsScale = telemetry.accelRangeMs2.coerceAtLeast(1f),
                    lineColor = SuccessTeal,
                    modifier = Modifier.weight(1f)
                )
            }

            // Rotation / Gyroscope waveform (orange)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.width(108.dp)) {
                    Text("Rotation", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text(
                        text = if (telemetry.hasGyroscope)
                            String.format("±%.0f °/s", telemetry.gyroRangeDegPerSec)
                        else "Unavailable",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                RealTimeWaveform(
                    samples = telemetry.waveformGyroDegPerSec,
                    maxAbsScale = telemetry.gyroRangeDegPerSec.coerceAtLeast(10f),
                    lineColor = EmergencyOrange,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // Primary Ride Action Buttons
        if (!telemetry.isMonitoring) {
            Button(
                onClick = onStartRide,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
            ) {
                NavMotorcycleIcon(color = Color.White, size = 22.dp)
                Spacer(Modifier.width(10.dp))
                Text("Start ride", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        } else {
            OutlinedButton(
                onClick = onEndRide,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, NavyPrimary)
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .background(Color.Transparent)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(color = NavyPrimary, style = Stroke(width = 3.5f))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text("End ride", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
            }
            OutlinedButton(
                onClick = onPauseResume,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, DividerGray)
            ) {
                Text(
                    if (telemetry.isPaused) "Resume monitoring" else "Pause monitoring",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextSecondary
                )
            }
        }

        // Expandable Advanced Sensor Details
        ExpandableSection(
            title = "Advanced sensor details",
            subtitle = "Raw IMU axes, tilt, inactivity, ML status & demo simulation",
            expanded = advancedExpanded,
            onToggle = { advancedExpanded = !advancedExpanded }
        ) {
            KeyValueRow("Accel X / Y / Z (m/s²)", fmtVec(telemetry.accelX, telemetry.accelY, telemetry.accelZ))
            KeyValueRow("Gyro X / Y / Z (°/s)", fmtVec(telemetry.gyroXDeg, telemetry.gyroYDeg, telemetry.gyroZDeg))
            KeyValueRow("Motion Magnitude", telemetry.motionMagnitudeMs2?.let { String.format("%.2f m/s² (%.2f g)", it, telemetry.impactG ?: 0f) } ?: "Waiting")
            KeyValueRow("Peak Impact", String.format("%.2f g", telemetry.peakImpactG))
            KeyValueRow("Device Tilt", telemetry.deviceTiltDeg?.let { String.format("%.2f°", it) } ?: "—")
            KeyValueRow("Orientation Change", telemetry.orientationChangeDeg?.let { String.format("%.1f°", it) } ?: "—")
            KeyValueRow("Inactivity", String.format("%.2f s", telemetry.postImpactInactivitySec))
            KeyValueRow(
                "GPS Coordinates",
                if (telemetry.latitude != null && telemetry.longitude != null)
                    String.format("%.5f, %.5f", telemetry.latitude, telemetry.longitude)
                else "Unavailable"
            )
            val cls = telemetry.lastClassification
            if (cls != null) {
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = DividerGray)
                Spacer(Modifier.height(6.dp))
                KeyValueRow("ML Estimate", cls.predictedClass, if (cls.triggerConfirmation) EmergencyRed else SuccessTeal)
                KeyValueRow("Confidence", String.format("%.1f%%", cls.confidence * 100.0))
                KeyValueRow("Model", cls.modelName)
                KeyValueRow("Source", cls.source.label, EmergencyOrange)
                Text(cls.disclaimer, fontSize = 11.sp, color = TextMuted)
            }
            Spacer(Modifier.height(10.dp))
            Text("Simulate crash (safe demo)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onSimulateCrash("Minor") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                    Text("Minor", fontSize = 12.sp)
                }
                OutlinedButton(onClick = { onSimulateCrash("Severe") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                    Text("Severe", fontSize = 12.sp, color = EmergencyOrange)
                }
                Button(
                    onClick = { onSimulateCrash("Critical") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed)
                ) { Text("Critical", fontSize = 12.sp) }
            }
        }
    }
}

private fun fmtVec(x: Float?, y: Float?, z: Float?): String {
    if (x == null || y == null || z == null) return "Sensor unavailable"
    return String.format("%.2f, %.2f, %.2f", x, y, z)
}
