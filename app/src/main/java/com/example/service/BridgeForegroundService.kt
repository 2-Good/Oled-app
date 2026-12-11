package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.OledBridgeApp
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class BridgeForegroundService : Service() {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var observerJob: Job? = null

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP_BRIDGE) {
      val app = applicationContext as? OledBridgeApp
      app?.usbManager?.disconnect(manual = true)
      stopSelf()
      return START_NOT_STICKY
    }

    val initialNotification =
      buildNotification(
        title = "OLED Music Bridge Active",
        subtitle = "Streaming playback metadata over USB OTG",
      )

    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        startForeground(
          NOTIFICATION_ID,
          initialNotification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
      } else {
        startForeground(NOTIFICATION_ID, initialNotification)
      }
    } catch (e: Exception) {
      Log.w(TAG, "Unable to enter foreground mode", e)
      stopSelf()
      return START_NOT_STICKY
    }

    observeBridgeState()
    return START_STICKY
  }

  private fun observeBridgeState() {
    observerJob?.cancel()
    val app = applicationContext as? OledBridgeApp ?: return
    val nm = getSystemService(NotificationManager::class.java)
    observerJob =
      scope.launch {
        combine(
            app.bridgeCoordinator.displayMetadata,
            app.usbManager.connectionState,
          ) { track, usb ->
            val trackLabel =
              if (track.hasTrack) {
                "${track.title.ifBlank { "Unknown" }} • ${track.status.wireValue}"
              } else {
                "Waiting for audio playback"
              }
            val usbLabel =
              when (usb) {
                is com.example.usb.UsbConnectionState.Connected ->
                  "Arduino Connected (${usb.baudRate} baud)"
                is com.example.usb.UsbConnectionState.Connecting -> "Connecting to Arduino..."
                else -> "USB Disconnected"
              }
            trackLabel to usbLabel
          }
          .collect { (title, subtitle) ->
            nm?.notify(NOTIFICATION_ID, buildNotification(title, subtitle))
          }
      }
  }

  private fun buildNotification(title: String, subtitle: String): Notification {
    val openAppIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val openPendingIntent =
      PendingIntent.getActivity(
        this,
        0,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val stopIntent =
      Intent(this, BridgeForegroundService::class.java).apply { action = ACTION_STOP_BRIDGE }
    val stopPendingIntent =
      PendingIntent.getService(
        this,
        1,
        stopIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(subtitle)
      .setOngoing(true)
      .setSilent(true)
      .setContentIntent(openPendingIntent)
      .addAction(0, "Disconnect", stopPendingIntent)
      .build()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
            CHANNEL_ID,
            getString(R.string.bridge_channel_name),
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply { description = getString(R.string.bridge_channel_description) }
      getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }
  }

  override fun onDestroy() {
    observerJob?.cancel()
    scope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    private const val TAG = "BridgeFGS"
    private const val CHANNEL_ID = "oled_usb_bridge_channel"
    private const val NOTIFICATION_ID = 4201
    private const val ACTION_STOP_BRIDGE = "com.aistudio.oledmusicbridge.STOP_BRIDGE"

    fun startIfConnected(context: Context) {
      try {
        val intent = Intent(context, BridgeForegroundService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          context.startForegroundService(intent)
        } else {
          context.startService(intent)
        }
      } catch (e: Exception) {
        Log.w(TAG, "Deferred foreground service start: ${e.message}")
      }
    }

    fun stop(context: Context) {
      try {
        context.stopService(Intent(context, BridgeForegroundService::class.java))
      } catch (_: Exception) {}
    }
  }
}
