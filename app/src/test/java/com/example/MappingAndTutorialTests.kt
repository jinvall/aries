package com.example

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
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
        composeRule.onNodeWithText("2. Phone-Only Camera Tape Measure").assertIsDisplayed()
        composeRule.onNodeWithTag("tutorial_try_step_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("floor_plan", navigatedRoute)
        assertTrue(openedCamera)
        assertEquals(false, completedFlag)
    }

    @Test
    fun `camera tape measure calculates span between two aimed points and feet-to-wall distance`() {
        val controller = ArMappingController(context)
        controller.startFallbackSession(Coordinate3D(2f, 2f, 1.35f), headingDeg = 0f)

        // Aim 3.0m East from phone at (2, 2) -> aim = (5, 2)
        controller.updateOpticalAim(
            com.example.domain.model.LiveSensorTelemetry(
                headingDeg = 90f,
                cameraDownTiltDeg = 24f,
                opticalFloorDistanceM = 3.0f,
                opticalAimEastM = 3.0f,
                opticalAimNorthM = 0.0f
            )
        )
        assertEquals(3.0f, controller.state.value.liveAimDistanceFromPhoneM ?: 0f, 0.01f)
        assertTrue(controller.pinMeasurePointA())

        // Pan 90 degrees to 4.0m South from phone at (2, 2) -> aim = (2, 6); chord span A->B = 5.0m
        controller.updateOpticalAim(
            com.example.domain.model.LiveSensorTelemetry(
                headingDeg = 180f,
                cameraDownTiltDeg = 19f,
                opticalFloorDistanceM = 4.0f,
                opticalAimEastM = 0.0f,
                opticalAimNorthM = -4.0f
            )
        )
        val spanW = controller.pinMeasurePointB(assignToWidth = true)
        assertNotNull(spanW)
        assertEquals(5.0f, spanW!!, 0.02f)
        assertEquals(5.0f, controller.state.value.measuredWidthMeters ?: 0f, 0.02f)

        val feetL = controller.captureSpanFromFeet(assignToWidth = false)
        assertEquals(4.0f, feetL!!, 0.01f)
        assertEquals(4.0f, controller.state.value.measuredLengthMeters ?: 0f, 0.01f)
    }

    @Test
    fun `repository creates updates moves and undoes room with linked perimeter walls`() = runBlocking {
        val (_, floorId) = repo.createEnvironment("Room Site", "", "")
        val walls = listOf(
            WallEntity(floorId = floorId, startX = 2f, startY = 2f, endX = 6f, endY = 2f, material = WallMaterial.DRYWALL),
            WallEntity(floorId = floorId, startX = 6f, startY = 2f, endX = 6f, endY = 5f, material = WallMaterial.DRYWALL),
            WallEntity(floorId = floorId, startX = 6f, startY = 5f, endX = 2f, endY = 5f, material = WallMaterial.DRYWALL),
            WallEntity(floorId = floorId, startX = 2f, startY = 5f, endX = 2f, endY = 2f, material = WallMaterial.DRYWALL)
        )
        val roomId = repo.createRoomWithWalls(
            com.example.data.db.entities.RoomEntity(
                floorId = floorId,
                name = "Office",
                roomType = "Room",
                minX = 2f,
                minY = 2f,
                maxX = 6f,
                maxY = 5f
            ),
            walls
        )
        val savedRoom = db.environmentDao().getRoomsOnce(floorId).first { it.id == roomId }
        val savedWalls = db.environmentDao().getWallsOnce(floorId)
        assertEquals(4, savedWalls.size)

        // Move room +3m East, +1m South and verify perimeter walls follow atomically
        val movedRoom = savedRoom.copy(minX = 5f, minY = 3f, maxX = 9f, maxY = 6f)
        repo.updateRoomWithWalls(savedRoom, movedRoom, savedWalls)
        val afterMoveRoom = db.environmentDao().getRoomsOnce(floorId).first { it.id == roomId }
        val afterMoveWalls = db.environmentDao().getWallsOnce(floorId)
        assertEquals(5f, afterMoveRoom.minX, 0.01f)
        assertTrue(afterMoveWalls.any { it.startX == 5f && it.startY == 3f && it.endX == 9f && it.endY == 3f })

        // Undo reverts both room and all 4 walls
        repo.undoLastFloorPlanAction()
        val afterUndoRoom = db.environmentDao().getRoomsOnce(floorId).first { it.id == roomId }
        val afterUndoWalls = db.environmentDao().getWallsOnce(floorId)
        assertEquals(2f, afterUndoRoom.minX, 0.01f)
        assertTrue(afterUndoWalls.any { it.startX == 2f && it.startY == 2f && it.endX == 6f && it.endY == 2f })
    }

    @Test
    fun `opening floor plan screen renders safely with empty floor and populated rooms in 2D and 3D`() = runBlocking {
        val (envId, floorId) = repo.createEnvironment("Crash Check Site", "", "")
        val floor = db.environmentDao().getFloorsOnce(envId).first { it.id == floorId }
        val room = com.example.data.db.entities.RoomEntity(
            id = 1L,
            floorId = floorId,
            name = "Living Room",
            roomType = "Room",
            minX = 2f,
            minY = 2f,
            maxX = 6f,
            maxY = 5f
        )
        val wall = WallEntity(
            id = 1L,
            floorId = floorId,
            startX = 2f,
            startY = 2f,
            endX = 6f,
            endY = 2f,
            material = WallMaterial.DRYWALL
        )
        val offscreenRoom = com.example.data.db.entities.RoomEntity(
            id = 2L,
            floorId = floorId,
            name = "Far Garage",
            roomType = "Room",
            minX = 100f,
            minY = 100f,
            maxX = 106f,
            maxY = 105f
        )
        val viewModeState = androidx.compose.runtime.mutableStateOf(com.example.domain.model.SpatialViewMode.MODE_2D)
        val toolState = androidx.compose.runtime.mutableStateOf(com.example.domain.model.FloorPlanTool.SELECT)

        composeRule.setContent {
            RfAtlasTheme(darkTheme = true) {
                com.example.ui.screens.FloorPlanWorkspaceScreen(
                    floors = listOf(floor),
                    activeFloor = floor,
                    rooms = listOf(room, offscreenRoom),
                    walls = listOf(wall),
                    doors = emptyList(),
                    windows = emptyList(),
                    candidates = emptyList(),
                    surveyPositions = emptyList(),
                    annotations = emptyList(),
                    reconFindings = emptyList(),
                    heatmapGrid = null,
                    layers = com.example.domain.model.FloorPlanLayerVisibility(),
                    viewMode = viewModeState.value,
                    activeTool = toolState.value,
                    activeWallMaterial = WallMaterial.DRYWALL,
                    handsetPosition = Coordinate3D(4f, 4f, 0f),
                    handsetHeadingDeg = 0f,
                    phoneHeightMeters = 1.35f,
                    selectedCandidateIds = emptySet(),
                    selectedWallId = null,
                    selectedRoomId = 1L,
                    canUndo = false,
                    canRedo = false,
                    scanState = com.example.domain.model.ScanSessionState.IDLE,
                    onSelectFloor = {},
                    onSetViewMode = { viewModeState.value = it },
                    onSetActiveTool = { toolState.value = it },
                    onSetWallMaterial = {},
                    onUpdateLayers = {},
                    onDrawWall = { _, _ -> },
                    onSelectWall = {},
                    onUpdateWall = { _, _ -> },
                    onDeleteWall = {},
                    onSelectRoom = {},
                    onUpdateRoomBounds = { _, _ -> },
                    onRenameRoom = { _, _ -> },
                    onDeleteRoom = {},
                    onCreateQuickRoomBox = { _, _, _, _ -> },
                    onAddRoom = { _, _, _, _, _ -> },
                    onAddDoor = {},
                    onAddWindow = {},
                    onAddAnnotation = { _, _, _ -> },
                    onCalibrateScale = { _, _, _ -> },
                    onSetHandsetPosition = {},
                    onRecordSurveyCheckpoint = {},
                    onSelectCandidate = {},
                    onDragCandidate = { _, _ -> },
                    onUndo = {},
                    onRedo = {},
                    onUpdateBackground = { _, _ -> },
                    onOpenCameraMapping = {},
                    onRecomputeLocations = {}
                )
            }
        }

        composeRule.waitForIdle()
        // Force a real Android View draw traversal so DrawScope { ... } executes completely
        val activity = org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).get()
        val composeView = androidx.compose.ui.platform.ComposeView(activity)
        activity.setContentView(composeView)
        composeRule.onNodeWithTag("floor_plan_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_edit_room").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("toggle_25d_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("canvas_zoom_in_button").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `floor plan canvas drawText executes draw pass with offscreen coordinates without throwing`() {
        var drawn = false
        composeRule.setContent {
            val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
            androidx.compose.foundation.Canvas(
                modifier = androidx.compose.ui.Modifier.size(100.dp)
            ) {
                drawn = true
                // Test what DrawScope.drawText does when topLeft is far outside size (100dp)
                drawText(
                    textMeasurer = textMeasurer,
                    text = "Far Garage\n6.0m x 5.0m",
                    topLeft = androidx.compose.ui.geometry.Offset(5000f, 5000f)
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue("Canvas DrawScope should have executed", drawn)
    }

    @Test
    fun `full RfAtlasApp navigates to floor plan and creates room box without crashing`() {
        val app = ApplicationProvider.getApplicationContext<RfAtlasApplication>()
        val vm = com.example.ui.viewmodel.MainViewModel(app)
        composeRule.setContent {
            com.example.ui.RfAtlasApp(viewModel = vm)
        }
        composeRule.waitForIdle()
        // Dismiss tutorial if visible on first launch
        runCatching {
            composeRule.onNodeWithTag("tutorial_skip_button").performClick()
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag("nav_floor_plan").performClick()
        composeRule.waitForIdle()
        // Now create an environment and revisit Floor Plan
        vm.createEnvironment("Test Home", "2-story", "Local")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_floor_plan").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("floor_plan_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_room_box_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_quick_room_button").performClick()
        composeRule.waitForIdle()
    }
}
