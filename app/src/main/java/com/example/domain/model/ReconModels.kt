package com.example.domain.model

data class SensorCapabilityStatus(
    val name: String,
    val available: Boolean,
    val accuracyLabel: String,
    val details: String
)

data class HardwareDiagnostics(
    val wifiSupported: Boolean,
    val wifi5GhzSupported: Boolean,
    val wifi6GhzSupported: Boolean,
    val wifiRttSupported: Boolean,
    val bleSupported: Boolean,
    val bleExtendedAdvSupported: Boolean,
    val bluetoothClassicSupported: Boolean,
    val arCoreStatus: String,
    val cameraAvailable: Boolean,
    val microphoneAvailable: Boolean,
    val sensors: List<SensorCapabilityStatus>,
    val locationServicesEnabled: Boolean,
    val wifiScanThrottlingNote: String
)

data class PermissionDiagnostic(
    val permission: String,
    val title: String,
    val rationale: String,
    val granted: Boolean,
    val requiredForCoreRf: Boolean
)

data class LiveSensorTelemetry(
    val headingDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val rollDeg: Float = 0f,
    val headingAccuracy: Int = 0,
    val magneticFieldUt: Float = 0f,
    val baselineMagneticUt: Float = 48f,
    val pressureHpa: Float? = null,
    val relativeAltitudeM: Float? = null,
    val stepCountSinceReset: Int = 0,
    val gnssLat: Double? = null,
    val gnssLon: Double? = null,
    val gnssAccuracyM: Float? = null,
    val cameraDownTiltDeg: Float = 0f,
    val cameraHeadingDeg: Float = 0f,
    val opticalFloorDistanceM: Float? = null,
    val opticalAimEastM: Float? = null,
    val opticalAimNorthM: Float? = null
)

data class AcousticSpectrumSnapshot(
    val peakFrequencyHz: Float,
    val peakDbFs: Float,
    val binsHz: List<Float>,
    val magnitudesDb: List<Float>,
    val sampleRateHz: Int,
    val fftSize: Int
)

/**
 * Modular interface for optional external thermal cameras (e.g., USB-C FLIR/Infiray).
 * Conventional Android cameras do NOT provide thermal imaging.
 */
interface ExternalThermalCameraAdapter {
    val adapterName: String
    val isConnected: Boolean
    fun getLimitationNotice(): String
    suspend fun readMaxMinTempCelsius(): Pair<Float, Float>?
}

/**
 * Modular interface for optional external Software-Defined Radio hardware (USB OTG).
 */
interface ExternalSdrAdapter {
    val adapterName: String
    val isConnected: Boolean
    val supportedFrequencyRangeHz: LongRange?
    suspend fun captureSpectrumSlice(centerFreqHz: Long, bandwidthHz: Long): List<Float>
    fun getLimitationNotice(): String
}
