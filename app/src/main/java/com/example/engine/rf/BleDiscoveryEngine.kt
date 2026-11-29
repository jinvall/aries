package com.example.engine.rf

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.util.SparseArray
import androidx.core.content.ContextCompat
import com.example.domain.model.RadioTechnology
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real Android BLE & Bluetooth Classic Discovery Engine (Section 7).
 * Preserves raw advertisement bytes, manufacturer data, service UUIDs, service data, and flags.
 */
class BleDiscoveryEngine(private val context: Context) {

    private val bluetoothManager = context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private val scanner: BluetoothLeScanner? get() = adapter?.bluetoothLeScanner

    private val _statusMessage = MutableStateFlow("Idle — ready to scan Bluetooth / BLE.")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var onPacketCallback: ((ObservedBlePacket) -> Unit)? = null
    private var classicReceiverRegistered = false

    private val bleScanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            parseBleScanResult(result)?.let { packet ->
                onPacketCallback?.invoke(packet)
            }
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach { result ->
                parseBleScanResult(result)?.let { packet ->
                    onPacketCallback?.invoke(packet)
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _isScanning.value = false
            _statusMessage.value = "BLE Scan failed with Android error code $errorCode (may be throttled)."
        }
    }

    private val classicReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action != BluetoothDevice.ACTION_FOUND) return
            val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
            val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
            if (device != null && rssi != Short.MIN_VALUE.toInt()) {
                val addr = device.address?.uppercase() ?: return
                val name = if (hasConnectPermission()) runCatching { device.name }.getOrNull() else null
                onPacketCallback?.invoke(
                    ObservedBlePacket(
                        address = addr,
                        deviceName = name,
                        technology = RadioTechnology.BLUETOOTH_CLASSIC,
                        rssi = rssi,
                        txPowerDbm = null,
                        advertiseFlags = null,
                        serviceUuids = emptyList(),
                        manufacturerData = emptyMap(),
                        serviceData = emptyMap(),
                        rawAdvertisementBytes = null,
                        observedAtMs = System.currentTimeMillis(),
                        isConnectable = null,
                        apiOrigin = "android.bluetooth.BluetoothDevice.ACTION_FOUND"
                    )
                )
            }
        }
    }

    fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan(includeClassicDiscovery: Boolean, onPacket: (ObservedBlePacket) -> Unit): Boolean {
        val btAdapter = adapter
        if (btAdapter == null) {
            _statusMessage.value = "Bluetooth adapter not available on this hardware."
            return false
        }
        if (!btAdapter.isEnabled) {
            _statusMessage.value = "Bluetooth radio is turned off."
            return false
        }
        if (!hasScanPermission()) {
            _statusMessage.value = "Missing BLUETOOTH_SCAN / Location permission."
            return false
        }
        val leScanner = scanner
        if (leScanner == null) {
            _statusMessage.value = "BLE Scanner unavailable (Bluetooth may be disabled)."
            return false
        }

        onPacketCallback = onPacket
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        runCatching {
            leScanner.startScan(null, settings, bleScanCallback)
            _isScanning.value = true
            _statusMessage.value = "BLE active advertisement scan running."
        }.onFailure { err ->
            _isScanning.value = false
            _statusMessage.value = "Failed to start BLE scan: ${err.localizedMessage}"
            return false
        }

        if (includeClassicDiscovery && hasConnectPermission()) {
            if (!classicReceiverRegistered) {
                val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.applicationContext.registerReceiver(classicReceiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    context.applicationContext.registerReceiver(classicReceiver, filter)
                }
                classicReceiverRegistered = true
            }
            runCatching { btAdapter.startDiscovery() }
        }
        return true
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (hasScanPermission()) {
            runCatching { scanner?.stopScan(bleScanCallback) }
            if (hasConnectPermission()) {
                runCatching {
                    if (adapter?.isDiscovering == true) adapter?.cancelDiscovery()
                }
            }
        }
        if (classicReceiverRegistered) {
            runCatching { context.applicationContext.unregisterReceiver(classicReceiver) }
            classicReceiverRegistered = false
        }
        _isScanning.value = false
        onPacketCallback = null
        _statusMessage.value = "Bluetooth / BLE scanning stopped."
    }

    @SuppressLint("MissingPermission")
    fun parseBleScanResult(result: ScanResult): ObservedBlePacket? {
        val address = result.device?.address?.uppercase() ?: return null
        val record = result.scanRecord
        val deviceName = record?.deviceName ?: if (hasConnectPermission()) {
            runCatching { result.device?.name }.getOrNull()
        } else null

        val serviceUuids = record?.serviceUuids?.map { it.uuid.toString() } ?: emptyList()

        val mfgMap = mutableMapOf<Int, ByteArray>()
        val sparse: SparseArray<ByteArray>? = record?.manufacturerSpecificData
        if (sparse != null) {
            for (i in 0 until sparse.size()) {
                mfgMap[sparse.keyAt(i)] = sparse.valueAt(i)
            }
        }

        val svcDataMap = mutableMapOf<String, ByteArray>()
        record?.serviceData?.forEach { (uuid, bytes) ->
            svcDataMap[uuid.uuid.toString()] = bytes
        }

        val txPower = record?.txPowerLevel?.takeIf { it != Int.MIN_VALUE }
        val flags = record?.advertiseFlags?.takeIf { it >= 0 }
        val connectable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            result.isConnectable
        } else null

        return ObservedBlePacket(
            address = address,
            deviceName = deviceName,
            technology = RadioTechnology.BLE,
            rssi = result.rssi,
            txPowerDbm = txPower,
            advertiseFlags = flags,
            serviceUuids = serviceUuids,
            manufacturerData = mfgMap,
            serviceData = svcDataMap,
            rawAdvertisementBytes = record?.bytes,
            observedAtMs = System.currentTimeMillis(),
            isConnectable = connectable,
            apiOrigin = "android.bluetooth.le.BluetoothLeScanner"
        )
    }
}
