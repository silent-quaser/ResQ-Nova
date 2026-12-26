package com.novaminds.resqnova

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.novaminds.resqnova.ui.components.DemoModeBanner
import com.novaminds.resqnova.ui.screens.CrashConfirmationScreen
import com.novaminds.resqnova.ui.screens.HistoryScreen
import com.novaminds.resqnova.ui.screens.HomeScreen
import com.novaminds.resqnova.ui.screens.RelayScreen
import com.novaminds.resqnova.ui.screens.RideScreen
import com.novaminds.resqnova.ui.screens.SettingsScreen
import com.novaminds.resqnova.ui.theme.NavyContainer
import com.novaminds.resqnova.ui.theme.NavyPrimary
import com.novaminds.resqnova.ui.theme.NeutralBg
import com.novaminds.resqnova.ui.theme.ResQNovaTheme
import com.novaminds.resqnova.ui.theme.SurfaceWhite
import com.novaminds.resqnova.ui.viewmodel.MainViewModel

/**
 * ResQ-Nova Native Android Application (Kotlin + Jetpack Compose + MVVM)
 * Team Nova Minds — Road Safety Hackathon 2027, IIT Madras
 *
 * SAFETY NOTICE: Demonstration prototype only. Never dials real 112/108 or sends live SMS.
 */
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private var permissionsGrantedState = mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        permissionsGrantedState.value = hasCorePermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permissionsGrantedState.value = hasCorePermissions()

        setContent {
            ResQNovaTheme {
                ResQNovaApp(
                    viewModel = viewModel,
                    permissionsGranted = permissionsGrantedState.value,
                    onRequestPermissions = { requestRequiredPermissions() }
                )
            }
        }
    }

    private fun requiredPermissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
            list.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list.add(Manifest.permission.BLUETOOTH_SCAN)
            list.add(Manifest.permission.BLUETOOTH_ADVERTISE)
            list.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        return list.toTypedArray()
    }

    private fun hasCorePermissions(): Boolean = requiredPermissions().all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestRequiredPermissions() {
        permissionLauncher.launch(requiredPermissions())
    }
}

@Composable
private fun ResQNovaApp(
    viewModel: MainViewModel,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit
) {
    val telemetry by viewModel.telemetry.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    val relayState by viewModel.relayState.collectAsState()
    val alerts by viewModel.alerts.collectAsState()
    val pendingCount by viewModel.pendingCount.collectAsState()
    val rides by viewModel.rides.collectAsState()
    val relayLogs by viewModel.relayLogs.collectAsState()
    val confirmation by viewModel.confirmation.collectAsState()
    val settingsState by viewModel.settingsState.collectAsState()
    val backendCheck by viewModel.backendCheck.collectAsState()
    val toast by viewModel.toastMessage.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toast) {
        toast?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    if (confirmation.active) {
        CrashConfirmationScreen(
            state = confirmation,
            onIAmSafe = { viewModel.cancelIAmSafe() },
            onSendSosNow = { viewModel.confirmSendSosNow() }
        )
        return
    }

    val navLabels = listOf("Home", "Ride", "Relay", "History", "Settings")

    Scaffold(
        containerColor = NeutralBg,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = NavyPrimary,
                    contentColor = Color.White
                )
            }
        },
        topBar = { DemoModeBanner() },
        bottomBar = {
            NavigationBar(containerColor = SurfaceWhite) {
                navLabels.forEachIndexed { idx, label ->
                    NavigationBarItem(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        icon = {
                            Text(
                                text = label.take(1),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        },
                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NavyPrimary,
                            selectedTextColor = NavyPrimary,
                            indicatorColor = NavyContainer
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                when (selectedTab) {
                    0 -> HomeScreen(
                        telemetry = telemetry,
                        isOnline = isOnline,
                        relayState = relayState,
                        volunteerRelayEnabled = settingsState.volunteerRelayEnabled,
                        pendingAlerts = pendingCount,
                        rides = rides,
                        onStartRide = {
                            if (!telemetry.isMonitoring) viewModel.startRide()
                            selectedTab = 1
                        },
                        onManualSos = { viewModel.triggerManualSosDemo() },
                        onOpenRelay = { selectedTab = 2 }
                    )

                    1 -> RideScreen(
                        telemetry = telemetry,
                        onStartRide = {
                            onRequestPermissions()
                            viewModel.startRide()
                        },
                        onPauseResume = { viewModel.pauseOrResumeRide() },
                        onEndRide = { viewModel.endRide() },
                        onSimulateCrash = { sev -> viewModel.triggerSimulatedCrash(sev) }
                    )

                    2 -> RelayScreen(
                        isOnline = isOnline,
                        volunteerRelayEnabled = settingsState.volunteerRelayEnabled,
                        relayState = relayState,
                        alerts = alerts,
                        relayLogs = relayLogs,
                        onToggleVolunteerRelay = { enabled ->
                            if (enabled) onRequestPermissions()
                            viewModel.toggleVolunteerRelay(enabled)
                        },
                        onStartScan = {
                            onRequestPermissions()
                            viewModel.startNearbyScan()
                        },
                        onStopRadio = { viewModel.stopNearby() },
                        onConnectPeer = { id, name -> viewModel.connectToPeer(id, name) },
                        onAcceptConnection = { viewModel.acceptPendingConnection() },
                        onRejectConnection = { viewModel.rejectPendingConnection() },
                        onBroadcastPacket = { pkt -> viewModel.startNearbyBroadcastForPacket(pkt) },
                        onSendToConnected = { pkt -> viewModel.sendPacketToConnectedPeer(pkt) },
                        onRetryUpload = { viewModel.retryQueueUpload() }
                    )

                    3 -> HistoryScreen(
                        alerts = alerts,
                        rides = rides,
                        onRetryUpload = { viewModel.retryQueueUpload() },
                        onCheckStatus = { pkt -> viewModel.checkPacketStatusOnBackend(pkt) }
                    )

                    4 -> SettingsScreen(
                        settingsState = settingsState,
                        backendCheck = backendCheck,
                        permissionsGranted = permissionsGranted,
                        onUpdateBackendUrl = { url -> viewModel.updateBackendUrl(url) },
                        onUpdateProfile = { r, d -> viewModel.updateProfile(r, d) },
                        onTestConnection = { viewModel.testBackendConnection() },
                        onRequestPermissions = onRequestPermissions
                    )
                }
            }
        }
    }
}
