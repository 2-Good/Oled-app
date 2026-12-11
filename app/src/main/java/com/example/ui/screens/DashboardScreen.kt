package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.UsbOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BridgeCoordinator
import com.example.model.PlaybackStatus
import com.example.model.SerialProtocol
import com.example.ui.BridgeUiState
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.StatusActive
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.usb.UsbConnectionState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
  uiState: BridgeUiState,
  onGrantNotificationAccess: () -> Unit,
  onConnectUsb: () -> Unit,
  onDisconnectUsb: () -> Unit,
  onTogglePlayPause: () -> Unit,
  onSkipNext: () -> Unit,
  onSkipPrevious: () -> Unit,
  onToggleTestMode: (Boolean) -> Unit,
  onSelectTestPreset: (Int) -> Unit,
  onSeekTestPosition: (Long) -> Unit,
  onSendPacketNow: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scrollState = rememberScrollState()
  val meta = uiState.metadata

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
      modifier =
        Modifier
          .widthIn(max = 720.dp)
          .fillMaxWidth()
          .verticalScroll(scrollState)
          .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Top Title & Live Telemetry Pill
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "OLED MUSIC BRIDGE",
            style = MaterialTheme.typography.labelLarge,
            color = ElectricCyan,
          )
          Text(
            text = "Live Audio Telemetry",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
        }

        if (uiState.testMode.enabled) {
          StatusPill(
            label = "TEST MODE",
            color = StatusWarning,
            pulsing = true,
          )
        } else {
          val (label, color, pulse) =
            when (uiState.usbConnectionState) {
              is UsbConnectionState.Connected -> Triple("USB LIVE", StatusActive, true)
              is UsbConnectionState.Connecting -> Triple("LINKING", ElectricCyan, true)
              is UsbConnectionState.PermissionRequired -> Triple("USB AUTH", StatusWarning, false)
              is UsbConnectionState.Error -> Triple("USB ERR", StatusError, false)
              UsbConnectionState.Disconnected -> Triple("USB IDLE", TextSecondary, false)
            }
          StatusPill(label = label, color = color, pulsing = pulse)
        }
      }

      // Notification Access Explanation Banner when missing or revoked
      AnimatedVisibility(visible = !uiState.notificationAccessGranted && !uiState.testMode.enabled) {
        LiquidGlassCard(highlighted = true) {
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier =
                Modifier
                  .size(42.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(StatusWarning.copy(alpha = 0.16f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = "Notification access required",
                tint = StatusWarning,
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Notification Access Required",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text =
                  "Android secures active MediaSession data behind Notification Listener access. Granting this lets OLED Music Bridge read song title, artist, album art, and live progress from any music player—100% locally with zero internet.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
              )
              Spacer(modifier = Modifier.height(12.dp))
              Button(
                onClick = onGrantNotificationAccess,
                modifier = Modifier.testTag("grant_notification_access_button"),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = ObsidianBlack,
                  ),
              ) {
                Text("Enable Notification Access", fontWeight = FontWeight.SemiBold)
              }
            }
          }
        }
      }

      // Now Playing Hero Card
      LiquidGlassCard(
        highlighted = meta.hasTrack && meta.status == PlaybackStatus.PLAYING,
        modifier = Modifier.testTag("now_playing_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val sourceLabel =
            when {
              meta.isTestMode -> "TEST SIGNAL GENERATOR"
              meta.sourceAppName.isNotBlank() -> meta.sourceAppName.uppercase()
              else -> "NO ACTIVE SOURCE"
            }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Album,
              contentDescription = null,
              tint = ElectricCyan,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = sourceLabel,
              style = MaterialTheme.typography.labelMedium,
              color = ElectricCyan,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          val stateColor =
            when (meta.status) {
              PlaybackStatus.PLAYING -> StatusActive
              PlaybackStatus.PAUSED -> StatusWarning
              PlaybackStatus.STOPPED -> TextMuted
            }
          StatusPill(
            label = meta.status.wireValue,
            color = stateColor,
            pulsing = meta.status == PlaybackStatus.PLAYING,
          )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Album Artwork Container
          Box(
            modifier =
              Modifier
                .size(104.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                  Brush.linearGradient(
                    colors = listOf(ElectricBlue.copy(alpha = 0.25f), ObsidianBlack)
                  )
                )
                .border(
                  width = 1.dp,
                  color =
                    if (meta.status == PlaybackStatus.PLAYING) {
                      ElectricCyan.copy(alpha = 0.5f)
                    } else {
                      Color.White.copy(alpha = 0.12f)
                    },
                  shape = RoundedCornerShape(18.dp),
                ),
            contentAlignment = Alignment.Center,
          ) {
            val bmp = meta.artwork
            if (bmp != null) {
              Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Album artwork for ${meta.title}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
              )
            } else {
              Image(
                painter = painterResource(id = R.drawable.img_no_artwork),
                contentDescription = "Default vinyl waveform artwork",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
              )
            }
          }

          // Song Metadata & Transport Controls
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                when {
                  meta.title.isNotBlank() -> meta.title
                  meta.hasTrack -> "Unknown Track"
                  else -> "No Track Playing"
                },
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text =
                when {
                  meta.artist.isNotBlank() -> meta.artist
                  meta.hasTrack -> "Unknown Artist"
                  else -> "Play music in any Android player or enable Test Mode"
                },
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            if (meta.album.isNotBlank()) {
              Spacer(modifier = Modifier.height(2.dp))
              Text(
                text = meta.album,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            if (meta.hasTrack) {
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IconButton(
                  onClick = onSkipPrevious,
                  modifier =
                    Modifier
                      .size(48.dp)
                      .clip(CircleShape)
                      .background(ObsidianElevated)
                      .testTag("transport_prev_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous track",
                    tint = MaterialTheme.colorScheme.onSurface,
                  )
                }

                IconButton(
                  onClick = onTogglePlayPause,
                  modifier =
                    Modifier
                      .size(48.dp)
                      .clip(CircleShape)
                      .background(
                        Brush.linearGradient(colors = listOf(ElectricCyan, ElectricBlue))
                      )
                      .testTag("transport_play_pause_button"),
                ) {
                  Icon(
                    imageVector =
                      if (meta.status == PlaybackStatus.PLAYING) {
                        Icons.Rounded.Pause
                      } else {
                        Icons.Rounded.PlayArrow
                      },
                    contentDescription =
                      if (meta.status == PlaybackStatus.PLAYING) "Pause playback" else "Resume playback",
                    tint = ObsidianBlack,
                  )
                }

                IconButton(
                  onClick = onSkipNext,
                  modifier =
                    Modifier
                      .size(48.dp)
                      .clip(CircleShape)
                      .background(ObsidianElevated)
                      .testTag("transport_next_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Live Playback Progress Bar
        val rawProgress =
          if (meta.durationMs > 0L) {
            (meta.positionMs.toFloat() / meta.durationMs.toFloat()).coerceIn(0f, 1f)
          } else {
            0f
          }
        val animatedProgress by
          animateFloatAsState(
            targetValue = rawProgress,
            animationSpec = tween(durationMillis = 220),
            label = "playback_progress",
          )

        LinearProgressIndicator(
          progress = { animatedProgress },
          modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
          color = ElectricCyan,
          trackColor = Color.White.copy(alpha = 0.1f),
          strokeCap = StrokeCap.Round,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = SerialProtocol.formatDuration(meta.positionMs),
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan,
          )
          Text(
            text = SerialProtocol.formatDuration(meta.durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
          )
        }
      }

      // Arduino Connection Indicator Card
      LiquidGlassCard(
        highlighted = uiState.usbConnectionState is UsbConnectionState.Connected,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            val isConnected = uiState.usbConnectionState is UsbConnectionState.Connected
            Box(
              modifier =
                Modifier
                  .size(46.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(
                    if (isConnected) StatusActive.copy(alpha = 0.15f)
                    else ElectricBlue.copy(alpha = 0.15f)
                  ),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = if (isConnected) Icons.Rounded.Usb else Icons.Rounded.UsbOff,
                contentDescription = "Arduino USB connection status",
                tint = if (isConnected) StatusActive else ElectricCyan,
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  when (val state = uiState.usbConnectionState) {
                    is UsbConnectionState.Connected -> state.device.productName
                    is UsbConnectionState.Connecting -> "Connecting ${state.device.productName}..."
                    is UsbConnectionState.PermissionRequired ->
                      "Permission needed: ${state.device.productName}"
                    is UsbConnectionState.Error -> "Connection Issue"
                    UsbConnectionState.Disconnected ->
                      if (uiState.detectedDevices.isNotEmpty()) {
                        "${uiState.detectedDevices.size} USB Device Ready"
                      } else {
                        "Arduino Uno R3 Disconnected"
                      }
                  },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  when (val state = uiState.usbConnectionState) {
                    is UsbConnectionState.Connected ->
                      "${state.device.driverName} • ${state.baudRate} baud • ${uiState.txPacketCount} TX"
                    is UsbConnectionState.Error -> state.message
                    UsbConnectionState.Disconnected ->
                      "Connect Uno R3 via USB OTG cable (${uiState.settings.baudRate} baud)"
                    else -> "Preparing CDC-ACM serial stream..."
                  },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          Spacer(modifier = Modifier.width(8.dp))

          if (uiState.usbConnectionState is UsbConnectionState.Connected) {
            OutlinedButton(
              onClick = onDisconnectUsb,
              modifier = Modifier.testTag("dashboard_usb_action_button"),
            ) {
              Text("Disconnect")
            }
          } else {
            Button(
              onClick = onConnectUsb,
              modifier = Modifier.testTag("dashboard_usb_action_button"),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = ElectricBlue,
                  contentColor = Color.White,
                ),
            ) {
              Text("Connect")
            }
          }
        }
      }

      // Test Mode Generator Card
      LiquidGlassCard(
        highlighted = uiState.testMode.enabled,
        modifier = Modifier.testTag("test_mode_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.BugReport,
              contentDescription = null,
              tint = if (uiState.testMode.enabled) StatusWarning else ElectricCyan,
            )
            Column {
              Text(
                text = "Hardware Test Mode",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Send sample payloads to verify OLED scroll, special chars & progress",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
              )
            }
          }
          Switch(
            checked = uiState.testMode.enabled,
            onCheckedChange = onToggleTestMode,
            modifier = Modifier.testTag("test_mode_switch"),
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = ObsidianBlack,
                checkedTrackColor = StatusWarning,
              ),
          )
        }

        AnimatedVisibility(visible = uiState.testMode.enabled) {
          Column(modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Text(
              text = "TEST PAYLOAD PRESETS",
              style = MaterialTheme.typography.labelSmall,
              color = StatusWarning,
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              BridgeCoordinator.TEST_PRESETS.forEachIndexed { idx, preset ->
                val selected = uiState.testMode.presetIndex == idx
                FilterChip(
                  selected = selected,
                  onClick = { onSelectTestPreset(idx) },
                  label = { Text(preset.label) },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = StatusWarning.copy(alpha = 0.22f),
                      selectedLabelColor = StatusWarning,
                    ),
                )
              }
            }

            Spacer(modifier = Modifier.height(10.dp))
            val activePreset =
              BridgeCoordinator.TEST_PRESETS[
                uiState.testMode.presetIndex.coerceIn(BridgeCoordinator.TEST_PRESETS.indices)
              ]
            Text(
              text = "Simulated Seek Position",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
            Slider(
              value =
                if (activePreset.durationMs > 0L) {
                  uiState.testMode.positionMs.toFloat() / activePreset.durationMs.toFloat()
                } else {
                  0f
                },
              onValueChange = { frac ->
                onSeekTestPosition((activePreset.durationMs * frac).toLong())
              },
              colors =
                SliderDefaults.colors(
                  thumbColor = StatusWarning,
                  activeTrackColor = StatusWarning,
                ),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  imageVector =
                    if (uiState.testMode.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (uiState.testMode.isPlaying) "Pause" else "Resume")
              }
              Button(
                onClick = onSendPacketNow,
                modifier = Modifier.weight(1f).testTag("send_test_packet_button"),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = ObsidianBlack,
                  ),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Send,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Push Now", fontWeight = FontWeight.SemiBold)
              }
            }
          }
        }
      }

      // Live Wire Protocol Preview Strip
      LiquidGlassCard {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Bolt,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "WIRE PAYLOAD PREVIEW",
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan,
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(ObsidianBlack)
              .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
              .padding(12.dp)
        ) {
          Text(
            text = uiState.previewPacket.ifBlank { "TRACK|No Media Playing|Waiting for audio|0|0|STOPPED" },
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}
