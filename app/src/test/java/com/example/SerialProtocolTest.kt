package com.example

import com.example.model.PlaybackMetadata
import com.example.model.PlaybackStatus
import com.example.model.SerialProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SerialProtocolTest {

  @Test
  fun `formats standard playing track with newline terminator`() {
    val meta =
      PlaybackMetadata(
        title = "Midnight City",
        artist = "M83",
        durationMs = 225_000L,
        positionMs = 84_000L,
        status = PlaybackStatus.PLAYING,
      )
    val packet = SerialProtocol.formatTrackPacket(meta)
    assertEquals("TRACK|Midnight City|M83|225000|84000|PLAYING\n", packet)
  }

  @Test
  fun `sanitizes pipes, newlines, and special characters safely`() {
    val meta =
      PlaybackMetadata(
        title = "Café Del Mar | \"L'Été\" &\nBjörk — [Live!]",
        artist = "José Padilla\r| Studio",
        durationMs = 198_000L,
        positionMs = 42_000L,
        status = PlaybackStatus.PAUSED,
      )
    val packet = SerialProtocol.formatTrackPacket(meta, asciiNormalize = true)
    assertTrue(packet.endsWith("\n"))
    val withoutNewline = packet.trimEnd('\n')
    val parts = withoutNewline.split("|")
    assertEquals(6, parts.size)
    assertEquals("TRACK", parts[0])
    assertFalse(parts[1].contains("|"))
    assertFalse(parts[1].contains("\n"))
    assertTrue(parts[1].contains("Cafe Del Mar / \"L'Ete\" & Bjork - [Live!]"))
    assertEquals("Jose Padilla / Studio", parts[2])
    assertEquals("PAUSED", parts[5])
  }

  @Test
  fun `handles empty metadata and clamps out-of-range position`() {
    val stoppedEmpty = PlaybackMetadata(status = PlaybackStatus.STOPPED)
    assertEquals(
      "TRACK|No Media Playing|Waiting for audio|0|0|STOPPED\n",
      SerialProtocol.formatTrackPacket(stoppedEmpty),
    )

    val missingArtist =
      PlaybackMetadata(
        title = "Analog Pulse",
        artist = "",
        durationMs = 100_000L,
        positionMs = 150_000L,
        status = PlaybackStatus.PLAYING,
      )
    assertEquals(
      "TRACK|Analog Pulse|Unknown Artist|100000|100000|PLAYING\n",
      SerialProtocol.formatTrackPacket(missingArtist),
    )
  }

  @Test
  fun `truncates ultra-long song titles within Arduino buffer budget`() {
    val longTitle = "A".repeat(150)
    val meta =
      PlaybackMetadata(
        title = longTitle,
        artist = "Artist",
        durationMs = 60_000L,
        positionMs = 10_000L,
        status = PlaybackStatus.PLAYING,
      )
    val packet = SerialProtocol.formatTrackPacket(meta)
    val titleField = packet.trimEnd('\n').split("|")[1]
    assertTrue(titleField.length <= 96)
    assertTrue(titleField.endsWith("..."))
  }

  @Test
  fun `formats durations accurately`() {
    assertEquals("00:00", SerialProtocol.formatDuration(0L))
    assertEquals("01:24", SerialProtocol.formatDuration(84_000L))
    assertEquals("1:02:05", SerialProtocol.formatDuration(3_725_000L))
  }
}
