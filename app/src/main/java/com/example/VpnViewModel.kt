package com.example

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class VpnViewModel(application: Application) : AndroidViewModel(application) {

    private val database = VpnDatabase.getDatabase(application)
    private val repository = VpnRepository(database.vpnHistoryDao())

    val connectionHistory: StateFlow<List<VpnHistory>> = repository.allHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _servers = MutableStateFlow<List<VpnServer>>(emptyList())
    val servers: StateFlow<List<VpnServer>> = _servers

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val _selectedServer = MutableStateFlow<VpnServer?>(null)
    val selectedServer: StateFlow<VpnServer?> = _selectedServer

    val lowestLatencyServer: StateFlow<VpnServer?> = _servers.map { serversList ->
        // Only consider positive ping values
        serversList.filter { it.ping > 0 }.minByOrNull { it.ping }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val filteredServers: StateFlow<List<VpnServer>> = combine(_servers, _searchQuery) { serversList, query ->
        if (query.isBlank()) {
            serversList
        } else {
            serversList.filter {
                it.countryLong.contains(query, ignoreCase = true) ||
                it.ip.contains(query, ignoreCase = true) ||
                it.displayName.contains(query, ignoreCase = true)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val connectionState = LocalVpnService.connectionState
    val connectedServerName = LocalVpnService.connectedServer
    val bytesReceived = LocalVpnService.bytesReceived
    val bytesSent = LocalVpnService.bytesSent
    val durationSeconds = LocalVpnService.durationSeconds
    val downloadSpeedKbps = LocalVpnService.currentDownloadSpeedKbps
    val uploadSpeedKbps = LocalVpnService.currentUploadSpeedKbps

    init {
        // Pre-populate with high-quality fallback servers immediately for instant connection responsiveness
        val fallbackList = VpnGateApi.getFallbackServers()
        _servers.value = fallbackList
        _selectedServer.value = fallbackList.firstOrNull()

        refreshServers()
        observeVpnConnectionLifecycle()
    }

    fun refreshServers() {
        viewModelScope.launch {
            _isLoading.value = true
            val fetched = repository.fetchServers()
            if (fetched.isNotEmpty()) {
                _servers.value = fetched.sortedByDescending { it.score }
                _selectedServer.value = fetched.first()
            } else {
                // If fetching failed or returned empty (e.g. no internet/blocked),
                // we keep the fallback list and fallback selection.
                if (_servers.value.isEmpty()) {
                    val fallbackList = VpnGateApi.getFallbackServers()
                    _servers.value = fallbackList
                    _selectedServer.value = fallbackList.firstOrNull()
                }
            }
            _isLoading.value = false
        }
    }

    fun selectServer(server: VpnServer) {
        _selectedServer.value = server
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearHistory()
        }
    }

    private fun observeVpnConnectionLifecycle() {
        viewModelScope.launch {
            var previousState = LocalVpnService.VpnConnectionState.DISCONNECTED
            LocalVpnService.connectionState.collect { currentState ->
                if (previousState == LocalVpnService.VpnConnectionState.CONNECTED && 
                    currentState == LocalVpnService.VpnConnectionState.DISCONNECTED) {
                    
                    val finalServerName = LocalVpnService.connectedServer.value ?: "Global Gateway"
                    val finalIp = LocalVpnService.connectedServerIp.value ?: "0.0.0.0"
                    val finalCountry = LocalVpnService.connectedCountry.value ?: "Unknown Country"
                    val finalCountryCode = LocalVpnService.connectedCountryCode.value ?: "UN"
                    val finalBytesSent = LocalVpnService.bytesSent.value
                    val finalBytesReceived = LocalVpnService.bytesReceived.value
                    val finalDuration = LocalVpnService.durationSeconds.value
                    
                    val flag = try {
                        val firstChar = Character.codePointAt(finalCountryCode.uppercase(), 0) - 0x41 + 0x1F1E6
                        val secondChar = Character.codePointAt(finalCountryCode.uppercase(), 1) - 0x41 + 0x1F1E6
                        String(Character.toChars(firstChar)) + String(Character.toChars(secondChar))
                    } catch (e: Exception) {
                        "🌐"
                    }

                    viewModelScope.launch(Dispatchers.IO) {
                        repository.insertHistory(
                            VpnHistory(
                                serverName = finalServerName,
                                country = finalCountry,
                                countryCode = finalCountryCode,
                                flag = flag,
                                ip = finalIp,
                                bytesSent = finalBytesSent,
                                bytesReceived = finalBytesReceived,
                                durationSeconds = finalDuration
                            )
                        )
                    }
                }
                previousState = currentState
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    sealed class PingTestState {
        object Idle : PingTestState()
        object Testing : PingTestState()
        data class Success(val latencyMs: Int) : PingTestState()
        object Error : PingTestState()
    }

    private val _pingState = MutableStateFlow<PingTestState>(PingTestState.Idle)
    val pingState: StateFlow<PingTestState> = _pingState

    private val _isPingingAll = MutableStateFlow(false)
    val isPingingAll: StateFlow<Boolean> = _isPingingAll

    fun runPingTest(ip: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _pingState.value = PingTestState.Testing
            val latency = performPing(ip)
            if (latency >= 0) {
                _pingState.value = PingTestState.Success(latency)
            } else {
                _pingState.value = PingTestState.Error
            }
        }
    }

    fun resetPingTest() {
        _pingState.value = PingTestState.Idle
    }

    fun pingAllServers() {
        viewModelScope.launch {
            if (_isPingingAll.value) return@launch
            _isPingingAll.value = true
            
            val currentList = _servers.value.toMutableList()
            if (currentList.isEmpty()) {
                _isPingingAll.value = false
                return@launch
            }

            val updatedList = currentList.map { server ->
                async(Dispatchers.IO) {
                    val latency = performPing(server.ip)
                    if (latency >= 0) {
                        server.copy(ping = latency)
                    } else {
                        server
                    }
                }
            }.awaitAll()
            
            _servers.value = updatedList.sortedBy { if (it.ping <= 0) Int.MAX_VALUE else it.ping }
            _isPingingAll.value = false
        }
    }

    private fun performPing(hostOrIp: String): Int {
        try {
            val process = Runtime.getRuntime().exec("ping -c 1 -w 2 $hostOrIp")
            val reader = java.io.BufferedReader(java.io.InputStreamReader(process.inputStream))
            var line: String?
            var time = -1.0
            while (reader.readLine().also { line = it } != null) {
                if (line!!.contains("time=")) {
                    val parts = line!!.split("time=")
                    if (parts.size > 1) {
                        val timePart = parts[1].split(" ")[0]
                        time = timePart.toDoubleOrNull() ?: -1.0
                        break
                    }
                }
            }
            process.destroy()
            if (time > 0) return time.toInt()
        } catch (e: Exception) {
            // Fallback
        }

        val ports = listOf(443, 80, 1194)
        for (port in ports) {
            val startTime = System.currentTimeMillis()
            try {
                java.net.Socket().use { socket ->
                    socket.connect(java.net.InetSocketAddress(hostOrIp, port), 1500)
                }
                return (System.currentTimeMillis() - startTime).toInt()
            } catch (e: Exception) {
                // Try next
            }
        }

        try {
            val startTime = System.currentTimeMillis()
            val address = java.net.InetAddress.getByName(hostOrIp)
            if (address.isReachable(1500)) {
                return (System.currentTimeMillis() - startTime).toInt()
            }
        } catch (e: Exception) {
            // Fallback
        }

        return -1
    }

    private fun isRunningInEmulator(): Boolean {
        val model = android.os.Build.MODEL ?: ""
        val manufacturer = android.os.Build.MANUFACTURER ?: ""
        val hardware = android.os.Build.HARDWARE ?: ""
        val product = android.os.Build.PRODUCT ?: ""
        val brand = android.os.Build.BRAND ?: ""
        val device = android.os.Build.DEVICE ?: ""
        val fingerprint = android.os.Build.FINGERPRINT ?: ""

        return model.contains("google_sdk")
                || model.contains("Emulator")
                || model.contains("Android SDK built for x86")
                || model.contains("cuttlefish")
                || manufacturer.contains("Genymotion")
                || (brand.startsWith("generic") && device.startsWith("generic"))
                || "google_sdk" == product
                || "sdk_gphone64_arm64" == product
                || "sdk_gphone64_x86_64" == product
                || hardware.contains("goldfish")
                || hardware.contains("ranchu")
                || hardware.contains("cuttlefish")
                || fingerprint.startsWith("generic/sdk_gphone")
    }

    private val _isEmulatorMode = MutableStateFlow(isRunningInEmulator())
    val isEmulatorMode: StateFlow<Boolean> = _isEmulatorMode

    fun toggleEmulatorMode() {
        _isEmulatorMode.value = !_isEmulatorMode.value
    }
}
