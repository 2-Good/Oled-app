package com.example.model

import java.text.Normalizer
import java.util.Locale
import kotlin.math.max

object SerialProtocol {
  private const val MAX_TITLE_LEN = 96
  private const val MAX_ARTIST_LEN = 64

  fun formatTrackPacket(
    metadata: PlaybackMetadata,
    effectivePositionMs: Long = metadata.positionMs,
    asciiNormalize: Boolean = true,
  ): String {
    val safeDuration = max(0L, metadata.durationMs)
    val safePosition =
      if (safeDuration > 0L) {
        effectivePositionMs.coerceIn(0L, safeDuration)
      } else {
        max(0L, effectivePositionMs)
      }

    val rawTitle =
      when {
        metadata.title.isNotBlank() -> metadata.title
        metadata.hasTrack -> "Unknown Track"
        else -> "No Media Playing"
      }

    val rawArtist =
      when {
        metadata.artist.isNotBlank() -> metadata.artist
        metadata.hasTrack -> "Unknown Artist"
        else -> "Waiting for audio"
      }

    val cleanTitle = sanitizeField(rawTitle, MAX_TITLE_LEN, asciiNormalize)
    val cleanArtist = sanitizeField(rawArtist, MAX_ARTIST_LEN, asciiNormalize)
    val statusWire = metadata.status.wireValue

    return "TRACK|$cleanTitle|$cleanArtist|$safeDuration|$safePosition|$statusWire\n"
  }

  fun sanitizeField(
    value: String,
    maxLength: Int = MAX_TITLE_LEN,
    asciiNormalize: Boolean = true,
  ): String {
    if (value.isBlank()) return ""

    var text = value
      .replace('\r', ' ')
      .replace('\n', ' ')
      .replace('\t', ' ')
      .replace('|', '/')
      .replace('\u2018', '\'')
      .replace('\u2019', '\'')
      .replace('\u201C', '"')
      .replace('\u201D', '"')
      .replace('\u2013', '-')
      .replace('\u2014', '-')
      .replace("\u2026", "...")

    if (asciiNormalize) {
      val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
      val sb = StringBuilder(decomposed.length)
      for (ch in decomposed) {
        val type = Character.getType(ch)
        if (type == Character.NON_SPACING_MARK.toInt() ||
          type == Character.COMBINING_SPACING_MARK.toInt() ||
          type == Character.ENCLOSING_MARK.toInt()
        ) {
          continue
        }
        val code = ch.code
        if (code in 0x20..0x7E) {
          sb.append(ch)
        } else if (Character.isWhitespace(ch)) {
          sb.append(' ')
        }
      }
      text = sb.toString()
    } else {
      val sb = StringBuilder(text.length)
      for (ch in text) {
        if (ch.code >= 0x20 && ch.code != 0x7F) {
          sb.append(ch)
        } else if (Character.isWhitespace(ch)) {
          sb.append(' ')
        }
      }
      text = sb.toString()
    }

    val collapsed = text.replace(Regex("\\s+"), " ").trim()
    if (collapsed.isEmpty()) return "-"
    return if (collapsed.length <= maxLength) {
      collapsed
    } else {
      collapsed.take(maxLength - 3).trimEnd() + "..."
    }
  }

  fun formatDuration(ms: Long): String {
    val totalSeconds = max(0L, ms) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
  }
}
