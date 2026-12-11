package com.example.model

import android.graphics.Bitmap

enum class PlaybackStatus(val wireValue: String) {
  PLAYING("PLAYING"),
  PAUSED("PAUSED"),
  STOPPED("STOPPED"),
}

data class PlaybackMetadata(
  val title: String = "",
  val artist: String = "",
  val album: String = "",
  val durationMs: Long = 0L,
  val positionMs: Long = 0L,
  val status: PlaybackStatus = PlaybackStatus.STOPPED,
  val sourcePackage: String = "",
  val sourceAppName: String = "",
  val artwork: Bitmap? = null,
  val playbackSpeed: Float = 1f,
  val lastPositionUpdateElapsedMs: Long = 0L,
  val isTestMode: Boolean = false,
) {
  val hasTrack: Boolean
    get() = title.isNotBlank() || artist.isNotBlank()
}

data class InstalledPlayerInfo(
  val packageName: String,
  val appName: String,
  val isActiveSession: Boolean = false,
)
