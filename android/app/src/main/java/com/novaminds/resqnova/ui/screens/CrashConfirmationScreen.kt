package com.novaminds.resqnova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.OrangeHighlight
import com.novaminds.resqnova.ui.theme.SafeGreen
import com.novaminds.resqnova.ui.viewmodel.ConfirmationState

@Composable
fun CrashConfirmationScreen(
    state: ConfirmationState,
    onIAmSafe: () -> Unit,
    onSendSosNow: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyPrimary)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(color = OrangeHighlight, shape = RoundedCornerShape(6.dp)) {
            Text(
                text = "DEMO MODE — CONFIRMATION CHECK",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = "POSSIBLE CRASH DETECTED",
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "${state.predictedClass} · ${state.inferenceSource.label}",
            color = Color(0xFFCBD5E1),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Experimental estimate — NOT a medical diagnosis",
            color = Color(0xFF94A3B8),
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(26.dp))

        Text(
            text = state.secondsLeft.toString(),
            color = Color.White,
            fontSize = 84.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "seconds until demo SOS is generated",
            color = Color(0xFFCBD5E1),
            fontSize = 14.sp
        )

        Spacer(Modifier.height(34.dp))

        Button(
            onClick = onIAmSafe,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SafeGreen),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = "I AM SAFE — CANCEL ALERT",
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }

        Spacer(Modifier.height(14.dp))

        Button(
            onClick = onSendSosNow,
            enabled = !state.submissionLocked,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = "SEND SOS NOW (DEMO)",
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = "Prototype safety notice: Never contacts real 112, 108, police, or hospitals.",
            color = Color(0xFF94A3B8),
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
    }
}
