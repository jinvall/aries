package com.example

import com.example.data.db.entities.RoomEntity
import com.example.data.db.entities.WallEntity
import com.example.domain.model.Coordinate3D
import com.example.domain.model.WallMaterial
import com.example.engine.mapping.ArMappingController
import com.example.engine.mapping.DiscoveredWallCandidate
import com.example.engine.mapping.FloorPlanAction
import com.example.engine.mapping.FloorPlanEngine
import com.example.engine.spatial.SensorFusionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class MappingUnitTests {

    private val engine = FloorPlanEngine()

    @Test
    fun `vertical plane extraction projects and deduplicates ar wall candidates`() {
        val c1 = ArMappingController.extractWallCandidateFromVerticalPlaneData(
            id = "p1",
            centerX = 3f,
            centerY = 1.2f,
            centerZ = -4f,
            xAxisX = 1f,
            xAxisZ = 0f,
            extentX = 2.0f
        )
        assertNotNull(c1)
        assertEquals(2.0f, c1!!.start.x, 0.01f)
        assertEquals(4.0f, c1.end.x, 0.01f)
        assertEquals(4.0f, c1.start.y, 0.01f)

        val map = LinkedHashMap<String, DiscoveredWallCandidate>()
        ArMappingController.mergeDiscoveredWallCandidate(map, c1)
        val c1Bigger = c1.copy(id = "p2", lengthMeters = 2.25f)
        ArMappingController.mergeDiscoveredWallCandidate(map, c1Bigger)
        assertEquals(1, map.size)
        assertEquals(2.25f, map.values.first().lengthMeters, 0.01f)
    }

    @Test
    fun `corner vertex snapping locks to nearby wall endpoint and otherwise snaps to grid`() {
        val w1 = WallEntity(id = 1, floorId = 1, startX = 1f, startY = 1f, endX = 5f, endY = 1f, material = WallMaterial.DRYWALL)
        val (snappedVertex, didSnap) = engine.snapToNearbyVertexOrGrid(Coordinate3D(5.18f, 1.12f, 0f), listOf(w1))
        assertTrue(didSnap)
        assertEquals(5.0f, snappedVertex.x, 0.001f)
        assertEquals(1.0f, snappedVertex.y, 0.001f)

        val (snappedGrid, didSnapGrid) = engine.snapToNearbyVertexOrGrid(Coordinate3D(2.38f, 3.62f, 0f), listOf(w1))
        assertFalse(didSnapGrid)
        assertEquals(2.5f, snappedGrid.x, 0.001f)
        assertEquals(3.5f, snappedGrid.y, 0.001f)
    }

    @Test
    fun `nearest wall hit and update wall undo redo actions behave accurately`() {
        val w1 = WallEntity(id = 10, floorId = 1, startX = 0f, startY = 0f, endX = 6f, endY = 0f, material = WallMaterial.DRYWALL)
        val w2 = WallEntity(id = 11, floorId = 1, startX = 6f, startY = 0f, endX = 6f, endY = 4f, material = WallMaterial.CONCRETE)
        val hit = engine.nearestWallHit(Coordinate3D(3f, 0.25f, 0f), listOf(w1, w2))
        assertEquals(10L, hit?.id)

        val updated = w1.copy(endX = 7f, material = WallMaterial.BRICK)
        engine.recordAction(FloorPlanAction.UpdateWall(oldWall = w1, newWall = updated))
        val undone = engine.popUndo() as FloorPlanAction.UpdateWall
        assertEquals(6f, undone.oldWall.endX, 0.001f)
        val redone = engine.popRedo() as FloorPlanAction.UpdateWall
        assertEquals(7f, redone.newWall.endX, 0.001f)
    }

    @Test
    fun `optical floor raycast computes horizontal distance from camera tilt and returns null above horizon`() {
        val invSqrt2 = (1.0 / sqrt(2.0)).toFloat()
        // Pointing North at 45 deg down from 1.40m height -> floor hit is 1.40m ahead
        val hit = SensorFusionEngine.computeOpticalFloorRaycast(
            dirEast = 0f,
            dirNorth = invSqrt2,
            dirUp = -invSqrt2,
            holdHeightMeters = 1.40f
        )
        assertEquals(45.0f, hit.downTiltDeg, 0.2f)
        assertNotNull(hit.floorDistanceMeters)
        assertEquals(1.40f, hit.floorDistanceMeters!!, 0.02f)
        assertEquals(1.40f, hit.northMeters!!, 0.02f)
        assertEquals(0.0f, hit.eastMeters!!, 0.02f)

        // Pointing level (horizon) returns null floor intersection
        val horizonHit = SensorFusionEngine.computeOpticalFloorRaycast(
            dirEast = 1f,
            dirNorth = 0f,
            dirUp = 0f,
            holdHeightMeters = 1.40f
        )
        assertNull(horizonHit.floorDistanceMeters)
    }

    @Test
    fun `room drag snaps flush to neighbor edges and suggests non-overlapping placement`() {
        val room1 = RoomEntity(id = 1, floorId = 1, name = "Living", roomType = "Room", minX = 2f, minY = 2f, maxX = 6f, maxY = 5f)
        val room2 = RoomEntity(id = 2, floorId = 1, name = "Kitchen", roomType = "Room", minX = 6.2f, minY = 2.15f, maxX = 10.2f, maxY = 5.15f)

        val snapped = engine.snapRoomDragToNeighbors(
            desiredMinX = room2.minX,
            desiredMinY = room2.minY,
            width = 4f,
            height = 3f,
            otherRooms = listOf(room1)
        )
        assertEquals(6.0f, snapped.minX, 0.001f)
        assertEquals(2.0f, snapped.minY, 0.001f)
        assertEquals(6.0f, snapped.snapGuideX)
        assertEquals(2.0f, snapped.snapGuideY)

        // Next suggested room attaches to the right without overlapping room1
        val next = engine.suggestNextRoomBounds(widthMeters = 4f, heightMeters = 3f, existingRooms = listOf(room1), anchorRoom = room1)
        assertEquals(6.0f, next.minX, 0.001f)
        assertEquals(2.0f, next.minY, 0.001f)
    }
}
