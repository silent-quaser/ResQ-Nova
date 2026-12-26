package com.novaminds.resqnova.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novaminds.resqnova.ui.theme.EmergencyOrange
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.SuccessTeal

/**
 * Geometric ResQ-Nova team fox head logo matching the reference brand header.
 */
@Composable
fun FoxBrandLogo(modifier: Modifier = Modifier, size: Dp = 32.dp) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Left ear + cheek
        val leftFace = Path().apply {
            moveTo(w * 0.12f, h * 0.10f)
            lineTo(w * 0.36f, h * 0.32f)
            lineTo(w * 0.50f, h * 0.36f)
            lineTo(w * 0.50f, h * 0.88f)
            lineTo(w * 0.18f, h * 0.58f)
            close()
        }
        // Right ear + cheek
        val rightFace = Path().apply {
            moveTo(w * 0.88f, h * 0.10f)
            lineTo(w * 0.64f, h * 0.32f)
            lineTo(w * 0.50f, h * 0.36f)
            lineTo(w * 0.50f, h * 0.88f)
            lineTo(w * 0.82f, h * 0.58f)
            close()
        }
        // Forehead center diamond highlight
        val forehead = Path().apply {
            moveTo(w * 0.36f, h * 0.32f)
            lineTo(w * 0.50f, h * 0.28f)
            lineTo(w * 0.64f, h * 0.32f)
            lineTo(w * 0.50f, h * 0.86f)
            close()
        }
        // Inner cheek darker facets
        val leftEar = Path().apply {
            moveTo(w * 0.16f, h * 0.18f)
            lineTo(w * 0.30f, h * 0.34f)
            lineTo(w * 0.19f, h * 0.44f)
            close()
        }
        val rightEar = Path().apply {
            moveTo(w * 0.84f, h * 0.18f)
            lineTo(w * 0.70f, h * 0.34f)
            lineTo(w * 0.81f, h * 0.44f)
            close()
        }

        drawPath(leftFace, color = EmergencyOrange)
        drawPath(rightFace, color = EmergencyOrange)
        drawPath(forehead, color = Color(0xFFFF8F2B))
        drawPath(leftEar, color = NavyPrimary)
        drawPath(rightEar, color = NavyPrimary)

        // Eyes
        drawCircle(color = NavyPrimary, radius = w * 0.045f, center = Offset(w * 0.35f, h * 0.53f))
        drawCircle(color = NavyPrimary, radius = w * 0.045f, center = Offset(w * 0.65f, h * 0.53f))

        // Nose tip
        val nose = Path().apply {
            moveTo(w * 0.43f, h * 0.77f)
            lineTo(w * 0.57f, h * 0.77f)
            lineTo(w * 0.50f, h * 0.89f)
            close()
        }
        drawPath(nose, color = NavyPrimary)
    }
}

@Composable
fun NavHomeIcon(color: Color, size: Dp = 24.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val house = Path().apply {
            moveTo(w * 0.16f, h * 0.46f)
            lineTo(w * 0.50f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.46f)
            lineTo(w * 0.84f, h * 0.84f)
            lineTo(w * 0.61f, h * 0.84f)
            lineTo(w * 0.61f, h * 0.58f)
            lineTo(w * 0.39f, h * 0.58f)
            lineTo(w * 0.39f, h * 0.84f)
            lineTo(w * 0.16f, h * 0.84f)
            close()
        }
        drawPath(house, color = color, style = stroke)
    }
}

@Composable
fun NavMotorcycleIcon(color: Color, size: Dp = 24.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Wheels
        drawCircle(color = color, radius = w * 0.145f, center = Offset(w * 0.24f, h * 0.66f), style = stroke)
        drawCircle(color = color, radius = w * 0.145f, center = Offset(w * 0.76f, h * 0.66f), style = stroke)
        // Frame & handlebars
        val frame = Path().apply {
            moveTo(w * 0.24f, h * 0.66f)
            lineTo(w * 0.40f, h * 0.44f)
            lineTo(w * 0.66f, h * 0.44f)
            lineTo(w * 0.76f, h * 0.66f)
            moveTo(w * 0.40f, h * 0.44f)
            lineTo(w * 0.52f, h * 0.66f)
            lineTo(w * 0.66f, h * 0.44f)
            moveTo(w * 0.62f, h * 0.30f)
            lineTo(w * 0.71f, h * 0.30f)
            lineTo(w * 0.66f, h * 0.44f)
            moveTo(w * 0.28f, h * 0.42f)
            lineTo(w * 0.46f, h * 0.42f)
        }
        drawPath(frame, color = color, style = stroke)
    }
}

@Composable
fun NavRelayNodesIcon(color: Color, size: Dp = 24.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round)
        val top = Offset(w * 0.50f, h * 0.24f)
        val bl = Offset(w * 0.24f, h * 0.72f)
        val br = Offset(w * 0.76f, h * 0.72f)
        drawLine(color, top, bl, strokeWidth = w * 0.075f)
        drawLine(color, top, br, strokeWidth = w * 0.075f)
        drawLine(color, bl, br, strokeWidth = w * 0.075f)
        listOf(top, bl, br).forEach {
            drawCircle(Color.White, radius = w * 0.11f, center = it)
            drawCircle(color, radius = w * 0.11f, center = it, style = stroke)
        }
    }
}

@Composable
fun NavHistoryIcon(color: Color, size: Dp = 24.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawArc(
            color = color,
            startAngle = -205f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(w * 0.18f, h * 0.18f),
            size = Size(w * 0.64f, h * 0.64f),
            style = stroke
        )
        // Arrow head
        val arrow = Path().apply {
            moveTo(w * 0.17f, h * 0.22f)
            lineTo(w * 0.21f, h * 0.39f)
            lineTo(w * 0.36f, h * 0.34f)
        }
        drawPath(arrow, color = color, style = stroke)
        // Clock hands
        drawLine(color, Offset(w * 0.50f, h * 0.35f), Offset(w * 0.50f, h * 0.52f), strokeWidth = w * 0.085f, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.50f, h * 0.52f), Offset(w * 0.63f, h * 0.60f), strokeWidth = w * 0.085f, cap = StrokeCap.Round)
    }
}

@Composable
fun NavSettingsIcon(color: Color, size: Dp = 24.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val c = Offset(w * 0.5f, h * 0.5f)
        val stroke = Stroke(width = w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawCircle(color = color, radius = w * 0.15f, center = c, style = stroke)
        drawCircle(color = color, radius = w * 0.29f, center = c, style = stroke)
        for (i in 0 until 8) {
            val angle = Math.toRadians(i * 45.0)
            val x1 = c.x + (w * 0.29f * kotlin.math.cos(angle)).toFloat()
            val y1 = c.y + (h * 0.29f * kotlin.math.sin(angle)).toFloat()
            val x2 = c.x + (w * 0.40f * kotlin.math.cos(angle)).toFloat()
            val y2 = c.y + (h * 0.40f * kotlin.math.sin(angle)).toFloat()
            drawLine(color, Offset(x1, y1), Offset(x2, y2), strokeWidth = w * 0.10f, cap = StrokeCap.Round)
        }
    }
}

@Composable
fun PinIcon(color: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = Stroke(width = w * 0.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.90f)
            cubicTo(w * 0.20f, h * 0.62f, w * 0.18f, h * 0.34f, w * 0.50f, h * 0.12f)
            cubicTo(w * 0.82f, h * 0.34f, w * 0.80f, h * 0.62f, w * 0.50f, h * 0.90f)
            close()
        }
        drawPath(path, color = color, style = stroke)
        drawCircle(color = color, radius = w * 0.11f, center = Offset(w * 0.5f, h * 0.41f))
    }
}

@Composable
fun ClockSmallIcon(color: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = Stroke(width = w * 0.1f, cap = StrokeCap.Round)
        drawCircle(color, radius = w * 0.38f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
        drawLine(color, Offset(w * 0.5f, h * 0.28f), Offset(w * 0.5f, h * 0.50f), strokeWidth = w * 0.1f, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.50f), Offset(w * 0.66f, h * 0.60f), strokeWidth = w * 0.1f, cap = StrokeCap.Round)
    }
}

@Composable
fun LockSmallIcon(color: Color, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawArc(
            color = color,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.30f, h * 0.14f),
            size = Size(w * 0.40f, h * 0.42f),
            style = stroke
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.20f, h * 0.42f),
            size = Size(w * 0.60f, h * 0.44f),
            cornerRadius = CornerRadius(w * 0.10f),
            style = stroke
        )
    }
}

@Composable
fun CheckCircleBadge(bg: Color = SuccessTeal, size: Dp = 24.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .background(bg, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.55f)) {
            val w = this.size.width; val h = this.size.height
            val p = Path().apply {
                moveTo(w * 0.12f, h * 0.54f)
                lineTo(w * 0.40f, h * 0.80f)
                lineTo(w * 0.88f, h * 0.22f)
            }
            drawPath(
                p,
                color = Color.White,
                style = Stroke(width = w * 0.19f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
fun CrossCircleBadge(bg: Color = EmergencyRed, size: Dp = 24.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .background(bg, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.48f)) {
            val w = this.size.width; val h = this.size.height
            drawLine(Color.White, Offset(w * 0.15f, h * 0.15f), Offset(w * 0.85f, h * 0.85f), strokeWidth = w * 0.2f, cap = StrokeCap.Round)
            drawLine(Color.White, Offset(w * 0.85f, h * 0.15f), Offset(w * 0.15f, h * 0.85f), strokeWidth = w * 0.2f, cap = StrokeCap.Round)
        }
    }
}

@Composable
fun WarningTriangleIcon(size: Dp = 76.dp, color: Color = EmergencyRed) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val tri = Path().apply {
            moveTo(w * 0.50f, h * 0.10f)
            lineTo(w * 0.90f, h * 0.86f)
            lineTo(w * 0.10f, h * 0.86f)
            close()
        }
        drawPath(tri, color = color, style = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(color, Offset(w * 0.50f, h * 0.36f), Offset(w * 0.50f, h * 0.62f), strokeWidth = w * 0.095f, cap = StrokeCap.Round)
        drawCircle(color, radius = w * 0.055f, center = Offset(w * 0.50f, h * 0.74f))
    }
}

@Composable
fun RadioWaveIcon(color: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = Stroke(width = w * 0.10f, cap = StrokeCap.Round)
        drawCircle(color, radius = w * 0.10f, center = Offset(w * 0.5f, h * 0.5f))
        drawArc(color, -45f, 90f, false, Offset(w * 0.25f, h * 0.25f), Size(w * 0.50f, h * 0.50f), style = stroke)
        drawArc(color, 135f, 90f, false, Offset(w * 0.25f, h * 0.25f), Size(w * 0.50f, h * 0.50f), style = stroke)
        drawArc(color, -50f, 100f, false, Offset(w * 0.08f, h * 0.08f), Size(w * 0.84f, h * 0.84f), style = stroke)
        drawArc(color, 130f, 100f, false, Offset(w * 0.08f, h * 0.08f), Size(w * 0.84f, h * 0.84f), style = stroke)
    }
}

@Composable
fun BluetoothIcon(color: Color, size: Dp = 22.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.30f, h * 0.30f)
            lineTo(w * 0.70f, h * 0.68f)
            lineTo(w * 0.50f, h * 0.88f)
            lineTo(w * 0.50f, h * 0.12f)
            lineTo(w * 0.70f, h * 0.32f)
            lineTo(w * 0.30f, h * 0.70f)
        }
        drawPath(p, color = color, style = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun BellIcon(color: Color, size: Dp = 22.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val bell = Path().apply {
            moveTo(w * 0.22f, h * 0.72f)
            lineTo(w * 0.28f, h * 0.38f)
            cubicTo(w * 0.28f, h * 0.16f, w * 0.72f, h * 0.16f, w * 0.72f, h * 0.38f)
            lineTo(w * 0.78f, h * 0.72f)
            close()
        }
        drawPath(bell, color = color, style = stroke)
        drawLine(color, Offset(w * 0.42f, h * 0.84f), Offset(w * 0.58f, h * 0.84f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
    }
}

@Composable
fun PeopleSmallIcon(color: Color, size: Dp = 22.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
        drawCircle(color, radius = w * 0.13f, center = Offset(w * 0.36f, h * 0.34f), style = stroke)
        drawArc(color, 180f, 180f, false, Offset(w * 0.12f, h * 0.52f), Size(w * 0.48f, h * 0.46f), style = stroke)
        drawCircle(color, radius = w * 0.11f, center = Offset(w * 0.70f, h * 0.38f), style = stroke)
        drawArc(color, 190f, 160f, false, Offset(w * 0.52f, h * 0.56f), Size(w * 0.38f, h * 0.40f), style = stroke)
    }
}

@Composable
fun ServerStackSmallIcon(color: Color, size: Dp = 22.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(color, Offset(w * 0.14f, h * 0.18f), Size(w * 0.72f, h * 0.26f), CornerRadius(w * 0.08f), style = stroke)
        drawRoundRect(color, Offset(w * 0.14f, h * 0.56f), Size(w * 0.72f, h * 0.26f), CornerRadius(w * 0.08f), style = stroke)
        drawCircle(color, radius = w * 0.045f, center = Offset(w * 0.28f, h * 0.31f))
        drawCircle(color, radius = w * 0.045f, center = Offset(w * 0.28f, h * 0.69f))
    }
}

@Composable
fun HelmetAvatar(modifier: Modifier = Modifier, size: Dp = 56.dp) {
    Box(
        modifier = modifier
            .size(size)
            .background(Color(0xFFF3EFE8), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.85f)) {
            val w = this.size.width; val h = this.size.height
            // Shoulders
            val shoulders = Path().apply {
                moveTo(w * 0.18f, h * 0.94f)
                quadraticTo(w * 0.50f, h * 0.70f, w * 0.82f, h * 0.94f)
                close()
            }
            drawPath(shoulders, color = NavyPrimary)
            // Helmet outer shell (orange)
            val shell = Path().apply {
                moveTo(w * 0.22f, h * 0.62f)
                cubicTo(w * 0.18f, h * 0.20f, w * 0.76f, h * 0.14f, w * 0.80f, h * 0.50f)
                lineTo(w * 0.78f, h * 0.70f)
                quadraticTo(w * 0.52f, h * 0.84f, w * 0.24f, h * 0.72f)
                close()
            }
            drawPath(shell, color = EmergencyOrange)
            // Visor (dark navy)
            val visor = Path().apply {
                moveTo(w * 0.44f, h * 0.36f)
                lineTo(w * 0.80f, h * 0.40f)
                lineTo(w * 0.78f, h * 0.58f)
                quadraticTo(w * 0.56f, h * 0.62f, w * 0.42f, h * 0.52f)
                close()
            }
            drawPath(visor, color = NavyPrimary)
            // Subtle visor highlight
            drawLine(
                color = Color(0xFF4F6B95),
                start = Offset(w * 0.50f, h * 0.42f),
                end = Offset(w * 0.70f, h * 0.44f),
                strokeWidth = w * 0.04f,
                cap = StrokeCap.Round
            )
            // Outline
            drawPath(shell, color = NavyPrimary, style = Stroke(width = w * 0.04f, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun ChevronIcon(color: Color = Color(0xFF64748B), expanded: Boolean = false, size: Dp = 18.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        val path = Path().apply {
            if (expanded) {
                moveTo(w * 0.22f, h * 0.62f)
                lineTo(w * 0.50f, h * 0.34f)
                lineTo(w * 0.78f, h * 0.62f)
            } else {
                moveTo(w * 0.36f, h * 0.22f)
                lineTo(w * 0.66f, h * 0.50f)
                lineTo(w * 0.36f, h * 0.78f)
            }
        }
        drawPath(path, color = color, style = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
