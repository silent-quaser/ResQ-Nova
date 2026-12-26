package com.novaminds.resqnova.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.ui.components.DemoModeBanner
import com.novaminds.resqnova.ui.components.RadioWaveIcon
import com.novaminds.resqnova.ui.components.WarningTriangleIcon
import com.novaminds.resqnova.ui.theme.BgWhite
import com.novaminds.resqnova.ui.theme.EmergencyOrange
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.OrangeTrack
import com.novaminds.resqnova.ui.theme.SuccessTeal
import com.novaminds.resqnova.ui.theme.TextPrimary
import com.novaminds.resqnova.ui.theme.TextSecondary
import com.novaminds.resqnova.ui.viewmodel.ConfirmationState

/**
 * Full-screen 20-second crash confirmation screen matching the reference design.
 * Countdown timer is owned by MainViewModel — never restarts on Compose recomposition.
 */
@Composable
fun CrashConfirmationScreen(
    state: ConfirmationState,
    onIAmSafe: () -> Unit,
    onSendSosNow: () -> Unit
) {
    val targetFraction = (state.secondsLeft.toFloat() / 20f).coerceIn(0f, 1f)
    val animatedSweep by animateFloatAsState(
        targetValue = targetFraction * 360f,
        animationSpec = tween(durationMillis = 850, easing = LinearEasing),
        label = "countdownSweep"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgWhite)
            .navigationBarsPadding()
    ) {
        DemoModeBanner()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(Modifier.height(4.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                WarningTriangleIcon(size = 86.dp, color = EmergencyRed)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Possible crash detected",
                    fontSize = 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                    letterSpacing = (-0.5).sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Are you safe?",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Normal,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }

            // Animated circular orange countdown ring
            Box(
                modifier = Modifier.size(214.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 20.dp.toPx()
                    val inset = stroke / 2f
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    // Track ring
                    drawArc(
                        color = OrangeTrack,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                    // Sweeping progress ring
                    drawArc(
                        color = EmergencyOrange,
                        startAngle = -90f,
                        sweepAngle = animatedSweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = state.secondsLeft.toString(),
                        fontSize = 68.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary,
                        lineHeight = 70.sp
                    )
                    Text(
                        text = "seconds",
                        fontSize = 18.sp,
                        color = TextSecondary
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "A demo SOS will be sent when time runs out.",
                    fontSize = 15.sp,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = onIAmSafe,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessTeal)
                ) {
                    Canvas(modifier = Modifier.size(22.dp)) {
                        val w = size.width; val h = size.height
                        val p = Path().apply {
                            moveTo(w * 0.14f, h * 0.54f)
                            lineTo(w * 0.40f, h * 0.80f)
                            lineTo(w * 0.86f, h * 0.22f)
                        }
                        drawPath(p, Color.White, style = Stroke(width = w * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "I'm safe",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Spacer(Modifier.height(12.dp))

                Button(
                    onClick = onSendSosNow,
                    enabled = !state.submissionLocked,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed)
                ) {
                    RadioWaveIcon(color = Color.White, size = 22.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Send SOS now",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Demo only • No emergency services contacted",
                    fontSize = 13.sp,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
