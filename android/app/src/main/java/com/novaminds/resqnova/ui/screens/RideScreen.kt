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
import com.novaminds.resqnova.service.SensorTelemetry
import com.novaminds.resqnova.ui.components.KeyValueRow
import com.novaminds.resqnova.ui.components.SectionCard
import com.novaminds.resqnova.ui.components.SensorWaveform
import com.novaminds.resqnova.ui.components.StatusBadge
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.OrangeHighlight
import com.novaminds.resqnova.ui.theme.SafeGreen
import com.novaminds.resqnova.ui.theme.TextMuted
import com.novaminds.resqnova.ui.theme.TextSecondary

@Composable
fun RideScreen(
    telemetry: SensorTelemetry,
    onStartRide: () -> Unit,
    onPauseResume: () -> Unit,
    onEndRide: () -> Unit,
    onSimulateCrash: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Active Ride Monitoring", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = NavyPrimary)
            StatusBadge(
                label = when {
                    !telemetry.isMonitoring -> "STOPPED"
                    telemetry.isPaused -> "PAUSED"
                    else -> "LIVE"
                },
                isOk = telemetry.isMonitoring && !telemetry.isPaused,
                warn = telemetry.isPaused
            )
        }

        // Controls
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!telemetry.isMonitoring) {
                Button(
                    onClick = onStartRide,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                ) { Text("Start Ride", fontWeight = FontWeight.Bold) }
            } else {
                OutlinedButton(
                    onClick = onPauseResume,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(8.dp)
                ) { Text(if (telemetry.isPaused) "Resume" else "Pause", color = NavyPrimary, fontWeight = FontWeight.Bold) }
                Button(
                    onClick = onEndRide,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed)
                ) { Text("End Ride", fontWeight = FontWeight.Bold) }
            }
        }

        // Live Motion Waveform
        SectionCard(title = "Live Accelerometer Waveform (g-force, orange = 3g)") {
            SensorWaveform(telemetry.waveformG)
            Spacer(Modifier.height(8.dp))
            KeyValueRow("Motion Magnitude", telemetry.motionMagnitudeMs2?.let { String.format("%.2f m/s² (%.2f g)", it, telemetry.impactG ?: 0f) } ?: "Waiting for sensor")
            KeyValueRow("Peak Impact (Ride)", String.format("%.2f g", telemetry.peakImpactG))
            KeyValueRow("Post-Impact Inactivity", String.format("%.1f s", telemetry.postImpactInactivitySec))
        }

        // Raw Sensor Acquisition
        SectionCard(title = "Live Smartphone Sensors (Real Hardware)") {
            KeyValueRow("Accel X / Y / Z (m/s²)", fmtVec(telemetry.accelX, telemetry.accelY, telemetry.accelZ))
            KeyValueRow("Gyro X / Y / Z (deg/s)", fmtVec(telemetry.gyroXDeg, telemetry.gyroYDeg, telemetry.gyroZDeg))
            KeyValueRow("Device Tilt", telemetry.deviceTiltDeg?.let { String.format("%.1f°", it) } ?: "—")
            KeyValueRow("Orientation Change", telemetry.orientationChangeDeg?.let { String.format("%.1f°", it) } ?: "—")
            KeyValueRow("GPS Coordinates", if (telemetry.latitude != null && telemetry.longitude != null)
                String.format("%.5f, %.5f (±%.0fm)", telemetry.latitude, telemetry.longitude, telemetry.locationAccuracyM ?: 0f)
                else "Unavailable / Permission denied"
            )
            KeyValueRow("GPS Speed", telemetry.gpsSpeedKmh?.let { String.format("%.1f km/h", it) } ?: "Unavailable")
        }

        // On-device ML Classification Readout
        SectionCard(title = "Experimental Crash Severity Estimate") {
            val cls = telemetry.lastClassification
            if (cls == null) {
                Text("Start Ride or tap Simulate Crash below to run the Kotlin MLP model (crash_severity_model.json).", fontSize = 12.sp, color = TextMuted)
            } else {
                KeyValueRow("Predicted Class", cls.predictedClass, if (cls.triggerConfirmation) EmergencyRed else SafeGreen)
                KeyValueRow("Confidence", String.format("%.1f%%", cls.confidence * 100.0))
                KeyValueRow("Model", cls.modelName)
                KeyValueRow("Inference Source", cls.source.label, OrangeHighlight)
                if (cls.missingInputs.isNotEmpty()) {
                    KeyValueRow("Missing Sensors", cls.missingInputs.joinToString(", "), EmergencyRed)
                }
                Spacer(Modifier.height(4.dp))
                Text(cls.disclaimer, fontSize = 11.sp, color = TextMuted)
            }
        }

        // Safe Demo Trigger for Judges
        SectionCard(title = "Simulate Crash (Safe Judge Demo)") {
            Text(
                "Replays a deterministic synthetic sample vector through the exact on-device Kotlin MLP model and launches the 20-second confirmation screen.",
                fontSize = 12.sp,
                color = TextSecondary
            )
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onSimulateCrash("Minor") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)) {
                    Text("Minor", fontSize = 12.sp)
                }
                OutlinedButton(onClick = { onSimulateCrash("Severe") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)) {
                    Text("Severe", fontSize = 12.sp, color = OrangeHighlight)
                }
                Button(
                    onClick = { onSimulateCrash("Critical") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed)
                ) {
                    Text("Critical", fontSize = 12.sp)
                }
            }
        }
    }
}

private fun fmtVec(x: Float?, y: Float?, z: Float?): String {
    if (x == null || y == null || z == null) return "Sensor unavailable"
    return String.format("%.1f, %.1f, %.1f", x, y, z)
}
