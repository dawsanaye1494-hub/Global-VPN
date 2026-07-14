package com.example

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private var pendingServer: VpnServer? = null
    private val isVpnRegistered = mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        isVpnRegistered.value = VpnService.prepare(this) == null
    }

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            isVpnRegistered.value = true
            val server = pendingServer
            if (server != null) {
                startVpnConnection(server, false)
            } else {
                Toast.makeText(this, "No server selected", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "VPN permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                val viewModel: VpnViewModel = viewModel()
                val connectionState by viewModel.connectionState.collectAsState()
                val selectedServer by viewModel.selectedServer.collectAsState()
                val lowestLatencyServer by viewModel.lowestLatencyServer.collectAsState()
                val filteredServers by viewModel.filteredServers.collectAsState()
                val bytesReceived by viewModel.bytesReceived.collectAsState()
                val bytesSent by viewModel.bytesSent.collectAsState()
                val duration by viewModel.durationSeconds.collectAsState()
                val downloadSpeed by viewModel.downloadSpeedKbps.collectAsState()
                val uploadSpeed by viewModel.uploadSpeedKbps.collectAsState()
                val searchQuery by viewModel.searchQuery.collectAsState()
                val isLoading by viewModel.isLoading.collectAsState()
                val connectionHistory by viewModel.connectionHistory.collectAsState()
                
                val pingState by viewModel.pingState.collectAsState()
                val isPingingAll by viewModel.isPingingAll.collectAsState()
                val isEmulatorMode by viewModel.isEmulatorMode.collectAsState()

                var showServerSheet by remember { mutableStateOf(false) }

                LaunchedEffect(selectedServer) {
                    viewModel.resetPingTest()
                }

                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(CosmicDark)
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                    containerColor = CosmicDark
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        // 1. Header Toolbar
                        HeaderToolbar(
                            isLoading = isLoading,
                            onRefresh = { viewModel.refreshServers() }
                        )

                        // 2. Central Pulse Connection Controller & Telemetry Panels
                        Box(
                            modifier = Modifier
                                .weight(1.5f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            val isRegistered by remember { isVpnRegistered }
                            VpnControllerLayout(
                                connectionState = connectionState,
                                selectedServer = selectedServer,
                                duration = duration,
                                downloadSpeed = downloadSpeed,
                                uploadSpeed = uploadSpeed,
                                bytesReceived = bytesReceived,
                                bytesSent = bytesSent,
                                pingState = pingState,
                                isEmulatorMode = isEmulatorMode,
                                isVpnRegistered = isRegistered,
                                onPingTap = {
                                    selectedServer?.let { viewModel.runPingTest(it.ip) }
                                },
                                onToggleMode = {
                                    viewModel.toggleEmulatorMode()
                                    Toast.makeText(
                                        this@MainActivity,
                                        if (isEmulatorMode) "Switched to Real Phone VPN Profile Mode!" else "Switched to Simulated Emulator Mode!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onRegisterVpn = {
                                    if (isEmulatorMode) {
                                        viewModel.toggleEmulatorMode()
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Switched to Real Phone Mode!",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    val vpnIntent = VpnService.prepare(this@MainActivity)
                                    if (vpnIntent != null) {
                                        vpnPermissionLauncher.launch(vpnIntent)
                                    } else {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Global VPN is already added to your phone's VPN settings!",
                                            Toast.LENGTH_LONG
                                        ).show()
                                        isVpnRegistered.value = true
                                    }
                                },
                                onConnectTap = {
                                    val server = selectedServer ?: viewModel.servers.value.firstOrNull()
                                    if (server != null) {
                                        if (selectedServer == null) {
                                            viewModel.selectServer(server)
                                        }
                                        handleVpnToggle(server, connectionState == LocalVpnService.VpnConnectionState.CONNECTED, isEmulatorMode)
                                    } else {
                                        Toast.makeText(this@MainActivity, "No server available.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }

                        // 3. Elegant bottom Selected Server Card
                        SelectedServerFooter(
                            selectedServer = selectedServer,
                            onClick = { showServerSheet = true }
                        )
                        
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    if (showServerSheet) {
                        ServerSelectionSheet(
                            servers = filteredServers,
                            selectedServer = selectedServer,
                            lowestLatencyServer = lowestLatencyServer,
                            searchQuery = searchQuery,
                            connectionHistory = connectionHistory,
                            isPingingAll = isPingingAll,
                            onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                            onPingAllTap = { viewModel.pingAllServers() },
                            onServerSelected = { server ->
                                if (connectionState == LocalVpnService.VpnConnectionState.CONNECTED) {
                                    Toast.makeText(this@MainActivity, "Disconnecting current VPN first...", Toast.LENGTH_SHORT).show()
                                    handleVpnToggle(server, true, isEmulatorMode)
                                }
                                viewModel.selectServer(server)
                            },
                            onClearLogs = { viewModel.clearHistory() },
                            onDismissRequest = { showServerSheet = false }
                        )
                    }
                }
            }
        }
    }

    private fun handleVpnToggle(server: VpnServer, isConnected: Boolean, isEmulatorMode: Boolean) {
        if (isConnected) {
            val intent = Intent(this, LocalVpnService::class.java).apply {
                action = LocalVpnService.ACTION_DISCONNECT
            }
            startService(intent)
        } else {
            if (isEmulatorMode) {
                // Directly start simulated VPN service to protect cloud streaming emulator link
                startVpnConnection(server, true)
            } else {
                // Real device mode: check for VPN profile system permission
                pendingServer = server
                val vpnIntent = VpnService.prepare(this)
                if (vpnIntent != null) {
                    vpnPermissionLauncher.launch(vpnIntent)
                } else {
                    startVpnConnection(server, false)
                }
            }
        }
    }

    private fun startVpnConnection(server: VpnServer, isEmulatorMode: Boolean) {
        val intent = Intent(this, LocalVpnService::class.java).apply {
            action = LocalVpnService.ACTION_CONNECT
            putExtra(LocalVpnService.EXTRA_SERVER_IP, server.ip)
            putExtra(LocalVpnService.EXTRA_SERVER_NAME, server.displayName)
            putExtra(LocalVpnService.EXTRA_SERVER_COUNTRY, server.countryLong)
            putExtra(LocalVpnService.EXTRA_SERVER_COUNTRY_CODE, server.countryShort)
            putExtra(LocalVpnService.EXTRA_EMULATOR_MODE, isEmulatorMode)
        }
        startService(intent)
    }
}

// ---------------- COMPOSE UI COMPONENTS ----------------

@Composable
fun HeaderToolbar(
    isLoading: Boolean,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = "Shield VPN Icon",
                tint = NeonCyan,
                modifier = Modifier
                    .size(28.dp)
                    .testTag("shield_logo")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "GLOBAL VPN",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.SansSerif,
                    letterSpacing = 2.sp
                ),
                color = TextPrimary
            )
        }

        IconButton(
            onClick = onRefresh,
            modifier = Modifier
                .background(SurfaceElevated, CircleShape)
                .size(40.dp)
                .testTag("refresh_button")
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = NeonCyan,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh Server List",
                    tint = TextPrimary
                )
            }
        }
    }
}

@Composable
fun VpnControllerLayout(
    connectionState: LocalVpnService.VpnConnectionState,
    selectedServer: VpnServer?,
    duration: Int,
    downloadSpeed: Double,
    uploadSpeed: Double,
    bytesReceived: Long,
    bytesSent: Long,
    pingState: VpnViewModel.PingTestState,
    isEmulatorMode: Boolean,
    isVpnRegistered: Boolean,
    onPingTap: () -> Unit,
    onToggleMode: () -> Unit,
    onRegisterVpn: () -> Unit,
    onConnectTap: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(horizontal = 24.dp)
    ) {
        // Status Title Label
        Text(
            text = "STATUS",
            color = TextSecondary,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Large 6xl-like Bold Black Italic Status Typography
        val statusText = when (connectionState) {
            LocalVpnService.VpnConnectionState.DISCONNECTED -> "NOT\nPROTECTED"
            LocalVpnService.VpnConnectionState.CONNECTING -> "SECURE\nHANDSHAKE..."
            LocalVpnService.VpnConnectionState.CONNECTED -> "SECURELY\nCONNECTED"
        }
        val statusColor = when (connectionState) {
            LocalVpnService.VpnConnectionState.DISCONNECTED -> AlertRed
            LocalVpnService.VpnConnectionState.CONNECTING -> WarmOrange
            LocalVpnService.VpnConnectionState.CONNECTED -> GlowGreen
        }

        Text(
            text = statusText,
            color = statusColor,
            style = MaterialTheme.typography.displayLarge.copy(
                fontWeight = FontWeight.Black,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                letterSpacing = (-2).sp,
                lineHeight = 44.sp,
                fontSize = 42.sp
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("connection_status_label")
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Selected Server Node
        selectedServer?.let { server ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${server.flagEmoji}  ${server.displayName} (${server.ip})",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                // Interactive active Ping Latency tester block
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceDark)
                        .border(1.dp, SurfaceElevated, RoundedCornerShape(12.dp))
                        .clickable { onPingTap() }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .testTag("ping_test_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = "Ping icon",
                        tint = when (pingState) {
                            is VpnViewModel.PingTestState.Success -> GlowGreen
                            is VpnViewModel.PingTestState.Error -> AlertRed
                            is VpnViewModel.PingTestState.Testing -> WarmOrange
                            else -> NeonCyan
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when (pingState) {
                            is VpnViewModel.PingTestState.Idle -> "RUN LATENCY TEST"
                            is VpnViewModel.PingTestState.Testing -> "PINGING..."
                            is VpnViewModel.PingTestState.Success -> "LATENCY: ${pingState.latencyMs} ms"
                            is VpnViewModel.PingTestState.Error -> "PING TIMEOUT"
                        },
                        color = when (pingState) {
                            is VpnViewModel.PingTestState.Success -> GlowGreen
                            is VpnViewModel.PingTestState.Error -> AlertRed.copy(alpha = 0.8f)
                            is VpnViewModel.PingTestState.Testing -> WarmOrange
                            else -> TextSecondary
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
            }
        } ?: Text(
            text = "No server selected",
            color = TextSecondary,
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Device Mode Indicator badge & interactive Switch
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceElevated.copy(alpha = 0.5f))
                .clickable { onToggleMode() }
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("device_mode_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (isEmulatorMode) Icons.Default.Cloud else Icons.Default.PhoneAndroid,
                contentDescription = "Device Mode Icon",
                tint = if (isEmulatorMode) WarmOrange else NeonCyan,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isEmulatorMode) "EMULATOR MODE (SIMULATED)" else "REAL PHONE MODE (SYSTEM VPN)",
                color = TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Change mode icon",
                tint = TextSecondary.copy(alpha = 0.5f),
                modifier = Modifier.size(10.dp)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        if (!isVpnRegistered) {
            SystemVpnNoticeCard(
                onRegisterClick = onRegisterVpn
            )
            Spacer(modifier = Modifier.height(18.dp))
        }

        // Central Connect Button Component with active state animations and loading spinner
        CentralConnectButton(
            connectionState = connectionState,
            statusColor = statusColor,
            onConnectTap = onConnectTap
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Time Counter (Color text primary)
        Text(
            text = formatDuration(duration),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace
            ),
            color = TextPrimary,
            modifier = Modifier.testTag("timer_label")
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Speed Metrics Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            SpeedTelemetryCard(
                label = "DOWNLOAD",
                rate = downloadSpeed,
                total = bytesReceived,
                isDownload = true
            )
            SpeedTelemetryCard(
                label = "UPLOAD",
                rate = uploadSpeed,
                total = bytesSent,
                isDownload = false
            )
        }
    }
}

@Composable
fun SystemVpnNoticeCard(
    onRegisterClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, WarmOrange.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(WarmOrange.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "VPN Registration Required",
                    tint = WarmOrange,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Setting ထဲတွင် VPN Profile အပ်ရန်",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Global VPN ကို ဖုန်း Setting စာရင်းထဲသို့ ထည့်သွင်းရန် အောက်ပါခလုတ်ကို နှိပ်ပါ။",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onRegisterClick,
                    colors = ButtonDefaults.buttonColors(containerColor = WarmOrange),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add VPN Icon",
                        tint = CosmicDark,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "VPN Profile အပ်မည် (Add VPN)",
                        color = CosmicDark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun RowScope.SpeedTelemetryCard(
    label: String,
    rate: Double,
    total: Long,
    isDownload: Boolean
) {
    Card(
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = 8.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, SurfaceElevated)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isDownload) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                contentDescription = if (isDownload) "Download Speed" else "Upload Speed",
                tint = if (isDownload) NeonCyan else GlowGreen,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = label,
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = String.format("%.1f Kbps", rate),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Total: ${formatBytes(total)}",
                    color = TextSecondary,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
fun BottomDashboardPane(
    servers: List<VpnServer>,
    selectedServer: VpnServer?,
    lowestLatencyServer: VpnServer?,
    searchQuery: String,
    connectionHistory: List<VpnHistory>,
    isPingingAll: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onPingAllTap: () -> Unit,
    onServerSelected: (VpnServer) -> Unit,
    onClearLogs: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Tab Layout headers
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
        ) {
            TabHeaderItem(
                title = "HIGH SPEED SERVERS",
                icon = Icons.Rounded.NetworkCheck,
                selected = selectedTab == 0,
                modifier = Modifier.weight(1f),
                onClick = { selectedTab = 0 }
            )
            TabHeaderItem(
                title = "CONNECTION LOGS",
                icon = Icons.Default.History,
                selected = selectedTab == 1,
                modifier = Modifier.weight(1f),
                onClick = { selectedTab = 1 }
            )
        }

        HorizontalDivider(color = SurfaceElevated)

        // Contents
        if (selectedTab == 0) {
            ServerSelectorContent(
                servers = servers,
                selectedServer = selectedServer,
                lowestLatencyServer = lowestLatencyServer,
                searchQuery = searchQuery,
                isPingingAll = isPingingAll,
                onSearchQueryChange = onSearchQueryChange,
                onPingAllTap = onPingAllTap,
                onServerSelected = onServerSelected
            )
        } else {
            ConnectionHistoryContent(
                history = connectionHistory,
                onClearLogs = onClearLogs
            )
        }
    }
}

@Composable
fun TabHeaderItem(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val indicatorColor = if (selected) NeonCyan else Color.Transparent
    val tintColor = if (selected) NeonCyan else TextSecondary

    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tintColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                color = if (selected) TextPrimary else TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.5f)
                .height(3.dp)
                .clip(CircleShape)
                .background(indicatorColor)
        )
    }
}

@Composable
fun ServerSelectorContent(
    servers: List<VpnServer>,
    selectedServer: VpnServer?,
    lowestLatencyServer: VpnServer?,
    searchQuery: String,
    isPingingAll: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onPingAllTap: () -> Unit,
    onServerSelected: (VpnServer) -> Unit
) {
    var selectedRegion by remember { mutableStateOf("All") }
    val regions = listOf("All", "Asia", "Europe", "North America", "Oceania", "South America", "Africa", "Others")

    // Filter by selected region
    val filteredByRegion = remember(servers, selectedRegion) {
        if (selectedRegion == "All") {
            servers
        } else {
            servers.filter { it.region.equals(selectedRegion, ignoreCase = true) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        // Search Field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_input"),
            placeholder = { Text("Search location or server IP...", color = TextSecondary) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search Icon", tint = TextSecondary) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CosmicDark,
                unfocusedContainerColor = CosmicDark,
                focusedBorderColor = NeonCyan,
                unfocusedBorderColor = BorderColorM3,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            shape = RoundedCornerShape(12.dp),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Title and Ping All Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "FILTER BY REGION",
                color = TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            
            // Ping All Button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isPingingAll) WarmOrange.copy(alpha = 0.15f) else NeonCyan.copy(alpha = 0.1f))
                    .clickable(enabled = !isPingingAll) { onPingAllTap() }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("ping_all_button"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isPingingAll) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(10.dp),
                        color = WarmOrange,
                        strokeWidth = 1.5.dp
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "PINGING...",
                        color = WarmOrange,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = "Speed icon",
                        tint = NeonCyan,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "PING ALL SERVERS",
                        color = NeonCyan,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Region Filter Chips Row
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(regions) { region ->
                val isSelected = selectedRegion == region
                val backgroundColor = if (isSelected) NeonCyan else SurfaceDark
                val contentColor = if (isSelected) Color.White else TextSecondary
                val borderColor = if (isSelected) NeonCyan else BorderColorM3

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(backgroundColor)
                        .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                        .clickable { selectedRegion = region }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("region_chip_${region.lowercase().replace(" ", "_")}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = region,
                        color = contentColor,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (filteredByRegion.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = "Empty state icon",
                        tint = TextSecondary,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (servers.isEmpty()) "No high-speed servers online.\nTap the refresh button to reload." else "No servers found in $selectedRegion region.",
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // If there's an identified lowest latency server, display it at the absolute top as a featured card
                lowestLatencyServer?.let { bestServer ->
                    item(key = "featured_optimal_server") {
                        Column {
                            Text(
                                text = "RECOMMENDED OPTIMAL SERVER (LOWEST LATENCY)",
                                color = GlowGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.2.sp,
                                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                            )
                            LowestLatencyCard(
                                server = bestServer,
                                isSelected = selectedServer?.ip == bestServer.ip,
                                onClick = { onServerSelected(bestServer) }
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }

                // Group servers by region
                val grouped = filteredByRegion.groupBy { it.region }
                grouped.forEach { (regionName, regionServers) ->
                    // Section header for region
                    item(key = "header_$regionName") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = regionName.uppercase(),
                                color = NeonCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.5.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            HorizontalDivider(
                                color = BorderColorM3.copy(alpha = 0.5f),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    
                    items(regionServers, key = { "${it.ip}_${it.hostName}" }) { server ->
                        val isSelected = selectedServer?.ip == server.ip
                        ServerRowItem(
                            server = server,
                            isSelected = isSelected,
                            isLowestLatency = server.ip == lowestLatencyServer?.ip,
                            onClick = { onServerSelected(server) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ServerRowItem(
    server: VpnServer,
    isSelected: Boolean,
    isLowestLatency: Boolean = false,
    onClick: () -> Unit
) {
    val borderColor = if (isSelected) NeonCyan else if (isLowestLatency) GlowGreen.copy(alpha = 0.5f) else SurfaceElevated
    val backgroundBrush = if (isSelected) {
        Brush.linearGradient(colors = listOf(SurfaceElevated, CosmicDark))
    } else if (isLowestLatency) {
        Brush.linearGradient(colors = listOf(GlowGreen.copy(alpha = 0.03f), SurfaceDark))
    } else {
        Brush.linearGradient(colors = listOf(SurfaceDark, SurfaceDark))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(backgroundBrush)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
            .testTag("server_item_${server.ip.replace(".", "_")}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Flag Emoji block
            Text(
                text = server.flagEmoji,
                fontSize = 28.sp,
                modifier = Modifier.padding(end = 14.dp)
            )

            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = server.displayName,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    if (isLowestLatency) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(GlowGreen.copy(alpha = 0.12f))
                                .border(0.5.dp, GlowGreen.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "⚡ BEST PING",
                                color = GlowGreen,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "IP: ${server.ip}",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Speed & Ping Node
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = String.format("%.1f Mbps", server.speedMbps),
                color = GlowGreen,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.NetworkCheck,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(10.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "${server.ping} ms",
                    color = if (isLowestLatency) GlowGreen else TextSecondary,
                    fontWeight = if (isLowestLatency) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
fun LowestLatencyCard(
    server: VpnServer,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isSelected) NeonCyan else GlowGreen.copy(alpha = 0.7f)
    val backgroundBrush = if (isSelected) {
        Brush.linearGradient(colors = listOf(SurfaceElevated, CosmicDark))
    } else {
        Brush.linearGradient(colors = listOf(GlowGreen.copy(alpha = 0.05f), SurfaceDark))
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .border(1.5.dp, borderColor, RoundedCornerShape(16.dp)),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(backgroundBrush)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Flag Emoji
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(GlowGreen.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = server.flagEmoji,
                        fontSize = 30.sp
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(GlowGreen)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "⚡ RECOMMENDED OPTIMAL",
                                color = Color.White,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${server.countryLong} ${server.displayName}",
                        color = TextPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "IP: ${server.ip} • Host: ${server.displayHostName}",
                        color = TextSecondary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Latency / Speed Metric
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${server.ping} ms",
                    color = GlowGreen,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = String.format("%.1f Mbps", server.speedMbps),
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun ConnectionHistoryContent(
    history: List<VpnHistory>,
    onClearLogs: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SESSION HISTORY RECORDS",
                color = TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            if (history.isNotEmpty()) {
                Text(
                    text = "CLEAR ALL LOGS",
                    color = AlertRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .clickable(onClick = onClearLogs)
                        .testTag("clear_history_button")
                )
            }
        }

        if (history.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = "Empty History",
                        tint = TextSecondary,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No connection sessions logged.\nConnect to a server to record sessions.",
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(history) { record ->
                    HistoryItemRow(record)
                }
            }
        }
    }
}

@Composable
fun HistoryItemRow(record: VpnHistory) {
    val dateString = remember(record.timestamp) {
        try {
            val sdf = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
            sdf.format(Date(record.timestamp))
        } catch (e: Exception) {
            "Unknown date"
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CosmicDark),
        border = BorderStroke(1.dp, SurfaceElevated)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = record.flag, fontSize = 24.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = record.country,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = record.ip,
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                Text(
                    text = dateString,
                    color = TextSecondary,
                    fontSize = 10.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = SurfaceElevated)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HistoryMetricItem(label = "DURATION", value = formatDuration(record.durationSeconds))
                HistoryMetricItem(label = "DOWNLOADED", value = formatBytes(record.bytesReceived))
                HistoryMetricItem(label = "UPLOADED", value = formatBytes(record.bytesSent))
            }
        }
    }
}

@Composable
fun HistoryMetricItem(label: String, value: String) {
    Column {
        Text(text = label, color = TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(text = value, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

// ---------------- UTILITIES ----------------

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val exp = (Math.log(bytes.toDouble()) / Math.log(1024.0)).toInt()
    val pre = "KMGTPE"[exp - 1] + ""
    return String.format(Locale.getDefault(), "%.1f %sB", bytes / Math.pow(1024.0, exp.toDouble()), pre)
}

fun formatDuration(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) {
        String.format(Locale.getDefault(), "%02d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", m, s)
    }
}

@Composable
fun SelectedServerFooter(
    selectedServer: VpnServer?,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .clickable { onClick() }
            .testTag("selected_server_footer_card"),
        colors = CardDefaults.cardColors(containerColor = LightPurpleContainer),
        shape = RoundedCornerShape(24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                // Circular/Rounded box with white bg for Flag Emoji
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.White, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = selectedServer?.flagEmoji ?: "🌐",
                        fontSize = 24.sp
                    )
                }
                
                Spacer(modifier = Modifier.width(16.dp))
                
                Column {
                    Text(
                        text = "SELECTED SERVER",
                        color = DarkPurpleText.copy(alpha = 0.7f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = selectedServer?.displayName ?: "No Server Selected",
                        color = DarkPurpleText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            
            // Circular button on the right
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(ShieldBlue, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open Server Selector",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerSelectionSheet(
    servers: List<VpnServer>,
    selectedServer: VpnServer?,
    lowestLatencyServer: VpnServer?,
    searchQuery: String,
    connectionHistory: List<VpnHistory>,
    isPingingAll: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onPingAllTap: () -> Unit,
    onServerSelected: (VpnServer) -> Unit,
    onClearLogs: () -> Unit,
    onDismissRequest: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CosmicDark,
        dragHandle = { BottomSheetDefaults.DragHandle(color = TextSecondary.copy(alpha = 0.4f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight(0.85f)
                .fillMaxWidth()
        ) {
            Text(
                text = "SELECT VPN LOCATION",
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp,
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .align(Alignment.CenterHorizontally)
            )
            
            BottomDashboardPane(
                servers = servers,
                selectedServer = selectedServer,
                lowestLatencyServer = lowestLatencyServer,
                searchQuery = searchQuery,
                connectionHistory = connectionHistory,
                isPingingAll = isPingingAll,
                onSearchQueryChange = onSearchQueryChange,
                onPingAllTap = onPingAllTap,
                onServerSelected = { server ->
                    onServerSelected(server)
                    onDismissRequest() // Auto close on select
                },
                onClearLogs = onClearLogs
            )
        }
    }
}

@Composable
fun CentralConnectButton(
    connectionState: LocalVpnService.VpnConnectionState,
    statusColor: Color,
    onConnectTap: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    
    // 1. Core Pulsating Radar Ring Animation
    val scaleFactor by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (connectionState) {
                    LocalVpnService.VpnConnectionState.DISCONNECTED -> 2500
                    LocalVpnService.VpnConnectionState.CONNECTING -> 1200
                    LocalVpnService.VpnConnectionState.CONNECTED -> 1800
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "scale"
    )
    
    val alphaFactor by infiniteTransition.animateFloat(
        initialValue = when (connectionState) {
            LocalVpnService.VpnConnectionState.DISCONNECTED -> 0.15f
            else -> 0.5f
        },
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (connectionState) {
                    LocalVpnService.VpnConnectionState.DISCONNECTED -> 2500
                    LocalVpnService.VpnConnectionState.CONNECTING -> 1200
                    LocalVpnService.VpnConnectionState.CONNECTED -> 1800
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "alpha"
    )

    // 2. Spinning Outer Loading Arc Animation
    val rotatingAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    // Breathing inner button glow during connecting
    val breathingAlpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathing"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(240.dp)
            .clip(CircleShape)
            .clickable { onConnectTap() }
            .testTag("power_connect_button")
    ) {
        // Outer boundary / background rings
        // Standard outer dashed ring (only shown/static on disconnected, or spins on connecting)
        Canvas(modifier = Modifier.size(220.dp)) {
            val rotationDegree = if (connectionState == LocalVpnService.VpnConnectionState.CONNECTING) rotatingAngle else 0f
            
            // Rotate canvas for nice loading spinner rotation using standard DrawScope.rotate
            rotate(degrees = rotationDegree) {
                // Draw standard background dashed ring
                drawCircle(
                    color = if (connectionState == LocalVpnService.VpnConnectionState.CONNECTING) RingPurpleDashed.copy(alpha = 0.3f) else RingPurpleDashed,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(15f, 15f), 0f)
                    )
                )
                
                // For connecting state: draw a prominent, thick spinning loading arc
                if (connectionState == LocalVpnService.VpnConnectionState.CONNECTING) {
                    drawArc(
                        color = WarmOrange,
                        startAngle = 0f,
                        sweepAngle = 100f,
                        useCenter = false,
                        style = Stroke(
                            width = 4.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    )
                }
            }
        }

        // Radar pulse ring
        Canvas(modifier = Modifier.size(180.dp)) {
            drawCircle(
                color = statusColor.copy(alpha = alphaFactor),
                radius = (size.minDimension / 2) * scaleFactor
            )
        }

        // Inner solid ring
        Canvas(modifier = Modifier.size(174.dp)) {
            drawCircle(
                color = when (connectionState) {
                    LocalVpnService.VpnConnectionState.DISCONNECTED -> RingPurpleSolid
                    LocalVpnService.VpnConnectionState.CONNECTING -> WarmOrange.copy(alpha = 0.4f)
                    LocalVpnService.VpnConnectionState.CONNECTED -> GlowGreen.copy(alpha = 0.6f)
                },
                style = Stroke(width = if (connectionState == LocalVpnService.VpnConnectionState.DISCONNECTED) 1.dp.toPx() else 2.dp.toPx())
            )
        }

        // Core central tactile button
        val coreBgColor = when (connectionState) {
            LocalVpnService.VpnConnectionState.DISCONNECTED -> RingPurpleDashed
            LocalVpnService.VpnConnectionState.CONNECTING -> RingPurpleDashed.copy(alpha = breathingAlpha)
            LocalVpnService.VpnConnectionState.CONNECTED -> GlowGreen.copy(alpha = 0.15f)
        }
        val coreBorderColor = when (connectionState) {
            LocalVpnService.VpnConnectionState.DISCONNECTED -> RingPurpleSolid
            LocalVpnService.VpnConnectionState.CONNECTING -> WarmOrange
            LocalVpnService.VpnConnectionState.CONNECTED -> GlowGreen
        }

        Box(
            modifier = Modifier
                .size(144.dp)
                .clip(CircleShape)
                .background(coreBgColor)
                .border(2.dp, coreBorderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(8.dp)
            ) {
                // Icon representation based on exact state
                when (connectionState) {
                    LocalVpnService.VpnConnectionState.DISCONNECTED -> {
                        Icon(
                            imageVector = Icons.Default.PowerSettingsNew,
                            contentDescription = "Tap to Connect",
                            tint = DarkPurpleText,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                    LocalVpnService.VpnConnectionState.CONNECTING -> {
                        // Rotating Sync icon for elegant connecting loader
                        val iconRotation by infiniteTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = -360f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 2000, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "icon_rotation"
                        )
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Connecting...",
                            tint = WarmOrange,
                            modifier = Modifier
                                .size(48.dp)
                                .graphicsLayer(rotationZ = iconRotation)
                        )
                    }
                    LocalVpnService.VpnConnectionState.CONNECTED -> {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Connected - Secured",
                            tint = GlowGreen,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(6.dp))
                
                // Connection Label Inside Button
                Text(
                    text = when (connectionState) {
                        LocalVpnService.VpnConnectionState.DISCONNECTED -> "CONNECT"
                        LocalVpnService.VpnConnectionState.CONNECTING -> "SHAKING..."
                        LocalVpnService.VpnConnectionState.CONNECTED -> "SECURED"
                    },
                    color = when (connectionState) {
                        LocalVpnService.VpnConnectionState.DISCONNECTED -> DarkPurpleText
                        LocalVpnService.VpnConnectionState.CONNECTING -> WarmOrange
                        LocalVpnService.VpnConnectionState.CONNECTED -> GlowGreen
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.2.sp
                )
            }
        }
    }
}
