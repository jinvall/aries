package com.example.engine.rf

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Real Android Wi-Fi Discovery Engine (Section 6).
 * Tracks scan start, completion, failure, OS throttling, cached results, and band support.
 * Never fabricates observations and never silently presents stale cached results as fresh.
 */
class WifiDiscoveryEngine(private val context: Context) {

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val locationManager = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val _latestResults = MutableStateFlow<List<ObservedWifiAp>>(emptyList())
    val latestResults: StateFlow<List<ObservedWifiAp>> = _latestResults.asStateFlow()

    private val _batchStatus = MutableStateFlow(
        WifiScanBatchStatus(
            isFresh = false,
            isThrottled = false,
            scanTimestampMs = 0L,
            diagnosticMessage = "Idle — ready to scan Wi-Fi."
        )
    )
    val batchStatus: StateFlow<WifiScanBatchStatus> = _batchStatus.asStateFlow()

    private val scanTimestampsInWindow = ArrayDeque<Long>()
    private var receiverRegistered = false
    private var onBatchCallback: ((List<ObservedWifiAp>, WifiScanBatchStatus) -> Unit)? = null

    private val wifiScanReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) return
            val updated = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)
            handleScanResults(isFresh = updated)
        }
    }

    fun hasRequiredPermissions(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val nearby = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        } else true
        return fine || nearby
    }

    fun isLocationEnabled(): Boolean {
        if (locationManager == null) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    fun startListening(onBatch: (List<ObservedWifiAp>, WifiScanBatchStatus) -> Unit) {
        onBatchCallback = onBatch
        if (!receiverRegistered) {
            val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.applicationContext.registerReceiver(wifiScanReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.applicationContext.registerReceiver(wifiScanReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    fun stopListening() {
        onBatchCallback = null
        if (receiverRegistered) {
            runCatching { context.applicationContext.unregisterReceiver(wifiScanReceiver) }
            receiverRegistered = false
        }
    }

    @Suppress("DEPRECATION")
    fun triggerScan(): WifiScanBatchStatus {
        val wm = wifiManager
        if (wm == null) {
            val status = WifiScanBatchStatus(false, false, System.currentTimeMillis(), "Wi-Fi hardware service unavailable on this device.")
            _batchStatus.value = status
            return status
        }
        if (!wm.isWifiEnabled) {
            val status = WifiScanBatchStatus(false, false, System.currentTimeMillis(), "Wi-Fi radio is disabled in system settings.")
            _batchStatus.value = status
            return status
        }
        if (!hasRequiredPermissions()) {
            val status = WifiScanBatchStatus(false, false, System.currentTimeMillis(), "Missing Location / Nearby Wi-Fi permission required by Android.")
            _batchStatus.value = status
            return status
        }
        if (!isLocationEnabled()) {
            val status = WifiScanBatchStatus(false, false, System.currentTimeMillis(), "Device Location Services must be enabled for Android Wi-Fi scan results.")
            _batchStatus.value = status
            return status
        }

        val now = System.currentTimeMillis()
        while (scanTimestampsInWindow.isNotEmpty() && now - scanTimestampsInWindow.first() > 120_000L) {
            scanTimestampsInWindow.removeFirst()
        }

        val started = runCatching { wm.startScan() }.getOrDefault(false)
        if (started) {
            scanTimestampsInWindow.addLast(now)
            val status = WifiScanBatchStatus(
                isFresh = true,
                isThrottled = false,
                scanTimestampMs = now,
                diagnosticMessage = "Wi-Fi scan initiated (${scanTimestampsInWindow.size}/4 in 2-min Android foreground budget)."
            )
            _batchStatus.value = status
            return status
        } else {
            val likelyThrottled = scanTimestampsInWindow.size >= 4
            val status = WifiScanBatchStatus(
                isFresh = false,
                isThrottled = likelyThrottled,
                scanTimestampMs = now,
                diagnosticMessage = if (likelyThrottled) {
                    "Android 9+ Wi-Fi scan throttling active (max 4 foreground scans / 2 min). Reading cached OS results separately."
                } else {
                    "WifiManager.startScan() failed or was throttled by OS. Cached OS buffer read with stale flag."
                }
            )
            _batchStatus.value = status
            handleScanResults(isFresh = false)
            return status
        }
    }

    @SuppressLint("MissingPermission")
    fun handleScanResults(isFresh: Boolean) {
        val wm = wifiManager ?: return
        if (!hasRequiredPermissions()) return
        val rawResults: List<ScanResult> = runCatching { wm.scanResults }.getOrElse { emptyList() }
        val nowMs = System.currentTimeMillis()
        val elapsedBootUs = SystemClock.elapsedRealtimeNanos() / 1000L

        val mapped = rawResults.mapNotNull { sr ->
            parseScanResult(sr, nowMs, elapsedBootUs, isCached = !isFresh)
        }
        _latestResults.value = mapped
        val status = WifiScanBatchStatus(
            isFresh = isFresh,
            isThrottled = !isFresh && scanTimestampsInWindow.size >= 4,
            scanTimestampMs = nowMs,
            diagnosticMessage = if (isFresh) {
                "Fresh Wi-Fi scan completed: ${mapped.size} APs observed."
            } else {
                "OS returned ${mapped.size} cached Wi-Fi records (marked CACHED/STALE)."
            }
        )
        _batchStatus.value = status
        onBatchCallback?.invoke(mapped, status)
    }

    fun parseScanResult(
        sr: ScanResult,
        nowMs: Long,
        elapsedBootUs: Long,
        isCached: Boolean
    ): ObservedWifiAp? {
        val bssid = sr.BSSID?.uppercase() ?: return null
        val ssid = extractSsid(sr)
        val freq = sr.frequency
        val channel = frequencyToChannel(freq)
        val width = channelWidthToMhz(sr.channelWidth)
        val caps = sr.capabilities ?: ""
        val sec = parseSecuritySummary(caps)
        val std = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wifiStandardToString(sr.wifiStandard)
        } else {
            "802.11 (API < 30)"
        }
        val freshnessMs = ((elapsedBootUs - sr.timestamp).coerceAtLeast(0L)) / 1000L
        val ies = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                sr.informationElements.map { ie ->
                    val buf = ie.bytes
                    val arr = ByteArray(buf.remaining())
                    buf.get(arr)
                    RawInformationElement(
                        id = ie.id,
                        idExt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ie.idExt else 0,
                        bytes = arr
                    )
                }
            }.getOrElse { emptyList() }
        } else {
            emptyList()
        }

        val isRtt = sr.is80211mcResponder

        return ObservedWifiAp(
            bssid = bssid,
            ssid = ssid,
            rssi = sr.level,
            frequencyMhz = freq,
            channel = channel,
            channelWidthMhz = width,
            capabilities = caps,
            securitySummary = sec,
            wifiStandardLabel = std,
            scanResultTimestampUs = sr.timestamp,
            observedAtMs = nowMs,
            isCachedResult = isCached || freshnessMs > 30_000L,
            scanFreshnessMs = freshnessMs,
            informationElements = ies,
            is80211mcResponder = isRtt
        )
    }

    @Suppress("DEPRECATION")
    private fun extractSsid(sr: ScanResult): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sr.wifiSsid?.bytes?.let { String(it, Charsets.UTF_8) } ?: sr.SSID.orEmpty()
        } else {
            sr.SSID.orEmpty()
        }
    }

    companion object {
        fun frequencyToChannel(freqMhz: Int): Int = when {
            freqMhz == 2484 -> 14
            freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
            freqMhz in 5170..5885 -> (freqMhz - 5000) / 5
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> 0
        }

        fun channelWidthToMhz(widthConst: Int): Int = when (widthConst) {
            ScanResult.CHANNEL_WIDTH_20MHZ -> 20
            ScanResult.CHANNEL_WIDTH_40MHZ -> 40
            ScanResult.CHANNEL_WIDTH_80MHZ -> 80
            ScanResult.CHANNEL_WIDTH_160MHZ -> 160
            ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
            else -> 20
        }

        fun wifiStandardToString(std: Int): String = when (std) {
            ScanResult.WIFI_STANDARD_LEGACY -> "802.11a/b/g"
            ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
            ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
            ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6 / 6E (802.11ax)"
            ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7 (802.11be)"
            else -> "Unknown Standard"
        }

        fun parseSecuritySummary(capabilities: String): String {
            return when {
                capabilities.contains("SAE") || capabilities.contains("WPA3") -> "WPA3"
                capabilities.contains("WPA2") || capabilities.contains("RSN") -> "WPA2"
                capabilities.contains("WPA") -> "WPA"
                capabilities.contains("WEP") -> "WEP (Legacy)"
                else -> "Open / Unencrypted"
            }
        }
    }
}
