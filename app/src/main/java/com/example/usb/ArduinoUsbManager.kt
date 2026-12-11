package com.example.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.hoho.android.usbserial.driver.CdcAcmSerialDriver
import com.hoho.android.usbserial.driver.ProbeTable
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.hoho.android.usbserial.util.SerialInputOutputManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UsbDeviceInfo(
  val deviceId: Int,
  val deviceName: String,
  val productName: String,
  val manufacturerName: String,
  val vendorId: Int,
  val productId: Int,
  val driverName: String,
  val isCdcAcm: Boolean,
  val isSupported: Boolean,
  val hasPermission: Boolean,
  val isConnected: Boolean,
) {
  val vidPidHex: String
    get() =
      String.format(Locale.US, "%04X:%04X", vendorId, productId)
}

sealed interface UsbConnectionState {
  data object Disconnected : UsbConnectionState

  data class PermissionRequired(val device: UsbDeviceInfo) : UsbConnectionState

  data class Connecting(val device: UsbDeviceInfo) : UsbConnectionState

  data class Connected(val device: UsbDeviceInfo, val baudRate: Int) : UsbConnectionState

  data class Error(val message: String, val device: UsbDeviceInfo? = null) : UsbConnectionState
}

data class SerialLogEntry(
  val timestamp: String,
  val direction: Direction,
  val message: String,
) {
  enum class Direction {
    TX,
    RX,
    SYS,
    ERR,
  }
}

class ArduinoUsbManager(private val context: Context) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val usbManager: UsbManager? = context.getSystemService(Context.USB_SERVICE) as? UsbManager
  private val portLock = Any()

  val isUsbHostSupported: Boolean =
    context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)

  private val _detectedDevices = MutableStateFlow<List<UsbDeviceInfo>>(emptyList())
  val detectedDevices: StateFlow<List<UsbDeviceInfo>> = _detectedDevices.asStateFlow()

  private val _connectionState =
    MutableStateFlow<UsbConnectionState>(UsbConnectionState.Disconnected)
  val connectionState: StateFlow<UsbConnectionState> = _connectionState.asStateFlow()

  private val _lastTransmittedMessage = MutableStateFlow("")
  val lastTransmittedMessage: StateFlow<String> = _lastTransmittedMessage.asStateFlow()

  private val _lastTransmittedAt = MutableStateFlow("")
  val lastTransmittedAt: StateFlow<String> = _lastTransmittedAt.asStateFlow()

  private val _txPacketCount = MutableStateFlow(0L)
  val txPacketCount: StateFlow<Long> = _txPacketCount.asStateFlow()

  private val _txErrorCount = MutableStateFlow(0L)
  val txErrorCount: StateFlow<Long> = _txErrorCount.asStateFlow()

  private val _serialLogs = MutableStateFlow<List<SerialLogEntry>>(emptyList())
  val serialLogs: StateFlow<List<SerialLogEntry>> = _serialLogs.asStateFlow()

  private var activeDeviceId: Int? = null
  private var activeConnection: UsbDeviceConnection? = null
  private var activePort: UsbSerialPort? = null
  private var ioManager: SerialInputOutputManager? = null
  private var currentBaudRate: Int = 9600
  private var autoReconnectEnabled: Boolean = true
  private var userManuallyDisconnected: Boolean = false
  private var onArduinoReadyCallback: (() -> Unit)? = null
  private val rxBuffer = StringBuilder()

  private val customProber: UsbSerialProber by lazy {
    val customTable = ProbeTable().apply {
      // Official Arduino Uno R3 ATmega16U2 & Genuino Uno
      addProduct(0x2341, 0x0043, CdcAcmSerialDriver::class.java)
      addProduct(0x2341, 0x0001, CdcAcmSerialDriver::class.java)
      addProduct(0x2341, 0x0243, CdcAcmSerialDriver::class.java)
      addProduct(0x2341, 0x0042, CdcAcmSerialDriver::class.java)
      addProduct(0x2A03, 0x0043, CdcAcmSerialDriver::class.java)
      addProduct(0x2A03, 0x0001, CdcAcmSerialDriver::class.java)
    }
    UsbSerialProber(customTable)
  }

  private val systemUsbReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(ctx: Context, intent: Intent) {
        val device = extractUsbDevice(intent)
        when (intent.action) {
          UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
            appendLog(
              SerialLogEntry.Direction.SYS,
              "USB attached: ${device?.productName ?: device?.deviceName ?: "Unknown"}",
            )
            userManuallyDisconnected = false
            scanDevices()
            if (autoReconnectEnabled && device != null) {
              connectToDevice(device.deviceId, currentBaudRate)
            }
          }
          UsbManager.ACTION_USB_DEVICE_DETACHED -> {
            appendLog(
              SerialLogEntry.Direction.SYS,
              "USB detached: ${device?.productName ?: device?.deviceName ?: "Unknown"}",
            )
            if (device != null && device.deviceId == activeDeviceId) {
              closePortInternal(keepManualFlag = false)
              _connectionState.value = UsbConnectionState.Disconnected
            }
            scanDevices()
          }
        }
      }
    }

  private val permissionReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != ACTION_USB_PERMISSION) return
        val device = extractUsbDevice(intent)
        val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
        scanDevices()
        if (granted && device != null) {
          appendLog(
            SerialLogEntry.Direction.SYS,
            "USB permission granted for ${device.productName ?: device.deviceName}",
          )
          openDriverForDevice(device, currentBaudRate)
        } else {
          val info = device?.let { buildDeviceInfo(it) }
          appendLog(SerialLogEntry.Direction.ERR, "USB permission denied by user")
          _connectionState.value =
            UsbConnectionState.Error("USB permission was denied. Tap Connect to retry.", info)
        }
      }
    }

  init {
    registerReceivers()
    scanDevices()
  }

  fun setOnArduinoReadyCallback(callback: () -> Unit) {
    onArduinoReadyCallback = callback
  }

  fun updateConfig(baudRate: Int, autoReconnect: Boolean) {
    val baudChanged = baudRate != currentBaudRate
    currentBaudRate = baudRate
    autoReconnectEnabled = autoReconnect
    if (baudChanged && activePort != null) {
      scope.launch {
        synchronized(portLock) {
          try {
            activePort?.setParameters(
              baudRate,
              8,
              UsbSerialPort.STOPBITS_1,
              UsbSerialPort.PARITY_NONE,
            )
            val current = _connectionState.value
            if (current is UsbConnectionState.Connected) {
              _connectionState.value = current.copy(baudRate = baudRate)
            }
            appendLog(SerialLogEntry.Direction.SYS, "Updated serial baud rate to $baudRate")
          } catch (e: IOException) {
            appendLog(SerialLogEntry.Direction.ERR, "Failed updating baud rate: ${e.message}")
          }
        }
      }
    }
  }

  fun scanDevices() {
    val manager = usbManager
    if (manager == null) {
      _detectedDevices.value = emptyList()
      return
    }
    val list =
      manager.deviceList.values
        .map { buildDeviceInfo(it) }
        .sortedByDescending { it.isConnected || it.isSupported }
    _detectedDevices.value = list
  }

  fun connectBestDevice(baudRate: Int = currentBaudRate) {
    userManuallyDisconnected = false
    currentBaudRate = baudRate
    val manager = usbManager
    if (manager == null) {
      _connectionState.value = UsbConnectionState.Error("USB Host service unavailable on device")
      return
    }
    scanDevices()
    val candidate =
      manager.deviceList.values.firstOrNull { findDriver(it) != null }
        ?: manager.deviceList.values.firstOrNull()
    if (candidate == null) {
      _connectionState.value = UsbConnectionState.Disconnected
      appendLog(SerialLogEntry.Direction.SYS, "No USB OTG device detected")
      return
    }
    connectToDevice(candidate.deviceId, baudRate)
  }

  fun connectToDevice(deviceId: Int, baudRate: Int = currentBaudRate) {
    userManuallyDisconnected = false
    currentBaudRate = baudRate
    val manager = usbManager ?: return
    val device = manager.deviceList.values.firstOrNull { it.deviceId == deviceId }
    if (device == null) {
      _connectionState.value = UsbConnectionState.Error("Selected USB device is no longer attached")
      scanDevices()
      return
    }

    if (!manager.hasPermission(device)) {
      val info = buildDeviceInfo(device)
      _connectionState.value = UsbConnectionState.PermissionRequired(info)
      requestUsbPermission(device)
      return
    }

    openDriverForDevice(device, baudRate)
  }

  fun disconnect(manual: Boolean = true) {
    userManuallyDisconnected = manual
    closePortInternal(keepManualFlag = manual)
    _connectionState.value = UsbConnectionState.Disconnected
    scanDevices()
    appendLog(SerialLogEntry.Direction.SYS, "Disconnected from USB serial port")
  }

  fun writePacket(packet: String): Boolean {
    val port = activePort ?: return false
    val bytes = packet.toByteArray(StandardCharsets.UTF_8)
    return synchronized(portLock) {
      try {
        port.write(bytes, WRITE_TIMEOUT_MS)
        val cleanPreview = packet.trimEnd('\r', '\n')
        _lastTransmittedMessage.value = cleanPreview
        _lastTransmittedAt.value = currentTimeLabel()
        _txPacketCount.value = _txPacketCount.value + 1L
        appendLog(SerialLogEntry.Direction.TX, cleanPreview)
        true
      } catch (e: IOException) {
        _txErrorCount.value = _txErrorCount.value + 1L
        appendLog(SerialLogEntry.Direction.ERR, "TX error: ${e.message ?: "I/O failure"}")
        handleUnexpectedDisconnect("USB serial write failed: ${e.message ?: "Device disconnected"}")
        false
      } catch (e: Exception) {
        _txErrorCount.value = _txErrorCount.value + 1L
        appendLog(SerialLogEntry.Direction.ERR, "TX exception: ${e.message}")
        false
      }
    }
  }

  fun handleIntentDeviceAttached(intent: Intent?) {
    if (intent?.action != UsbManager.ACTION_USB_DEVICE_ATTACHED) return
    val device = extractUsbDevice(intent) ?: return
    userManuallyDisconnected = false
    scanDevices()
    connectToDevice(device.deviceId, currentBaudRate)
  }

  fun release() {
    closePortInternal(keepManualFlag = true)
    try {
      context.unregisterReceiver(systemUsbReceiver)
    } catch (_: Exception) {}
    try {
      context.unregisterReceiver(permissionReceiver)
    } catch (_: Exception) {}
  }

  private fun openDriverForDevice(device: UsbDevice, baudRate: Int) {
    val manager = usbManager ?: return
    val driver = findDriver(device)
    val info = buildDeviceInfo(device)
    if (driver == null || driver.ports.isEmpty()) {
      val msg =
        "Unsupported USB device (${info.vidPidHex}). Expected CDC-ACM or standard serial bridge."
      appendLog(SerialLogEntry.Direction.ERR, msg)
      _connectionState.value = UsbConnectionState.Error(msg, info)
      return
    }

    _connectionState.value = UsbConnectionState.Connecting(info)
    scope.launch {
      synchronized(portLock) {
        closePortInternal(keepManualFlag = false)
        val connection = manager.openDevice(device)
        if (connection == null) {
          val msg = "Unable to open USB device connection"
          appendLog(SerialLogEntry.Direction.ERR, msg)
          _connectionState.value = UsbConnectionState.Error(msg, info)
          return@launch
        }

        val port = driver.ports[0]
        try {
          port.open(connection)
          port.setParameters(
            baudRate,
            8,
            UsbSerialPort.STOPBITS_1,
            UsbSerialPort.PARITY_NONE,
          )
          try {
            port.dtr = true
            port.rts = true
          } catch (_: UnsupportedOperationException) {}

          activeDeviceId = device.deviceId
          activeConnection = connection
          activePort = port

          val io =
            SerialInputOutputManager(
              port,
              object : SerialInputOutputManager.Listener {
                override fun onNewData(data: ByteArray) {
                  handleIncomingBytes(data)
                }

                override fun onRunError(e: Exception) {
                  appendLog(
                    SerialLogEntry.Direction.ERR,
                    "Serial stream error: ${e.message ?: "Disconnected"}",
                  )
                  handleUnexpectedDisconnect("Serial connection lost")
                }
              },
            )
          ioManager = io
          io.start()

          val connectedInfo = buildDeviceInfo(device, forceConnected = true)
          _connectionState.value = UsbConnectionState.Connected(connectedInfo, baudRate)
          scanDevices()
          appendLog(
            SerialLogEntry.Direction.SYS,
            "Connected ${connectedInfo.driverName} @ $baudRate baud",
          )
        } catch (e: Exception) {
          Log.e(TAG, "Error opening USB serial port", e)
          try {
            port.close()
          } catch (_: Exception) {}
          try {
            connection.close()
          } catch (_: Exception) {}
          val msg = "Failed opening serial port: ${e.message ?: "Unknown I/O error"}"
          appendLog(SerialLogEntry.Direction.ERR, msg)
          _connectionState.value = UsbConnectionState.Error(msg, info)
          return@launch
        }
      }

      // Arduino Uno R3 ATmega16U2 pulses RESET on DTR; wait briefly for bootloader before initial sync
      delay(1650L)
      if (_connectionState.value is UsbConnectionState.Connected) {
        onArduinoReadyCallback?.invoke()
      }
    }
  }

  private fun handleIncomingBytes(data: ByteArray) {
    val chunk = String(data, StandardCharsets.UTF_8)
    rxBuffer.append(chunk)
    var newlineIdx = rxBuffer.indexOf('\n')
    while (newlineIdx >= 0) {
      val line = rxBuffer.substring(0, newlineIdx).trim()
      rxBuffer.delete(0, newlineIdx + 1)
      if (line.isNotEmpty()) {
        appendLog(SerialLogEntry.Direction.RX, line)
        if (line.contains("BRIDGE_READY", ignoreCase = true)) {
          onArduinoReadyCallback?.invoke()
        }
      }
      newlineIdx = rxBuffer.indexOf('\n')
    }
  }

  private fun handleUnexpectedDisconnect(reason: String) {
    val previousId = activeDeviceId
    closePortInternal(keepManualFlag = false)
    _connectionState.value = UsbConnectionState.Error(reason)
    scanDevices()
    if (autoReconnectEnabled && !userManuallyDisconnected && previousId != null) {
      scope.launch {
        delay(1800L)
        val stillAttached =
          usbManager?.deviceList?.values?.any { it.deviceId == previousId } == true
        if (stillAttached && !userManuallyDisconnected && activePort == null) {
          appendLog(SerialLogEntry.Direction.SYS, "Attempting auto-reconnect...")
          connectToDevice(previousId, currentBaudRate)
        } else if (!stillAttached) {
          _connectionState.value = UsbConnectionState.Disconnected
        }
      }
    }
  }

  private fun closePortInternal(keepManualFlag: Boolean) {
    synchronized(portLock) {
      try {
        ioManager?.listener = null
        ioManager?.stop()
      } catch (_: Exception) {}
      ioManager = null

      try {
        activePort?.close()
      } catch (_: Exception) {}
      activePort = null

      try {
        activeConnection?.close()
      } catch (_: Exception) {}
      activeConnection = null

      activeDeviceId = null
      rxBuffer.clear()
      if (!keepManualFlag) {
        // leave userManuallyDisconnected as-is
      }
    }
  }

  private fun requestUsbPermission(device: UsbDevice) {
    val manager = usbManager ?: return
    val intent = Intent(ACTION_USB_PERMISSION).apply { setPackage(context.packageName) }
    val flags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
      } else {
        PendingIntent.FLAG_UPDATE_CURRENT
      }
    val pendingIntent = PendingIntent.getBroadcast(context, device.deviceId, intent, flags)
    appendLog(
      SerialLogEntry.Direction.SYS,
      "Requesting USB permission for ${device.productName ?: device.deviceName}",
    )
    manager.requestPermission(device, pendingIntent)
  }

  private fun findDriver(device: UsbDevice): UsbSerialDriver? {
    customProber.probeDevice(device)?.let { return it }
    UsbSerialProber.getDefaultProber().probeDevice(device)?.let { return it }
    if (hasCdcInterface(device)) {
      return CdcAcmSerialDriver(device)
    }
    return null
  }

  private fun hasCdcInterface(device: UsbDevice): Boolean {
    for (i in 0 until device.interfaceCount) {
      val intf = device.getInterface(i)
      if (
        intf.interfaceClass == UsbConstants.USB_CLASS_COMM ||
          intf.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA
      ) {
        return true
      }
    }
    return false
  }

  private fun buildDeviceInfo(device: UsbDevice, forceConnected: Boolean = false): UsbDeviceInfo {
    val driver = findDriver(device)
    val isCdc = driver is CdcAcmSerialDriver || hasCdcInterface(device)
    val driverLabel =
      when {
        driver is CdcAcmSerialDriver &&
          (device.vendorId == 0x2341 || device.vendorId == 0x2A03) ->
          "CDC-ACM (ATmega16U2)"
        driver != null -> driver.javaClass.simpleName
        hasCdcInterface(device) -> "CDC-ACM Generic"
        else -> "Unsupported"
      }
    val hasPerm = usbManager?.hasPermission(device) == true
    val connected = forceConnected || (activeDeviceId == device.deviceId && activePort != null)
    return UsbDeviceInfo(
      deviceId = device.deviceId,
      deviceName = device.deviceName,
      productName =
        device.productName?.takeIf { it.isNotBlank() }
          ?: if (device.vendorId == 0x2341 || device.vendorId == 0x2A03) {
            "Arduino Uno R3"
          } else {
            "USB Serial Device"
          },
      manufacturerName =
        device.manufacturerName?.takeIf { it.isNotBlank() } ?: "Unknown Manufacturer",
      vendorId = device.vendorId,
      productId = device.productId,
      driverName = driverLabel,
      isCdcAcm = isCdc,
      isSupported = driver != null,
      hasPermission = hasPerm,
      isConnected = connected,
    )
  }

  private fun registerReceivers() {
    val sysFilter =
      IntentFilter().apply {
        addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
        addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
      }
    ContextCompat.registerReceiver(
      context,
      systemUsbReceiver,
      sysFilter,
      ContextCompat.RECEIVER_EXPORTED,
    )

    val permFilter = IntentFilter(ACTION_USB_PERMISSION)
    ContextCompat.registerReceiver(
      context,
      permissionReceiver,
      permFilter,
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
  }

  private fun extractUsbDevice(intent: Intent): UsbDevice? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
    } else {
      @Suppress("DEPRECATION")
      intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
    }
  }

  private fun appendLog(direction: SerialLogEntry.Direction, message: String) {
    val entry = SerialLogEntry(timestamp = currentTimeLabel(), direction = direction, message = message)
    val updated = (_serialLogs.value + entry).takeLast(MAX_LOG_ENTRIES)
    _serialLogs.value = updated
  }

  private fun currentTimeLabel(): String =
    SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

  companion object {
    private const val TAG = "ArduinoUsbManager"
    private const val ACTION_USB_PERMISSION = "com.aistudio.oledmusicbridge.USB_PERMISSION"
    private const val WRITE_TIMEOUT_MS = 1000
    private const val MAX_LOG_ENTRIES = 60
  }
}
