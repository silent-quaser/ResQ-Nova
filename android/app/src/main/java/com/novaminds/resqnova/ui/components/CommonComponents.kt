package com.novaminds.resqnova.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.ui.theme.BorderGray
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.EmergencyRedBg
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.OrangeBg
import com.novaminds.resqnova.ui.theme.OrangeHighlight
import com.novaminds.resqnova.ui.theme.SafeGreen
import com.novaminds.resqnova.ui.theme.SafeGreenBg
import com.novaminds.resqnova.ui.theme.SurfaceWhite
import com.novaminds.resqnova.ui.theme.TextMuted
import com.novaminds.resqnova.ui.theme.TextPrimary
import com.novaminds.resqnova.ui.theme.TextSecondary

@Composable
fun DemoModeBanner() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(NavyPrimary)
            .padding(horizontal = 16.dp, vertical = 7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "RESQ-NOVA  ·  TEAM NOVA MINDS",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
            Surface(
                color = OrangeHighlight,
                shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    text = "DEMO MODE",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SurfaceWhite,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, BorderGray)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (title != null) {
                Text(
                    text = title.uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextMuted,
                    letterSpacing = 0.6.sp
                )
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable
fun StatusBadge(label: String, isOk: Boolean, warn: Boolean = false) {
    val bg = when {
        warn -> OrangeBg
        isOk -> SafeGreenBg
        else -> EmergencyRedBg
    }
    val fg = when {
        warn -> OrangeHighlight
        isOk -> SafeGreen
        else -> EmergencyRed
    }
    Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(fg, CircleShape)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                color = fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun KeyValueRow(key: String, value: String, valueColor: Color = TextPrimary) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = key, fontSize = 13.sp, color = TextSecondary)
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}

@Composable
fun SensorWaveform(samplesG: List<Float>, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp),
        color = Color(0xFF0A162B),
        shape = RoundedCornerShape(8.dp)
    ) {
        Canvas(modifier = Modifier.padding(8.dp)) {
            val w = size.width
            val h = size.height
            val maxG = 8f
            // Draw 1g and 3g reference lines
            val y1g = h - (1f / maxG) * h
            val y3g = h - (3f / maxG) * h
            drawLine(Color(0xFF334155), Offset(0f, y1g), Offset(w, y1g), strokeWidth = 1f)
            drawLine(Color(0xFFEA580C), Offset(0f, y3g), Offset(w, y3g), strokeWidth = 1.5f)

            if (samplesG.size >= 2) {
                val path = Path()
                val step = w / (samplesG.size - 1).coerceAtLeast(1)
                samplesG.forEachIndexed { idx, g ->
                    val clamped = g.coerceIn(0f, maxG)
                    val x = idx * step
                    val y = h - (clamped / maxG) * h
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = Color(0xFF38BDF8), style = Stroke(width = 3f))
            }
        }
    }
}

fun formatAlertStatusLabel(status: String): Pair<String, Color> = when (status) {
    "acknowledged" -> "ACK BY BACKEND" to SafeGreen
    "forwarded" -> "FORWARDED (AWAITING ACK)" to OrangeHighlight
    "stored_on_relay" -> "STORED ON RELAY" to OrangeHighlight
    "pending" -> "PENDING (LOCAL QUEUE)" to OrangeHighlight
    "expired" -> "EXPIRED" to EmergencyRed
    "cancelled_safe" -> "CANCELLED SAFE" to SafeGreen
    else -> status.uppercase() to TextMuted
}
