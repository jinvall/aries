package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.RfReconDatabase
import com.example.data.db.entities.WallEntity
import com.example.data.oui.OuiDatabase
import com.example.data.repository.RfAtlasRepository
import com.example.domain.model.Coordinate3D
import com.example.domain.model.WallMaterial
import com.example.engine.intelligence.DeviceCorrelationEngine
import com.example.engine.mac.MacAddressAnalyzer
import com.example.engine.mapping.ArMappingController
import com.example.engine.mapping.DiscoveredWallCandidate
import com.example.engine.mapping.FloorPlanEngine
import com.example.engine.spatial.LocationEstimator
import com.example.ui.components.TutorialOverlayDialog
import com.example.ui.theme.RfAtlasTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MappingAndTutorialTests {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: RfReconDatabase
    private lateinit var floorPlanEngine: FloorPlanEngine
    private lateinit var repo: RfAtlasRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RfReconDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        floorPlanEngine = FloorPlanEngine()
        val macAnalyzer = MacAddressAnalyzer(OuiDatabase(context))
        val estimator = LocationEstimator(floorPlanEngine)
        val correlation = DeviceCorrelationEngine(db.deviceDao(), db.surveyDao(), macAnalyzer)
        repo = RfAtlasRepository(db, floorPlanEngine, estimator, correlation)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `ar controller avoids play store install binding and plots closed room corners via imu fallback`() {
        val controller = ArMappingController(context)
        val avail = controller.checkAvailability()
        assertFalse(avail.arCoreAvailable)
        assertTrue(avail.arCoreStatusMessage.contains("fallback", ignoreCase = true))

        controller.startFallbackSession(Coordinate3D(1f, 1f, 1.25f), headingDeg = 90f)
        assertTrue(controller.state.value.trackingActive)

        // Plot a 4m x 3m room perimeter
        controller.captureAnchorPoint() // (1,1)
        controller.nudgePoseCartesian(4f, 0f)
        controller.captureAnchorPoint() // (5,1)
        controller.nudgePoseCartesian(0f, 3f)
        controller.captureAnchorPoint() // (5,4)
        controller.nudgePoseCartesian(-4f, 0f)
        controller.captureAnchorPoint() // (1,4)
        assertEquals(4, controller.state.value.capturedCorners.size)

        // Undo and re-add
        controller.undoLastCapturedCorner()
        assertEquals(3, controller.state.value.capturedCorners.size)
        controller.captureAnchorPoint()

        val walls = controller.buildWallsFromCapturedCorners(floorId = 1L, closeLoop = true)
        assertEquals(4, walls.size)
        assertEquals(1f, walls.last().endX, 0.01f)
        assertEquals(1f, walls.last().endY, 0.01f)
    }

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
        // Larger duplicate observation at roughly same midpoint replaces smaller duplicate
        val c1Bigger = c1.copy(id = "p2", lengthMeters = 2.25f)
        ArMappingController.mergeDiscoveredWallCandidate(map, c1Bigger)
        assertEquals(1, map.size)
        assertEquals(2.25f, map.values.first().lengthMeters, 0.01f)
    }

    @Test
    fun `floor plan engine snaps corners, hits nearest wall, and repository undo redo restores wall edit`() = runBlocking {
        val (_, floorId) = repo.createEnvironment("Edit Site", "", "")
        val id1 = repo.addWall(
            WallEntity(floorId = floorId, startX = 1f, startY = 1f, endX = 5f, endY = 1f, material = WallMaterial.DRYWALL)
        )
        val wall1 = db.environmentDao().getWallsOnce(floorId).first { it.id == id1 }

        // Snapping within 0.35m locks right onto (5, 1)
        val (snapped, didSnap) = floorPlanEngine.snapToNearbyVertexOrGrid(
            point = Coordinate3D(5.18f, 1.12f, 0f),
            walls = listOf(wall1)
        )
        assertTrue(didSnap)
        assertEquals(5.0f, snapped.x, 0.001f)
        assertEquals(1.0f, snapped.y, 0.001f)

        // Hit-test selects wall1
        val hit = floorPlanEngine.nearestWallHit(Coordinate3D(3f, 1.25f, 0f), listOf(wall1))
        assertEquals(wall1.id, hit?.id)

        // Fine-tune wall endpoint & material, then verify undo & redo
        val edited = wall1.copy(endX = 6.5f, material = WallMaterial.CONCRETE)
        repo.updateWall(wall1, edited)
        assertEquals(6.5f, db.environmentDao().getWallsOnce(floorId).first().endX, 0.01f)
        assertEquals(WallMaterial.CONCRETE, db.environmentDao().getWallsOnce(floorId).first().material)

        repo.undoLastFloorPlanAction()
        assertEquals(5.0f, db.environmentDao().getWallsOnce(floorId).first().endX, 0.01f)
        assertEquals(WallMaterial.DRYWALL, db.environmentDao().getWallsOnce(floorId).first().material)

        repo.redoLastFloorPlanAction()
        assertEquals(6.5f, db.environmentDao().getWallsOnce(floorId).first().endX, 0.01f)
    }

    @Test
    fun `tutorial overlay navigates steps and invokes try-step and completion callbacks`() {
        var navigatedRoute: String? = null
        var openedCamera = false
        var completedFlag: Boolean? = null

        composeRule.setContent {
            RfAtlasTheme(darkTheme = true) {
                TutorialOverlayDialog(
                    onNavigateAndClose = { route, cam ->
                        navigatedRoute = route
                        openedCamera = cam
                    },
                    onDismiss = { markCompleted ->
                        completedFlag = markCompleted
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("1. Project & Multi-Floor Setup").assertIsDisplayed()
        composeRule.onNodeWithTag("tutorial_next_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2. Automated Corner & Wall Mapping").assertIsDisplayed()
        composeRule.onNodeWithTag("tutorial_try_step_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("floor_plan", navigatedRoute)
        assertTrue(openedCamera)
        assertEquals(false, completedFlag)
    }
}
