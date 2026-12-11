package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SettingsRepository
import com.example.ui.BridgeUiState
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.OledDisplayPreview
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.StatusActive
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  uiState: BridgeUiState,
  onSelectPlayer: (String?) -> Unit,
  onOpenNotificationSettings: () -> Unit,
  onSelectBaudRate: (Int) -> Unit,
  onSelectUpdateInterval: (Long) -> Unit,
  onToggleAutoReconnect: (Boolean) -> Unit,
  onToggleAsciiNormalize: (Boolean) -> Unit,
  onCopySketch: () -> Unit,
  onShareSketch: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scrollState = rememberScrollState()
  var showSketchSheet by remember { mutableStateOf(false) }
  var copiedFeedback by remember { mutableStateOf(false) }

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
      Column {
        Text(
          text = "BRIDGE CONFIGURATION",
          style = MaterialTheme.typography.labelLarge,
          color = ElectricCyan,
        )
        Text(
          text = "Settings & OLED Preview",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
      }

      // Live Monochrome 128x64 OLED Display Preview
      LiquidGlassCard(highlighted = true) {
        SectionHeader(
          title = "OLED DISPLAY PREVIEW",
          subtitle = "Monochrome 128×64 output simulated live from active or test track",
        )
        Spacer(modifier = Modifier.height(12.dp))
        OledDisplayPreview(
          metadata = uiState.metadata,
          asciiNormalize = uiState.settings.asciiNormalize,
        )
      }

      // Notification Access Status
      LiquidGlassCard {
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
              imageVector = Icons.Rounded.NotificationsActive,
              contentDescription = null,
              tint = if (uiState.notificationAccessGranted) StatusActive else StatusWarning,
            )
            Column {
              Text(
                text = "Notification Access",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  if (uiState.notificationAccessGranted) {
                    "Granted — MediaSession listener is active locally"
                  } else {
                    "Required so Android allows reading track metadata from third-party players"
                  },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
              )
            }
          }
          StatusPill(
            label = if (uiState.notificationAccessGranted) "GRANTED" else "REVOKED",
            color = if (uiState.notificationAccessGranted) StatusActive else StatusWarning,
          )
        }
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedButton(
          onClick = onOpenNotificationSettings,
          modifier = Modifier.fillMaxWidth().testTag("settings_notification_access_button"),
        ) {
          Text(
            if (uiState.notificationAccessGranted) "Manage Notification Access"
            else "Grant Notification Access in Android Settings"
          )
        }
      }

      // Music Player Selection
      LiquidGlassCard {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "SELECT MUSIC PLAYER",
            style = MaterialTheme.typography.labelLarge,
            color = ElectricCyan,
          )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Lock onto a specific player or follow whichever app is playing",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        PlayerOptionRow(
          title = "Auto (Any Active Player)",
          subtitle = "Automatically follows playing MediaSessions",
          selected = uiState.settings.selectedPlayerPackage == null,
          isActive = true,
          onClick = { onSelectPlayer(null) },
        )

        uiState.availablePlayers.forEach { player ->
          Spacer(modifier = Modifier.height(6.dp))
          PlayerOptionRow(
            title = player.appName,
            subtitle = player.packageName,
            selected = uiState.settings.selectedPlayerPackage == player.packageName,
            isActive = player.isActiveSession,
            onClick = { onSelectPlayer(player.packageName) },
          )
        }
      }

      // USB & Serial Connection Settings
      LiquidGlassCard {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "USB CONNECTION SETTINGS",
            style = MaterialTheme.typography.labelLarge,
            color = ElectricCyan,
          )
        }
        Spacer(modifier = Modifier.height(12.dp))

        Text(
          text = "Serial Baud Rate (Match Arduino Sketch)",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          SettingsRepository.SUPPORTED_BAUD_RATES.forEach { baud ->
            FilterChip(
              selected = uiState.settings.baudRate == baud,
              onClick = { onSelectBaudRate(baud) },
              label = { Text("$baud") },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                  selectedLabelColor = ElectricCyan,
                ),
            )
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = "Playback Update Interval",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          SettingsRepository.SUPPORTED_UPDATE_INTERVALS_MS.forEach { intervalMs ->
            val label = if (intervalMs == 1000L) "1.0s (Default)" else "${intervalMs}ms"
            FilterChip(
              selected = uiState.settings.updateIntervalMs == intervalMs,
              onClick = { onSelectUpdateInterval(intervalMs) },
              label = { Text(label) },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = ElectricBlue.copy(alpha = 0.25f),
                  selectedLabelColor = ElectricCyan,
                ),
            )
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Auto-Reconnect USB OTG",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Automatically reopen CDC-ACM port when Arduino reattaches",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
          }
          Switch(
            checked = uiState.settings.autoReconnect,
            onCheckedChange = onToggleAutoReconnect,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = ObsidianBlack,
                checkedTrackColor = ElectricCyan,
              ),
          )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "OLED ASCII Safe Normalization",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Convert accented letters & smart punctuation cleanly for SSD1306 5×7 font",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
          }
          Switch(
            checked = uiState.settings.asciiNormalize,
            onCheckedChange = onToggleAsciiNormalize,
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = ObsidianBlack,
                checkedTrackColor = ElectricCyan,
              ),
          )
        }
      }

      // Arduino Sketch & Installation Guide
      LiquidGlassCard {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Code,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "ARDUINO UNO R3 SKETCH & SETUP",
            style = MaterialTheme.typography.labelLarge,
            color = ElectricCyan,
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text =
            "Includes complete Adafruit SSD1306 + GFX firmware (oled_music_bridge.ino) and wiring/OTG instructions for Realme Narzo N53.",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = { showSketchSheet = true },
          modifier = Modifier.fillMaxWidth().testTag("open_arduino_sketch_button"),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = ElectricBlue,
              contentColor = Color.White,
            ),
        ) {
          Text("View Arduino Sketch & Install Guide", fontWeight = FontWeight.SemiBold)
        }
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }

  if (showSketchSheet) {
    ModalBottomSheet(
      onDismissRequest = { showSketchSheet = false },
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      containerColor = ObsidianSurface,
      contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "oled_music_bridge.ino",
          style = MaterialTheme.typography.headlineSmall,
          color = ElectricCyan,
        )
        Text(
          text =
            "1. Install 'Adafruit SSD1306' & 'Adafruit GFX Library' in Arduino IDE.\n" +
              "2. Wire SSD1306 OLED: VCC->5V, GND->GND, SDA->A4, SCL->A5.\n" +
              "3. Select Board: Arduino Uno, upload the sketch below.\n" +
              "4. On Realme Narzo N53 (Android 15), enable 'OTG connection' in Settings > Additional Settings, connect via USB OTG, and grant USB + Notification Access.",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = {
              onCopySketch()
              copiedFeedback = true
            },
            modifier = Modifier.weight(1f),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = ElectricCyan,
                contentColor = ObsidianBlack,
              ),
          ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (copiedFeedback) "Copied!" else "Copy Sketch", fontWeight = FontWeight.SemiBold)
          }

          OutlinedButton(
            onClick = onShareSketch,
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Share .ino")
          }
        }

        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(ObsidianBlack)
              .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
              .padding(12.dp)
        ) {
          Text(
            text = uiState.arduinoSketchCode,
            style = MaterialTheme.typography.labelSmall,
            color = ElectricCyan,
          )
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }
}

@Composable
private fun PlayerOptionRow(
  title: String,
  subtitle: String,
  selected: Boolean,
  isActive: Boolean,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(14.dp))
        .background(if (selected) ElectricBlue.copy(alpha = 0.16f) else ObsidianElevated)
        .border(
          1.dp,
          if (selected) ElectricCyan.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f),
          RoundedCornerShape(14.dp),
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    RadioButton(
      selected = selected,
      onClick = null,
      colors =
        RadioButtonDefaults.colors(
          selectedColor = ElectricCyan,
          unselectedColor = TextSecondary,
        ),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (isActive) {
      StatusPill(label = "ACTIVE", color = StatusActive)
    }
  }
}
