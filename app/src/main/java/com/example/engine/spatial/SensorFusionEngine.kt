package com.example.engine.spatial

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.example.domain.model.LiveSensorTelemetry
import com.example.domain.model.SensorCapabilityStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class OpticalFloorHit(
    val downTiltDeg: Float,
    val cameraHeadingDeg: Float,
    val floorDistanceMeters: Float?,
    val eastMeters: Float?,
    val northMeters: Float?
)

/**
 * Hardware Sensor Integration & Dead-Reckoning Engine (Section 4.3).
 * Integrates Accelerometer, Gyroscope, Magnetometer, RotationVector, Barometer,
 * Step Detector, optional GNSS, and real back-camera optical floor-plane raycast trigonometry.
 */
class SensorFusionEngine(private val context: Context) : SensorEventListener, LocationListener {

    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val locationManager = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val _telemetry = MutableStateFlow(LiveSensorTelemetry())
    val telemetry: StateFlow<LiveSensorTelemetry> = _telemetry.asStateFlow()

    private val _stepDisplacementDelta = MutableSharedFlow<Pair<Float, Float>>(extraBufferCapacity = 32)
    val stepDisplacementDelta: SharedFlow<Pair<Float, Float>> = _stepDisplacementDelta.asSharedFlow()

    private var compassCorrectionDeg: Float = 0f
    private var opticalHoldHeightMeters: Float = 1.35f
    private var referencePressureHpa: Float? = null
    private var magneticBaselineUt: Float = 48.0f
    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private val accelValues = FloatArray(3)
    private val magValues = FloatArray(3)
    private var hasAccel = false
    private var hasMag = false
    private var running = false

    fun getSensorCapabilities(): List<SensorCapabilityStatus> {
        val sm = sensorManager ?: return emptyList()
        val types = listOf(
            Sensor.TYPE_ACCELEROMETER to "Accelerometer",
            Sensor.TYPE_GYROSCOPE to "Gyroscope",
            Sensor.TYPE_MAGNETIC_FIELD to "Magnetometer / Compass",
            Sensor.TYPE_ROTATION_VECTOR to "Rotation Vector (IMU Fusion)",
            Sensor.TYPE_PRESSURE to "Barometer (Elevation Delta)",
            Sensor.TYPE_STEP_DETECTOR to "Step Detector (Dead Reckoning)"
        )
        return types.map { (type, label) ->
            val sensor = sm.getDefaultSensor(type)
            SensorCapabilityStatus(
                name = label,
                available = sensor != null,
                accuracyLabel = if (sensor != null) "Resolution ${sensor.resolution} / Power ${sensor.power} mA" else "Not present on hardware",
                details = sensor?.let { "${it.vendor} - ${it.name}" } ?: "Optional sensor absent"
            )
        }
    }

    fun setCompassCorrectionDeg(deg: Float) {
        compassCorrectionDeg = deg
    }

    fun setOpticalCameraHoldHeight(heightMeters: Float) {
        opticalHoldHeightMeters = heightMeters.coerceIn(0.4f, 2.5f)
    }

    fun calibrateMagneticBaseline() {
        val current = _telemetry.value.magneticFieldUt
        if (current > 1f) {
            magneticBaselineUt = current
            _telemetry.value = _telemetry.value.copy(baselineMagneticUt = current)
        }
    }

    fun calibrateBarometerZero() {
        referencePressureHpa = _telemetry.value.pressureHpa
        _telemetry.value = _telemetry.value.copy(relativeAltitudeM = 0f)
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (running) return
        running = true
        val sm = sensorManager ?: return
        listOf(
            Sensor.TYPE_ROTATION_VECTOR,
            Sensor.TYPE_ACCELEROMETER,
            Sensor.TYPE_MAGNETIC_FIELD,
            Sensor.TYPE_PRESSURE,
            Sensor.TYPE_STEP_DETECTOR
        ).forEach { type ->
            sm.getDefaultSensor(type)?.let { sensor ->
                sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            runCatching {
                if (locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true) {
                    locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5000L, 2f, this)
                }
            }
        }
    }

    fun stop() {
        if (!running) return
        running = false
        sensorManager?.unregisterListener(this)
        runCatching { locationManager?.removeUpdates(this) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                val rawAzimuthDeg = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
                val heading = ((rawAzimuthDeg + compassCorrectionDeg) % 360f + 360f) % 360f
                val pitch = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
                val roll = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()
                val hit = computeOpticalFloorRaycast(
                    dirEast = -rotationMatrix[2],
                    dirNorth = -rotationMatrix[5],
                    dirUp = -rotationMatrix[8],
                    holdHeightMeters = opticalHoldHeightMeters,
                    compassCorrectionDeg = compassCorrectionDeg
                )
                _telemetry.value = _telemetry.value.copy(
                    headingDeg = heading,
                    pitchDeg = pitch,
                    rollDeg = roll,
                    headingAccuracy = event.accuracy,
                    cameraDownTiltDeg = hit.downTiltDeg,
                    cameraHeadingDeg = hit.cameraHeadingDeg,
                    opticalFloorDistanceM = hit.floorDistanceMeters,
                    opticalAimEastM = hit.eastMeters,
                    opticalAimNorthM = hit.northMeters
                )
            }
            Sensor.TYPE_ACCELEROMETER -> {
                System.arraycopy(event.values, 0, accelValues, 0, 3)
                hasAccel = true
                updateFallbackOrientation()
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, magValues, 0, 3)
                hasMag = true
                val mx = event.values[0]
                val my = event.values[1]
                val mz = event.values[2]
                val totalUt = sqrt(mx * mx + my * my + mz * mz)
                _telemetry.value = _telemetry.value.copy(
                    magneticFieldUt = totalUt,
                    baselineMagneticUt = magneticBaselineUt
                )
                updateFallbackOrientation()
            }
            Sensor.TYPE_PRESSURE -> {
                val hpa = event.values[0]
                val ref = referencePressureHpa ?: hpa.also { referencePressureHpa = it }
                val altDelta = 44330f * (1f - (hpa / ref).pow(1f / 5.255f))
                _telemetry.value = _telemetry.value.copy(
                    pressureHpa = hpa,
                    relativeAltitudeM = altDelta
                )
            }
            Sensor.TYPE_STEP_DETECTOR -> {
                val headingRad = Math.toRadians(_telemetry.value.headingDeg.toDouble())
                val strideMeters = 0.70f
                val dx = (sin(headingRad) * strideMeters).toFloat()
                val dy = (-cos(headingRad) * strideMeters).toFloat()
                _telemetry.value = _telemetry.value.copy(
                    stepCountSinceReset = _telemetry.value.stepCountSinceReset + 1
                )
                _stepDisplacementDelta.tryEmit(dx to dy)
            }
        }
    }

    private fun updateFallbackOrientation() {
        if (sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null) return
        if (hasAccel && hasMag && SensorManager.getRotationMatrix(rotationMatrix, null, accelValues, magValues)) {
            SensorManager.getOrientation(rotationMatrix, orientationAngles)
            val rawAzimuthDeg = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
            val heading = ((rawAzimuthDeg + compassCorrectionDeg) % 360f + 360f) % 360f
            val hit = computeOpticalFloorRaycast(
                dirEast = -rotationMatrix[2],
                dirNorth = -rotationMatrix[5],
                dirUp = -rotationMatrix[8],
                holdHeightMeters = opticalHoldHeightMeters,
                compassCorrectionDeg = compassCorrectionDeg
            )
            _telemetry.value = _telemetry.value.copy(
                headingDeg = heading,
                pitchDeg = Math.toDegrees(orientationAngles[1].toDouble()).toFloat(),
                rollDeg = Math.toDegrees(orientationAngles[2].toDouble()).toFloat(),
                cameraDownTiltDeg = hit.downTiltDeg,
                cameraHeadingDeg = hit.cameraHeadingDeg,
                opticalFloorDistanceM = hit.floorDistanceMeters,
                opticalAimEastM = hit.eastMeters,
                opticalAimNorthM = hit.northMeters
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD || sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
            _telemetry.value = _telemetry.value.copy(headingAccuracy = accuracy)
        }
    }

    override fun onLocationChanged(location: Location) {
        _telemetry.value = _telemetry.value.copy(
            gnssLat = location.latitude,
            gnssLon = location.longitude,
            gnssAccuracyM = if (location.hasAccuracy()) location.accuracy else null
        )
    }

    @Deprecated("Deprecated in Android API")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    companion object {
        /**
         * Intersects the back-camera optical axis ray (dirEast, dirNorth, dirUp) originating at
         * [holdHeightMeters] above the floor with the ground plane (z = 0).
         * Returns null floor distance if camera points near or above the horizon (downTilt < 3°).
         */
        fun computeOpticalFloorRaycast(
            dirEast: Float,
            dirNorth: Float,
            dirUp: Float,
            holdHeightMeters: Float,
            compassCorrectionDeg: Float = 0f
        ): OpticalFloorHit {
            val downTiltDeg = Math.toDegrees(asin((-dirUp).coerceIn(-1f, 1f).toDouble())).toFloat()
            val rawAzimuth = Math.toDegrees(atan2(dirEast.toDouble(), dirNorth.toDouble())).toFloat()
            val camHeading = ((rawAzimuth + compassCorrectionDeg) % 360f + 360f) % 360f
            val horizNorm = hypot(dirEast, dirNorth)
            return if (dirUp < -0.052f && horizNorm > 0.001f) {
                val t = holdHeightMeters / (-dirUp)
                val eastM = (t * dirEast).coerceIn(-25f, 25f)
                val northM = (t * dirNorth).coerceIn(-25f, 25f)
                val distM = hypot(eastM, northM).coerceAtMost(25f)
                OpticalFloorHit(
                    downTiltDeg = downTiltDeg,
                    cameraHeadingDeg = camHeading,
                    floorDistanceMeters = distM,
                    eastMeters = eastM,
                    northMeters = northM
                )
            } else {
                OpticalFloorHit(
                    downTiltDeg = downTiltDeg,
                    cameraHeadingDeg = camHeading,
                    floorDistanceMeters = null,
                    eastMeters = null,
                    northMeters = null
                )
            }
        }
    }
}
