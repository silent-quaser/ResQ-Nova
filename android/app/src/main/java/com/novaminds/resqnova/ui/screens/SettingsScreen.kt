package com.novaminds.resqnova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novaminds.resqnova.data.prefs.SettingsStore
import com.novaminds.resqnova.ui.components.BellIcon
import com.novaminds.resqnova.ui.components.BluetoothIcon
import com.novaminds.resqnova.ui.components.CheckCircleBadge
import com.novaminds.resqnova.ui.components.ChevronIcon
import com.novaminds.resqnova.ui.components.CrossCircleBadge
import com.novaminds.resqnova.ui.components.ExpandableSection
import com.novaminds.resqnova.ui.components.HelmetAvatar
import com.novaminds.resqnova.ui.components.KeyValueRow
import com.novaminds.resqnova.ui.components.LockSmallIcon
import com.novaminds.resqnova.ui.components.PeopleSmallIcon
import com.novaminds.resqnova.ui.components.PinIcon
import com.novaminds.resqnova.ui.components.ServerStackSmallIcon
import com.novaminds.resqnova.ui.theme.BgWhite
import com.novaminds.resqnova.ui.theme.DisabledGray
import com.novaminds.resqnova.ui.theme.DividerGray
import com.novaminds.resqnova.ui.theme.EmergencyOrange
import com.novaminds.resqnova.ui.theme.EmergencyRed
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.SuccessTeal
import com.novaminds.resqnova.ui.theme.TextPrimary
import com.novaminds.resqnova.ui.theme.TextSecondary
import com.novaminds.resqnova.ui.viewmodel.BackendCheckState
import com.novaminds.resqnova.ui.viewmodel.SettingsUiState

@Composable
fun SettingsScreen(
    settingsState: SettingsUiState,
    backendCheck: BackendCheckState,
    locationGranted: Boolean,
    nearbyGranted: Boolean,
    notificationsGranted: Boolean,
    onUpdateBackendUrl: (String) -> Unit,
    onUpdateProfile: (String, String) -> Unit,
    onToggleVolunteerRelay: (Boolean) -> Unit,
    onTestConnection: () -> Unit,
    onRequestPermissions: () -> Unit,
    onSimulateCrash: (String) -> Unit
) {
    var editProfileOpen by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }
    var urlInput by remember(settingsState.baseUrl) { mutableStateOf(settingsState.baseUrl) }
    var riderInput by remember(settingsState.riderLabel) { mutableStateOf(settingsState.riderLabel) }
    var deviceInput by remember(settingsState.deviceLabel) { mutableStateOf(settingsState.deviceLabel) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgWhite)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Settings",
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            color = TextPrimary,
            letterSpacing = (-0.5).sp
        )

        Spacer(Modifier.height(2.dp))

        // Rider Profile Row with Helmet Avatar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    riderInput = settingsState.riderLabel
                    deviceInput = settingsState.deviceLabel
                    editProfileOpen = true
                }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HelmetAvatar(size = 62.dp)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(settingsState.riderLabel, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text(settingsState.deviceLabel, fontSize = 14.sp, color = TextSecondary)
            }
            ChevronIcon(color = TextSecondary, expanded = false)
        }

        // Permissions Section
        Text("Permissions", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary, modifier = Modifier.padding(top = 6.dp))
        PermissionRow(
            icon = { PinIcon(color = TextPrimary, size = 22.dp) },
            title = "Location",
            subtitle = "Used for alerting and volunteer relay",
            granted = locationGranted,
            onClick = onRequestPermissions
        )
        HorizontalDivider(color = DividerGray)
        PermissionRow(
            icon = { BluetoothIcon(color = TextPrimary, size = 22.dp) },
            title = "Nearby devices",
            subtitle = "Used to connect with nearby volunteers",
            granted = nearbyGranted,
            onClick = onRequestPermissions
        )
        HorizontalDivider(color = DividerGray)
        PermissionRow(
            icon = { BellIcon(color = TextPrimary, size = 22.dp) },
            title = "Notifications",
            subtitle = "Alerts, status updates, and confirmations",
            granted = notificationsGranted,
            onClick = onRequestPermissions
        )

        // Relay Section
        Text("Relay", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary, modifier = Modifier.padding(top = 10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PeopleSmallIcon(color = TextPrimary, size = 22.dp)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Volunteer mode", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                Text("Receive and respond to nearby alerts", fontSize = 13.sp, color = TextSecondary)
            }
            Switch(
                checked = settingsState.volunteerRelayEnabled,
                onCheckedChange = onToggleVolunteerRelay,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = SuccessTeal,
                    uncheckedThumbColor = Color.White,
                    uncheckedTrackColor = DisabledGray
                )
            )
        }
        HorizontalDivider(color = DividerGray)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LockSmallIcon(color = TextPrimary, size = 20.dp)
            Spacer(Modifier.width(14.dp))
            Text("Relay alerts stay encrypted", fontSize = 15.sp, color = TextPrimary)
        }

        // Demo Server Section
        Text("Demo server", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = TextPrimary, modifier = Modifier.padding(top = 8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onTestConnection() }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ServerStackSmallIcon(color = TextPrimary, size = 22.dp)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (backendCheck.checking) "Testing connection..." else "Test connection",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = if (backendCheck.reachable != null) backendCheck.message else "Check the demo server and fetch key",
                    fontSize = 12.sp,
                    color = when (backendCheck.reachable) {
                        true -> SuccessTeal
                        false -> EmergencyRed
                        null -> TextSecondary
                    }
                )
            }
            ChevronIcon(color = TextSecondary, expanded = false)
        }

        Spacer(Modifier.height(4.dp))

        // Expandable Advanced Settings (preserves every existing control!)
        ExpandableSection(
            title = "Advanced settings",
            subtitle = "Backend URL presets, encryption key, ML & demo controls",
            expanded = advancedExpanded,
            onToggle = { advancedExpanded = !advancedExpanded }
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("FastAPI base URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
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
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onUpdateBackendUrl(urlInput) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("Save URL", fontSize = 12.sp, color = NavyPrimary) }
                Button(
                    onClick = {
                        onUpdateBackendUrl(urlInput)
                        onTestConnection()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("Test & fetch key", fontSize = 12.sp) }
            }
            Spacer(Modifier.height(10.dp))
            KeyValueRow("Public key ID", settingsState.publicKeyId ?: "Not loaded")
            KeyValueRow("ML model", if (settingsState.modelLoaded) settingsState.modelName else "Fallback heuristic")
            Spacer(Modifier.height(10.dp))
            Text("Demo crash simulation", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onSimulateCrash("Minor") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)) {
                    Text("Minor", fontSize = 12.sp)
                }
                OutlinedButton(onClick = { onSimulateCrash("Severe") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp)) {
                    Text("Severe", fontSize = 12.sp, color = EmergencyOrange)
                }
                Button(
                    onClick = { onSimulateCrash("Critical") },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed)
                ) { Text("Critical", fontSize = 12.sp) }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Prototype notice: Fictional emergency workflow only. Never dials real 112/108 or hospitals. Severity estimates are experimental and not medical diagnoses.",
                fontSize = 11.sp,
                color = TextSecondary
            )
        }
    }

    if (editProfileOpen) {
        AlertDialog(
            onDismissRequest = { editProfileOpen = false },
            title = { Text("Edit rider profile", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = riderInput,
                        onValueChange = { riderInput = it },
                        label = { Text("Rider display name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = deviceInput,
                        onValueChange = { deviceInput = it },
                        label = { Text("Device label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfile(riderInput, deviceInput)
                        editProfileOpen = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editProfileOpen = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PermissionRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(subtitle, fontSize = 13.sp, color = TextSecondary)
        }
        if (granted) {
            CheckCircleBadge(bg = SuccessTeal, size = 24.dp)
        } else {
            CrossCircleBadge(bg = EmergencyOrange, size = 24.dp)
        }
    }
}
