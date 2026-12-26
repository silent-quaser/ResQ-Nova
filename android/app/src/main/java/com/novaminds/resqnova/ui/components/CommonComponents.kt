package com.novaminds.resqnova.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.ui.theme.BgWhite
import com.novaminds.resqnova.ui.theme.BorderLight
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
import kotlin.math.abs

/**
 * Branded navy app header respecting Android status bar insets (fixes overlap!).
 */
@Composable
fun DemoModeBanner() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(NavyPrimary)
            .statusBarsPadding()
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FoxBrandLogo(size = 30.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "ResQ-Nova",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp
                )
            }
            Surface(
                color = EmergencyOrange,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "DEMO",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * Clean 5-tab bottom navigation bar matching reference screenshots with crisp vector icons
 * and soft orange active pill background.
 */
@Composable
fun ResQNovaBottomBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    val labels = listOf("Home", "Ride", "Relay", "History", "Settings")
    Surface(color = BgWhite, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(thickness = 1.dp, color = DividerGray)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                labels.forEachIndexed { idx, label ->
                    val selected = selectedTab == idx
                    val fg = if (selected) EmergencyOrange else TextPrimary
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) OrangeSoftBg else Color.Transparent)
                            .clickable { onSelectTab(idx) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when (idx) {
                            0 -> NavHomeIcon(fg, size = 22.dp)
                            1 -> NavMotorcycleIcon(fg, size = 22.dp)
                            2 -> NavRelayNodesIcon(fg, size = 22.dp)
                            3 -> NavHistoryIcon(fg, size = 22.dp)
                            else -> NavSettingsIcon(fg, size = 22.dp)
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = fg,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Subtle topographic contour-line background used on the Home screen.
 */
@Composable
fun ContourBackground(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = this.size.width
        val h = this.size.height
        val lineColor = Color(0xFFEDF1F5)
        val stroke = Stroke(width = 2.5f)
        for (i in 0..7) {
            val offset = i * 44f
            // Top-right contour arcs
            val tr = Path().apply {
                moveTo(w * 0.45f - offset * 0.3f, 0f)
                cubicTo(w * 0.55f, h * 0.14f + offset * 0.35f, w * 0.85f - offset * 0.25f, h * 0.25f + offset * 0.2f, w, h * 0.28f + offset * 0.45f)
            }
            drawPath(tr, color = lineColor, style = stroke)
            // Bottom-left contour arcs
            val bl = Path().apply {
                moveTo(0f, h * 0.45f + offset * 0.35f)
                cubicTo(w * 0.24f + offset * 0.25f, h * 0.52f, w * 0.32f, h * 0.72f - offset * 0.15f, w * 0.58f, h)
            }
            drawPath(bl, color = lineColor, style = stroke)
        }
    }
}

/**
 * Real-time bounded waveform line chart (zero fake/random noise).
 */
@Composable
fun RealTimeWaveform(
    samples: List<Float>,
    maxAbsScale: Float,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.height(38.dp)) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        if (samples.size < 2) {
            drawLine(lineColor.copy(alpha = 0.35f), Offset(0f, midY), Offset(w, midY), strokeWidth = 2.5f, cap = StrokeCap.Round)
            return@Canvas
        }
        val scale = maxAbsScale.coerceAtLeast(0.1f)
        val step = w / (samples.size - 1).coerceAtLeast(1)
        val path = Path()
        samples.forEachIndexed { idx, value ->
            val norm = (value / scale).coerceIn(-1f, 1f)
            val x = idx * step
            val y = midY - norm * (midY * 0.88f)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path,
            color = lineColor,
            style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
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
        color = BgWhite,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, BorderLight)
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
fun ExpandableSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = BgWhite,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, BorderLight)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle() }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                    if (subtitle != null) {
                        Text(subtitle, fontSize = 12.sp, color = TextSecondary)
                    }
                }
                ChevronIcon(color = TextSecondary, expanded = expanded)
            }
            if (expanded) {
                HorizontalDivider(thickness = 1.dp, color = DividerGray)
                Column(modifier = Modifier.padding(14.dp)) {
                    content()
                }
            }
        }
    }
}

@Composable
fun StatusBadge(label: String, isOk: Boolean, warn: Boolean = false) {
    val bg = when {
        warn -> OrangeSoftBg
        isOk -> TealSoftBg
        else -> EmergencyRedBg
    }
    val fg = when {
        warn -> EmergencyOrange
        isOk -> SuccessTeal
        else -> EmergencyRed
    }
    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(7.dp).background(fg, CircleShape))
            Spacer(Modifier.width(5.dp))
            Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun KeyValueRow(key: String, value: String, valueColor: Color = TextPrimary) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(key, fontSize = 13.sp, color = TextSecondary)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}

@Composable
fun SensorWaveform(samplesG: List<Float>, modifier: Modifier = Modifier) {
    RealTimeWaveform(
        samples = samplesG.map { abs(it - 1f) },
        maxAbsScale = 4f,
        lineColor = SuccessTeal,
        modifier = modifier.fillMaxWidth()
    )
}

fun formatAlertStatusLabel(status: String): Pair<String, Color> = when (status) {
    "acknowledged" -> "Delivered" to SuccessTeal
    "forwarded" -> "Sent to volunteer" to EmergencyOrange
    "stored_on_relay" -> "Stored on relay" to EmergencyOrange
    "pending" -> "Queued offline" to EmergencyOrange
    "expired" -> "Expired" to EmergencyRed
    "cancelled_safe" -> "Cancelled safe" to SuccessTeal
    "failed" -> "Delivery failed" to EmergencyRed
    else -> status.replace("_", " ").replaceFirstChar { it.uppercase() } to TextMuted
}
