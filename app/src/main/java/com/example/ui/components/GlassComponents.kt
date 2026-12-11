package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.offset
import com.example.model.PlaybackMetadata
import com.example.model.PlaybackStatus
import com.example.model.SerialProtocol
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassCardBottom
import com.example.ui.theme.GlassCardTop
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun ObsidianBackdrop(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(ObsidianBlack)
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(ElectricBlue.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(size.width * 0.15f, size.height * 0.08f),
            radius = size.maxDimension * 0.55f,
          ),
        radius = size.maxDimension * 0.55f,
        center = Offset(size.width * 0.15f, size.height * 0.08f),
      )
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(ElectricCyan.copy(alpha = 0.14f), Color.Transparent),
            center = Offset(size.width * 0.92f, size.height * 0.35f),
            radius = size.maxDimension * 0.45f,
          ),
        radius = size.maxDimension * 0.45f,
        center = Offset(size.width * 0.92f, size.height * 0.35f),
      )
    }
    content()
  }
}

@Composable
fun LiquidGlassCard(
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
  cornerRadius: Int = 24,
  content: @Composable ColumnScope.() -> Unit,
) {
  val borderColor by
    animateColorAsState(
      targetValue = if (highlighted) GlassBorder else GlassBorderSubtle,
      animationSpec = tween(260),
      label = "glass_border_color",
    )
  val shape = RoundedCornerShape(cornerRadius.dp)
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = shape,
    color = Color.Transparent,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Column(
      modifier =
        Modifier
          .background(
            brush =
              Brush.linearGradient(
                colors =
                  if (highlighted) {
                    listOf(GlassCardTop.copy(alpha = 0.92f), GlassCardBottom.copy(alpha = 0.88f))
                  } else {
                    listOf(GlassCardTop, GlassCardBottom)
                  }
              )
          )
          .padding(18.dp),
      content = content,
    )
  }
}

@Composable
fun StatusPill(
  label: String,
  color: Color,
  pulsing: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "status_pulse")
  val pulseAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(900, easing = LinearEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "pulse_alpha",
    )
  val dotAlpha = if (pulsing) pulseAlpha else 1f

  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(50))
        .background(color.copy(alpha = 0.14f))
        .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
        .padding(horizontal = 10.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(7.dp)
          .clip(CircleShape)
          .background(color.copy(alpha = dotAlpha))
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = color,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
fun SectionHeader(
  title: String,
  subtitle: String? = null,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge,
      color = ElectricCyan,
    )
    if (!subtitle.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
    }
  }
}

/**
 * Live 128x64 monochrome SSD1306 OLED hardware preview matching the Arduino sketch layout.
 */
@Composable
fun OledDisplayPreview(
  metadata: PlaybackMetadata,
  asciiNormalize: Boolean,
  modifier: Modifier = Modifier,
) {
  val sanitizedTitle =
    remember(metadata.title, metadata.hasTrack, asciiNormalize) {
      val raw =
        when {
          metadata.title.isNotBlank() -> metadata.title
          metadata.hasTrack -> "Unknown Track"
          else -> "READY FOR AUDIO"
        }
      SerialProtocol.sanitizeField(raw, maxLength = 96, asciiNormalize = asciiNormalize)
    }
  val sanitizedArtist =
    remember(metadata.artist, metadata.hasTrack, asciiNormalize) {
      val raw =
        when {
          metadata.artist.isNotBlank() -> metadata.artist
          metadata.hasTrack -> "Unknown Artist"
          else -> "Connect phone via OTG"
        }
      SerialProtocol.sanitizeField(raw, maxLength = 64, asciiNormalize = asciiNormalize)
    }

  val oledCyan = Color(0xFF8BE9FD)
  val oledPanelBg = Color(0xFF020408)
  val oledYellowHeader = Color(0xFFFFF59D) // Popular dual-color yellow/blue 0.96" SSD1306 accent feel or pure monochrome cyan

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(Color(0xFF0A0F1A))
        .border(1.5.dp, Color(0xFF1F3252), RoundedCornerShape(18.dp))
        .padding(14.dp)
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "SSD1306 128×64 I2C PREVIEW",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
        Text(
          text = "0x3C",
          style = MaterialTheme.typography.labelSmall,
          color = ElectricCyan,
        )
      }
      Spacer(modifier = Modifier.height(10.dp))

      // 2:1 Aspect Ratio matching 128x64 physical OLED
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .aspectRatio(2f)
            .clip(RoundedCornerShape(8.dp))
            .background(oledPanelBg)
            .border(1.dp, oledCyan.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
      ) {
        Column(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.SpaceBetween,
        ) {
          // Row 1: NOW PLAYING + status icon
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text =
                when {
                  !metadata.hasTrack -> "OLED MUSIC BRIDGE"
                  metadata.status == PlaybackStatus.PAUSED -> "PAUSED"
                  metadata.status == PlaybackStatus.STOPPED -> "STOPPED"
                  else -> "NOW PLAYING"
                },
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 10.sp,
              letterSpacing = 1.sp,
              color = oledYellowHeader,
              fontWeight = FontWeight.Bold,
            )

            Canvas(modifier = Modifier.size(10.dp)) {
              when (metadata.status) {
                PlaybackStatus.PLAYING -> {
                  val path =
                    Path().apply {
                      moveTo(0f, 0f)
                      lineTo(size.width, size.height / 2f)
                      lineTo(0f, size.height)
                      close()
                    }
                  drawPath(path, color = oledYellowHeader)
                }
                PlaybackStatus.PAUSED -> {
                  drawRect(oledYellowHeader, Offset.Zero, Size(size.width * 0.32f, size.height))
                  drawRect(
                    oledYellowHeader,
                    Offset(size.width * 0.62f, 0f),
                    Size(size.width * 0.32f, size.height),
                  )
                }
                PlaybackStatus.STOPPED -> {
                  drawRect(oledYellowHeader, Offset(1f, 1f), Size(size.width - 2f, size.height - 2f))
                }
              }
            }
          }

          Box(
            modifier = Modifier.fillMaxWidth().height(1.dp).background(oledCyan.copy(alpha = 0.5f))
          )

          // Row 2: Marquee scrolling song title
          OledScrollingTitle(
            text = sanitizedTitle,
            color = oledCyan,
          )

          // Row 3: Artist
          Text(
            text = sanitizedArtist,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            color = oledCyan.copy(alpha = 0.9f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          // Row 4: Monochrome rounded progress bar
          val progress =
            if (metadata.durationMs > 0L) {
              (metadata.positionMs.toFloat() / metadata.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
              0f
            }
          Canvas(modifier = Modifier.fillMaxWidth().height(10.dp)) {
            drawRoundRect(
              color = oledCyan,
              topLeft = Offset.Zero,
              size = size,
              cornerRadius = CornerRadius(4f, 4f),
              style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f),
            )
            val innerWidth = ((size.width - 8f) * progress).coerceAtLeast(0f)
            if (innerWidth > 0f) {
              drawRect(
                color = oledCyan,
                topLeft = Offset(4f, 3f),
                size = Size(innerWidth, size.height - 6f),
              )
            }
          }

          // Row 5: Elapsed / Status / Total
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = SerialProtocol.formatDuration(metadata.positionMs),
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 10.sp,
              color = oledCyan,
            )
            Text(
              text =
                when (metadata.status) {
                  PlaybackStatus.PLAYING -> "PLAY"
                  PlaybackStatus.PAUSED -> "PAUSE"
                  PlaybackStatus.STOPPED -> "IDLE"
                },
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 10.sp,
              color = oledCyan.copy(alpha = 0.85f),
            )
            Text(
              text = SerialProtocol.formatDuration(metadata.durationMs),
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 10.sp,
              color = oledCyan,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun OledScrollingTitle(text: String, color: Color) {
  var containerWidthPx by remember { mutableIntStateOf(0) }
  var textWidthPx by remember { mutableIntStateOf(0) }
  val needsScroll = textWidthPx > containerWidthPx && containerWidthPx > 0
  val infiniteTransition = rememberInfiniteTransition(label = "oled_marquee")
  val scrollFraction by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 6500, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "marquee_fraction",
    )

  val travelPx = (textWidthPx - containerWidthPx + 48).coerceAtLeast(0)
  val xOffset = if (needsScroll) -(travelPx * scrollFraction).roundToInt() else 0

  Box(
    modifier =
      Modifier
        .fillMaxWidth()
        .onSizeChanged { containerWidthPx = it.width }
        .clipToBounds()
  ) {
    Text(
      text = text,
      fontFamily = JetBrainsMonoFontFamily,
      fontSize = 16.sp,
      fontWeight = FontWeight.Bold,
      color = color,
      maxLines = 1,
      softWrap = false,
      onTextLayout = { result -> textWidthPx = result.size.width },
      modifier = Modifier.offset { IntOffset(xOffset, 0) },
    )
  }
}
