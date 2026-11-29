package com.example.engine.rf

import com.example.domain.model.RadioTechnology

data class RawInformationElement(
    val id: Int,
    val idExt: Int,
    val bytes: ByteArray
)

data class WifiScanBatchStatus(
    val isFresh: Boolean,
    val isThrottled: Boolean,
    val scanTimestampMs: Long,
    val diagnosticMessage: String
)

data class ObservedWifiAp(
    val bssid: String,
    val ssid: String,
    val rssi: Int,
    val frequencyMhz: Int,
    val channel: Int,
    val channelWidthMhz: Int,
    val capabilities: String,
    val securitySummary: String,
    val wifiStandardLabel: String,
    val scanResultTimestampUs: Long,
    val observedAtMs: Long,
    val isCachedResult: Boolean,
    val scanFreshnessMs: Long,
    val informationElements: List<RawInformationElement>,
    val is80211mcResponder: Boolean,
    val apiOrigin: String = "android.net.wifi.WifiManager.getScanResults()"
)

data class ObservedBlePacket(
    val address: String,
    val deviceName: String?,
    val technology: RadioTechnology,
    val rssi: Int,
    val txPowerDbm: Int?,
    val advertiseFlags: Int?,
    val serviceUuids: List<String>,
    val manufacturerData: Map<Int, ByteArray>,
    val serviceData: Map<String, ByteArray>,
    val rawAdvertisementBytes: ByteArray?,
    val observedAtMs: Long,
    val isConnectable: Boolean?,
    val apiOrigin: String
)
