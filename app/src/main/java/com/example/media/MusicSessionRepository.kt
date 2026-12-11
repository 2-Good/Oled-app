package com.example.media

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.model.InstalledPlayerInfo
import com.example.model.PlaybackMetadata
import com.example.model.PlaybackStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.max

class MusicSessionRepository(private val context: Context) {

  private val mediaSessionManager: MediaSessionManager? =
    context.getSystemService(MediaSessionManager::class.java)
  private val listenerComponent: ComponentName =
    MusicNotificationListenerService.componentName(context)

  private val _notificationAccessGranted =
    MutableStateFlow(MusicNotificationListenerService.isNotificationAccessGranted(context))
  val notificationAccessGranted: StateFlow<Boolean> = _notificationAccessGranted.asStateFlow()

  private val _listenerConnected = MutableStateFlow(false)
  val listenerConnected: StateFlow<Boolean> = _listenerConnected.asStateFlow()

  private val _activePlayback = MutableStateFlow(PlaybackMetadata())
  val activePlayback: StateFlow<PlaybackMetadata> = _activePlayback.asStateFlow()

  private val _availablePlayers = MutableStateFlow<List<InstalledPlayerInfo>>(emptyList())
  val availablePlayers: StateFlow<List<InstalledPlayerInfo>> = _availablePlayers.asStateFlow()

  private var selectedPlayerPackage: String? = null
  private val registeredControllers = mutableMapOf<String, ControllerEntry>()
  private val notificationFallbackCache = mutableMapOf<String, NotificationFallbackData>()
  private var sessionListenerRegistered = false

  private data class ControllerEntry(
    val controller: MediaController,
    val callback: MediaController.Callback,
  )

  private data class NotificationFallbackData(
    val title: String,
    val artist: String,
    val artwork: Bitmap?,
  )

  private val activeSessionsListener =
    MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
      updateControllers(controllers.orEmpty())
    }

  fun refreshPermissionAndSessions() {
    val granted = MusicNotificationListenerService.isNotificationAccessGranted(context)
    _notificationAccessGranted.value = granted
    if (granted) {
      ensureSessionListenerRegistered()
      refreshActiveSessions()
    } else {
      clearControllers()
      _activePlayback.value = PlaybackMetadata()
    }
    refreshInstalledPlayers()
  }

  fun onNotificationListenerStateChanged(connected: Boolean) {
    _listenerConnected.value = connected
    _notificationAccessGranted.value =
      MusicNotificationListenerService.isNotificationAccessGranted(context)
    if (connected) {
      ensureSessionListenerRegistered()
      refreshActiveSessions()
    } else {
      refreshPermissionAndSessions()
    }
  }

  fun setSelectedPlayerPackage(packageName: String?) {
    selectedPlayerPackage = packageName?.takeIf { it.isNotBlank() }
    publishBestSessionMetadata()
  }

  fun onMediaNotificationUpdated(sbn: StatusBarNotification) {
    val extras = sbn.notification.extras
    val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
    val artist = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
    val artwork = extractNotificationBitmap(sbn.notification)
    notificationFallbackCache[sbn.packageName] =
      NotificationFallbackData(title = title, artist = artist, artwork = artwork)

    @Suppress("DEPRECATION")
    val token =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        extras?.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
      } else {
        extras?.getParcelable(Notification.EXTRA_MEDIA_SESSION)
      }

    if (token != null && !registeredControllers.containsKey(sbn.packageName)) {
      try {
        val controller = MediaController(context, token)
        registerSingleController(controller)
      } catch (e: Exception) {
        Log.w(TAG, "Failed attaching MediaController from notification token", e)
      }
    }
    refreshActiveSessions()
  }

  fun onMediaNotificationRemoved(packageName: String) {
    notificationFallbackCache.remove(packageName)
    refreshActiveSessions()
  }

  fun refreshActiveSessions() {
    val manager = mediaSessionManager ?: return
    if (!MusicNotificationListenerService.isNotificationAccessGranted(context)) {
      _notificationAccessGranted.value = false
      clearControllers()
      _activePlayback.value = PlaybackMetadata()
      return
    }
    _notificationAccessGranted.value = true
    ensureSessionListenerRegistered()
    try {
      val controllers = manager.getActiveSessions(listenerComponent)
      updateControllers(controllers)
    } catch (se: SecurityException) {
      Log.w(TAG, "Notification access revoked while querying active sessions", se)
      _notificationAccessGranted.value = false
      sessionListenerRegistered = false
      clearControllers()
      _activePlayback.value = PlaybackMetadata()
    } catch (e: Exception) {
      Log.e(TAG, "Unexpected error refreshing active media sessions", e)
    }
  }

  fun sendTransportCommand(action: TransportAction) {
    val controller = pickBestController() ?: return
    val controls = controller.transportControls
    when (action) {
      TransportAction.PLAY -> controls.play()
      TransportAction.PAUSE -> controls.pause()
      TransportAction.TOGGLE_PLAY_PAUSE -> {
        val state = controller.playbackState?.state
        if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
          controls.pause()
        } else {
          controls.play()
        }
      }
      TransportAction.NEXT -> controls.skipToNext()
      TransportAction.PREVIOUS -> controls.skipToPrevious()
    }
  }

  fun computeLivePositionMs(metadata: PlaybackMetadata): Long {
    if (!metadata.hasTrack) return 0L
    val base = max(0L, metadata.positionMs)
    val projected =
      if (metadata.status == PlaybackStatus.PLAYING && metadata.lastPositionUpdateElapsedMs > 0L) {
        val delta = max(0L, SystemClock.elapsedRealtime() - metadata.lastPositionUpdateElapsedMs)
        val speed = if (metadata.playbackSpeed > 0f) metadata.playbackSpeed else 1f
        base + (delta * speed).toLong()
      } else {
        base
      }
    return if (metadata.durationMs > 0L) {
      projected.coerceIn(0L, metadata.durationMs)
    } else {
      projected
    }
  }

  private fun ensureSessionListenerRegistered() {
    if (sessionListenerRegistered) return
    val manager = mediaSessionManager ?: return
    try {
      manager.addOnActiveSessionsChangedListener(activeSessionsListener, listenerComponent)
      sessionListenerRegistered = true
    } catch (se: SecurityException) {
      _notificationAccessGranted.value = false
      sessionListenerRegistered = false
    } catch (e: Exception) {
      Log.w(TAG, "Unable to register active sessions listener", e)
    }
  }

  private fun updateControllers(controllers: List<MediaController>) {
    val activePackages = controllers.map { it.packageName }.toSet()
    val staleKeys = registeredControllers.keys.filter { it !in activePackages }
    staleKeys.forEach { pkg ->
      registeredControllers.remove(pkg)?.let { entry ->
        try {
          entry.controller.unregisterCallback(entry.callback)
        } catch (_: Exception) {}
      }
    }

    controllers.forEach { controller ->
      val existing = registeredControllers[controller.packageName]
      if (existing == null || existing.controller.sessionToken != controller.sessionToken) {
        existing?.let {
          try {
            it.controller.unregisterCallback(it.callback)
          } catch (_: Exception) {}
        }
        registerSingleController(controller)
      }
    }

    refreshInstalledPlayers()
    publishBestSessionMetadata()
  }

  private fun registerSingleController(controller: MediaController) {
    val callback =
      object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
          publishBestSessionMetadata()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
          publishBestSessionMetadata()
        }

        override fun onSessionDestroyed() {
          registeredControllers.remove(controller.packageName)
          refreshInstalledPlayers()
          publishBestSessionMetadata()
        }
      }
    try {
      controller.registerCallback(callback)
      registeredControllers[controller.packageName] = ControllerEntry(controller, callback)
    } catch (e: Exception) {
      Log.w(TAG, "Failed registering callback for ${controller.packageName}", e)
    }
  }

  private fun clearControllers() {
    registeredControllers.values.forEach { entry ->
      try {
        entry.controller.unregisterCallback(entry.callback)
      } catch (_: Exception) {}
    }
    registeredControllers.clear()
  }

  private fun pickBestController(): MediaController? {
    val controllers = registeredControllers.values.map { it.controller }
    if (controllers.isEmpty()) return null

    val chosenPkg = selectedPlayerPackage
    if (!chosenPkg.isNullOrBlank()) {
      return controllers.firstOrNull { it.packageName == chosenPkg }
    }

    return controllers.firstOrNull {
      val s = it.playbackState?.state
      s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING
    }
      ?: controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }
      ?: controllers.firstOrNull()
  }

  private fun publishBestSessionMetadata() {
    val controller = pickBestController()
    if (controller == null) {
      _activePlayback.value = PlaybackMetadata()
      return
    }

    val mediaMeta = controller.metadata
    val playbackState = controller.playbackState
    val fallback = notificationFallbackCache[controller.packageName]

    val title =
      firstNonBlank(
        mediaMeta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
        mediaMeta?.getString(MediaMetadata.METADATA_KEY_TITLE),
        fallback?.title,
      )
    val artist =
      firstNonBlank(
        mediaMeta?.getString(MediaMetadata.METADATA_KEY_ARTIST),
        mediaMeta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
        mediaMeta?.getString(MediaMetadata.METADATA_KEY_AUTHOR),
        mediaMeta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
        fallback?.artist,
      )
    val album =
      firstNonBlank(
        mediaMeta?.getString(MediaMetadata.METADATA_KEY_ALBUM),
        mediaMeta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION),
      )

    val durationMs = max(0L, mediaMeta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L)
    val rawPos = max(0L, playbackState?.position ?: 0L)
    val clampedPos = if (durationMs > 0L) rawPos.coerceIn(0L, durationMs) else rawPos
    val status =
      when (playbackState?.state) {
        PlaybackState.STATE_PLAYING,
        PlaybackState.STATE_BUFFERING,
        PlaybackState.STATE_FAST_FORWARDING,
        PlaybackState.STATE_REWINDING -> PlaybackStatus.PLAYING
        PlaybackState.STATE_PAUSED -> PlaybackStatus.PAUSED
        else -> PlaybackStatus.STOPPED
      }

    val artwork = extractMediaBitmap(mediaMeta) ?: fallback?.artwork
    val appName = resolveAppLabel(controller.packageName)

    val lastUpdateElapsed =
      playbackState?.lastPositionUpdateTime?.takeIf { it > 0L } ?: SystemClock.elapsedRealtime()
    val speed = playbackState?.playbackSpeed?.takeIf { it > 0f } ?: 1f

    _activePlayback.value =
      PlaybackMetadata(
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        positionMs = clampedPos,
        status = status,
        sourcePackage = controller.packageName,
        sourceAppName = appName,
        artwork = artwork,
        playbackSpeed = speed,
        lastPositionUpdateElapsedMs = lastUpdateElapsed,
        isTestMode = false,
      )
  }

  private fun extractMediaBitmap(meta: MediaMetadata?): Bitmap? {
    if (meta == null) return null
    val direct =
      meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
        ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
        ?: meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
    if (direct != null) return direct

    val uriString =
      firstNonBlank(
        meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI),
        meta.getString(MediaMetadata.METADATA_KEY_ART_URI),
        meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI),
      )
    if (uriString.isNotBlank()) {
      return decodeUriSafely(Uri.parse(uriString))
    }
    return null
  }

  private fun decodeUriSafely(uri: Uri): Bitmap? {
    return try {
      context.contentResolver.openInputStream(uri)?.use { stream ->
        val options = BitmapFactory.Options().apply { inSampleSize = 2 }
        BitmapFactory.decodeStream(stream, null, options)
      }
    } catch (_: Exception) {
      null
    }
  }

  private fun extractNotificationBitmap(notification: Notification): Bitmap? {
    return try {
      val icon: Icon? = notification.getLargeIcon()
      if (icon != null) {
        val drawable = icon.loadDrawable(context)
        when (drawable) {
          is BitmapDrawable -> drawable.bitmap
          null -> null
          else -> {
            val width = max(1, drawable.intrinsicWidth.coerceAtMost(256))
            val height = max(1, drawable.intrinsicHeight.coerceAtMost(256))
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, width, height)
            drawable.draw(canvas)
            bmp
          }
        }
      } else {
        @Suppress("DEPRECATION")
        notification.largeIcon
      }
    } catch (_: Exception) {
      null
    }
  }

  fun refreshInstalledPlayers() {
    val pm = context.packageManager
    val activePkgs = registeredControllers.keys.toSet()
    val discovered = linkedMapOf<String, InstalledPlayerInfo>()

    activePkgs.forEach { pkg ->
      discovered[pkg] =
        InstalledPlayerInfo(
          packageName = pkg,
          appName = resolveAppLabel(pkg),
          isActiveSession = true,
        )
    }

    val queryIntents =
      listOf(
        Intent("android.intent.action.MUSIC_PLAYER"),
        Intent(Intent.ACTION_VIEW).apply { setDataAndType(Uri.parse("file:///"), "audio/*") },
      )
    queryIntents.forEach { intent ->
      try {
        val activities = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        activities.forEach { info ->
          val pkg = info.activityInfo?.packageName ?: return@forEach
          if (pkg != context.packageName && !discovered.containsKey(pkg)) {
            val label = info.loadLabel(pm).toString().ifBlank { resolveAppLabel(pkg) }
            discovered[pkg] =
              InstalledPlayerInfo(
                packageName = pkg,
                appName = label,
                isActiveSession = pkg in activePkgs,
              )
          }
        }
      } catch (_: Exception) {}
    }

    val serviceIntents =
      listOf(
        Intent("android.media.browse.MediaBrowserService"),
        Intent("androidx.media3.session.MediaSessionService"),
      )
    serviceIntents.forEach { intent ->
      try {
        val services = pm.queryIntentServices(intent, 0)
        services.forEach { info ->
          val pkg = info.serviceInfo?.packageName ?: return@forEach
          if (pkg != context.packageName && !discovered.containsKey(pkg)) {
            val label = info.loadLabel(pm).toString().ifBlank { resolveAppLabel(pkg) }
            discovered[pkg] =
              InstalledPlayerInfo(
                packageName = pkg,
                appName = label,
                isActiveSession = pkg in activePkgs,
              )
          }
        }
      } catch (_: Exception) {}
    }

    _availablePlayers.value =
      discovered.values.sortedWith(
        compareByDescending<InstalledPlayerInfo> { it.isActiveSession }
          .thenBy { it.appName.lowercase() }
      )
  }

  private fun resolveAppLabel(packageName: String): String {
    return try {
      val pm = context.packageManager
      val appInfo = pm.getApplicationInfo(packageName, 0)
      pm.getApplicationLabel(appInfo).toString()
    } catch (_: Exception) {
      packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }
  }

  private fun firstNonBlank(vararg values: String?): String =
    values.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()

  enum class TransportAction {
    PLAY,
    PAUSE,
    TOGGLE_PLAY_PAUSE,
    NEXT,
    PREVIOUS,
  }

  companion object {
    private const val TAG = "MusicSessionRepo"
  }
}
