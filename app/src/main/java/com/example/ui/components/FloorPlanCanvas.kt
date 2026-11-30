package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DoorEntity
import com.example.data.db.entities.FloorEntity
import com.example.data.db.entities.ReconFindingEntity
import com.example.data.db.entities.RoomEntity
import com.example.data.db.entities.SurveyPositionEntity
import com.example.data.db.entities.UserAnnotationEntity
import com.example.data.db.entities.WallEntity
import com.example.data.db.entities.WindowEntity
import com.example.domain.model.Coordinate3D
import com.example.domain.model.DeviceCategory
import com.example.domain.model.FloorPlanLayerVisibility
import com.example.domain.model.FloorPlanTool
import com.example.domain.model.HeatmapGrid
import com.example.domain.model.RadioTechnology
import com.example.domain.model.SpatialViewMode
import com.example.engine.mapping.FloorPlanEngine
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.BleDeviceColor
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ProvenanceUserConfirmedColor
import com.example.ui.theme.ProvenanceUserEnteredColor
import com.example.ui.theme.SignalWeakCoral
import com.example.ui.theme.UnknownTxColor
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private enum class WallEndpointDrag { START, END }
private enum class RoomCornerHandle { TOP_LEFT, TOP_RIGHT, BOTTOM_RIGHT, BOTTOM_LEFT }

/**
 * Interactive 2D and 2.5D/3D Zoomable Spatial RF Canvas (Sections 5, 12, 15, 20).
 *
 * - Always supports 2-finger pinch-zoom & pan on every tool in both 2D and 2.5D/3D.
 * - Supports 1-finger 3D orbit & tilt in 2.5D mode plus quick +/-/Fit/Rotate HUD buttons.
 * - Supports dragging rooms and resizing room corners with magnetic neighbor edge-snapping
 *   and live snap guide lines (`EDIT_ROOM`).
 * - Supports endpoint dragging with corner snapping (`EDIT_WALL`), wall drawing, and device placement.
 */
@Composable
fun FloorPlanCanvas(
    floor: FloorEntity?,
    rooms: List<RoomEntity>,
    walls: List<WallEntity>,
    doors: List<DoorEntity>,
    windows: List<WindowEntity>,
    candidates: List<DeviceCandidateEntity>,
    surveyPositions: List<SurveyPositionEntity>,
    annotations: List<UserAnnotationEntity>,
    reconFindings: List<ReconFindingEntity>,
    heatmapGrid: HeatmapGrid?,
    layers: FloorPlanLayerVisibility,
    viewMode: SpatialViewMode,
    activeTool: FloorPlanTool,
    handsetPosition: Coordinate3D,
    handsetHeadingDeg: Float,
    phoneHeightMeters: Float,
    selectedCandidateIds: Set<Long>,
    calibrationPoints: List<Coordinate3D>,
    onTapWorld: (Coordinate3D) -> Unit,
    onDrawWallComplete: (Coordinate3D, Coordinate3D) -> Unit,
    onAddRoomRect: (Coordinate3D, Coordinate3D) -> Unit,
    onSelectCandidate: (Long) -> Unit,
    onDragCandidate: (Long, Coordinate3D) -> Unit,
    modifier: Modifier = Modifier,
    selectedWallId: Long? = null,
    onSelectWall: (Long?) -> Unit = {},
    onCommitWallEdit: (oldWall: WallEntity, newWall: WallEntity) -> Unit = { _, _ -> },
    selectedRoomId: Long? = null,
    onSelectRoom: (Long?) -> Unit = {},
    onCommitRoomBounds: (oldRoom: RoomEntity, newRoom: RoomEntity) -> Unit = { _, _ -> }
) {
    val engine = remember { FloorPlanEngine() }
    val textMeasurer = rememberTextMeasurer()

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var scalePxPerMeter by remember { mutableFloatStateOf(28f) }
    var panOffset by remember { mutableStateOf(Offset(48f, 48f)) }
    var isoAzimuthDeg by remember { mutableFloatStateOf(32f) }
    var isoElevationTilt by remember { mutableFloatStateOf(0.55f) }

    var draftStartWorld by remember { mutableStateOf<Coordinate3D?>(null) }
    var draftEndWorld by remember { mutableStateOf<Coordinate3D?>(null) }
    var draftSnappedVertex by remember { mutableStateOf<Coordinate3D?>(null) }
    var draggingCandidateId by remember { mutableStateOf<Long?>(null) }

    // Interactive wall endpoint fine-tuning state
    var editingOriginalWall by remember { mutableStateOf<WallEntity?>(null) }
    var editingEndpoint by remember { mutableStateOf<WallEndpointDrag?>(null) }
    var editingPreviewWall by remember { mutableStateOf<WallEntity?>(null) }

    // Interactive room drag / resize / snap-attach preview state
    var editingOriginalRoom by remember { mutableStateOf<RoomEntity?>(null) }
    var editingPreviewRoom by remember { mutableStateOf<RoomEntity?>(null) }
    var roomSnapGuideX by remember { mutableStateOf<Float?>(null) }
    var roomSnapGuideY by remember { mutableStateOf<Float?>(null) }

    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    val wallColor = MaterialTheme.colorScheme.onSurface
    val roomFill = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val bgColor = MaterialTheme.colorScheme.background

    fun toScreen(x: Float, y: Float, z: Float = 0f): Offset {
        return if (viewMode == SpatialViewMode.MODE_2D) {
            engine.worldToScreen(x, y, scalePxPerMeter, panOffset)
        } else {
            engine.world3DToIso25D(
                point = Coordinate3D(x, y, z),
                scalePxPerMeter = scalePxPerMeter,
                panOffsetPx = panOffset,
                azimuthDeg = isoAzimuthDeg,
                elevationTilt = isoElevationTilt
            )
        }
    }

    fun fitToFloor(size: IntSize) {
        if (size.width <= 0 || size.height <= 0) return
        val wM = (floor?.widthMeters ?: 18f).coerceAtLeast(4f)
        val hM = (floor?.heightMeters ?: 14f).coerceAtLeast(4f)
        val fit = minOf((size.width * 0.82f) / wM, (size.height * 0.82f) / hM).coerceIn(12f, 75f)
        scalePxPerMeter = fit
        panOffset = if (viewMode == SpatialViewMode.MODE_2_5D) {
            Offset(size.width * 0.45f, size.height * 0.24f)
        } else {
            Offset((size.width - wM * fit) / 2f, (size.height - hM * fit) / 2f)
        }
    }

    fun zoomAtCenter(factor: Float) {
        val oldScale = scalePxPerMeter
        val newScale = (oldScale * factor).coerceIn(8f, 150f)
        val cx = canvasSize.width * 0.5f
        val cy = canvasSize.height * 0.5f
        val ratio = newScale / oldScale
        panOffset = Offset(
            x = cx - (cx - panOffset.x) * ratio,
            y = cy - (cy - panOffset.y) * ratio
        )
        scalePxPerMeter = newScale
    }

    val visibleCandidates = remember(candidates, floor, layers) {
        candidates.filter { c ->
            if (c.markerHidden || c.markerRemovedFromPlot) return@filter false
            if (floor != null && c.assignedFloorId != null && c.assignedFloorId != floor.id) return@filter false
            when {
                c.isMarkedUnknown || c.category == DeviceCategory.UNKNOWN_TRANSMITTER -> layers.unknownTransmitters
                c.primaryTechnology == RadioTechnology.WIFI || c.primaryTechnology == RadioTechnology.WIFI_RTT -> layers.wifiDevices
                c.primaryTechnology == RadioTechnology.BLE || c.primaryTechnology == RadioTechnology.BLUETOOTH_CLASSIC -> layers.bluetoothDevices
                else -> true
            }
        }
    }

    // Build preview wall list when dragging/resizing a room so walls move smoothly with the room
    val renderedWalls = remember(walls, editingOriginalRoom, editingPreviewRoom, editingPreviewWall) {
        val origR = editingOriginalRoom
        val prevR = editingPreviewRoom
        val wallIdsToTransform = if (origR != null && prevR != null) {
            engine.findRoomPerimeterWalls(origR, walls).map { it.id }.toSet()
        } else emptySet()

        walls.map { raw ->
            when {
                editingPreviewWall?.id == raw.id -> editingPreviewWall!!
                origR != null && prevR != null && raw.id in wallIdsToTransform ->
                    engine.transformWallForRoomChange(raw, origR, prevR)
                else -> raw
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .clip(RoundedCornerShape(12.dp))
            .onSizeChanged { size ->
                if (canvasSize == IntSize.Zero && size.width > 0 && floor != null) {
                    fitToFloor(size)
                }
                canvasSize = size
            }
            .testTag("floor_plan_canvas")
    ) {
        if (viewMode == SpatialViewMode.MODE_2D && floor?.backgroundImageUri != null) {
            Image(
                painter = rememberAsyncImagePainter(Uri.parse(floor.backgroundImageUri)),
                contentDescription = "Floor plan background reference",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(floor.backgroundOpacity)
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(
                    activeTool, viewMode, scalePxPerMeter, panOffset,
                    visibleCandidates, walls, rooms, selectedWallId, selectedRoomId
                ) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val startOffset = firstDown.position
                        var wasMultiTouch = false
                        var dragStarted = false

                        // Determine single-finger drag mode lazily once touchSlop is crossed
                        var activeDragKind: String? = null // "PAN", "ORBIT_3D", "ROOM_MOVE", "ROOM_RESIZE", "WALL_EDIT", "DRAW_WALL", "ADD_ROOM", "DRAG_MARKER"
                        var roomDragStartWorld: Coordinate3D? = null
                        var roomOriginalAtStart: RoomEntity? = null
                        var roomResizeHandle: RoomCornerHandle? = null

                        fun prepareSingleFingerDrag() {
                            if (viewMode == SpatialViewMode.MODE_2_5D) {
                                activeDragKind = "ORBIT_3D"
                                return
                            }
                            when (activeTool) {
                                FloorPlanTool.SELECT -> {
                                    activeDragKind = "PAN"
                                }
                                FloorPlanTool.DRAG_MARKER -> {
                                    val hit = visibleCandidates.firstOrNull { c ->
                                        val mx = c.userConfirmedX ?: c.userAdjustedX ?: c.estimatedX
                                        val my = c.userConfirmedY ?: c.userAdjustedY ?: c.estimatedY
                                        if (mx != null && my != null) {
                                            val pt = toScreen(mx, my)
                                            hypot(pt.x - startOffset.x, pt.y - startOffset.y) <= 36f
                                        } else false
                                    }
                                    if (hit != null) {
                                        draggingCandidateId = hit.id
                                        activeDragKind = "DRAG_MARKER"
                                    } else {
                                        activeDragKind = "PAN"
                                    }
                                }
                                FloorPlanTool.EDIT_ROOM -> {
                                    // 1. Check 4 corner resize handles of selected room first
                                    val selRoom = rooms.find { it.id == selectedRoomId }
                                    var matchedHandle: RoomCornerHandle? = null
                                    if (selRoom != null) {
                                        val corners = listOf(
                                            RoomCornerHandle.TOP_LEFT to toScreen(selRoom.minX, selRoom.minY),
                                            RoomCornerHandle.TOP_RIGHT to toScreen(selRoom.maxX, selRoom.minY),
                                            RoomCornerHandle.BOTTOM_RIGHT to toScreen(selRoom.maxX, selRoom.maxY),
                                            RoomCornerHandle.BOTTOM_LEFT to toScreen(selRoom.minX, selRoom.maxY)
                                        )
                                        for ((handle, pt) in corners) {
                                            if (hypot(pt.x - startOffset.x, pt.y - startOffset.y) <= 38f) {
                                                matchedHandle = handle
                                                break
                                            }
                                        }
                                    }
                                    if (selRoom != null && matchedHandle != null) {
                                        editingOriginalRoom = selRoom
                                        editingPreviewRoom = selRoom
                                        roomOriginalAtStart = selRoom
                                        roomResizeHandle = matchedHandle
                                        activeDragKind = "ROOM_RESIZE"
                                    } else {
                                        val startWorld = engine.screenToWorld(startOffset, scalePxPerMeter, panOffset)
                                        val hitRoom = engine.findContainingRoom(startWorld, rooms)
                                        if (hitRoom != null) {
                                            onSelectRoom(hitRoom.id)
                                            editingOriginalRoom = hitRoom
                                            editingPreviewRoom = hitRoom
                                            roomOriginalAtStart = hitRoom
                                            roomDragStartWorld = startWorld
                                            activeDragKind = "ROOM_MOVE"
                                        } else {
                                            activeDragKind = "PAN"
                                        }
                                    }
                                }
                                FloorPlanTool.EDIT_WALL -> {
                                    val orderedWalls = walls.sortedByDescending { it.id == selectedWallId }
                                    var matchedWall: WallEntity? = null
                                    var matchedEnd: WallEndpointDrag? = null
                                    for (w in orderedWalls) {
                                        val sPt = toScreen(w.startX, w.startY)
                                        val ePt = toScreen(w.endX, w.endY)
                                        val ds = hypot(sPt.x - startOffset.x, sPt.y - startOffset.y)
                                        val de = hypot(ePt.x - startOffset.x, ePt.y - startOffset.y)
                                        if (ds <= 42f && ds <= de) {
                                            matchedWall = w
                                            matchedEnd = WallEndpointDrag.START
                                            break
                                        } else if (de <= 42f) {
                                            matchedWall = w
                                            matchedEnd = WallEndpointDrag.END
                                            break
                                        }
                                    }
                                    if (matchedWall != null && matchedEnd != null) {
                                        onSelectWall(matchedWall.id)
                                        editingOriginalWall = matchedWall
                                        editingEndpoint = matchedEnd
                                        editingPreviewWall = matchedWall
                                        activeDragKind = "WALL_EDIT"
                                    } else {
                                        activeDragKind = "PAN"
                                    }
                                }
                                FloorPlanTool.DRAW_WALL -> {
                                    val w = engine.screenToWorld(startOffset, scalePxPerMeter, panOffset)
                                    val (snapped, didSnap) = engine.snapToNearbyVertexOrGrid(w, walls)
                                    draftStartWorld = snapped
                                    draftEndWorld = snapped
                                    draftSnappedVertex = if (didSnap) snapped else null
                                    activeDragKind = "DRAW_WALL"
                                }
                                FloorPlanTool.ADD_ROOM -> {
                                    val w = engine.screenToWorld(startOffset, scalePxPerMeter, panOffset)
                                    draftStartWorld = snapHalfMeter(w)
                                    draftEndWorld = draftStartWorld
                                    activeDragKind = "ADD_ROOM"
                                }
                                else -> {
                                    activeDragKind = "PAN"
                                }
                            }
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            if (pressed.size >= 2) {
                                // Multi-touch: always pinch-zoom, pan, and (in 2.5D) twist-rotate!
                                if (!wasMultiTouch) {
                                    wasMultiTouch = true
                                    // Cancel any in-progress single-finger draft
                                    draftStartWorld = null
                                    draftEndWorld = null
                                    draftSnappedVertex = null
                                    draggingCandidateId = null
                                    editingOriginalWall = null
                                    editingPreviewWall = null
                                    editingOriginalRoom = null
                                    editingPreviewRoom = null
                                    roomSnapGuideX = null
                                    roomSnapGuideY = null
                                }
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = false)
                                if (zoomChange != 1f && centroid != Offset.Unspecified) {
                                    val oldScale = scalePxPerMeter
                                    val newScale = (oldScale * zoomChange).coerceIn(8f, 150f)
                                    val ratio = newScale / oldScale
                                    panOffset = Offset(
                                        x = centroid.x - (centroid.x - panOffset.x) * ratio + panChange.x,
                                        y = centroid.y - (centroid.y - panOffset.y) * ratio + panChange.y
                                    )
                                    scalePxPerMeter = newScale
                                } else {
                                    panOffset += panChange
                                }
                                if (viewMode == SpatialViewMode.MODE_2_5D) {
                                    val rot = event.calculateRotation()
                                    if (abs(rot) > 0.05f) {
                                        isoAzimuthDeg = (isoAzimuthDeg + rot) % 360f
                                    }
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (!wasMultiTouch) {
                                val change = pressed.first()
                                val distFromStart = hypot(
                                    change.position.x - startOffset.x,
                                    change.position.y - startOffset.y
                                )
                                if (!dragStarted && distFromStart > viewConfiguration.touchSlop) {
                                    dragStarted = true
                                    prepareSingleFingerDrag()
                                }
                                if (dragStarted) {
                                    val deltaPx = change.position - change.previousPosition
                                    when (activeDragKind) {
                                        "PAN" -> {
                                            panOffset += deltaPx
                                        }
                                        "ORBIT_3D" -> {
                                            isoAzimuthDeg = (isoAzimuthDeg + deltaPx.x * 0.35f) % 360f
                                            isoElevationTilt = (isoElevationTilt + deltaPx.y * 0.0025f).coerceIn(0.25f, 0.95f)
                                        }
                                        "DRAG_MARKER" -> {
                                            val w = engine.screenToWorld(change.position, scalePxPerMeter, panOffset)
                                            draggingCandidateId?.let { onDragCandidate(it, w) }
                                        }
                                        "ROOM_MOVE" -> {
                                            val orig = roomOriginalAtStart
                                            val startW = roomDragStartWorld
                                            if (orig != null && startW != null) {
                                                val curW = engine.screenToWorld(change.position, scalePxPerMeter, panOffset)
                                                val dx = curW.x - startW.x
                                                val dy = curW.y - startW.y
                                                val rw = maxOf(orig.minX, orig.maxX) - minOf(orig.minX, orig.maxX)
                                                val rh = maxOf(orig.minY, orig.maxY) - minOf(orig.minY, orig.maxY)
                                                val snap = engine.snapRoomDragToNeighbors(
                                                    desiredMinX = minOf(orig.minX, orig.maxX) + dx,
                                                    desiredMinY = minOf(orig.minY, orig.maxY) + dy,
                                                    width = rw,
                                                    height = rh,
                                                    otherRooms = rooms.filter { it.id != orig.id }
                                                )
                                                editingPreviewRoom = orig.copy(
                                                    minX = snap.minX,
                                                    minY = snap.minY,
                                                    maxX = snap.maxX,
                                                    maxY = snap.maxY
                                                )
                                                roomSnapGuideX = snap.snapGuideX
                                                roomSnapGuideY = snap.snapGuideY
                                            }
                                        }
                                        "ROOM_RESIZE" -> {
                                            val orig = roomOriginalAtStart
                                            val handle = roomResizeHandle
                                            if (orig != null && handle != null) {
                                                val curW = engine.screenToWorld(change.position, scalePxPerMeter, panOffset)
                                                val others = rooms.filter { it.id != orig.id }
                                                val (snapX, guideX) = engine.snapScalarEdgeToNeighbors(curW.x, isXAxis = true, otherRooms = others)
                                                val (snapY, guideY) = engine.snapScalarEdgeToNeighbors(curW.y, isXAxis = false, otherRooms = others)
                                                val minSize = 1.2f
                                                val newRoom = when (handle) {
                                                    RoomCornerHandle.TOP_LEFT -> orig.copy(
                                                        minX = snapX.coerceAtMost(orig.maxX - minSize),
                                                        minY = snapY.coerceAtMost(orig.maxY - minSize)
                                                    )
                                                    RoomCornerHandle.TOP_RIGHT -> orig.copy(
                                                        maxX = snapX.coerceAtLeast(orig.minX + minSize),
                                                        minY = snapY.coerceAtMost(orig.maxY - minSize)
                                                    )
                                                    RoomCornerHandle.BOTTOM_RIGHT -> orig.copy(
                                                        maxX = snapX.coerceAtLeast(orig.minX + minSize),
                                                        maxY = snapY.coerceAtLeast(orig.minY + minSize)
                                                    )
                                                    RoomCornerHandle.BOTTOM_LEFT -> orig.copy(
                                                        minX = snapX.coerceAtMost(orig.maxX - minSize),
                                                        maxY = snapY.coerceAtLeast(orig.minY + minSize)
                                                    )
                                                }
                                                editingPreviewRoom = newRoom
                                                roomSnapGuideX = guideX
                                                roomSnapGuideY = guideY
                                            }
                                        }
                                        "WALL_EDIT" -> {
                                            val origW = editingOriginalWall
                                            val ep = editingEndpoint
                                            if (origW != null && ep != null) {
                                                val curW = engine.screenToWorld(change.position, scalePxPerMeter, panOffset)
                                                val (snapped, didSnap) = engine.snapToNearbyVertexOrGrid(curW, walls, excludeWallId = origW.id)
                                                draftSnappedVertex = if (didSnap) snapped else null
                                                editingPreviewWall = if (ep == WallEndpointDrag.START) {
                                                    origW.copy(startX = snapped.x, startY = snapped.y)
                                                } else {
                                                    origW.copy(endX = snapped.x, endY = snapped.y)
                                                }
                                            }
                                        }
                                        "DRAW_WALL" -> {
                                            val curW = engine.screenToWorld(change.position, scalePxPerMeter, panOffset)
                                            val (snapped, didSnap) = engine.snapToNearbyVertexOrGrid(curW, walls)
                                            draftEndWorld = snapped
                                            draftSnappedVertex = if (didSnap) snapped else null
                                        }
                                        "ADD_ROOM" -> {
                                            val curW = engine.screenToWorld(change.position, scalePxPerMeter, panOffset)
                                            draftEndWorld = snapHalfMeter(curW)
                                        }
                                    }
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        }

                        // Gesture ended: commit drag or handle tap
                        if (!wasMultiTouch) {
                            if (dragStarted) {
                                when (activeDragKind) {
                                    "ROOM_MOVE", "ROOM_RESIZE" -> {
                                        val orig = editingOriginalRoom
                                        val prev = editingPreviewRoom
                                        if (orig != null && prev != null && prev != orig) {
                                            onCommitRoomBounds(orig, prev)
                                        }
                                    }
                                    "WALL_EDIT" -> {
                                        val origW = editingOriginalWall
                                        val prevW = editingPreviewWall
                                        if (origW != null && prevW != null && engine.wallLengthMeters(prevW) >= 0.25f && prevW != origW) {
                                            onCommitWallEdit(origW, prevW)
                                        }
                                    }
                                    "DRAW_WALL" -> {
                                        val s = draftStartWorld
                                        val e = draftEndWorld
                                        if (s != null && e != null && s.distance2D(e) >= 0.25f) {
                                            onDrawWallComplete(s, e)
                                        }
                                    }
                                    "ADD_ROOM" -> {
                                        val s = draftStartWorld
                                        val e = draftEndWorld
                                        if (s != null && e != null && s.distance2D(e) >= 0.5f) {
                                            onAddRoomRect(s, e)
                                        }
                                    }
                                }
                            } else {
                                // Handle single Tap
                                val world = if (viewMode == SpatialViewMode.MODE_2D) {
                                    engine.screenToWorld(startOffset, scalePxPerMeter, panOffset)
                                } else null

                                val hitCandidate = visibleCandidates.firstOrNull { c ->
                                    val mx = c.userConfirmedX ?: c.userAdjustedX ?: c.estimatedX
                                    val my = c.userConfirmedY ?: c.userAdjustedY ?: c.estimatedY
                                    val mz = c.userConfirmedZ ?: c.userAdjustedZ ?: c.estimatedZ ?: (floor?.elevationMeters ?: 0f)
                                    if (mx != null && my != null) {
                                        val pt = toScreen(mx, my, mz)
                                        hypot(pt.x - startOffset.x, pt.y - startOffset.y) <= 28f
                                    } else false
                                }

                                if (activeTool == FloorPlanTool.EDIT_ROOM && world != null) {
                                    val hitRoom = engine.findContainingRoom(world, rooms)
                                    onSelectRoom(hitRoom?.id)
                                } else if (activeTool == FloorPlanTool.EDIT_WALL && world != null) {
                                    val hitWall = engine.nearestWallHit(world, walls, maxDistanceMeters = 0.65f)
                                    onSelectWall(hitWall?.id)
                                } else if (hitCandidate != null && (activeTool == FloorPlanTool.SELECT || activeTool == FloorPlanTool.DRAG_MARKER)) {
                                    onSelectCandidate(hitCandidate.id)
                                } else if (world != null) {
                                    onTapWorld(world)
                                }
                            }
                        }

                        // Clear temporary drag overlays
                        draftStartWorld = null
                        draftEndWorld = null
                        draftSnappedVertex = null
                        draggingCandidateId = null
                        editingOriginalWall = null
                        editingEndpoint = null
                        editingPreviewWall = null
                        editingOriginalRoom = null
                        editingPreviewRoom = null
                        roomSnapGuideX = null
                        roomSnapGuideY = null
                    }
                }
        ) {
            val floorW = floor?.widthMeters ?: 18f
            val floorH = floor?.heightMeters ?: 14f
            val floorElev = floor?.elevationMeters ?: 0f
            val ceilingH = floor?.ceilingHeightMeters ?: 2.8f

            // 1. Metric grid
            drawMetricGrid(floorW, floorH, floorElev, gridColor, ::toScreen)

            // 2. Heatmap layer
            if (layers.signalHeatmaps && heatmapGrid != null) {
                drawHeatmapLayer(heatmapGrid, floorElev, scalePxPerMeter, ::toScreen)
            }

            // 3. Structural geometry (Rooms, Walls, Doors, Windows)
            if (layers.structuralGeometry) {
                rooms.forEach { rawRoom ->
                    val room = if (editingPreviewRoom?.id == rawRoom.id) editingPreviewRoom!! else rawRoom
                    val isSelectedRoom = room.id == selectedRoomId && (activeTool == FloorPlanTool.EDIT_ROOM || activeTool == FloorPlanTool.SELECT)
                    drawRoom(
                        room = room,
                        floorElev = floorElev,
                        isSelected = isSelectedRoom,
                        fill = if (isSelectedRoom) CyanPrimary.copy(alpha = 0.16f) else roomFill,
                        stroke = if (isSelectedRoom) CyanPrimary else wallColor.copy(alpha = 0.45f),
                        labelColor = if (isSelectedRoom) CyanPrimary else labelColor,
                        textMeasurer = textMeasurer,
                        toScreen = ::toScreen
                    )

                    // Draw 4 corner resize handles on the selected room in 2D EDIT_ROOM mode
                    if (isSelectedRoom && activeTool == FloorPlanTool.EDIT_ROOM && viewMode == SpatialViewMode.MODE_2D) {
                        listOf(
                            toScreen(room.minX, room.minY, floorElev),
                            toScreen(room.maxX, room.minY, floorElev),
                            toScreen(room.maxX, room.maxY, floorElev),
                            toScreen(room.minX, room.maxY, floorElev)
                        ).forEach { corner ->
                            drawCircle(color = Color.White, radius = 11f, center = corner)
                            drawCircle(color = CyanPrimary, radius = 8f, center = corner)
                        }
                    }
                }

                // Magnetic room-to-room alignment snap lines
                roomSnapGuideX?.let { gx ->
                    val top = toScreen(gx, -4f, floorElev)
                    val bot = toScreen(gx, floorH + 4f, floorElev)
                    drawLine(
                        color = CyanPrimary,
                        start = top,
                        end = bot,
                        strokeWidth = 2.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
                    )
                }
                roomSnapGuideY?.let { gy ->
                    val left = toScreen(-4f, gy, floorElev)
                    val right = toScreen(floorW + 4f, gy, floorElev)
                    drawLine(
                        color = CyanPrimary,
                        start = left,
                        end = right,
                        strokeWidth = 2.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
                    )
                }

                renderedWalls.forEach { w ->
                    val isSelected = w.id == selectedWallId && activeTool == FloorPlanTool.EDIT_WALL
                    val drawColor = when {
                        editingPreviewWall?.id == w.id -> AmberTertiary
                        isSelected -> CyanPrimary
                        else -> wallColor
                    }
                    drawWall(w, floorElev, ceilingH, viewMode, drawColor, textMeasurer, ::toScreen)

                    if (activeTool == FloorPlanTool.EDIT_WALL && viewMode == SpatialViewMode.MODE_2D) {
                        val b1 = toScreen(w.startX, w.startY, floorElev)
                        val b2 = toScreen(w.endX, w.endY, floorElev)
                        val handleRadius = if (isSelected) 11f else 7.5f
                        val handleColor = if (isSelected) AmberTertiary else CyanPrimary.copy(alpha = 0.75f)
                        drawCircle(color = Color.White, radius = handleRadius + 2f, center = b1)
                        drawCircle(color = handleColor, radius = handleRadius, center = b1)
                        drawCircle(color = Color.White, radius = handleRadius + 2f, center = b2)
                        drawCircle(color = handleColor, radius = handleRadius, center = b2)
                    }
                }

                doors.forEach { d ->
                    val p = toScreen(d.x, d.y, floorElev)
                    drawArc(
                        color = CyanPrimary,
                        startAngle = d.angleDeg,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = Offset(p.x - d.widthMeters * scalePxPerMeter * 0.5f, p.y - d.widthMeters * scalePxPerMeter * 0.5f),
                        size = Size(d.widthMeters * scalePxPerMeter, d.widthMeters * scalePxPerMeter),
                        style = Stroke(width = 2.5f)
                    )
                }
                windows.forEach { win ->
                    val p = toScreen(win.x, win.y, floorElev)
                    val half = (win.widthMeters * scalePxPerMeter) / 2f
                    val rad = Math.toRadians(win.angleDeg.toDouble())
                    val dx = (cos(rad) * half).toFloat()
                    val dy = (sin(rad) * half).toFloat()
                    drawLine(
                        color = Color(0xFF4FC3F7),
                        start = Offset(p.x - dx, p.y - dy),
                        end = Offset(p.x + dx, p.y + dy),
                        strokeWidth = 6f
                    )
                }
            }

            // 4. Survey positions
            if (layers.surveyPositions) {
                surveyPositions.forEach { sp ->
                    val p = toScreen(sp.x, sp.y, sp.z)
                    drawCircle(color = AmberTertiary.copy(alpha = 0.35f), radius = 10f, center = p)
                    drawCircle(color = AmberTertiary, radius = 4f, center = p)
                }
            }

            // 5. Magnetometer / Optical recon pins
            if (layers.magneticAnomalies) {
                reconFindings.filter { it.moduleType == "MAGNETOMETER" && (floor == null || it.floorId == floor.id) }.forEach { rf ->
                    val p = toScreen(rf.x, rf.y, rf.z)
                    drawCircle(color = Color(0xFFE040FB).copy(alpha = 0.25f), radius = 16f, center = p)
                    drawCircle(color = Color(0xFFE040FB), radius = 5f, center = p)
                }
            }
            if (layers.opticalFindings) {
                reconFindings.filter { it.moduleType == "OPTICAL" && (floor == null || it.floorId == floor.id) }.forEach { rf ->
                    val p = toScreen(rf.x, rf.y, rf.z)
                    drawRect(color = Color(0xFFFFEA00), topLeft = Offset(p.x - 5f, p.y - 5f), size = Size(10f, 10f))
                }
            }

            // 6. User Annotations
            if (layers.annotations) {
                annotations.filter { floor == null || it.floorId == floor.id }.forEach { ann ->
                    val p = toScreen(ann.x, ann.y, ann.z)
                    drawCircle(color = ProvenanceUserEnteredColor, radius = 6f, center = p)
                    drawText(
                        textMeasurer = textMeasurer,
                        text = ann.title.take(16),
                        topLeft = Offset(p.x + 8f, p.y - 8f),
                        style = TextStyle(color = ProvenanceUserEnteredColor, fontSize = 10.sp, fontFamily = JetBrainsMonoFamily)
                    )
                }
            }

            // 7. Device Candidates & Uncertainty Regions
            visibleCandidates.forEach { cand ->
                val activeX = cand.userConfirmedX ?: cand.userAdjustedX ?: cand.estimatedX
                val activeY = cand.userConfirmedY ?: cand.userAdjustedY ?: cand.estimatedY
                if (activeX != null && activeY != null) {
                    val hasVertical = cand.userConfirmedZ != null || cand.userAdjustedZ != null || cand.estimatedZ != null
                    val plotZ = cand.userConfirmedZ ?: cand.userAdjustedZ ?: cand.estimatedZ ?: floorElev
                    val posScreen = toScreen(activeX, activeY, plotZ)
                    val isSelected = cand.id in selectedCandidateIds

                    val uncRadius = cand.estimatedUncertaintyMeters
                    if (layers.uncertaintyRegions && !cand.isUserConfirmed && uncRadius != null && uncRadius > 0f) {
                        drawCircle(
                            color = CyanPrimary.copy(alpha = if (isSelected) 0.18f else 0.08f),
                            radius = uncRadius * scalePxPerMeter,
                            center = posScreen
                        )
                        drawCircle(
                            color = CyanPrimary.copy(alpha = 0.45f),
                            radius = uncRadius * scalePxPerMeter,
                            center = posScreen,
                            style = Stroke(width = 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                        )
                    }

                    if (viewMode == SpatialViewMode.MODE_2_5D) {
                        val floorPt = toScreen(activeX, activeY, floorElev)
                        val topPt = toScreen(activeX, activeY, floorElev + ceilingH)
                        if (!hasVertical) {
                            drawLine(
                                color = AmberTertiary.copy(alpha = 0.55f),
                                start = floorPt,
                                end = topPt,
                                strokeWidth = 2f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                            )
                        } else {
                            drawLine(color = ProvenanceUserConfirmedColor, start = floorPt, end = posScreen, strokeWidth = 2.5f)
                        }
                    }

                    val markerColor = when {
                        cand.isUserConfirmed -> ProvenanceUserConfirmedColor
                        cand.isMarkedUnknown -> UnknownTxColor
                        cand.primaryTechnology == RadioTechnology.BLE || cand.primaryTechnology == RadioTechnology.BLUETOOTH_CLASSIC -> BleDeviceColor
                        else -> CyanPrimary
                    }
                    if (isSelected) {
                        drawCircle(color = Color.White, radius = 16f, center = posScreen, style = Stroke(width = 3f))
                    }
                    drawCircle(color = markerColor.copy(alpha = 0.25f), radius = 14f, center = posScreen)
                    drawCircle(color = markerColor, radius = 7.5f, center = posScreen)

                    val tag = if (viewMode == SpatialViewMode.MODE_2_5D && !hasVertical) {
                        "${cand.displayName.take(14)} [Z:?]"
                    } else {
                        cand.displayName.take(15)
                    }
                    drawText(
                        textMeasurer = textMeasurer,
                        text = tag,
                        topLeft = Offset(posScreen.x + 10f, posScreen.y - 9f),
                        style = TextStyle(
                            color = markerColor,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontFamily = JetBrainsMonoFamily
                        )
                    )
                }
            }

            // 8. Scale calibration points
            calibrationPoints.forEachIndexed { idx, pt ->
                val p = toScreen(pt.x, pt.y, floorElev)
                drawCircle(color = SignalWeakCoral, radius = 7f, center = p)
                drawText(
                    textMeasurer = textMeasurer,
                    text = "Cal ${idx + 1}",
                    topLeft = Offset(p.x + 8f, p.y - 8f),
                    style = TextStyle(color = SignalWeakCoral, fontSize = 10.sp, fontFamily = JetBrainsMonoFamily)
                )
            }

            // 9. Handset live survey cursor + phone height indicator + heading cone
            val handsetScreen = toScreen(handsetPosition.x, handsetPosition.y, floorElev + if (viewMode == SpatialViewMode.MODE_2_5D) phoneHeightMeters else 0f)
            if (viewMode == SpatialViewMode.MODE_2_5D) {
                val base = toScreen(handsetPosition.x, handsetPosition.y, floorElev)
                drawLine(color = Color.White.copy(alpha = 0.7f), start = base, end = handsetScreen, strokeWidth = 2.5f)
                drawCircle(color = Color.White.copy(alpha = 0.4f), radius = 4f, center = base)
            }
            rotate(degrees = handsetHeadingDeg, pivot = handsetScreen) {
                val cone = Path().apply {
                    moveTo(handsetScreen.x, handsetScreen.y)
                    lineTo(handsetScreen.x - 16f, handsetScreen.y - 34f)
                    lineTo(handsetScreen.x + 16f, handsetScreen.y - 34f)
                    close()
                }
                drawPath(cone, color = CyanPrimary.copy(alpha = 0.25f))
            }
            drawCircle(color = Color.White, radius = 9f, center = handsetScreen)
            drawCircle(color = CyanPrimary, radius = 5.5f, center = handsetScreen)

            // 10. Draft wall / room preview + snap indicator
            val ds = draftStartWorld
            val de = draftEndWorld
            if (ds != null && de != null) {
                val p1 = toScreen(ds.x, ds.y, floorElev)
                val p2 = toScreen(de.x, de.y, floorElev)
                if (activeTool == FloorPlanTool.DRAW_WALL) {
                    drawLine(color = AmberTertiary, start = p1, end = p2, strokeWidth = 5f)
                    val dist = ds.distance2D(de)
                    drawText(
                        textMeasurer = textMeasurer,
                        text = "%.2f m".format(dist),
                        topLeft = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f - 18f),
                        style = TextStyle(color = AmberTertiary, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFamily)
                    )
                } else if (activeTool == FloorPlanTool.ADD_ROOM) {
                    val left = minOf(p1.x, p2.x)
                    val top = minOf(p1.y, p2.y)
                    drawRect(
                        color = AmberTertiary.copy(alpha = 0.25f),
                        topLeft = Offset(left, top),
                        size = Size(abs(p2.x - p1.x), abs(p2.y - p1.y))
                    )
                }
            }

            draftSnappedVertex?.let { snapPt ->
                val sp = toScreen(snapPt.x, snapPt.y, floorElev)
                drawCircle(color = ProvenanceUserConfirmedColor, radius = 16f, center = sp, style = Stroke(width = 3f))
            }
        }

        // Floating Zoom / Fit / 3D Orbit HUD Pill (always accessible in 2D and 2.5D/3D)
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            shape = RoundedCornerShape(12.dp),
            tonalElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { zoomAtCenter(1.25f) },
                        modifier = Modifier.size(48.dp).testTag("canvas_zoom_in_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Zoom in")
                    }
                    IconButton(
                        onClick = { zoomAtCenter(0.8f) },
                        modifier = Modifier.size(48.dp).testTag("canvas_zoom_out_button")
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Zoom out")
                    }
                    IconButton(
                        onClick = {
                            isoAzimuthDeg = 32f
                            isoElevationTilt = 0.55f
                            fitToFloor(canvasSize)
                        },
                        modifier = Modifier.size(48.dp).testTag("canvas_fit_button")
                    ) {
                        Icon(Icons.Default.CenterFocusStrong, contentDescription = "Fit floor to screen")
                    }
                }
                if (viewMode == SpatialViewMode.MODE_2_5D) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { isoAzimuthDeg = (isoAzimuthDeg - 20f) % 360f },
                            modifier = Modifier.size(48.dp).testTag("canvas_rotate_left_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "Rotate 3D left")
                        }
                        IconButton(
                            onClick = { isoAzimuthDeg = (isoAzimuthDeg + 20f) % 360f },
                            modifier = Modifier.size(48.dp).testTag("canvas_rotate_right_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 3D right")
                        }
                    }
                }
            }
        }

        // Corner coordinate HUD
        Text(
            text = if (viewMode == SpatialViewMode.MODE_2_5D) {
                "3D (Pinch Zoom / Drag Orbit) | %.0f° | Cursor (%.1f, %.1f)m".format(
                    isoAzimuthDeg, handsetPosition.x, handsetPosition.y
                )
            } else {
                "2D | %.0f px/m | Cursor (%.1f, %.1f)m | Hdg %.0f°".format(
                    scalePxPerMeter, handsetPosition.x, handsetPosition.y, handsetHeadingDeg
                )
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.82f), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun snapHalfMeter(c: Coordinate3D): Coordinate3D {
    val sx = kotlin.math.round(c.x * 2f) / 2f
    val sy = kotlin.math.round(c.y * 2f) / 2f
    return c.copy(x = sx, y = sy)
}

private fun DrawScope.drawMetricGrid(
    widthM: Float,
    heightM: Float,
    elevM: Float,
    gridColor: Color,
    toScreen: (Float, Float, Float) -> Offset
) {
    val maxX = widthM.toInt().coerceAtLeast(10)
    val maxY = heightM.toInt().coerceAtLeast(10)
    for (x in 0..maxX) {
        drawLine(
            color = if (x % 5 == 0) gridColor.copy(alpha = 0.5f) else gridColor,
            start = toScreen(x.toFloat(), 0f, elevM),
            end = toScreen(x.toFloat(), heightM, elevM),
            strokeWidth = if (x % 5 == 0) 1.5f else 0.8f
        )
    }
    for (y in 0..maxY) {
        drawLine(
            color = if (y % 5 == 0) gridColor.copy(alpha = 0.5f) else gridColor,
            start = toScreen(0f, y.toFloat(), elevM),
            end = toScreen(widthM, y.toFloat(), elevM),
            strokeWidth = if (y % 5 == 0) 1.5f else 0.8f
        )
    }
}

private fun DrawScope.drawHeatmapLayer(
    grid: HeatmapGrid,
    floorElev: Float,
    scalePxPerMeter: Float,
    toScreen: (Float, Float, Float) -> Offset
) {
    val radius = grid.cellSizeMeters * scalePxPerMeter * 0.65f
    grid.cells.forEach { cell ->
        val p = toScreen(cell.worldX, cell.worldY, floorElev)
        val t = cell.normalizedIntensity
        val col = when {
            t >= 0.75f -> Color(0xFFFF5252)
            t >= 0.5f -> Color(0xFFFFB300)
            t >= 0.25f -> Color(0xFF00E676)
            else -> Color(0xFF00B0FF)
        }
        drawCircle(color = col.copy(alpha = 0.32f), radius = radius, center = p)
    }
}

private fun DrawScope.drawRoom(
    room: RoomEntity,
    floorElev: Float,
    isSelected: Boolean,
    fill: Color,
    stroke: Color,
    labelColor: Color,
    textMeasurer: TextMeasurer,
    toScreen: (Float, Float, Float) -> Offset
) {
    val p1 = toScreen(room.minX, room.minY, floorElev)
    val p2 = toScreen(room.maxX, room.minY, floorElev)
    val p3 = toScreen(room.maxX, room.maxY, floorElev)
    val p4 = toScreen(room.minX, room.maxY, floorElev)
    val path = Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        lineTo(p4.x, p4.y)
        close()
    }
    drawPath(path, color = fill)
    drawPath(path, color = stroke, style = Stroke(width = if (isSelected) 3f else 1.5f))
    val wM = abs(room.maxX - room.minX)
    val hM = abs(room.maxY - room.minY)
    val cx = (p1.x + p3.x) / 2f
    val cy = (p1.y + p3.y) / 2f
    val label = "${room.name}\n%.1fm × %.1fm".format(wM, hM)
    drawText(
        textMeasurer = textMeasurer,
        text = label,
        topLeft = Offset(cx - 34f, cy - 12f),
        style = TextStyle(
            color = labelColor,
            fontSize = 10.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            fontFamily = JetBrainsMonoFamily
        )
    )
}

private fun DrawScope.drawWall(
    wall: WallEntity,
    floorElev: Float,
    ceilingH: Float,
    viewMode: SpatialViewMode,
    wallColor: Color,
    textMeasurer: TextMeasurer,
    toScreen: (Float, Float, Float) -> Offset
) {
    val b1 = toScreen(wall.startX, wall.startY, floorElev)
    val b2 = toScreen(wall.endX, wall.endY, floorElev)
    if (viewMode == SpatialViewMode.MODE_2_5D) {
        val t1 = toScreen(wall.startX, wall.startY, floorElev + wall.heightMeters.coerceAtMost(ceilingH))
        val t2 = toScreen(wall.endX, wall.endY, floorElev + wall.heightMeters.coerceAtMost(ceilingH))
        val wallPoly = Path().apply {
            moveTo(b1.x, b1.y)
            lineTo(b2.x, b2.y)
            lineTo(t2.x, t2.y)
            lineTo(t1.x, t1.y)
            close()
        }
        drawPath(wallPoly, color = wallColor.copy(alpha = 0.16f))
        drawLine(color = wallColor.copy(alpha = 0.65f), start = t1, end = t2, strokeWidth = 2.5f)
        drawLine(color = wallColor.copy(alpha = 0.45f), start = b1, end = t1, strokeWidth = 1.5f)
        drawLine(color = wallColor.copy(alpha = 0.45f), start = b2, end = t2, strokeWidth = 1.5f)
    }
    drawLine(color = wallColor, start = b1, end = b2, strokeWidth = (wall.thicknessMeters * 22f).coerceIn(3f, 10f))
    val len = hypot(wall.endX - wall.startX, wall.endY - wall.startY)
    if (len >= 0.6f && viewMode == SpatialViewMode.MODE_2D) {
        drawText(
            textMeasurer = textMeasurer,
            text = "%.2fm".format(len),
            topLeft = Offset((b1.x + b2.x) / 2f, (b1.y + b2.y) / 2f - 14f),
            style = TextStyle(color = wallColor.copy(alpha = 0.75f), fontSize = 9.sp, fontFamily = JetBrainsMonoFamily)
        )
    }
}
