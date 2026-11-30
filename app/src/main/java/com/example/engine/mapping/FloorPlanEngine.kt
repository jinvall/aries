package com.example.engine.mapping

import androidx.compose.ui.geometry.Offset
import com.example.data.db.entities.DoorEntity
import com.example.data.db.entities.RoomEntity
import com.example.data.db.entities.WallEntity
import com.example.data.db.entities.WindowEntity
import com.example.domain.model.Coordinate3D
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.sin

sealed interface FloorPlanAction {
    data class AddWall(val wall: WallEntity) : FloorPlanAction
    data class RemoveWall(val wall: WallEntity) : FloorPlanAction
    data class UpdateWall(val oldWall: WallEntity, val newWall: WallEntity) : FloorPlanAction
    data class AddRoom(val room: RoomEntity) : FloorPlanAction
    data class RemoveRoom(val room: RoomEntity) : FloorPlanAction
    data class AddRoomWithWalls(val room: RoomEntity, val walls: List<WallEntity>) : FloorPlanAction
    data class RemoveRoomWithWalls(val room: RoomEntity, val walls: List<WallEntity>) : FloorPlanAction
    data class UpdateRoomAndWalls(
        val oldRoom: RoomEntity,
        val newRoom: RoomEntity,
        val wallUpdates: List<Pair<WallEntity, WallEntity>>
    ) : FloorPlanAction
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

data class RoomSnapResult(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val snapGuideX: Float? = null,
    val snapGuideY: Float? = null
)

/**
 * Pure spatial geometry, coordinate transform, wall-attenuation raycast,
 * 2.5D projection, room drag/attach snapping, and Undo/Redo stack engine (Sections 4 & 5).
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

    /**
     * Snaps a world point to the nearest existing wall corner within [vertexSnapRadiusMeters]
     * so multi-wall rooms close seamlessly; otherwise snaps to [gridStepMeters] (default 0.25m).
     */
    fun snapToNearbyVertexOrGrid(
        point: Coordinate3D,
        walls: List<WallEntity>,
        excludeWallId: Long? = null,
        gridStepMeters: Float = 0.25f,
        vertexSnapRadiusMeters: Float = 0.35f
    ): Pair<Coordinate3D, Boolean> {
        var bestVertex: Coordinate3D? = null
        var bestDist = vertexSnapRadiusMeters
        for (w in walls) {
            if (excludeWallId != null && w.id == excludeWallId) continue
            val s = Coordinate3D(w.startX, w.startY, point.z)
            val d1 = point.distance2D(s)
            if (d1 <= bestDist) {
                bestDist = d1
                bestVertex = s
            }
            val e = Coordinate3D(w.endX, w.endY, point.z)
            val d2 = point.distance2D(e)
            if (d2 <= bestDist) {
                bestDist = d2
                bestVertex = e
            }
        }
        if (bestVertex != null) return bestVertex to true

        val gx = round(point.x / gridStepMeters) * gridStepMeters
        val gy = round(point.y / gridStepMeters) * gridStepMeters
        return point.copy(x = gx, y = gy) to false
    }

    /**
     * Snaps a dragged room's position magnetically to adjacent rooms' edges (left/right/top/bottom)
     * within [snapRadiusMeters] so rooms lock flush side-by-side. Falls back to 0.25m grid snap.
     */
    fun snapRoomDragToNeighbors(
        desiredMinX: Float,
        desiredMinY: Float,
        width: Float,
        height: Float,
        otherRooms: List<RoomEntity>,
        snapRadiusMeters: Float = 0.45f,
        gridStepMeters: Float = 0.25f
    ): RoomSnapResult {
        var bestDx = 0f
        var bestDistX = snapRadiusMeters
        var guideX: Float? = null

        var bestDy = 0f
        var bestDistY = snapRadiusMeters
        var guideY: Float? = null

        val desiredMaxX = desiredMinX + width
        val desiredMaxY = desiredMinY + height

        for (other in otherRooms) {
            val oMinX = minOf(other.minX, other.maxX)
            val oMaxX = maxOf(other.minX, other.maxX)
            val oMinY = minOf(other.minY, other.maxY)
            val oMaxY = maxOf(other.minY, other.maxY)

            // X-axis alignment candidates: attach left->right, right->left, or flush align left/right
            val xCandidates = listOf(
                (oMaxX - desiredMinX) to oMaxX,
                (oMinX - desiredMaxX) to oMinX,
                (oMinX - desiredMinX) to oMinX,
                (oMaxX - desiredMaxX) to oMaxX
            )
            for ((dx, lineX) in xCandidates) {
                if (abs(dx) < bestDistX) {
                    bestDistX = abs(dx)
                    bestDx = dx
                    guideX = lineX
                }
            }

            // Y-axis alignment candidates: attach top->bottom, bottom->top, or flush align top/bottom
            val yCandidates = listOf(
                (oMaxY - desiredMinY) to oMaxY,
                (oMinY - desiredMaxY) to oMinY,
                (oMinY - desiredMinY) to oMinY,
                (oMaxY - desiredMaxY) to oMaxY
            )
            for ((dy, lineY) in yCandidates) {
                if (abs(dy) < bestDistY) {
                    bestDistY = abs(dy)
                    bestDy = dy
                    guideY = lineY
                }
            }
        }

        val finalMinX = if (guideX != null) {
            desiredMinX + bestDx
        } else {
            round(desiredMinX / gridStepMeters) * gridStepMeters
        }
        val finalMinY = if (guideY != null) {
            desiredMinY + bestDy
        } else {
            round(desiredMinY / gridStepMeters) * gridStepMeters
        }
        return RoomSnapResult(
            minX = finalMinX,
            minY = finalMinY,
            maxX = finalMinX + width,
            maxY = finalMinY + height,
            snapGuideX = guideX,
            snapGuideY = guideY
        )
    }

    /**
     * Snaps an individual room edge coordinate to any neighboring room edge within [snapRadiusMeters],
     * otherwise snaps to 0.25m grid.
     */
    fun snapScalarEdgeToNeighbors(
        value: Float,
        isXAxis: Boolean,
        otherRooms: List<RoomEntity>,
        snapRadiusMeters: Float = 0.40f,
        gridStepMeters: Float = 0.25f
    ): Pair<Float, Float?> {
        var bestVal = value
        var bestDist = snapRadiusMeters
        var guide: Float? = null
        for (r in otherRooms) {
            val a = if (isXAxis) r.minX else r.minY
            val b = if (isXAxis) r.maxX else r.maxY
            if (abs(a - value) < bestDist) {
                bestDist = abs(a - value)
                bestVal = a
                guide = a
            }
            if (abs(b - value) < bestDist) {
                bestDist = abs(b - value)
                bestVal = b
                guide = b
            }
        }
        if (guide != null) return bestVal to guide
        return (round(value / gridStepMeters) * gridStepMeters) to null
    }

    /**
     * Chooses clean non-overlapping coordinates for a newly created room:
     * attaches directly East of [anchorRoom] (or the right-most existing room) if rooms exist,
     * otherwise places at (2.0m, 2.0m).
     */
    fun suggestNextRoomBounds(
        widthMeters: Float,
        heightMeters: Float,
        existingRooms: List<RoomEntity>,
        anchorRoom: RoomEntity? = null
    ): RoomSnapResult {
        val w = widthMeters.coerceIn(1.2f, 40f)
        val h = heightMeters.coerceIn(1.2f, 40f)
        if (existingRooms.isEmpty()) {
            return RoomSnapResult(2.0f, 2.0f, 2.0f + w, 2.0f + h)
        }
        val ref = anchorRoom ?: existingRooms.maxByOrNull { maxOf(it.minX, it.maxX) }!!
        val startX = maxOf(ref.minX, ref.maxX)
        val startY = minOf(ref.minY, ref.maxY)
        return RoomSnapResult(startX, startY, startX + w, startY + h)
    }

    /**
     * Finds walls belonging to a room's 4 perimeter edges (within [tol] meters) so dragging or
     * resizing the room moves its walls atomically.
     */
    fun findRoomPerimeterWalls(
        room: RoomEntity,
        walls: List<WallEntity>,
        tol: Float = 0.12f
    ): List<WallEntity> {
        val rMinX = minOf(room.minX, room.maxX)
        val rMaxX = maxOf(room.minX, room.maxX)
        val rMinY = minOf(room.minY, room.maxY)
        val rMaxY = maxOf(room.minY, room.maxY)
        return walls.filter { w ->
            val onTop = abs(w.startY - rMinY) <= tol && abs(w.endY - rMinY) <= tol &&
                minOf(w.startX, w.endX) >= rMinX - tol && maxOf(w.startX, w.endX) <= rMaxX + tol
            val onBottom = abs(w.startY - rMaxY) <= tol && abs(w.endY - rMaxY) <= tol &&
                minOf(w.startX, w.endX) >= rMinX - tol && maxOf(w.startX, w.endX) <= rMaxX + tol
            val onLeft = abs(w.startX - rMinX) <= tol && abs(w.endX - rMinX) <= tol &&
                minOf(w.startY, w.endY) >= rMinY - tol && maxOf(w.startY, w.endY) <= rMaxY + tol
            val onRight = abs(w.startX - rMaxX) <= tol && abs(w.endX - rMaxX) <= tol &&
                minOf(w.startY, w.endY) >= rMinY - tol && maxOf(w.startY, w.endY) <= rMaxY + tol
            onTop || onBottom || onLeft || onRight
        }
    }

    /**
     * Maps a wall's endpoints from [oldRoom] coordinate box into [newRoom] coordinate box
     * so dragging OR resizing a room cleanly moves/scales its perimeter walls.
     */
    fun transformWallForRoomChange(
        wall: WallEntity,
        oldRoom: RoomEntity,
        newRoom: RoomEntity
    ): WallEntity {
        val oldW = (oldRoom.maxX - oldRoom.minX).coerceAtLeast(0.1f)
        val oldH = (oldRoom.maxY - oldRoom.minY).coerceAtLeast(0.1f)
        val newW = (newRoom.maxX - newRoom.minX).coerceAtLeast(0.1f)
        val newH = (newRoom.maxY - newRoom.minY).coerceAtLeast(0.1f)

        fun mapX(x: Float): Float = newRoom.minX + ((x - oldRoom.minX) / oldW) * newW
        fun mapY(y: Float): Float = newRoom.minY + ((y - oldRoom.minY) / oldH) * newH

        return wall.copy(
            startX = mapX(wall.startX),
            startY = mapY(wall.startY),
            endX = mapX(wall.endX),
            endY = mapY(wall.endY)
        )
    }

    fun nearestWallHit(
        point: Coordinate3D,
        walls: List<WallEntity>,
        maxDistanceMeters: Float = 0.45f
    ): WallEntity? {
        var best: WallEntity? = null
        var bestDist = maxDistanceMeters
        for (w in walls) {
            val d = pointToSegmentDistance(point.x, point.y, w.startX, w.startY, w.endX, w.endY)
            if (d <= bestDist) {
                bestDist = d
                best = w
            }
        }
        return best
    }

    fun pointToSegmentDistance(
        px: Float, py: Float,
        ax: Float, ay: Float,
        bx: Float, by: Float
    ): Float {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = ax + t * dx
        val projY = ay + t * dy
        return hypot(px - projX, py - projY)
    }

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
        return rooms.lastOrNull { r ->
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
