package com.example.engine.spatial

import com.example.data.db.entities.CalibrationSettingsEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.FloorEntity
import com.example.data.db.entities.WallEntity
import com.example.domain.model.Coordinate3D
import com.example.domain.model.DirectionalPolarBin
import com.example.domain.model.LocationAlgorithm
import com.example.domain.model.LocationEstimateResult
import com.example.domain.model.RadioTechnology
import com.example.domain.model.RssiStats
import com.example.engine.mapping.FloorPlanEngine
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Spatial RF Survey & Multi-Algorithm Location Estimation Engine (Section 11).
 * Implements RSSI statistics, calibrated log-distance path loss, centroid, weighted least squares,
 * k-NN signal fingerprinting, directional handset sampling (distinct from true antenna DF),
 * temporal stability weighting, and multi-floor comparison.
 */
class LocationEstimator(
    private val floorPlanEngine: FloorPlanEngine = FloorPlanEngine()
) {

    fun computeRssiStats(
        observations: List<DeviceObservationEntity>,
        floorAreaSqM: Float = 100f
    ): RssiStats? {
        if (observations.isEmpty()) return null
        val sorted = observations.map { it.rssi }.sorted()
        val count = sorted.size
        val min = sorted.first()
        val max = sorted.last()
        val avg = sorted.average()
        val median = if (count % 2 == 1) {
            sorted[count / 2].toDouble()
        } else {
            (sorted[count / 2 - 1] + sorted[count / 2]) / 2.0
        }
        val variance = if (count > 1) {
            sorted.sumOf { (it - avg) * (it - avg) } / count
        } else {
            0.0
        }
        val stdDev = sqrt(variance)
        val consistency = (1f - (stdDev.toFloat() / 15f)).coerceIn(0f, 1f)
        val density = count / floorAreaSqM.coerceAtLeast(1f)
        return RssiStats(
            minRssi = min,
            maxRssi = max,
            avgRssi = avg,
            medianRssi = median,
            variance = variance,
            stdDev = stdDev,
            count = count,
            consistencyScore = consistency,
            observationDensityPerSqM = density
        )
    }

    /**
     * Calibrated Log-Distance Path-Loss Distance Estimate.
     * Note: Never treats a single RSSI reading as exact physical distance.
     */
    fun estimateDistanceMeters(
        rssi: Float,
        frequencyMhz: Int,
        technology: RadioTechnology,
        calibration: CalibrationSettingsEntity,
        wallAttenuationDb: Float = 0f
    ): Float {
        val refRssi = if (technology == RadioTechnology.BLE || technology == RadioTechnology.BLUETOOTH_CLASSIC) {
            calibration.referenceRssiAt1mBle
        } else {
            calibration.referenceRssiAt1mWifi
        }
        val pathLossExp = when {
            technology == RadioTechnology.BLE || technology == RadioTechnology.BLUETOOTH_CLASSIC -> calibration.pathLossExponentBle
            frequencyMhz >= 4900 -> calibration.pathLossExponent5Ghz
            else -> calibration.pathLossExponent24Ghz
        }.coerceIn(1.5f, 5.5f)

        val effectiveLossDb = (refRssi - rssi - wallAttenuationDb).coerceAtLeast(-10f)
        val distance = 10.0.pow((effectiveLossDb / (10.0 * pathLossExp))).toFloat()
        return distance.coerceIn(0.3f, 60f)
    }

    fun estimateLocation(
        candidateId: Long,
        targetFloor: FloorEntity,
        allFloors: List<FloorEntity>,
        observations: List<DeviceObservationEntity>,
        walls: List<WallEntity>,
        calibration: CalibrationSettingsEntity,
        algorithm: LocationAlgorithm = LocationAlgorithm.WEIGHTED_LEAST_SQUARES
    ): LocationEstimateResult? {
        if (observations.isEmpty()) return null

        // Multi-floor assignment check: compare mean RSSI across floors
        val obsByFloor = observations.groupBy { it.floorId ?: targetFloor.id }
        val dominantFloorId = obsByFloor.maxByOrNull { (_, list) ->
            list.map { it.rssi }.average()
        }?.key ?: targetFloor.id

        val floorObs = obsByFloor[targetFloor.id].orEmpty().ifEmpty { observations }
        val uniquePositions = floorObs.distinctBy { "${(it.posX * 2).toInt()}_${(it.posY * 2).toInt()}" }

        // Evaluate vertical elevation evidence strictly (Rule: phone height != transmitter height)
        val hasMultiFloorEvidence = obsByFloor.size >= 2
        val verticalKnown = false // Handset RSSI alone rarely resolves exact Z height within a single floor
        val verticalNote = if (hasMultiFloorEvidence) {
            val bestFloorName = allFloors.find { it.id == dominantFloorId }?.name ?: "Floor #$dominantFloorId"
            "Multi-floor observations suggest strongest signal on $bestFloorName; exact vertical height (Z) remains uncertain."
        } else {
            "Transmitter height (Z) is UNKNOWN/UNCERTAIN (handset height ${calibration.defaultPhoneHeightMeters}m is observation altitude, not transmitter altitude)."
        }

        val estimate = when (algorithm) {
            LocationAlgorithm.MULTI_POSITION_CENTROID,
            LocationAlgorithm.TEMPORAL_STABILITY -> computeWeightedCentroid(floorObs, calibration, algorithm == LocationAlgorithm.TEMPORAL_STABILITY)
            LocationAlgorithm.LOG_DISTANCE_PATH_LOSS,
            LocationAlgorithm.WEIGHTED_LEAST_SQUARES -> computeWlsEstimate(floorObs, walls, calibration)
            LocationAlgorithm.SIGNAL_FINGERPRINTING -> computeFingerprintingKnn(floorObs, calibration)
            LocationAlgorithm.DIRECTIONAL_RSSI -> computeDirectionalEstimate(floorObs)
            LocationAlgorithm.MULTI_FLOOR_COMPARISON -> computeWeightedCentroid(floorObs, calibration, temporalWeight = false)
        }

        val spreadUncertainty = when {
            uniquePositions.size <= 1 -> 8.5f
            uniquePositions.size == 2 -> 5.0f
            else -> estimate.second.coerceIn(1.2f, 12.0f)
        }

        val confidenceLabel = when {
            uniquePositions.size >= 4 && spreadUncertainty <= 2.5f -> "Moderate-High Spatial Support (${uniquePositions.size} positions)"
            uniquePositions.size >= 3 -> "Moderate Spatial Support (${uniquePositions.size} positions)"
            uniquePositions.size == 2 -> "Low Spatial Support (2 positions — collinear ambiguity)"
            else -> "Single-Position Estimate Only (High Uncertainty — survey >= 3 positions)"
        }

        return LocationEstimateResult(
            candidateId = candidateId,
            floorId = targetFloor.id,
            estimatedPosition = Coordinate3D(
                x = estimate.first.x,
                y = estimate.first.y,
                z = targetFloor.elevationMeters // Assigned to floor elevation plane; vertical height unknown
            ),
            uncertaintyRadiusMeters = spreadUncertainty,
            verticalHeightKnown = verticalKnown,
            verticalUncertaintyNote = verticalNote,
            algorithm = algorithm,
            confidenceLabel = confidenceLabel,
            sampleCount = floorObs.size,
            wallAttenuationApplied = walls.isNotEmpty(),
            residualErrorMeters = estimate.second,
            limitationNote = if (uniquePositions.size < 3) {
                "Insufficient multi-position geometry for trilateration; collect RSSI at >= 3 non-collinear points."
            } else {
                "RSSI-based spatial estimate subject to multipath and wall attenuation variance."
            }
        )
    }

    private fun computeWeightedCentroid(
        obs: List<DeviceObservationEntity>,
        calibration: CalibrationSettingsEntity,
        temporalWeight: Boolean
    ): Pair<Coordinate3D, Float> {
        val newestTs = obs.maxOf { it.timestampMs }
        var sumW = 0.0
        var sumX = 0.0
        var sumY = 0.0

        obs.forEach { o ->
            val d = estimateDistanceMeters(o.rssi.toFloat(), o.frequencyMhz, o.technology, calibration)
            val distWeight = 1.0 / (d * d).coerceAtLeast(0.25f)
            val ageSec = ((newestTs - o.timestampMs) / 1000.0).coerceAtLeast(0.0)
            val timeFactor = if (temporalWeight) 1.0 / (1.0 + ageSec / 120.0) else 1.0
            val w = distWeight * timeFactor
            sumW += w
            sumX += o.posX * w
            sumY += o.posY * w
        }

        val cx = (sumX / sumW.coerceAtLeast(1e-6)).toFloat()
        val cy = (sumY / sumW.coerceAtLeast(1e-6)).toFloat()
        val spread = obs.map { hypot(it.posX - cx, it.posY - cy) }.average().toFloat().coerceAtLeast(1.5f)
        return Coordinate3D(cx, cy, 0f) to spread
    }

    /**
     * Weighted Least-Squares Gauss-Newton solver minimizing weighted distance residuals
     * between estimated transmitter (x, y) and path-loss distances d_i from each observation position.
     */
    private fun computeWlsEstimate(
        obs: List<DeviceObservationEntity>,
        walls: List<WallEntity>,
        calibration: CalibrationSettingsEntity
    ): Pair<Coordinate3D, Float> {
        // Group repeated observations at near-identical coordinates to stabilize solver
        val grouped = obs.groupBy { "${(it.posX * 2).toInt()}_${(it.posY * 2).toInt()}" }
            .values.map { group ->
                val avgX = group.map { it.posX }.average().toFloat()
                val avgY = group.map { it.posY }.average().toFloat()
                val avgRssi = group.map { it.rssi }.average().toFloat()
                val rep = group.first()
                Triple(Coordinate3D(avgX, avgY, 0f), avgRssi, rep)
            }

        if (grouped.size < 3) {
            return computeWeightedCentroid(obs, calibration, temporalWeight = false)
        }

        val initial = computeWeightedCentroid(obs, calibration, temporalWeight = false).first
        var estX = initial.x
        var estY = initial.y

        repeat(18) {
            var gradX = 0f
            var gradY = 0f
            var hessSum = 0f

            for ((anchor, avgRssi, rep) in grouped) {
                val (_, wallDb) = floorPlanEngine.computeWallAttenuationDb(
                    anchor,
                    Coordinate3D(estX, estY, 0f),
                    walls,
                    rep.frequencyMhz >= 4900
                )
                val targetDist = estimateDistanceMeters(avgRssi, rep.frequencyMhz, rep.technology, calibration, wallDb)
                val dx = estX - anchor.x
                val dy = estY - anchor.y
                val currDist = hypot(dx, dy).coerceAtLeast(0.05f)
                val error = currDist - targetDist
                val weight = (1f / (targetDist + 1f)).pow(2)

                gradX += weight * error * (dx / currDist)
                gradY += weight * error * (dy / currDist)
                hessSum += weight
            }

            if (hessSum > 1e-5f) {
                val stepX = (gradX / hessSum).coerceIn(-1.5f, 1.5f)
                val stepY = (gradY / hessSum).coerceIn(-1.5f, 1.5f)
                estX -= stepX * 0.65f
                estY -= stepY * 0.65f
            }
        }

        val residual = grouped.map { (anchor, avgRssi, rep) ->
            val (_, wallDb) = floorPlanEngine.computeWallAttenuationDb(
                anchor,
                Coordinate3D(estX, estY, 0f),
                walls,
                rep.frequencyMhz >= 4900
            )
            val dTarget = estimateDistanceMeters(avgRssi, rep.frequencyMhz, rep.technology, calibration, wallDb)
            abs(hypot(estX - anchor.x, estY - anchor.y) - dTarget)
        }.average().toFloat()

        return Coordinate3D(estX, estY, 0f) to max(1.0f, residual)
    }

    private fun computeFingerprintingKnn(
        obs: List<DeviceObservationEntity>,
        calibration: CalibrationSettingsEntity
    ): Pair<Coordinate3D, Float> {
        val topK = obs.sortedByDescending { it.rssi }.take(4)
        var sumW = 0f
        var sumX = 0f
        var sumY = 0f
        val maxRssi = topK.first().rssi
        topK.forEach { o ->
            val w = 1f / (1f + abs(maxRssi - o.rssi).toFloat())
            sumW += w
            sumX += o.posX * w
            sumY += o.posY * w
        }
        val x = sumX / sumW.coerceAtLeast(1e-4f)
        val y = sumY / sumW.coerceAtLeast(1e-4f)
        val dist = estimateDistanceMeters(maxRssi.toFloat(), topK.first().frequencyMhz, topK.first().technology, calibration)
        return Coordinate3D(x, y, 0f) to dist.coerceIn(1.5f, 8.0f)
    }

    private fun computeDirectionalEstimate(obs: List<DeviceObservationEntity>): Pair<Coordinate3D, Float> {
        val bins = computeDirectionalPolarBins(obs, binSizeDeg = 30f)
        val peakBin = bins.maxByOrNull { it.avgRssi } ?: return Coordinate3D(obs.first().posX, obs.first().posY, 0f) to 6.0f
        val origin = obs.first()
        val rad = Math.toRadians(peakBin.headingCenterDeg.toDouble())
        val estDist = 3.5f
        return Coordinate3D(
            x = origin.posX + (sin(rad) * estDist).toFloat(),
            y = origin.posY - (cos(rad) * estDist).toFloat(),
            z = 0f
        ) to 4.5f
    }

    /**
     * Generates a polar RSSI distribution from stationary 360-degree handset rotation samples.
     * Note: Represents handset directional signal sampling, NOT true antenna array direction finding.
     */
    fun computeDirectionalPolarBins(
        observations: List<DeviceObservationEntity>,
        binSizeDeg: Float = 30f
    ): List<DirectionalPolarBin> {
        if (observations.isEmpty()) return emptyList()
        val numBins = (360f / binSizeDeg).toInt().coerceAtLeast(4)
        return (0 until numBins).mapNotNull { idx ->
            val startDeg = idx * binSizeDeg
            val endDeg = startDeg + binSizeDeg
            val centerDeg = startDeg + binSizeDeg / 2f
            val inBin = observations.filter { o ->
                val norm = ((o.headingDeg % 360f) + 360f) % 360f
                norm >= startDeg && norm < endDeg
            }
            if (inBin.isEmpty()) {
                null
            } else {
                DirectionalPolarBin(
                    headingCenterDeg = centerDeg,
                    avgRssi = inBin.map { it.rssi }.average().toFloat(),
                    maxRssi = inBin.maxOf { it.rssi },
                    sampleCount = inBin.size
                )
            }
        }
    }
}
