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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.data.prefs.SettingsStore
import com.novaminds.resqnova.ui.components.KeyValueRow
import com.novaminds.resqnova.ui.components.SectionCard
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.SafeGreen
import com.novaminds.resqnova.ui.theme.TextMuted
import com.novaminds.resqnova.ui.theme.TextSecondary
import com.novaminds.resqnova.ui.viewmodel.BackendCheckState
import com.novaminds.resqnova.ui.viewmodel.SettingsUiState

@Composable
fun SettingsScreen(
    settingsState: SettingsUiState,
    backendCheck: BackendCheckState,
    permissionsGranted: Boolean,
    onUpdateBackendUrl: (String) -> Unit,
    onUpdateProfile: (String, String) -> Unit,
    onTestConnection: () -> Unit,
    onRequestPermissions: () -> Unit
) {
    var urlInput by remember(settingsState.baseUrl) { mutableStateOf(settingsState.baseUrl) }
    var riderInput by remember(settingsState.riderLabel) { mutableStateOf(settingsState.riderLabel) }
    var deviceInput by remember(settingsState.deviceLabel) { mutableStateOf(settingsState.deviceLabel) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings & Backend Setup", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = NavyPrimary)

        SectionCard(title = "Backend API Endpoint") {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("FastAPI Base URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text("Quick Presets:", fontSize = 11.sp, color = TextMuted, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { urlInput = SettingsStore.URL_EMULATOR; onUpdateBackendUrl(urlInput) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("Emulator", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = { urlInput = SettingsStore.URL_LAN_EXAMPLE; onUpdateBackendUrl(urlInput) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("Wi-Fi LAN", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = { urlInput = SettingsStore.URL_HTTPS_DEPLOY; onUpdateBackendUrl(urlInput) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("HTTPS", fontSize = 11.sp) }
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onUpdateBackendUrl(urlInput) },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(8.dp)
                ) { Text("Save URL", color = NavyPrimary) }
                Button(
                    onClick = {
                        onUpdateBackendUrl(urlInput)
                        onTestConnection()
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(8.dp)
                ) { Text(if (backendCheck.checking) "Testing..." else "Test & Fetch Key", fontSize = 12.sp) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                backendCheck.message,
                fontSize = 12.sp,
                color = when (backendCheck.reachable) {
                    true -> SafeGreen
                    false -> EmergencyRed
                    null -> TextSecondary
                },
                fontWeight = FontWeight.SemiBold
            )
            KeyValueRow("Active E2EE Public Key", settingsState.publicKeyId ?: "Not loaded")
            KeyValueRow("On-Device ML Model", if (settingsState.modelLoaded) settingsState.modelName else "Fallback heuristic")
        }

        SectionCard(title = "Demo Device & Rider Label") {
            OutlinedTextField(
                value = riderInput,
                onValueChange = { riderInput = it },
                label = { Text("Rider Display Label (Demo)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = deviceInput,
                onValueChange = { deviceInput = it },
                label = { Text("Nearby Peer Device Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onUpdateProfile(riderInput, deviceInput) },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                shape = RoundedCornerShape(8.dp)
            ) { Text("Save Profile", fontWeight = FontWeight.Bold) }
        }

        SectionCard(title = "Runtime Permissions") {
            KeyValueRow(
                "Location / BT / Nearby / Notifications",
                if (permissionsGranted) "GRANTED" else "ACTION REQUIRED",
                if (permissionsGranted) SafeGreen else EmergencyRed
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onRequestPermissions,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(8.dp)
            ) { Text("Request Required Permissions", color = NavyPrimary) }
        }

        SectionCard(title = "Safety & Prototype Notice") {
            Text(
                "ResQ-Nova (Team Nova Minds · IIT Madras Road Safety Hackathon 2027) is an experimental demonstration prototype. " +
                    "It uses fictional emergency services and synthetic ML training data. It NEVER contacts real 112, 108, police, or hospitals, " +
                    "and crash severity predictions are NOT medical diagnoses.",
                fontSize = 12.sp,
                color = TextSecondary
            )
        }
    }
}
