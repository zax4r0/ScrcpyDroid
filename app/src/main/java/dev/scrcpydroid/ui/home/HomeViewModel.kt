package dev.scrcpydroid.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.scrcpydroid.core.adb.AdbPairingManager
import dev.scrcpydroid.core.adb.usb.UsbAdbManager
import dev.scrcpydroid.core.adb.usb.UsbTarget
import dev.scrcpydroid.core.discovery.DeviceDiscoveryManager
import dev.scrcpydroid.core.discovery.DiscoveredDevice
import dev.scrcpydroid.core.discovery.SavedDeviceItem
import dev.scrcpydroid.core.discovery.resolveDevicesOverview
import dev.scrcpydroid.core.ota.AppReleaseInfo
import dev.scrcpydroid.core.ota.OtaInstaller
import dev.scrcpydroid.core.ota.OtaUpdateManager
import dev.scrcpydroid.core.ota.UpdateCheckResult
import dev.scrcpydroid.core.scrcpy.MirrorSession
import dev.scrcpydroid.core.scrcpy.ScrcpyClient
import dev.scrcpydroid.core.scrcpy.ScrcpyState
import dev.scrcpydroid.data.ConnectionRepository
import dev.scrcpydroid.data.SettingsRepository
import dev.scrcpydroid.data.model.DeviceConnection
import dev.scrcpydroid.data.model.DeviceSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface PairingStatus {
    data object Idle : PairingStatus
    data object Pairing : PairingStatus
    data class Success(val message: String) : PairingStatus
    data class Error(val message: String) : PairingStatus
}

data class HomeUiState(
    val isConnecting: Boolean = false,
    val connectingLabel: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    // Unified devices state
    val savedDevices: List<SavedDeviceItem> = emptyList(),
    val unsavedNearby: List<DiscoveredDevice> = emptyList(),
    val pairingServices: List<DiscoveredDevice> = emptyList(),
    val usbTargets: List<UsbTarget> = emptyList(),
    val isScanning: Boolean = false,
    // Pairing sheet
    val showPairingSheet: Boolean = false,
    val pairingHost: String = "",
    val pairingPort: String = "",
    val pairingCode: String = "",
    val pairingStatus: PairingStatus = PairingStatus.Idle,
    // OTA Update
    val updateResult: UpdateCheckResult = UpdateCheckResult.Idle,
    val updateBannerDismissed: Boolean = false,
)

sealed interface HomeNavigationEvent {
    data class NavigateToMirror(val host: String, val port: Int, val usbDeviceName: String? = null) : HomeNavigationEvent
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val scrcpyClient: ScrcpyClient,
    private val mirrorSession: MirrorSession,
    private val settingsRepository: SettingsRepository,
    private val connectionRepository: ConnectionRepository,
    private val discoveryManager: DeviceDiscoveryManager,
    private val pairingManager: AdbPairingManager,
    private val usb: UsbAdbManager,
    private val otaUpdateManager: OtaUpdateManager,
    private val otaInstaller: OtaInstaller,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    val otaTransfer = otaInstaller.transfer

    private var connectionRequest: Job? = null

    private val _navigationEvent = MutableSharedFlow<HomeNavigationEvent>()
    val navigationEvent: SharedFlow<HomeNavigationEvent> = _navigationEvent.asSharedFlow()

    init {
        viewModelScope.launch {
            combine(
                discoveryManager.discoveredDevices,
                connectionRepository.getRecentConnections(),
                ::resolveDevicesOverview
            ).collect { overview ->
                _uiState.update {
                    it.copy(
                        savedDevices = overview.savedDevices,
                        unsavedNearby = overview.unsavedNearby,
                        pairingServices = overview.pairingServices,
                    )
                }
            }
        }

        viewModelScope.launch {
            scrcpyClient.state.collect { state ->
                when (state) {
                    is ScrcpyState.Connecting,
                    is ScrcpyState.ServerStarting -> {
                        _uiState.update { it.copy(isConnecting = true, errorMessage = null) }
                    }
                    is ScrcpyState.Connected,
                    is ScrcpyState.Streaming,
                    is ScrcpyState.Disconnected -> {
                        _uiState.update { it.copy(isConnecting = false, connectingLabel = null) }
                    }
                    is ScrcpyState.Error -> {
                        _uiState.update {
                            it.copy(isConnecting = false, connectingLabel = null, errorMessage = state.message)
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            discoveryManager.isScanning.collect { scanning ->
                _uiState.update { it.copy(isScanning = scanning) }
            }
        }

        viewModelScope.launch {
            usb.targets.collect { targets ->
                _uiState.update { it.copy(usbTargets = targets) }
            }
        }

        discoveryManager.startDiscovery()
        checkForUpdates()
    }

    fun startDiscovery() {
        usb.refresh()
        discoveryManager.stopDiscovery()
        discoveryManager.startDiscovery()
    }

    fun stopDiscovery() {
        discoveryManager.stopDiscovery()
    }

    fun onConnectSaved(item: SavedDeviceItem) {
        if (!item.hasActiveEndpoint) {
            _uiState.update {
                it.copy(errorMessage = "${item.connection.displayName} has no wireless endpoint yet. Connect over USB or edit its IP in Manage.")
            }
            return
        }
        val host = item.activeHost
        val port = item.activePort
        connectAndNavigate(
            label = item.connection.displayName,
            event = HomeNavigationEvent.NavigateToMirror(host, port),
        ) {
            mirrorSession.openSaved(item.connection, item.liveWireless)
        }
    }

    fun onConnectDiscovered(device: DiscoveredDevice) {
        if (device.isPairing) {
            openPairingSheet(device.host, device.port.toString())
            return
        }
        connectAndNavigate(
            label = device.name,
            event = HomeNavigationEvent.NavigateToMirror(device.host, device.port),
        ) {
            mirrorSession.open(device.host, device.port)
        }
    }

    fun onConnectDirect(host: String, portText: String, nickname: String = "") {
        val trimmedHost = host.trim()
        val portInt = portText.trim().toIntOrNull()
        if (trimmedHost.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter an IP address or hostname") }
            return
        }
        if (portInt == null || portInt !in 1..65535) {
            _uiState.update { it.copy(errorMessage = "Port must be between 1 and 65535") }
            return
        }

        viewModelScope.launch {
            if (nickname.isNotBlank()) {
                connectionRepository.saveManualConnection(
                    host = trimmedHost,
                    port = portInt,
                    customName = nickname,
                )
            }
            connectAndNavigate(
                label = nickname.ifBlank { "$trimmedHost:$portInt" },
                event = HomeNavigationEvent.NavigateToMirror(trimmedHost, portInt),
            ) {
                mirrorSession.open(trimmedHost, portInt)
            }
        }
    }

    fun onSaveDirectDevice(host: String, portText: String, nickname: String) {
        val trimmedHost = host.trim()
        val portInt = portText.trim().toIntOrNull()
        if (trimmedHost.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter an IP address or hostname") }
            return
        }
        if (portInt == null || portInt !in 1..65535) {
            _uiState.update { it.copy(errorMessage = "Port must be between 1 and 65535") }
            return
        }
        viewModelScope.launch {
            connectionRepository.saveManualConnection(
                host = trimmedHost,
                port = portInt,
                customName = nickname,
            )
            _uiState.update {
                it.copy(successMessage = "Saved ${nickname.ifBlank { "$trimmedHost:$portInt" }}")
            }
        }
    }

    fun onConnectUsb(target: UsbTarget) {
        connectAndNavigate(
            label = target.label,
            event = HomeNavigationEvent.NavigateToMirror("", 0, target.deviceName),
        ) {
            mirrorSession.openUsb(target.deviceName)
        }
    }

    private fun connectAndNavigate(
        label: String,
        event: HomeNavigationEvent.NavigateToMirror,
        connect: suspend () -> Unit,
    ) {
        if (connectionRequest?.isActive == true) return
        connectionRequest = viewModelScope.launch {
            _uiState.update { it.copy(isConnecting = true, connectingLabel = label, errorMessage = null) }
            try {
                connect()
                _navigationEvent.emit(event)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        connectingLabel = null,
                        errorMessage = error.message ?: "Connection failed",
                    )
                }
            }
        }
    }

    fun openPairingSheet(defaultHost: String = "", defaultPort: String = "") {
        val pairingDev = _uiState.value.pairingServices.firstOrNull()
        val host = defaultHost.ifEmpty { pairingDev?.host.orEmpty() }
        val port = defaultPort.ifEmpty { pairingDev?.port?.toString().orEmpty() }
        _uiState.update {
            it.copy(
                showPairingSheet = true,
                pairingHost = host,
                pairingPort = port,
                pairingCode = "",
                pairingStatus = PairingStatus.Idle,
            )
        }
    }

    fun closePairingSheet() {
        _uiState.update { it.copy(showPairingSheet = false) }
    }

    fun onPairingHostChange(host: String) {
        _uiState.update { it.copy(pairingHost = host) }
    }

    fun onPairingPortChange(port: String) {
        _uiState.update { it.copy(pairingPort = port) }
    }

    fun onPairingCodeChange(code: String) {
        _uiState.update { it.copy(pairingCode = code.filter { ch -> ch.isDigit() }.take(6)) }
    }

    fun executePairing() {
        val host = _uiState.value.pairingHost.trim()
        val port = _uiState.value.pairingPort.trim().toIntOrNull()
        val code = _uiState.value.pairingCode.trim()

        if (host.isBlank() || port == null || port !in 1..65535 || code.length < 6) {
            _uiState.update {
                it.copy(pairingStatus = PairingStatus.Error("Enter IP address, valid pairing port, and 6-digit code."))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(pairingStatus = PairingStatus.Pairing) }
            val result = pairingManager.pair(host, port, code)
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            pairingStatus = PairingStatus.Success("Paired successfully! You can now connect to this device."),
                            successMessage = "Device paired successfully",
                        )
                    }
                    startDiscovery()
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(pairingStatus = PairingStatus.Error(error.message ?: "Pairing failed"))
                    }
                }
            )
        }
    }

    fun onSaveDeviceEdits(
        originalKey: String,
        customName: String,
        host: String,
        portText: String,
        settings: DeviceSettings,
    ) {
        val port = portText.trim().toIntOrNull() ?: 0
        viewModelScope.launch {
            connectionRepository.updateConnection(
                originalKey = originalKey,
                customName = customName,
                host = host,
                port = port,
                customSettings = settings,
            )
            _uiState.update { it.copy(successMessage = "Device updated") }
        }
    }

    fun onDeleteConnection(connection: DeviceConnection) {
        viewModelScope.launch {
            connectionRepository.removeConnection(connection)
            _uiState.update { it.copy(successMessage = "Removed ${connection.displayName}") }
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            _uiState.update { it.copy(updateResult = UpdateCheckResult.Checking) }
            val repo = settingsRepository.getOtaRepo().first()
            val includePrereleases = settingsRepository.getOtaIncludePrerelease().first()
            val result = otaUpdateManager.checkForUpdates(repo, includePrereleases)
            _uiState.update { it.copy(updateResult = result) }
        }
    }

    fun updateAction(release: AppReleaseInfo) = otaInstaller.act(release)

    fun cancelUpdate() = otaInstaller.cancel()

    fun dismissUpdateBanner() {
        _uiState.update { it.copy(updateBannerDismissed = true) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearSuccess() {
        _uiState.update { it.copy(successMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        discoveryManager.stopDiscovery()
    }
}
