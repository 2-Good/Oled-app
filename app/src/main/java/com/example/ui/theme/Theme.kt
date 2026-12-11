package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ObsidianColorScheme =
  darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianBlack,
    primaryContainer = DeepCobalt,
    onPrimaryContainer = ElectricCyan,
    secondary = ElectricBlue,
    onSecondary = TextPrimary,
    secondaryContainer = ObsidianElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = StatusActive,
    onTertiary = ObsidianBlack,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorder,
    outlineVariant = GlassBorderSubtle,
    error = StatusError,
    onError = ObsidianBlack,
  )

@Composable
fun OledMusicBridgeTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = ObsidianColorScheme,
    typography = AppTypography,
    content = content,
  )
}
