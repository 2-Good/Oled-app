package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.BridgeUiState
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.SectionHeader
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
import com.example.usb.SerialLogEntry
import com.example.usb.UsbConnectionState

@Composable
fun HardwareScreen(
  uiState: BridgeUiState,
  onScanUsb: () -> Unit,
  onConnectBestUsb: () -> Unit,
  onConnectDevice: (Int) -> Unit,
  onDisconnectUsb: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scrollState = rememberScrollState()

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
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "USB OTG INTERFACE",
            style = MaterialTheme.typography.labelLarge,
            color = ElectricCyan,
          )
          Text(
            text = "Hardware & Serial",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
        }
        StatusPill(
          label = if (uiState.usbHostSupported) "OTG READY" else "NO OTG",
          color = if (uiState.usbHostSupported) ElectricCyan else StatusError,
        )
      }

      // Primary USB Control Card
      LiquidGlassCard(
        highlighted = uiState.usbConnectionState is UsbConnectionState.Connected,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(ElectricBlue.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.DeveloperBoard,
              contentDescription = "Arduino Uno R3 Controller",
              tint = ElectricCyan,
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                when (val s = uiState.usbConnectionState) {
                  is UsbConnectionState.Connected -> "Connected: ${s.device.productName}"
                  is UsbConnectionState.Connecting -> "Opening ${s.device.productName}..."
                  is UsbConnectionState.PermissionRequired ->
                    "Awaiting USB Permission (${s.device.vidPidHex})"
                  is UsbConnectionState.Error -> "Serial Link Error"
                  UsbConnectionState.Disconnected -> "Ready for Arduino Uno R3"
                },
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                when (val s = uiState.usbConnectionState) {
                  is UsbConnectionState.Connected ->
                    "${s.device.driverName} • ${s.baudRate} 8N1 • DTR/RTS High"
                  is UsbConnectionState.Error -> s.message
                  else ->
                    "Supports ATmega16U2 CDC-ACM and standard USB-UART interfaces at ${uiState.settings.baudRate} baud."
                },
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onScanUsb,
            modifier = Modifier.weight(1f).testTag("hardware_scan_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Scan OTG")
          }

          if (uiState.usbConnectionState is UsbConnectionState.Connected) {
            Button(
              onClick = onDisconnectUsb,
              modifier = Modifier.weight(1f).testTag("hardware_connect_button"),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = StatusError,
                  contentColor = Color.White,
                ),
            ) {
              Text("Disconnect", fontWeight = FontWeight.SemiBold)
            }
          } else {
            Button(
              onClick = onConnectBestUsb,
              modifier = Modifier.weight(1f).testTag("hardware_connect_button"),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = ElectricCyan,
                  contentColor = ObsidianBlack,
                ),
            ) {
              Icon(
                imageVector = Icons.Rounded.Usb,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Connect", fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }

      // Detected USB Devices
      LiquidGlassCard {
        SectionHeader(
          title = "DETECTED USB DEVICES",
          subtitle = "Hardware enumerated via Android UsbManager",
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (uiState.detectedDevices.isEmpty()) {
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ObsidianBlack)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                .padding(16.dp),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "No USB serial hardware found",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text =
                  "Plug your Arduino Uno R3 into your phone using a USB OTG adapter. On Realme devices (Android 15), make sure 'OTG connection' is enabled in System Settings > Additional Settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
              )
            }
          }
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            uiState.detectedDevices.forEach { dev ->
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianElevated)
                    .border(
                      1.dp,
                      if (dev.isConnected) StatusActive.copy(alpha = 0.5f)
                      else Color.White.copy(alpha = 0.1f),
                      RoundedCornerShape(16.dp),
                    )
                    .padding(14.dp)
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = dev.productName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                      Text(
                        text = "${dev.manufacturerName} • VID:PID ${dev.vidPidHex}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                      )
                    }
                    StatusPill(
                      label =
                        when {
                          dev.isConnected -> "ACTIVE"
                          dev.isCdcAcm -> "CDC-ACM"
                          dev.isSupported -> "SERIAL"
                          else -> "UNKNOWN"
                        },
                      color =
                        when {
                          dev.isConnected -> StatusActive
                          dev.isSupported -> ElectricBlue
                          else -> StatusWarning
                        },
                    )
                  }

                  Text(
                    text =
                      "Driver: ${dev.driverName} | Path: ${dev.deviceName} | Permission: ${if (dev.hasPermission) "Granted" else "Needs Approval"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                  )

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                  ) {
                    if (dev.isConnected) {
                      OutlinedButton(onClick = onDisconnectUsb) {
                        Text("Disconnect")
                      }
                    } else {
                      Button(
                        onClick = { onConnectDevice(dev.deviceId) },
                        enabled = dev.isSupported,
                        colors =
                          ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue,
                            contentColor = Color.White,
                          ),
                      ) {
                        Text(if (dev.hasPermission) "Open Port" else "Request Permission & Connect")
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Serial Telemetry & Last Transmitted Message
      LiquidGlassCard {
        SectionHeader(
          title = "SERIAL TELEMETRY",
          subtitle = "Live packet counters and last transmitted frame",
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          TelemetryStatTile(
            label = "BAUD RATE",
            value = "${uiState.settings.baudRate}",
            modifier = Modifier.weight(1f),
          )
          TelemetryStatTile(
            label = "TX PACKETS",
            value = "${uiState.txPacketCount}",
            modifier = Modifier.weight(1f),
          )
          TelemetryStatTile(
            label = "TX ERRORS",
            value = "${uiState.txErrorCount}",
            valueColor = if (uiState.txErrorCount > 0L) StatusError else StatusActive,
            modifier = Modifier.weight(1f),
          )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "LAST TRANSMITTED MESSAGE",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
          if (uiState.lastTransmittedAt.isNotBlank()) {
            Text(
              text = uiState.lastTransmittedAt,
              style = MaterialTheme.typography.labelSmall,
              color = ElectricCyan,
            )
          }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(ObsidianBlack)
              .border(1.dp, ElectricCyan.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
              .padding(12.dp)
              .testTag("last_transmitted_message")
        ) {
          Text(
            text =
              uiState.lastTransmittedMessage.ifBlank {
                "No serial packet sent yet. Connect Arduino Uno R3 to begin streaming."
              },
            style = MaterialTheme.typography.labelMedium,
            color =
              if (uiState.lastTransmittedMessage.isNotBlank()) ElectricCyan else TextMuted,
          )
        }
      }

      // Serial Event Log
      LiquidGlassCard {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Terminal,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "SERIAL EVENT LOG",
            style = MaterialTheme.typography.labelLarge,
            color = ElectricCyan,
          )
        }
        Spacer(modifier = Modifier.height(10.dp))

        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(ObsidianBlack)
              .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
              .padding(12.dp)
        ) {
          if (uiState.serialLogs.isEmpty()) {
            Text(
              text = "Waiting for USB serial activity...",
              style = MaterialTheme.typography.labelMedium,
              color = TextMuted,
            )
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              uiState.serialLogs.takeLast(12).reversed().forEach { entry ->
                val dirColor =
                  when (entry.direction) {
                    SerialLogEntry.Direction.TX -> ElectricCyan
                    SerialLogEntry.Direction.RX -> StatusActive
                    SerialLogEntry.Direction.SYS -> ElectricBlue
                    SerialLogEntry.Direction.ERR -> StatusError
                  }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = entry.timestamp,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                  )
                  Text(
                    text = entry.direction.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = dirColor,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text = entry.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
          }
        }
      }

      // Hardware Pinout Reference
      LiquidGlassCard {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Cable,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "ARDUINO UNO R3 + SSD1306 WIRING",
            style = MaterialTheme.typography.labelLarge,
            color = ElectricCyan,
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        WiringRow("OLED VCC", "Uno 5V (or 3.3V)")
        HorizontalDivider(color = Color.White.copy(alpha = 0.07f), modifier = Modifier.padding(vertical = 6.dp))
        WiringRow("OLED GND", "Uno GND")
        HorizontalDivider(color = Color.White.copy(alpha = 0.07f), modifier = Modifier.padding(vertical = 6.dp))
        WiringRow("OLED SDA", "Uno Analog Pin A4")
        HorizontalDivider(color = Color.White.copy(alpha = 0.07f), modifier = Modifier.padding(vertical = 6.dp))
        WiringRow("OLED SCL", "Uno Analog Pin A5")
        HorizontalDivider(color = Color.White.copy(alpha = 0.07f), modifier = Modifier.padding(vertical = 6.dp))
        WiringRow("USB OTG", "Narzo N53 -> OTG -> Uno USB-B")
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}

@Composable
private fun TelemetryStatTile(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  valueColor: Color = ElectricCyan,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(14.dp))
        .background(ObsidianElevated)
        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.titleLarge,
      color = valueColor,
    )
  }
}

@Composable
private fun WiringRow(pin: String, target: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Memory,
        contentDescription = null,
        tint = ElectricBlue,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = pin,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
    Text(
      text = target,
      style = MaterialTheme.typography.labelMedium,
      color = ElectricCyan,
    )
  }
}
