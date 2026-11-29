package com.example.engine.rf

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import androidx.core.content.ContextCompat

data class WifiRttMeasurement(
    val bssid: String,
    val statusSuccess: Boolean,
    val distanceMm: Int?,
    val distanceStdDevMm: Int?,
    val rssi: Int?,
    val attemptedCount: Int,
    val successfulCount: Int,
    val timestampMs: Long,
    val note: String
)

/**
 * Optional IEEE 802.11mc/az Wi-Fi RTT Ranging Module (Section 17.6).
 * Strictly reports hardware/OS/AP availability; never fabricates ranging distances.
 */
class WifiRttEngine(private val context: Context) {

    fun isRttSupportedByHardware(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)
    }

    fun isRttAvailable(): Boolean {
        if (!isRttSupportedByHardware() || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val mgr = context.applicationContext.getSystemService(Context.WIFI_RTT_RANGING_SERVICE) as? WifiRttManager
        return mgr?.isAvailable == true
    }

    fun hasRttPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val nearby = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        } else true
        return fine || nearby
    }

    @SuppressLint("MissingPermission")
    fun rangeResponderAps(onResults: (List<WifiRttMeasurement>, String) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !isRttSupportedByHardware()) {
            onResults(emptyList(), "Wi-Fi RTT requires Android 9+ and FEATURE_WIFI_RTT hardware.")
            return
        }
        val rttManager = context.applicationContext.getSystemService(Context.WIFI_RTT_RANGING_SERVICE) as? WifiRttManager
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (rttManager == null || !rttManager.isAvailable) {
            onResults(emptyList(), "WifiRttManager unavailable (check Wi-Fi and Location state).")
            return
        }
        if (!hasRttPermission()) {
            onResults(emptyList(), "Missing Fine Location / Nearby Wi-Fi Devices permission.")
            return
        }

        val scanResults: List<ScanResult> = runCatching { wifiManager?.scanResults.orEmpty() }.getOrElse { emptyList() }
        val rttResponders = scanResults.filter { it.is80211mcResponder }.take(RangingRequest.getMaxPeers())
        if (rttResponders.isEmpty()) {
            onResults(emptyList(), "No nearby APs advertise IEEE 802.11mc RTT responder capability.")
            return
        }

        val request = RangingRequest.Builder().addAccessPoints(rttResponders).build()
        rttManager.startRanging(
            request,
            context.mainExecutor,
            object : RangingResultCallback() {
                override fun onRangingFailure(code: Int) {
                    onResults(emptyList(), "Wi-Fi RTT ranging failed with code $code.")
                }

                override fun onRangingResults(results: MutableList<RangingResult>) {
                    val now = System.currentTimeMillis()
                    val parsed = results.map { res ->
                        val ok = res.status == RangingResult.STATUS_SUCCESS
                        WifiRttMeasurement(
                            bssid = res.macAddress?.toString()?.uppercase() ?: "UNKNOWN",
                            statusSuccess = ok,
                            distanceMm = if (ok) res.distanceMm else null,
                            distanceStdDevMm = if (ok) res.distanceStdDevMm else null,
                            rssi = if (ok) res.rssi else null,
                            attemptedCount = if (ok) res.numAttemptedMeasurements else 0,
                            successfulCount = if (ok) res.numSuccessfulMeasurements else 0,
                            timestampMs = now,
                            note = if (ok) "802.11mc RTT Success" else "RTT status=${res.status}"
                        )
                    }
                    onResults(parsed, "Completed RTT ranging across ${parsed.size} responder(s).")
                }
            }
        )
    }
}
