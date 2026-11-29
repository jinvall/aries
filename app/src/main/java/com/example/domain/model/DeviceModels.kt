package com.example.domain.model

enum class RadioTechnology(val label: String) {
    WIFI("Wi-Fi"),
    BLE("Bluetooth LE"),
    BLUETOOTH_CLASSIC("Bluetooth Classic"),
    WIFI_RTT("Wi-Fi RTT"),
    UNKNOWN("Unknown")
}

enum class DeviceCategory(val label: String) {
    WIFI_ACCESS_POINT("Wi-Fi Access Point"),
    ROUTER("Router"),
    MESH_NODE("Mesh Node"),
    WIRELESS_CLIENT("Wireless Client"),
    BLUETOOTH_DEVICE("Bluetooth Device"),
    BLE_BEACON("BLE Beacon"),
    SMART_HOME_EQUIPMENT("Smart Home Equipment"),
    CAMERA("Camera"),
    SENSOR("Sensor"),
    COMPUTER("Computer"),
    MOBILE_DEVICE("Mobile Device"),
    AUDIO_EQUIPMENT("Audio Equipment"),
    NETWORK_EQUIPMENT("Network Equipment"),
    UNKNOWN_TRANSMITTER("Unknown Transmitter"),
    UNCLASSIFIED("Unclassified")
}

enum class CorrelationConfidence(val label: String, val rank: Int) {
    UNRELATED("Unrelated", 0),
    INSUFFICIENT_EVIDENCE("Insufficient Evidence", 1),
    POSSIBLE("Possible Correlation", 2),
    PROBABLE("Probable Correlation", 3),
    STRONG("Strong Correlation", 4),
    USER_CONFIRMED("User-Confirmed Relationship", 5)
}

enum class EvidenceType(val label: String, val baseWeight: Float) {
    FULL_MAC_MATCH("Exact MAC Address Match", 1.0f),
    OUI_MATCH("Shared Universal OUI", 0.15f),
    PREFIX_SIMILARITY("MAC Prefix Similarity (Weak)", 0.05f),
    SUFFIX_SIMILARITY("MAC Suffix Similarity (Weak)", 0.05f),
    ADDRESS_ROTATION_TIMING("Address Rotation Temporal Continuity", 0.25f),
    WIFI_SSID_ASSOCIATION("Shared Wi-Fi SSID", 0.20f),
    BSSID_CO_LOCATION("BSSID Co-location / Multi-SSID AP", 0.35f),
    BLE_SERVICE_UUIDS("Shared BLE Service UUIDs", 0.30f),
    BLE_MANUFACTURER_DATA("BLE Manufacturer Payload Fingerprint", 0.40f),
    DEVICE_NAME_MATCH("Observed Device / Local Name", 0.30f),
    ADVERTISEMENT_FINGERPRINT("Advertisement Payload Structure Fingerprint", 0.35f),
    RSSI_MOVEMENT_PATTERN("Co-varying RSSI Movement Pattern", 0.25f),
    SPATIAL_PROXIMITY("Spatial Proximity Estimate", 0.20f),
    TEMPORAL_OVERLAP("Simultaneous Observation Timing", 0.15f),
    USER_IDENTIFICATION("User-Provided Identification", 0.50f)
}

data class CorrelationScoreExplanation(
    val candidateAId: Long,
    val candidateBId: Long,
    val confidence: CorrelationConfidence,
    val compositeScore: Float,
    val contributingEvidence: List<EvidenceContribution>,
    val caveats: List<String>
)

data class EvidenceContribution(
    val type: EvidenceType,
    val summary: String,
    val weight: Float,
    val provenance: DataProvenance
)

enum class DeviceSortOption(val label: String) {
    LAST_OBSERVED("Last Observed"),
    FIRST_OBSERVED("First Observed"),
    RSSI_DESC("Strongest RSSI"),
    DEVICE_TYPE("Device Category"),
    MANUFACTURER("Manufacturer"),
    ADDRESS("MAC Address"),
    CONFIDENCE("Correlation Confidence"),
    OBSERVATION_COUNT("Observation Count"),
    ROOM("Assigned Room"),
    FLOOR("Assigned Floor")
}
