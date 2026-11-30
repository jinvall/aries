package com.example

import com.example.data.db.entities.WallEntity
import com.example.domain.model.Coordinate3D
import com.example.domain.model.WallMaterial
import com.example.engine.mapping.ArMappingController
import com.example.engine.mapping.DiscoveredWallCandidate
import com.example.engine.mapping.FloorPlanAction
import com.example.engine.mapping.FloorPlanEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
