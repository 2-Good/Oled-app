package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.bridgeDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "oled_bridge_settings")

data class BridgeSettings(
  val baudRate: Int = 9600,
  val updateIntervalMs: Long = 1000L,
  val selectedPlayerPackage: String? = null,
  val autoReconnect: Boolean = true,
  val asciiNormalize: Boolean = true,
)

class SettingsRepository(private val context: Context) {

  private object Keys {
    val BAUD_RATE = intPreferencesKey("baud_rate")
    val UPDATE_INTERVAL_MS = longPreferencesKey("update_interval_ms")
    val SELECTED_PLAYER_PACKAGE = stringPreferencesKey("selected_player_package")
    val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
    val ASCII_NORMALIZE = booleanPreferencesKey("ascii_normalize")
  }

  val settingsFlow: Flow<BridgeSettings> =
    context.bridgeDataStore.data.map { prefs ->
      BridgeSettings(
        baudRate = prefs[Keys.BAUD_RATE] ?: 9600,
        updateIntervalMs = prefs[Keys.UPDATE_INTERVAL_MS] ?: 1000L,
        selectedPlayerPackage = prefs[Keys.SELECTED_PLAYER_PACKAGE]?.takeIf { it.isNotBlank() },
        autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
        asciiNormalize = prefs[Keys.ASCII_NORMALIZE] ?: true,
      )
    }

  suspend fun setBaudRate(baudRate: Int) {
    context.bridgeDataStore.edit { it[Keys.BAUD_RATE] = baudRate }
  }

  suspend fun setUpdateIntervalMs(intervalMs: Long) {
    context.bridgeDataStore.edit { it[Keys.UPDATE_INTERVAL_MS] = intervalMs }
  }

  suspend fun setSelectedPlayerPackage(packageName: String?) {
    context.bridgeDataStore.edit { prefs ->
      if (packageName.isNullOrBlank()) {
        prefs.remove(Keys.SELECTED_PLAYER_PACKAGE)
      } else {
        prefs[Keys.SELECTED_PLAYER_PACKAGE] = packageName
      }
    }
  }

  suspend fun setAutoReconnect(enabled: Boolean) {
    context.bridgeDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
  }

  suspend fun setAsciiNormalize(enabled: Boolean) {
    context.bridgeDataStore.edit { it[Keys.ASCII_NORMALIZE] = enabled }
  }

  companion object {
    val SUPPORTED_BAUD_RATES = listOf(9600, 19200, 38400, 57600, 115200)
    val SUPPORTED_UPDATE_INTERVALS_MS = listOf(500L, 1000L, 1500L, 2000L)
  }
}
