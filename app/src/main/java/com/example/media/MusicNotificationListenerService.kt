package com.example.media

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.example.OledBridgeApp

class MusicNotificationListenerService : NotificationListenerService() {

  override fun onListenerConnected() {
    super.onListenerConnected()
    (applicationContext as? OledBridgeApp)?.musicSessionRepository?.let { repo ->
      repo.onNotificationListenerStateChanged(connected = true)
      repo.refreshActiveSessions()
    }
  }

  override fun onListenerDisconnected() {
    super.onListenerDisconnected()
    (applicationContext as? OledBridgeApp)?.musicSessionRepository?.onNotificationListenerStateChanged(
      connected = false
    )
  }

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    super.onNotificationPosted(sbn)
    val repo = (applicationContext as? OledBridgeApp)?.musicSessionRepository ?: return
    if (sbn != null) {
      val extras = sbn.notification.extras
      val isMediaStyle =
        extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true ||
          sbn.notification.category == Notification.CATEGORY_TRANSPORT
      if (isMediaStyle) {
        repo.onMediaNotificationUpdated(sbn)
      }
    }
  }

  override fun onNotificationRemoved(sbn: StatusBarNotification?) {
    super.onNotificationRemoved(sbn)
    val repo = (applicationContext as? OledBridgeApp)?.musicSessionRepository ?: return
    if (sbn != null) {
      repo.onMediaNotificationRemoved(sbn.packageName)
    }
  }

  companion object {
    fun componentName(context: Context): ComponentName =
      ComponentName(context, MusicNotificationListenerService::class.java)

    fun isNotificationAccessGranted(context: Context): Boolean {
      val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
      if (enabledPackages.contains(context.packageName)) {
        return true
      }
      val flat = componentName(context).flattenToString()
      val enabledListeners =
        Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
      return enabledListeners?.contains(flat) == true
    }

    fun openNotificationListenerSettings(context: Context) {
      val intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        } else {
          Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }.apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
    }
  }
}
