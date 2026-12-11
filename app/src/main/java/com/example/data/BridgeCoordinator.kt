package com.example.data

import android.content.Context
import android.os.SystemClock
import com.example.media.MusicSessionRepository
import com.example.model.PlaybackMetadata
import com.example.model.PlaybackStatus
import com.example.model.SerialProtocol
import com.example.usb.ArduinoUsbManager
import com.example.usb.UsbConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

data class TestPreset(
  val id: String,
  val label: String,
  val title: String,
  val artist: String,
  val album: String,
  val durationMs: Long,
)

data class TestModeState(
  val enabled: Boolean = false,
  val presetIndex: Int = 0,
  val isPlaying: Boolean = true,
  val positionMs: Long = 84_000L,
)

class BridgeCoordinator(
  private val context: Context,
  private val settingsRepository: SettingsRepository,
  private val musicRepository: MusicSessionRepository,
  private val usbManager: ArduinoUsbManager,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  private val _settings = MutableStateFlow(BridgeSettings())
  val settings: StateFlow<BridgeSettings> = _settings.asStateFlow()

  private val _testModeState = MutableStateFlow(TestModeState())
  val testModeState: StateFlow<TestModeState> = _testModeState.asStateFlow()

  private val _displayMetadata = MutableStateFlow(PlaybackMetadata())
  val displayMetadata: StateFlow<PlaybackMetadata> = _displayMetadata.asStateFlow()

  private val _previewPacket = MutableStateFlow("")
  val previewPacket: StateFlow<String> = _previewPacket.asStateFlow()

  private var lastSentFingerprint: String = ""
  private var lastTransmitElapsedMs: Long = 0L

  init {
    usbManager.setOnArduinoReadyCallback {
      scope.launch { transmitCurrentNow(force = true) }
    }

    scope.launch {
      settingsRepository.settingsFlow.collectLatest { cfg ->
        _settings.value = cfg
        musicRepository.setSelectedPlayerPackage(cfg.selectedPlayerPackage)
        usbManager.updateConfig(cfg.baudRate, cfg.autoReconnect)
        recomputeDisplayMetadata()
      }
    }

    scope.launch {
      musicRepository.activePlayback.collectLatest {
        recomputeDisplayMetadata()
        transmitCurrentNow(force = false)
      }
    }

    scope.launch {
      usbManager.connectionState.collectLatest { state ->
        if (state is UsbConnectionState.Connected) {
          com.example.service.BridgeForegroundService.startIfConnected(context)
        } else if (state is UsbConnectionState.Disconnected || state is UsbConnectionState.Error) {
          com.example.service.BridgeForegroundService.stop(context)
        }
      }
    }

    // Smooth ticker: updates UI live position every 500ms and transmits over USB at configured interval
    scope.launch {
      var lastTickElapsed = SystemClock.elapsedRealtime()
      while (true) {
        delay(250L)
        val now = SystemClock.elapsedRealtime()
        val delta = (now - lastTickElapsed).coerceIn(0L, 2000L)
        lastTickElapsed = now

        val tm = _testModeState.value
        if (tm.enabled && tm.isPlaying) {
          val preset = TEST_PRESETS[tm.presetIndex.coerceIn(TEST_PRESETS.indices)]
          val nextPos =
            if (preset.durationMs > 0L) {
              val candidate = tm.positionMs + delta
              if (candidate >= preset.durationMs) 0L else candidate
            } else {
              tm.positionMs + delta
            }
          _testModeState.value = tm.copy(positionMs = nextPos)
        }

        recomputeDisplayMetadata()

        val intervalMs = _settings.value.updateIntervalMs
        val meta = _displayMetadata.value
        if (usbManager.connectionState.value is UsbConnectionState.Connected) {
          val elapsedSinceTx = now - lastTransmitElapsedMs
          if (meta.status == PlaybackStatus.PLAYING && elapsedSinceTx >= intervalMs) {
            transmitCurrentNow(force = true)
          }
        }
      }
    }
  }

  fun toggleTestMode(enabled: Boolean) {
    _testModeState.value =
      if (enabled) {
        _testModeState.value.copy(enabled = true)
      } else {
        _testModeState.value.copy(enabled = false)
      }
    recomputeDisplayMetadata()
    scope.launch { transmitCurrentNow(force = true) }
  }

  fun selectTestPreset(index: Int) {
    val safeIndex = index.coerceIn(TEST_PRESETS.indices)
    val preset = TEST_PRESETS[safeIndex]
    val initialPos = if (preset.durationMs > 84_000L) 84_000L else preset.durationMs / 3L
    _testModeState.value =
      _testModeState.value.copy(
        enabled = true,
        presetIndex = safeIndex,
        positionMs = initialPos,
      )
    recomputeDisplayMetadata()
    scope.launch { transmitCurrentNow(force = true) }
  }

  fun toggleTestPlayPause() {
    val current = _testModeState.value
    if (!current.enabled) return
    _testModeState.value = current.copy(isPlaying = !current.isPlaying)
    recomputeDisplayMetadata()
    scope.launch { transmitCurrentNow(force = true) }
  }

  fun seekTestPosition(positionMs: Long) {
    val current = _testModeState.value
    if (!current.enabled) return
    val preset = TEST_PRESETS[current.presetIndex.coerceIn(TEST_PRESETS.indices)]
    val clamped =
      if (preset.durationMs > 0L) positionMs.coerceIn(0L, preset.durationMs)
      else positionMs.coerceAtLeast(0L)
    _testModeState.value = current.copy(positionMs = clamped)
    recomputeDisplayMetadata()
    scope.launch { transmitCurrentNow(force = true) }
  }

  fun sendNow() {
    scope.launch { transmitCurrentNow(force = true) }
  }

  private fun recomputeDisplayMetadata() {
    val tm = _testModeState.value
    val metadata =
      if (tm.enabled) {
        val preset = TEST_PRESETS[tm.presetIndex.coerceIn(TEST_PRESETS.indices)]
        PlaybackMetadata(
          title = preset.title,
          artist = preset.artist,
          album = preset.album,
          durationMs = preset.durationMs,
          positionMs = tm.positionMs,
          status = if (tm.isPlaying) PlaybackStatus.PLAYING else PlaybackStatus.PAUSED,
          sourcePackage = "test.mode",
          sourceAppName = "Test Mode Simulator",
          artwork = null,
          playbackSpeed = 1f,
          lastPositionUpdateElapsedMs = SystemClock.elapsedRealtime(),
          isTestMode = true,
        )
      } else {
        val raw = musicRepository.activePlayback.value
        val livePos = musicRepository.computeLivePositionMs(raw)
        raw.copy(positionMs = livePos)
      }

    _displayMetadata.value = metadata
    _previewPacket.value =
      SerialProtocol.formatTrackPacket(
        metadata = metadata,
        effectivePositionMs = metadata.positionMs,
        asciiNormalize = _settings.value.asciiNormalize,
      ).trimEnd('\n')
  }

  private fun transmitCurrentNow(force: Boolean) {
    if (usbManager.connectionState.value !is UsbConnectionState.Connected) return
    val meta = _displayMetadata.value
    val packet =
      SerialProtocol.formatTrackPacket(
        metadata = meta,
        effectivePositionMs = meta.positionMs,
        asciiNormalize = _settings.value.asciiNormalize,
      )
    val fingerprint = "${meta.title}|${meta.artist}|${meta.durationMs}|${meta.status}"
    if (force || fingerprint != lastSentFingerprint) {
      if (usbManager.writePacket(packet)) {
        lastSentFingerprint = fingerprint
        lastTransmitElapsedMs = SystemClock.elapsedRealtime()
      }
    }
  }

  companion object {
    val TEST_PRESETS =
      listOf(
        TestPreset(
          id = "standard",
          label = "Standard",
          title = "Midnight City",
          artist = "M83",
          album = "Hurry Up, We're Dreaming",
          durationMs = 243_000L,
        ),
        TestPreset(
          id = "long_title",
          label = "Long Title",
          title = "Symphony No. 9 in D Minor, Op. 125 (Choral) - IV. Presto / Allegro Assai",
          artist = "Ludwig van Beethoven & Berlin Philharmonic Orchestra",
          album = "Beethoven: Complete Symphonies",
          durationMs = 312_000L,
        ),
        TestPreset(
          id = "special_chars",
          label = "Special Chars",
          title = "Café Del Mar | \"L'Été\" & Björk — [24-Bit Remaster] (Live!)",
          artist = "José Padilla & Múm | Studio",
          album = "Ibiza Sunset Sessions",
          durationMs = 198_000L,
        ),
        TestPreset(
          id = "missing_artist",
          label = "Empty Artist",
          title = "Analog Pulse 04",
          artist = "",
          album = "",
          durationMs = 128_000L,
        ),
      )
  }
}
