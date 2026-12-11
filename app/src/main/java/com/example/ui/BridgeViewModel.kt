package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.OledBridgeApp
import com.example.data.BridgeSettings
import com.example.data.TestModeState
import com.example.media.MusicNotificationListenerService
import com.example.media.MusicSessionRepository
import com.example.model.InstalledPlayerInfo
import com.example.model.PlaybackMetadata
import com.example.usb.SerialLogEntry
import com.example.usb.UsbConnectionState
import com.example.usb.UsbDeviceInfo
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BridgeUiState(
  val metadata: PlaybackMetadata = PlaybackMetadata(),
  val previewPacket: String = "",
  val notificationAccessGranted: Boolean = false,
  val listenerConnected: Boolean = false,
  val usbHostSupported: Boolean = true,
  val usbConnectionState: UsbConnectionState = UsbConnectionState.Disconnected,
  val detectedDevices: List<UsbDeviceInfo> = emptyList(),
  val lastTransmittedMessage: String = "",
  val lastTransmittedAt: String = "",
  val txPacketCount: Long = 0L,
  val txErrorCount: Long = 0L,
  val serialLogs: List<SerialLogEntry> = emptyList(),
  val settings: BridgeSettings = BridgeSettings(),
  val availablePlayers: List<InstalledPlayerInfo> = emptyList(),
  val testMode: TestModeState = TestModeState(),
  val arduinoSketchCode: String = "",
)

class BridgeViewModel(application: Application) : AndroidViewModel(application) {

  private val app = application as OledBridgeApp
  private val settingsRepo = app.settingsRepository
  private val musicRepo = app.musicSessionRepository
  private val usbManager = app.usbManager
  private val coordinator = app.bridgeCoordinator

  private val sketchText: String by lazy {
    try {
      app.assets.open("oled_music_bridge.ino").bufferedReader().use { it.readText() }
    } catch (_: Exception) {
      "// Unable to load oled_music_bridge.ino asset"
    }
  }

  private val mediaSubState =
    combine(
      coordinator.displayMetadata,
      coordinator.previewPacket,
      musicRepo.notificationAccessGranted,
      musicRepo.listenerConnected,
      musicRepo.availablePlayers,
    ) { meta, packet, notifGranted, listenerConn, players ->
      MediaSubState(meta, packet, notifGranted, listenerConn, players)
    }

  private val usbSubState =
    combine(
      usbManager.connectionState,
      usbManager.detectedDevices,
      usbManager.lastTransmittedMessage,
      usbManager.lastTransmittedAt,
      usbManager.txPacketCount,
      usbManager.txErrorCount,
      usbManager.serialLogs,
    ) { values ->
      @Suppress("UNCHECKED_CAST")
      UsbSubState(
        connectionState = values[0] as UsbConnectionState,
        devices = values[1] as List<UsbDeviceInfo>,
        lastTx = values[2] as String,
        lastTxAt = values[3] as String,
        txCount = values[4] as Long,
        errCount = values[5] as Long,
        logs = values[6] as List<SerialLogEntry>,
      )
    }

  val uiState: StateFlow<BridgeUiState> =
    combine(
        mediaSubState,
        usbSubState,
        coordinator.settings,
        coordinator.testModeState,
      ) { media, usb, settings, testMode ->
        BridgeUiState(
          metadata = media.metadata,
          previewPacket = media.previewPacket,
          notificationAccessGranted = media.notificationAccessGranted,
          listenerConnected = media.listenerConnected,
          usbHostSupported = usbManager.isUsbHostSupported,
          usbConnectionState = usb.connectionState,
          detectedDevices = usb.devices,
          lastTransmittedMessage = usb.lastTx,
          lastTransmittedAt = usb.lastTxAt,
          txPacketCount = usb.txCount,
          txErrorCount = usb.errCount,
          serialLogs = usb.logs,
          settings = settings,
          availablePlayers = media.players,
          testMode = testMode,
          arduinoSketchCode = sketchText,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue =
          BridgeUiState(
            usbHostSupported = usbManager.isUsbHostSupported,
            arduinoSketchCode = sketchText,
          ),
      )

  fun refreshSystemState() {
    musicRepo.refreshPermissionAndSessions()
    usbManager.scanDevices()
  }

  fun openNotificationAccessSettings() {
    MusicNotificationListenerService.openNotificationListenerSettings(app)
  }

  fun scanUsbDevices() {
    usbManager.scanDevices()
  }

  fun connectBestUsb() {
    usbManager.connectBestDevice(uiState.value.settings.baudRate)
  }

  fun connectUsbDevice(deviceId: Int) {
    usbManager.connectToDevice(deviceId, uiState.value.settings.baudRate)
  }

  fun disconnectUsb() {
    usbManager.disconnect(manual = true)
  }

  fun selectBaudRate(baudRate: Int) {
    viewModelScope.launch { settingsRepo.setBaudRate(baudRate) }
  }

  fun selectUpdateInterval(intervalMs: Long) {
    viewModelScope.launch { settingsRepo.setUpdateIntervalMs(intervalMs) }
  }

  fun selectPlayer(packageName: String?) {
    viewModelScope.launch { settingsRepo.setSelectedPlayerPackage(packageName) }
  }

  fun setAutoReconnect(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.setAutoReconnect(enabled) }
  }

  fun setAsciiNormalize(enabled: Boolean) {
    viewModelScope.launch { settingsRepo.setAsciiNormalize(enabled) }
  }

  fun toggleTestMode(enabled: Boolean) {
    coordinator.toggleTestMode(enabled)
  }

  fun selectTestPreset(index: Int) {
    coordinator.selectTestPreset(index)
  }

  fun togglePlayPause() {
    if (uiState.value.testMode.enabled) {
      coordinator.toggleTestPlayPause()
    } else {
      musicRepo.sendTransportCommand(MusicSessionRepository.TransportAction.TOGGLE_PLAY_PAUSE)
    }
  }

  fun skipNext() {
    if (uiState.value.testMode.enabled) {
      val nextIdx = (uiState.value.testMode.presetIndex + 1) % 4
      coordinator.selectTestPreset(nextIdx)
    } else {
      musicRepo.sendTransportCommand(MusicSessionRepository.TransportAction.NEXT)
    }
  }

  fun skipPrevious() {
    if (uiState.value.testMode.enabled) {
      val prevIdx = (uiState.value.testMode.presetIndex + 3) % 4
      coordinator.selectTestPreset(prevIdx)
    } else {
      musicRepo.sendTransportCommand(MusicSessionRepository.TransportAction.PREVIOUS)
    }
  }

  fun seekTestPosition(positionMs: Long) {
    coordinator.seekTestPosition(positionMs)
  }

  fun sendPacketNow() {
    coordinator.sendNow()
  }

  fun copySketchToClipboard(): Boolean {
    val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
    cm.setPrimaryClip(ClipData.newPlainText("oled_music_bridge.ino", sketchText))
    return true
  }

  fun shareSketchIntent(): Intent {
    val shareIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "oled_music_bridge.ino (Arduino Uno R3)")
        putExtra(Intent.EXTRA_TEXT, sketchText)
      }
    return Intent.createChooser(shareIntent, "Export Arduino Sketch").apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }

  private data class MediaSubState(
    val metadata: PlaybackMetadata,
    val previewPacket: String,
    val notificationAccessGranted: Boolean,
    val listenerConnected: Boolean,
    val players: List<InstalledPlayerInfo>,
  )

  private data class UsbSubState(
    val connectionState: UsbConnectionState,
    val devices: List<UsbDeviceInfo>,
    val lastTx: String,
    val lastTxAt: String,
    val txCount: Long,
    val errCount: Long,
    val logs: List<SerialLogEntry>,
  )
}
