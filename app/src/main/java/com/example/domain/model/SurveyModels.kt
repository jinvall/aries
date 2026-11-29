package com.example.domain.model

enum class ScanSessionState(val label: String) {
    IDLE("Idle"),
    SCANNING("Scanning"),
    PAUSED("Paused"),
    THROTTLED("OS Throttled"),
    STOPPED("Stopped"),
    ERROR("Permission / Hardware Error")
}

data class RssiStats(
    val minRssi: Int,
    val maxRssi: Int,
    val avgRssi: Double,
    val medianRssi: Double,
    val variance: Double,
    val stdDev: Double,
    val count: Int,
    val consistencyScore: Float,
    val observationDensityPerSqM: Float
)

enum class LocationAlgorithm(val label: String) {
    LOG_DISTANCE_PATH_LOSS("Calibrated Log-Distance Path Loss"),
    MULTI_POSITION_CENTROID("Multi-Position RSSI Centroid"),
    WEIGHTED_LEAST_SQUARES("Weighted Least-Squares (WLS)"),
    SIGNAL_FINGERPRINTING("Signal Fingerprinting (k-NN)"),
    DIRECTIONAL_RSSI("Directional Handset RSSI Sampling"),
    TEMPORAL_STABILITY("Temporal Signal Weighted"),
    MULTI_FLOOR_COMPARISON("Multi-Floor Spatial Comparison")
}

data class LocationEstimateResult(
    val candidateId: Long,
    val floorId: Long,
    val estimatedPosition: Coordinate3D,
    val uncertaintyRadiusMeters: Float,
    val verticalHeightKnown: Boolean,
    val verticalUncertaintyNote: String,
    val algorithm: LocationAlgorithm,
    val confidenceLabel: String,
    val sampleCount: Int,
    val wallAttenuationApplied: Boolean,
    val residualErrorMeters: Float,
    val limitationNote: String
)

data class DirectionalPolarBin(
    val headingCenterDeg: Float,
    val avgRssi: Float,
    val maxRssi: Int,
    val sampleCount: Int
)

enum class HeatmapMetric(val label: String) {
    SIGNAL_STRENGTH("Signal Strength (RSSI)"),
    OBSERVATION_DENSITY("Observation Density"),
    SIGNAL_VARIABILITY("Signal Variability (StdDev)"),
    LOCATION_UNCERTAINTY("Location Uncertainty"),
    MAGNETIC_ANOMALY("Magnetic Field Anomaly (µT)")
}

data class HeatmapCell(
    val gridX: Int,
    val gridY: Int,
    val worldX: Float,
    val worldY: Float,
    val value: Float,
    val normalizedIntensity: Float,
    val sampleCount: Int
)

data class HeatmapGrid(
    val floorId: Long,
    val metric: HeatmapMetric,
    val minWorldX: Float,
    val minWorldY: Float,
    val cellSizeMeters: Float,
    val cols: Int,
    val rows: Int,
    val cells: List<HeatmapCell>,
    val minValue: Float,
    val maxValue: Float
)

enum class AnomalyType(val label: String) {
    NEWLY_OBSERVED("Newly Observed Transmitter"),
    DISAPPEARED("Previously Observed Transmitter Absent"),
    INTERMITTENT("Intermittent Appearance Pattern"),
    UNUSUALLY_PERSISTENT("Unusually Persistent Advertisement"),
    SUDDEN_SIGNAL_CHANGE("Sudden RSSI Shift"),
    NEW_MAC_ADDRESS("New MAC Address Observed"),
    POSSIBLE_ADDRESS_ROTATION("Possible Address Rotation"),
    UNUSUAL_APPEARANCE_PATTERN("Unusual Temporal Pattern"),
    FINGERPRINT_DRIFT("RF Fingerprint Drift")
}

enum class AnomalySeverity(val label: String) {
    INFO("Informational"),
    LOW("Low"),
    MEDIUM("Moderate"),
    HIGH("Significant")
}

data class AnomalyRecord(
    val id: String,
    val candidateId: Long?,
    val address: String?,
    val type: AnomalyType,
    val severity: AnomalySeverity,
    val measuredChange: String,
    val suspectedExplanation: String,
    val provenanceNote: String,
    val detectedAtMs: Long,
    val floorId: Long?
)
