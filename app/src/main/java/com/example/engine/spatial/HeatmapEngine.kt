package com.example.engine.spatial

import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.FloorEntity
import com.example.data.db.entities.ReconFindingEntity
import com.example.data.db.entities.WallEntity
import com.example.domain.model.Coordinate3D
import com.example.domain.model.HeatmapCell
import com.example.domain.model.HeatmapGrid
import com.example.domain.model.HeatmapMetric
import com.example.engine.mapping.FloorPlanEngine
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Spatial RF & Magnetic Heatmap Generator (Section 12 & 17.1).
 * Uses inverse-distance weighting (IDW) with optional wall attenuation awareness.
 */
class HeatmapEngine(
    private val floorPlanEngine: FloorPlanEngine = FloorPlanEngine()
) {

    fun generateHeatmap(
        floor: FloorEntity,
        observations: List<DeviceObservationEntity>,
        walls: List<WallEntity>,
        reconFindings: List<ReconFindingEntity> = emptyList(),
        metric: HeatmapMetric,
        cellSizeMeters: Float = 0.8f
    ): HeatmapGrid {
        val cols = (floor.widthMeters / cellSizeMeters).toInt().coerceIn(6, 40)
        val rows = (floor.heightMeters / cellSizeMeters).toInt().coerceIn(6, 40)

        if (metric == HeatmapMetric.MAGNETIC_ANOMALY) {
            return generateMagneticHeatmap(floor, reconFindings, cols, rows, cellSizeMeters)
        }

        val floorObs = observations.filter { it.floorId == null || it.floorId == floor.id }
        if (floorObs.isEmpty()) {
            return HeatmapGrid(floor.id, metric, 0f, 0f, cellSizeMeters, cols, rows, emptyList(), 0f, 0f)
        }

        val cells = mutableListOf<HeatmapCell>()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val wx = (c + 0.5f) * cellSizeMeters
                val wy = (r + 0.5f) * cellSizeMeters
                val cellPt = Coordinate3D(wx, wy, floor.elevationMeters)

                val nearby = floorObs.filter { hypot(it.posX - wx, it.posY - wy) <= cellSizeMeters * 3.2f }
                if (nearby.isEmpty()) continue

                val value: Float = when (metric) {
                    HeatmapMetric.SIGNAL_STRENGTH -> {
                        var sumW = 0.0
                        var sumV = 0.0
                        for (o in nearby) {
                            val d = hypot(o.posX - wx, o.posY - wy).coerceAtLeast(0.25f)
                            val (wallCrossings, _) = floorPlanEngine.computeWallAttenuationDb(
                                Coordinate3D(o.posX, o.posY, 0f),
                                cellPt,
                                walls,
                                o.frequencyMhz >= 4900
                            )
                            val penalty = 1.0 + wallCrossings * 1.5
                            val w = 1.0 / (d.pow(2) * penalty)
                            sumW += w
                            sumV += o.rssi * w
                        }
                        (sumV / sumW.coerceAtLeast(1e-6)).toFloat()
                    }
                    HeatmapMetric.OBSERVATION_DENSITY -> nearby.size.toFloat()
                    HeatmapMetric.SIGNAL_VARIABILITY -> {
                        if (nearby.size < 2) 0f else {
                            val mean = nearby.map { it.rssi }.average()
                            sqrt(nearby.sumOf { (it.rssi - mean) * (it.rssi - mean) } / nearby.size).toFloat()
                        }
                    }
                    HeatmapMetric.LOCATION_UNCERTAINTY -> {
                        val spread = nearby.map { hypot(it.posX - wx, it.posY - wy) }.average().toFloat()
                        spread / nearby.size.toFloat().coerceAtLeast(1f)
                    }
                    HeatmapMetric.MAGNETIC_ANOMALY -> 0f
                }

                cells.add(
                    HeatmapCell(
                        gridX = c,
                        gridY = r,
                        worldX = wx,
                        worldY = wy,
                        value = value,
                        normalizedIntensity = 0f,
                        sampleCount = nearby.size
                    )
                )
            }
        }

        if (cells.isEmpty()) {
            return HeatmapGrid(floor.id, metric, 0f, 0f, cellSizeMeters, cols, rows, emptyList(), 0f, 0f)
        }

        val minV = when (metric) {
            HeatmapMetric.SIGNAL_STRENGTH -> -95f
            else -> cells.minOf { it.value }
        }
        val maxV = when (metric) {
            HeatmapMetric.SIGNAL_STRENGTH -> -35f
            else -> cells.maxOf { it.value }.coerceAtLeast(minV + 0.01f)
        }
        val span = (maxV - minV).coerceAtLeast(0.01f)

        val normalizedCells = cells.map { cell ->
            cell.copy(normalizedIntensity = ((cell.value - minV) / span).coerceIn(0f, 1f))
        }

        return HeatmapGrid(
            floorId = floor.id,
            metric = metric,
            minWorldX = 0f,
            minWorldY = 0f,
            cellSizeMeters = cellSizeMeters,
            cols = cols,
            rows = rows,
            cells = normalizedCells,
            minValue = minV,
            maxValue = maxV
        )
    }

    private fun generateMagneticHeatmap(
        floor: FloorEntity,
        findings: List<ReconFindingEntity>,
        cols: Int,
        rows: Int,
        cellSizeMeters: Float
    ): HeatmapGrid {
        val magPoints = findings.filter { it.moduleType == "MAGNETOMETER" && it.floorId == floor.id }
        if (magPoints.isEmpty()) {
            return HeatmapGrid(floor.id, HeatmapMetric.MAGNETIC_ANOMALY, 0f, 0f, cellSizeMeters, cols, rows, emptyList(), 0f, 0f)
        }
        val cells = mutableListOf<HeatmapCell>()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val wx = (c + 0.5f) * cellSizeMeters
                val wy = (r + 0.5f) * cellSizeMeters
                val near = magPoints.filter { hypot(it.x - wx, it.y - wy) <= cellSizeMeters * 3f }
                if (near.isEmpty()) continue
                val avg = near.map { it.measuredValue }.average().toFloat()
                cells.add(HeatmapCell(c, r, wx, wy, avg, 0f, near.size))
            }
        }
        val minV = cells.minOfOrNull { it.value } ?: 0f
        val maxV = (cells.maxOfOrNull { it.value } ?: 1f).coerceAtLeast(minV + 1f)
        val norm = cells.map { it.copy(normalizedIntensity = ((it.value - minV) / (maxV - minV)).coerceIn(0f, 1f)) }
        return HeatmapGrid(floor.id, HeatmapMetric.MAGNETIC_ANOMALY, 0f, 0f, cellSizeMeters, cols, rows, norm, minV, maxV)
    }
}
