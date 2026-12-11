package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.BridgeViewModel
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HardwareScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.DeepCobalt
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OledMusicBridgeTheme
import com.example.ui.theme.TextSecondary

enum class BridgeTab(
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  DASHBOARD("Dashboard", Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq, "nav_dashboard"),
  HARDWARE("Hardware", Icons.Rounded.DeveloperBoard, Icons.Outlined.DeveloperBoard, "nav_hardware"),
  SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings"),
}

class MainActivity : ComponentActivity() {

  private val viewModel: BridgeViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    (application as OledBridgeApp).usbManager.handleIntentDeviceAttached(intent)

    setContent {
      OledMusicBridgeTheme {
        OledMusicBridgeAppShell(
          viewModel = viewModel,
          onShareIntent = { startActivity(it) },
        )
      }
    }
  }

  override fun onResume() {
    super.onResume()
    viewModel.refreshSystemState()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    (application as OledBridgeApp).usbManager.handleIntentDeviceAttached(intent)
  }
}

@Composable
fun OledMusicBridgeAppShell(
  viewModel: BridgeViewModel,
  onShareIntent: (Intent) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var currentTab by rememberSaveable { mutableStateOf(BridgeTab.DASHBOARD) }
  val context = LocalContext.current

  // Request POST_NOTIFICATIONS on Android 13+ so the foreground USB service notification can appear
  val notificationPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

  LaunchedEffect(Unit) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  if (currentTab != BridgeTab.DASHBOARD) {
    BackHandler { currentTab = BridgeTab.DASHBOARD }
  }

  ObsidianBackdrop {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useNavRail = maxWidth >= 600.dp

      if (useNavRail) {
        Scaffold(
          containerColor = Color.Transparent,
          contentWindowInsets = WindowInsets.safeDrawing,
        ) { innerPadding ->
          Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            NavigationRail(
              containerColor = ObsidianSurface.copy(alpha = 0.85f),
              modifier = Modifier.fillMaxHeight(),
            ) {
              BridgeTab.entries.forEach { tab ->
                val selected = currentTab == tab
                NavigationRailItem(
                  selected = selected,
                  onClick = { currentTab = tab },
                  modifier = Modifier.testTag(tab.testTag),
                  icon = {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = tab.label,
                    )
                  },
                  label = { Text(tab.label) },
                  colors =
                    NavigationRailItemDefaults.colors(
                      selectedIconColor = ElectricCyan,
                      selectedTextColor = ElectricCyan,
                      indicatorColor = DeepCobalt,
                      unselectedIconColor = TextSecondary,
                      unselectedTextColor = TextSecondary,
                    ),
                )
              }
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
              BridgeTabContent(
                currentTab = currentTab,
                uiState = uiState,
                viewModel = viewModel,
                onShareIntent = onShareIntent,
              )
            }
          }
        }
      } else {
        Scaffold(
          containerColor = Color.Transparent,
          contentWindowInsets = WindowInsets.safeDrawing,
          bottomBar = {
            NavigationBar(
              containerColor = ObsidianSurface.copy(alpha = 0.94f),
              windowInsets = WindowInsets.navigationBars,
            ) {
              BridgeTab.entries.forEach { tab ->
                val selected = currentTab == tab
                NavigationBarItem(
                  selected = selected,
                  onClick = { currentTab = tab },
                  modifier = Modifier.testTag(tab.testTag),
                  icon = {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = tab.label,
                    )
                  },
                  label = { Text(tab.label) },
                  colors =
                    NavigationBarItemDefaults.colors(
                      selectedIconColor = ElectricCyan,
                      selectedTextColor = ElectricCyan,
                      indicatorColor = DeepCobalt,
                      unselectedIconColor = TextSecondary,
                      unselectedTextColor = TextSecondary,
                    ),
                )
              }
            }
          },
        ) { innerPadding ->
          Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            BridgeTabContent(
              currentTab = currentTab,
              uiState = uiState,
              viewModel = viewModel,
              onShareIntent = onShareIntent,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun BridgeTabContent(
  currentTab: BridgeTab,
  uiState: com.example.ui.BridgeUiState,
  viewModel: BridgeViewModel,
  onShareIntent: (Intent) -> Unit,
) {
  when (currentTab) {
    BridgeTab.DASHBOARD ->
      DashboardScreen(
        uiState = uiState,
        onGrantNotificationAccess = viewModel::openNotificationAccessSettings,
        onConnectUsb = viewModel::connectBestUsb,
        onDisconnectUsb = viewModel::disconnectUsb,
        onTogglePlayPause = viewModel::togglePlayPause,
        onSkipNext = viewModel::skipNext,
        onSkipPrevious = viewModel::skipPrevious,
        onToggleTestMode = viewModel::toggleTestMode,
        onSelectTestPreset = viewModel::selectTestPreset,
        onSeekTestPosition = viewModel::seekTestPosition,
        onSendPacketNow = viewModel::sendPacketNow,
      )
    BridgeTab.HARDWARE ->
      HardwareScreen(
        uiState = uiState,
        onScanUsb = viewModel::scanUsbDevices,
        onConnectBestUsb = viewModel::connectBestUsb,
        onConnectDevice = viewModel::connectUsbDevice,
        onDisconnectUsb = viewModel::disconnectUsb,
      )
    BridgeTab.SETTINGS ->
      SettingsScreen(
        uiState = uiState,
        onSelectPlayer = viewModel::selectPlayer,
        onOpenNotificationSettings = viewModel::openNotificationAccessSettings,
        onSelectBaudRate = viewModel::selectBaudRate,
        onSelectUpdateInterval = viewModel::selectUpdateInterval,
        onToggleAutoReconnect = viewModel::setAutoReconnect,
        onToggleAsciiNormalize = viewModel::setAsciiNormalize,
        onCopySketch = { viewModel.copySketchToClipboard() },
        onShareSketch = { onShareIntent(viewModel.shareSketchIntent()) },
      )
  }
}
