package com.example.engine.mapping

import androidx.compose.ui.geometry.Offset
import com.example.data.db.entities.DoorEntity
import com.example.data.db.entities.RoomEntity
import com.example.data.db.entities.WallEntity
import com.example.data.db.entities.WindowEntity
import com.example.domain.model.Coordinate3D
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

sealed interface FloorPlanAction {
    data class AddWall(val wall: WallEntity) : FloorPlanAction
    data class RemoveWall(val wall: WallEntity) : FloorPlanAction
    data class AddRoom(val room: RoomEntity) : FloorPlanAction
    data class RemoveRoom(val room: RoomEntity) : FloorPlanAction
    data class AddDoor(val door: DoorEntity) : FloorPlanAction
    data class RemoveDoor(val door: DoorEntity) : FloorPlanAction
    data class AddWindow(val window: WindowEntity) : FloorPlanAction
    data class RemoveWindow(val window: WindowEntity) : FloorPlanAction
    data class MoveCandidateMarker(
        val candidateId: Long,
        val oldX: Float?,
        val oldY: Float?,
        val oldZ: Float?,
        val newX: Float,
        val newY: Float,
        val newZ: Float?
    ) : FloorPlanAction
}

/**
 * Pure spatial geometry, coordinate transform, wall-attenuation raycast,
 * 2.5D projection, and Undo/Redo stack engine (Sections 4 & 5).
 */
class FloorPlanEngine {

    private val undoStack = ArrayDeque<FloorPlanAction>()
    private val redoStack = ArrayDeque<FloorPlanAction>()

    fun recordAction(action: FloorPlanAction) {
        undoStack.addLast(action)
        if (undoStack.size > 50) undoStack.removeFirst()
        redoStack.clear()
    }

    fun popUndo(): FloorPlanAction? {
        val action = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(action)
        return action
    }

    fun popRedo(): FloorPlanAction? {
        val action = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(action)
        return action
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()
    fun canRedo(): Boolean = redoStack.isNotEmpty()

    fun worldToScreen(
        worldX: Float,
        worldY: Float,
        scalePxPerMeter: Float,
        panOffsetPx: Offset
    ): Offset = Offset(
        x = worldX * scalePxPerMeter + panOffsetPx.x,
        y = worldY * scalePxPerMeter + panOffsetPx.y
    )

    fun screenToWorld(
        screenOffset: Offset,
        scalePxPerMeter: Float,
        panOffsetPx: Offset
    ): Coordinate3D {
        val safeScale = scalePxPerMeter.coerceAtLeast(1f)
        return Coordinate3D(
            x = (screenOffset.x - panOffsetPx.x) / safeScale,
            y = (screenOffset.y - panOffsetPx.y) / safeScale,
            z = 0f
        )
    }

    /**
     * Oblique / Isometric 2.5D projection preserving X, Y, and vertical Z elevation.
     */
    fun world3DToIso25D(
        point: Coordinate3D,
        scalePxPerMeter: Float,
        panOffsetPx: Offset,
        azimuthDeg: Float = 32f,
        elevationTilt: Float = 0.55f
    ): Offset {
        val rad = Math.toRadians(azimuthDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val rx = point.x * cosA - point.y * sinA
        val ry = (point.x * sinA + point.y * cosA) * elevationTilt - point.z * 0.92f
        return Offset(
            x = rx * scalePxPerMeter + panOffsetPx.x,
            y = ry * scalePxPerMeter + panOffsetPx.y
        )
    }

    fun wallLengthMeters(wall: WallEntity): Float =
        hypot(wall.endX - wall.startX, wall.endY - wall.startY)

    fun scaleCalibrationFactor(
        pointA: Coordinate3D,
        pointB: Coordinate3D,
        knownRealDistanceMeters: Float
    ): Float {
        val measured = pointA.distance2D(pointB)
        if (measured <= 0.001f || knownRealDistanceMeters <= 0.001f) return 1f
        return knownRealDistanceMeters / measured
    }

    /**
     * Counts how many walls intersect the straight-line RF path between two 2D points
     * and returns total estimated wall attenuation in dB for the target frequency band.
     */
    fun computeWallAttenuationDb(
        p1: Coordinate3D,
        p2: Coordinate3D,
        walls: List<WallEntity>,
        is5GhzOrHigher: Boolean
    ): Pair<Int, Float> {
        var count = 0
        var totalDb = 0f
        for (w in walls) {
            if (segmentsIntersect(p1.x, p1.y, p2.x, p2.y, w.startX, w.startY, w.endX, w.endY)) {
                count++
                totalDb += if (is5GhzOrHigher) w.material.attenuationDb5Ghz else w.material.attenuationDb24Ghz
            }
        }
        return count to totalDb
    }

    fun findContainingRoom(point: Coordinate3D, rooms: List<RoomEntity>): RoomEntity? {
        return rooms.firstOrNull { r ->
            val minX = minOf(r.minX, r.maxX)
            val maxX = maxOf(r.minX, r.maxX)
            val minY = minOf(r.minY, r.maxY)
            val maxY = maxOf(r.minY, r.maxY)
            point.x in minX..maxX && point.y in minY..maxY
        }
    }

    private fun segmentsIntersect(
        ax: Float, ay: Float, bx: Float, by: Float,
        cx: Float, cy: Float, dx: Float, dy: Float
    ): Boolean {
        fun ccw(p1x: Float, p1y: Float, p2x: Float, p2y: Float, p3x: Float, p3y: Float): Float {
            return (p3y - p1y) * (p2x - p1x) - (p2y - p1y) * (p3x - p1x)
        }
        val d1 = ccw(ax, ay, cx, cy, dx, dy)
        val d2 = ccw(bx, by, cx, cy, dx, dy)
        val d3 = ccw(ax, ay, bx, by, cx, cy)
        val d4 = ccw(ax, ay, bx, by, dx, dy)
        return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
    }
}
