package com.example

import androidx.compose.ui.geometry.Offset
import com.example.data.db.entities.AddressIdentityEntity
import com.example.data.db.entities.CalibrationSettingsEntity
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.FloorEntity
import com.example.data.db.entities.SurveySessionEntity
import com.example.data.db.entities.WallEntity
import com.example.domain.model.AnomalyType
import com.example.domain.model.Coordinate3D
import com.example.domain.model.HeatmapMetric
import com.example.domain.model.LocationAlgorithm
import com.example.domain.model.MacAdministrationType
import com.example.domain.model.MacTransmissionType
import com.example.domain.model.OuiProvenance
import com.example.domain.model.RadioTechnology
import com.example.domain.model.WallMaterial
import com.example.engine.intelligence.AnomalyDetector
import com.example.engine.mapping.FloorPlanAction
import com.example.engine.mapping.FloorPlanEngine
import com.example.engine.spatial.HeatmapEngine
import com.example.engine.spatial.LocationEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelligenceAndSpatialTests {

    private val floorPlanEngine = FloorPlanEngine()
    private val locationEstimator = LocationEstimator(floorPlanEngine)
    private val heatmapEngine = HeatmapEngine(floorPlanEngine)
    private val anomalyDetector = AnomalyDetector()

    @Test
    fun `floor plan coordinate transforms, 2_5d projection, calibration, and undo redo work`() {
        val world = Coordinate3D(5.5f, 3.2f, 2.0f)
        val screen = floorPlanEngine.worldToScreen(world.x, world.y, 40f, Offset(20f, 10f))
        val back = floorPlanEngine.screenToWorld(screen, 40f, Offset(20f, 10f))
        assertEquals(world.x, back.x, 0.001f)
        assertEquals(world.y, back.y, 0.001f)

        val isoGround = floorPlanEngine.world3DToIso25D(Coordinate3D(5f, 5f, 0f), 40f, Offset(100f, 100f))
        val isoElevated = floorPlanEngine.world3DToIso25D(Coordinate3D(5f, 5f, 2.8f), 40f, Offset(100f, 100f))
        assertTrue(isoElevated.y < isoGround.y)

        val factor = floorPlanEngine.scaleCalibrationFactor(
            Coordinate3D(0f, 0f, 0f),
            Coordinate3D(3f, 4f, 0f),
            knownRealDistanceMeters = 10f
        )
        assertEquals(2.0f, factor, 0.001f)

        val wall = WallEntity(id = 1, floorId = 1, startX = 2f, startY = 0f, endX = 2f, endY = 6f, material = WallMaterial.CONCRETE)
        val (hitCount, attenDb) = floorPlanEngine.computeWallAttenuationDb(
            Coordinate3D(0f, 3f, 0f),
            Coordinate3D(4f, 3f, 0f),
            listOf(wall),
            is5GhzOrHigher = true
        )
        assertEquals(1, hitCount)
        assertTrue(attenDb > 5f)

        floorPlanEngine.recordAction(FloorPlanAction.AddWall(wall))
        assertTrue(floorPlanEngine.canUndo())
        assertFalse(floorPlanEngine.canRedo())
        assertNotNull(floorPlanEngine.popUndo())
        assertTrue(floorPlanEngine.canRedo())
        assertNotNull(floorPlanEngine.popRedo())
        assertTrue(floorPlanEngine.canUndo())
    }

    @Test
    fun `location estimator computes rssi stats, wls convergence, polar bins, and vertical caveat`() {
        val floor = FloorEntity(id = 1, environmentId = 1, name = "Floor 1", levelIndex = 0, elevationMeters = 0f, widthMeters = 20f, heightMeters = 20f)
        val cal = CalibrationSettingsEntity(environmentId = 1)
        val trueTx = Coordinate3D(10f, 10f, 0f)

        // Four survey points surrounding (10,10) with stronger RSSI closer to (10,10)
        val observations = listOf(
            obs(1, posX = 8f, posY = 10f, rssi = -48, heading = 90f),
            obs(2, posX = 12f, posY = 10f, rssi = -48, heading = 270f),
            obs(3, posX = 10f, posY = 8f, rssi = -50, heading = 180f),
            obs(4, posX = 10f, posY = 13f, rssi = -56, heading = 0f)
        )

        val stats = locationEstimator.computeRssiStats(observations, 400f)!!
        assertEquals(-56, stats.minRssi)
        assertEquals(-48, stats.maxRssi)
        assertEquals(4, stats.count)

        val wls = locationEstimator.estimateLocation(
            candidateId = 1L,
            targetFloor = floor,
            allFloors = listOf(floor),
            observations = observations,
            walls = emptyList(),
            calibration = cal,
            algorithm = LocationAlgorithm.WEIGHTED_LEAST_SQUARES
        )!!
        assertEquals(trueTx.x, wls.estimatedPosition.x, 1.5f)
        assertEquals(trueTx.y, wls.estimatedPosition.y, 1.5f)
        assertFalse(wls.verticalHeightKnown)
        assertTrue(wls.uncertaintyRadiusMeters > 0f)

        val polar = locationEstimator.computeDirectionalPolarBins(observations, binSizeDeg = 30f)
        assertEquals(4, polar.size)
        assertTrue(polar.all { it.sampleCount > 0 })
    }

    @Test
    fun `heatmap engine builds normalized grid for signal strength and density`() {
        val floor = FloorEntity(id = 1, environmentId = 1, name = "F1", levelIndex = 0, widthMeters = 10f, heightMeters = 10f)
        val observations = listOf(
            obs(1, posX = 2f, posY = 2f, rssi = -45, heading = 0f),
            obs(2, posX = 8f, posY = 8f, rssi = -85, heading = 0f)
        )
        val grid = heatmapEngine.generateHeatmap(
            floor = floor,
            observations = observations,
            walls = emptyList(),
            reconFindings = emptyList(),
            metric = HeatmapMetric.SIGNAL_STRENGTH,
            cellSizeMeters = 1.0f
        )
        assertEquals(10, grid.cols)
        assertEquals(10, grid.rows)
        assertTrue(grid.cells.isNotEmpty() && grid.cells.size <= 100)
        assertTrue(grid.maxValue >= grid.minValue)
    }

    @Test
    fun `anomaly detector separates measured change from suspected explanation without surveillance claims`() {
        val now = 1_000_000L
        val cand = DeviceCandidateEntity(id = 1, environmentId = 1, displayName = "Test Node", firstObservedMs = now - 20_000L, lastObservedMs = now, totalObservations = 3)
        val addr1 = AddressIdentityEntity(id = 1, environmentId = 1, candidateId = 1, macAddress = "02:00:00:00:00:01", technology = RadioTechnology.BLE, ulBit = 1, igBit = 0, administrationType = MacAdministrationType.LOCALLY_ADMINISTERED, transmissionType = MacTransmissionType.UNICAST, ouiHex = "02:00:00", nicHex = "00:00:01", resolvedManufacturer = null, ouiProvenance = OuiProvenance.LOCALLY_ADMINISTERED_NOT_APPLICABLE)
        val addr2 = addr1.copy(id = 2, macAddress = "02:00:00:00:00:02")
        val observations = listOf(
            obs(1, posX = 1f, posY = 1f, rssi = -42, heading = 0f, ts = now - 5_000L),
            obs(2, posX = 1f, posY = 1f, rssi = -72, heading = 0f, ts = now)
        )
        val sessions = listOf(
            SurveySessionEntity(id = 1, environmentId = 1, floorId = 1, name = "S1", surveyMode = "WALKTHROUGH", phoneHeightMeters = 1.2f, startedAtMs = now - 10_000L)
        )

        val anomalies = anomalyDetector.analyzeEnvironment(listOf(cand), listOf(addr1, addr2), observations, sessions)
        assertTrue(anomalies.any { it.type == AnomalyType.POSSIBLE_ADDRESS_ROTATION })
        assertTrue(anomalies.any { it.type == AnomalyType.SUDDEN_SIGNAL_CHANGE })
        anomalies.forEach { a ->
            assertTrue(a.measuredChange.isNotBlank())
            assertTrue(a.suspectedExplanation.isNotBlank())
            assertFalse(a.suspectedExplanation.contains("hidden camera", ignoreCase = true))
        }
    }

    private fun obs(
        id: Long,
        posX: Float,
        posY: Float,
        rssi: Int,
        heading: Float,
        ts: Long = 1000L * id
    ) = DeviceObservationEntity(
        id = id,
        environmentId = 1,
        sessionId = null,
        surveyPositionId = null,
        addressIdentityId = 1,
        candidateId = 1,
        floorId = 1,
        technology = RadioTechnology.WIFI,
        rssi = rssi,
        frequencyMhz = 2412,
        channel = 1,
        posX = posX,
        posY = posY,
        posZ = 0f,
        phoneHeightMeters = 1.2f,
        headingDeg = heading,
        pitchDeg = 0f,
        rollDeg = 0f,
        positionAccuracyMeters = 1.0f,
        timestampMs = ts
    )
}
