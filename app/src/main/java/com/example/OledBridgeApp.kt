package com.example

import android.app.Application
import com.example.data.BridgeCoordinator
import com.example.data.SettingsRepository
import com.example.media.MusicSessionRepository
import com.example.usb.ArduinoUsbManager

class OledBridgeApp : Application() {

  lateinit var settingsRepository: SettingsRepository
    private set

  lateinit var musicSessionRepository: MusicSessionRepository
    private set

  lateinit var usbManager: ArduinoUsbManager
    private set

  lateinit var bridgeCoordinator: BridgeCoordinator
    private set

  override fun onCreate() {
    super.onCreate()
    settingsRepository = SettingsRepository(this)
    musicSessionRepository = MusicSessionRepository(this)
    usbManager = ArduinoUsbManager(this)
    bridgeCoordinator =
      BridgeCoordinator(
        context = this,
        settingsRepository = settingsRepository,
        musicRepository = musicSessionRepository,
        usbManager = usbManager,
      )
  }
}
