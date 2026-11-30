package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SquareFoot
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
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
import com.example.domain.model.FloorPlanLayerVisibility
import com.example.domain.model.FloorPlanTool
import com.example.domain.model.HeatmapGrid
import com.example.domain.model.ScanSessionState
import com.example.domain.model.SpatialViewMode
import com.example.domain.model.WallMaterial
import com.example.ui.components.EmptyInstrumentState
import com.example.ui.components.FloorPlanCanvas
import com.example.ui.components.TelemetryPill
import kotlin.math.hypot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloorPlanWorkspaceScreen(
    floors: List<FloorEntity>,
    activeFloor: FloorEntity?,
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
    activeWallMaterial: WallMaterial,
    handsetPosition: Coordinate3D,
    handsetHeadingDeg: Float,
    phoneHeightMeters: Float,
    selectedCandidateIds: Set<Long>,
    selectedWallId: Long?,
    selectedRoomId: Long?,
    canUndo: Boolean,
    canRedo: Boolean,
    scanState: ScanSessionState,
    onSelectFloor: (Long) -> Unit,
    onSetViewMode: (SpatialViewMode) -> Unit,
    onSetActiveTool: (FloorPlanTool) -> Unit,
    onSetWallMaterial: (WallMaterial) -> Unit,
    onUpdateLayers: ((FloorPlanLayerVisibility) -> FloorPlanLayerVisibility) -> Unit,
    onDrawWall: (Coordinate3D, Coordinate3D) -> Unit,
    onSelectWall: (Long?) -> Unit,
    onUpdateWall: (WallEntity, WallEntity) -> Unit,
    onDeleteWall: (WallEntity) -> Unit,
    onSelectRoom: (Long?) -> Unit,
    onUpdateRoomBounds: (RoomEntity, RoomEntity) -> Unit,
    onRenameRoom: (RoomEntity, String) -> Unit,
    onDeleteRoom: (RoomEntity) -> Unit,
    onCreateQuickRoomBox: (roomName: String, widthM: Float, lengthM: Float, attachDirection: String?) -> Unit,
    onAddRoom: (String, Float, Float, Float, Float) -> Unit,
    onAddDoor: (Coordinate3D) -> Unit,
    onAddWindow: (Coordinate3D) -> Unit,
    onAddAnnotation: (String, String, Coordinate3D) -> Unit,
    onCalibrateScale: (Coordinate3D, Coordinate3D, Float) -> Unit,
    onSetHandsetPosition: (Coordinate3D) -> Unit,
    onRecordSurveyCheckpoint: (String) -> Unit,
    onSelectCandidate: (Long) -> Unit,
    onDragCandidate: (Long, Coordinate3D) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onUpdateBackground: (Uri?, Float) -> Unit,
    onOpenCameraMapping: () -> Unit,
    onRecomputeLocations: () -> Unit
) {
    if (activeFloor == null) {
        EmptyInstrumentState(
            icon = Icons.Default.Layers,
            title = "No Active Environment",
            subtitle = "Create or select an environment in the Projects tab to construct a floor plan."
        )
        return
    }

    var showLayersSheet by remember { mutableStateOf(false) }
    var floorMenuOpen by remember { mutableStateOf(false) }
    var materialMenuOpen by remember { mutableStateOf(false) }
    var editWallMaterialMenuOpen by remember { mutableStateOf(false) }
    var moreToolsMenuOpen by remember { mutableStateOf(false) }
    var showQuickRoomDialog by remember { mutableStateOf(false) }
    var pendingAttachDirection by remember { mutableStateOf<String?>(null) }
    var roomToRename by remember { mutableStateOf<RoomEntity?>(null) }

    var pendingRoomRect by remember { mutableStateOf<Pair<Coordinate3D, Coordinate3D>?>(null) }
    var pendingAnnotationPoint by remember { mutableStateOf<Coordinate3D?>(null) }
    val calPoints = remember { mutableStateListOf<Coordinate3D>() }
    var showCalibrationDialog by remember { mutableStateOf(false) }
    var bgOpacity by remember(activeFloor.id) { mutableFloatStateOf(activeFloor.backgroundOpacity) }

    val selectedWall = remember(walls, selectedWallId) { walls.find { it.id == selectedWallId } }
    val selectedRoom = remember(rooms, selectedRoomId) { rooms.find { it.id == selectedRoomId } }

    // Zero-permission Android Photo Picker for reference floor-plan image import
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onUpdateBackground(uri, bgOpacity)
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
        // Top Spatial Action Strip: Floor, 2D/3D, +Room Box, Cam Measure, Undo/Redo, Layers, Estimate Pos
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box {
                OutlinedButton(onClick = { floorMenuOpen = true }) {
                    Text(activeFloor.name)
                }
                DropdownMenu(expanded = floorMenuOpen, onDismissRequest = { floorMenuOpen = false }) {
                    floors.forEach { f ->
                        DropdownMenuItem(
                            text = { Text("${f.name} (z=${f.elevationMeters}m)") },
                            onClick = {
                                floorMenuOpen = false
                                onSelectFloor(f.id)
                            }
                        )
                    }
                }
            }

            FilterChip(
                selected = viewMode == SpatialViewMode.MODE_2_5D,
                onClick = {
                    onSetViewMode(
                        if (viewMode == SpatialViewMode.MODE_2D) SpatialViewMode.MODE_2_5D else SpatialViewMode.MODE_2D
                    )
                },
                leadingIcon = { Icon(Icons.Default.ViewInAr, contentDescription = null) },
                label = { Text(if (viewMode == SpatialViewMode.MODE_2_5D) "3D View" else "2D") },
                modifier = Modifier.testTag("toggle_25d_button")
            )

            AssistChip(
                onClick = {
                    pendingAttachDirection = null
                    showQuickRoomDialog = true
                },
                leadingIcon = { Icon(Icons.Default.CheckBoxOutlineBlank, contentDescription = null) },
                label = { Text("+ Room Box") },
                modifier = Modifier.testTag("quick_room_box_button")
            )

            AssistChip(
                onClick = onOpenCameraMapping,
                leadingIcon = { Icon(Icons.Default.CameraAlt, contentDescription = null) },
                label = { Text("Cam Measure") },
                modifier = Modifier.testTag("camera_mapping_button")
            )

            IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.testTag("undo_button")) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
            }
            IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.testTag("redo_button")) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
            }
            IconButton(onClick = { showLayersSheet = true }, modifier = Modifier.testTag("layers_button")) {
                Icon(Icons.Default.Layers, contentDescription = "Map Layers")
            }

            OutlinedButton(onClick = onRecomputeLocations, modifier = Modifier.testTag("solve_locations_button")) {
                Icon(Icons.Default.Radar, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Estimate Pos")
            }
        }

        // Primary Tool Strip (clean, room-first + More overflow)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                FloorPlanTool.EDIT_ROOM to "Rooms",
                FloorPlanTool.SELECT to "Pan / 3D",
                FloorPlanTool.DRAW_WALL to "Wall",
                FloorPlanTool.EDIT_WALL to "Edit Wall",
                FloorPlanTool.ADD_DOOR to "Door",
                FloorPlanTool.ADD_WINDOW to "Window",
                FloorPlanTool.DRAG_MARKER to "Move Device"
            ).forEach { (tool, label) ->
                FilterChip(
                    selected = activeTool == tool,
                    onClick = {
                        onSetActiveTool(tool)
                        if (tool != FloorPlanTool.CALIBRATE_SCALE) calPoints.clear()
                    },
                    label = { Text(label) },
                    modifier = Modifier.testTag("tool_${tool.name.lowercase()}")
                )
            }

            if (activeTool == FloorPlanTool.DRAW_WALL) {
                Box {
                    OutlinedButton(onClick = { materialMenuOpen = true }) {
                        Text(activeWallMaterial.label)
                    }
                    DropdownMenu(expanded = materialMenuOpen, onDismissRequest = { materialMenuOpen = false }) {
                        WallMaterial.entries.forEach { mat ->
                            DropdownMenuItem(
                                text = { Text("${mat.label} (-${mat.attenuationDb24Ghz}dB)") },
                                onClick = {
                                    materialMenuOpen = false
                                    onSetWallMaterial(mat)
                                }
                            )
                        }
                    }
                }
            }

            val isMoreToolActive = activeTool in listOf(
                FloorPlanTool.CALIBRATE_SCALE,
                FloorPlanTool.ADD_ROOM,
                FloorPlanTool.MARK_SURVEY_POINT,
                FloorPlanTool.ADD_ANNOTATION
            )
            Box {
                FilterChip(
                    selected = isMoreToolActive,
                    onClick = { moreToolsMenuOpen = true },
                    leadingIcon = { Icon(Icons.Default.MoreHoriz, contentDescription = "More tools") },
                    label = { Text("More") },
                    modifier = Modifier.testTag("more_tools_button")
                )
                DropdownMenu(
                    expanded = moreToolsMenuOpen,
                    onDismissRequest = { moreToolsMenuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Import Blueprint Image") },
                        leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                        onClick = {
                            moreToolsMenuOpen = false
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("import_blueprint_button")
                    )
                    DropdownMenuItem(
                        text = { Text("Calibrate Scale (2 pts)") },
                        leadingIcon = { Icon(Icons.Default.Straighten, contentDescription = null) },
                        onClick = {
                            moreToolsMenuOpen = false
                            onSetActiveTool(FloorPlanTool.CALIBRATE_SCALE)
                        },
                        modifier = Modifier.testTag("tool_calibrate_scale")
                    )
                    DropdownMenuItem(
                        text = { Text("Draw Room Area Only") },
                        leadingIcon = { Icon(Icons.Default.SquareFoot, contentDescription = null) },
                        onClick = {
                            moreToolsMenuOpen = false
                            onSetActiveTool(FloorPlanTool.ADD_ROOM)
                        },
                        modifier = Modifier.testTag("tool_add_room")
                    )
                    DropdownMenuItem(
                        text = { Text("Mark Survey Pt") },
                        leadingIcon = { Icon(Icons.Default.AddLocationAlt, contentDescription = null) },
                        onClick = {
                            moreToolsMenuOpen = false
                            onSetActiveTool(FloorPlanTool.MARK_SURVEY_POINT)
                        },
                        modifier = Modifier.testTag("tool_mark_survey_point")
                    )
                    DropdownMenuItem(
                        text = { Text("Add Structural Note") },
                        leadingIcon = { Icon(Icons.Default.NoteAdd, contentDescription = null) },
                        onClick = {
                            moreToolsMenuOpen = false
                            onSetActiveTool(FloorPlanTool.ADD_ANNOTATION)
                        },
                        modifier = Modifier.testTag("tool_add_annotation")
                    )
                }
            }
        }

        // Compact Telemetry Status Bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TelemetryPill("SCAN", scanState.label)
            TelemetryPill("ROOMS", rooms.size.toString())
            TelemetryPill("WALLS", walls.size.toString())
            TelemetryPill("DEVICES", candidates.count { !it.markerRemovedFromPlot && !it.markerHidden }.toString())
            TelemetryPill("SURVEY PTS", surveyPositions.size.toString())
        }

        // Selected Room Contextual Inspector Bar (Drag, Snap-Attach, Quick Neighbor, Rename, Delete)
        if (activeTool == FloorPlanTool.EDIT_ROOM) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            ) {
                if (selectedRoom == null) {
                    Text(
                        text = "Rooms mode: Tap any room to select it. Drag a room to move & snap-attach edges flush with neighbors, or drag corners to resize.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                } else {
                    val rw = selectedRoom.maxX - selectedRoom.minX
                    val rl = selectedRoom.maxY - selectedRoom.minY
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${selectedRoom.name} (%.1fm × %.1fm)".format(rw, rl),
                            style = MaterialTheme.typography.labelLarge
                        )
                        listOf("N" to "+ N", "E" to "+ E", "S" to "+ S", "W" to "+ W").forEach { (dir, btnLabel) ->
                            AssistChip(
                                onClick = {
                                    pendingAttachDirection = dir
                                    showQuickRoomDialog = true
                                },
                                label = { Text(btnLabel) },
                                modifier = Modifier.testTag("attach_room_${dir.lowercase()}")
                            )
                        }
                        OutlinedButton(
                            onClick = { roomToRename = selectedRoom },
                            modifier = Modifier.testTag("rename_selected_room_button")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename Room")
                            Spacer(Modifier.width(4.dp))
                            Text("Rename")
                        }
                        OutlinedButton(
                            onClick = { onDeleteRoom(selectedRoom) },
                            modifier = Modifier.testTag("delete_selected_room_button")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Room")
                            Spacer(Modifier.width(4.dp))
                            Text("Delete")
                        }
                        TextButton(onClick = { onSelectRoom(null) }) {
                            Text("Done")
                        }
                    }
                }
            }
        }

        // Selected Wall Fine-Tuning Inspector Bar
        if (activeTool == FloorPlanTool.EDIT_WALL) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            ) {
                if (selectedWall == null) {
                    Text(
                        text = "Edit Wall mode: Tap a wall to change material or delete it, or drag any corner handle (auto-snaps to corners).",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                } else {
                    val lenM = hypot(selectedWall.endX - selectedWall.startX, selectedWall.endY - selectedWall.startY)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Wall #${selectedWall.id} (%.2f m)".format(lenM),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Box {
                            OutlinedButton(onClick = { editWallMaterialMenuOpen = true }) {
                                Text(selectedWall.material.label)
                            }
                            DropdownMenu(
                                expanded = editWallMaterialMenuOpen,
                                onDismissRequest = { editWallMaterialMenuOpen = false }
                            ) {
                                WallMaterial.entries.forEach { mat ->
                                    DropdownMenuItem(
                                        text = { Text("${mat.label} (-${mat.attenuationDb24Ghz}dB)") },
                                        onClick = {
                                            editWallMaterialMenuOpen = false
                                            onUpdateWall(selectedWall, selectedWall.copy(material = mat))
                                        }
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { onDeleteWall(selectedWall) },
                            modifier = Modifier.testTag("delete_selected_wall_button")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Wall")
                            Spacer(Modifier.width(4.dp))
                            Text("Delete")
                        }
                        TextButton(onClick = { onSelectWall(null) }) {
                            Text("Done")
                        }
                    }
                }
            }
        }

        // Interactive 2D / 2.5D-3D Canvas
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            FloorPlanCanvas(
                floor = activeFloor,
                rooms = rooms,
                walls = walls,
                doors = doors,
                windows = windows,
                candidates = candidates,
                surveyPositions = surveyPositions,
                annotations = annotations,
                reconFindings = reconFindings,
                heatmapGrid = heatmapGrid,
                layers = layers,
                viewMode = viewMode,
                activeTool = activeTool,
                handsetPosition = handsetPosition,
                handsetHeadingDeg = handsetHeadingDeg,
                phoneHeightMeters = phoneHeightMeters,
                selectedCandidateIds = selectedCandidateIds,
                selectedWallId = selectedWallId,
                selectedRoomId = selectedRoomId,
                calibrationPoints = calPoints.toList(),
                onTapWorld = { worldPt ->
                    when (activeTool) {
                        FloorPlanTool.ADD_DOOR -> onAddDoor(worldPt)
                        FloorPlanTool.ADD_WINDOW -> onAddWindow(worldPt)
                        FloorPlanTool.MARK_SURVEY_POINT -> {
                            onSetHandsetPosition(worldPt)
                            onRecordSurveyCheckpoint("Manual Pt")
                        }
                        FloorPlanTool.ADD_ANNOTATION -> pendingAnnotationPoint = worldPt
                        FloorPlanTool.CALIBRATE_SCALE -> {
                            calPoints.add(worldPt)
                            if (calPoints.size == 2) showCalibrationDialog = true
                        }
                        FloorPlanTool.SELECT -> onSetHandsetPosition(worldPt)
                        else -> {}
                    }
                },
                onDrawWallComplete = onDrawWall,
                onAddRoomRect = { s, e -> pendingRoomRect = s to e },
                onSelectCandidate = onSelectCandidate,
                onDragCandidate = onDragCandidate,
                onSelectWall = onSelectWall,
                onCommitWallEdit = onUpdateWall,
                onSelectRoom = onSelectRoom,
                onCommitRoomBounds = onUpdateRoomBounds
            )
        }
    }

    // Quick Room Box Generator / Directional Neighbor Attach Dialog
    if (showQuickRoomDialog) {
        var roomName by remember(rooms.size, pendingAttachDirection) {
            mutableStateOf("Room ${rooms.size + 1}")
        }
        var widthStr by remember { mutableStateOf("4.5") }
        var lengthStr by remember { mutableStateOf("3.5") }
        AlertDialog(
            onDismissRequest = {
                showQuickRoomDialog = false
                pendingAttachDirection = null
            },
            title = {
                Text(
                    if (pendingAttachDirection != null && selectedRoom != null) {
                        "Attach Room (${pendingAttachDirection} of ${selectedRoom.name})"
                    } else {
                        "New Room Box"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (pendingAttachDirection != null) {
                            "Snaps flush alongside the selected room. Drag any room or corner afterward to adjust."
                        } else {
                            "Creates a room area with 4 linked perimeter walls. Drag the room anywhere and snap edges to adjacent rooms."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = roomName,
                        onValueChange = { roomName = it },
                        label = { Text("Room Name") },
                        singleLine = true,
                        modifier = Modifier.testTag("quick_room_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = widthStr,
                            onValueChange = { widthStr = it },
                            label = { Text("Width (m)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("quick_room_width_input")
                        )
                        OutlinedTextField(
                            value = lengthStr,
                            onValueChange = { lengthStr = it },
                            label = { Text("Length (m)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("quick_room_length_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val w = widthStr.toFloatOrNull() ?: 4.5f
                        val l = lengthStr.toFloatOrNull() ?: 3.5f
                        onCreateQuickRoomBox(roomName, w, l, pendingAttachDirection)
                        showQuickRoomDialog = false
                        pendingAttachDirection = null
                    },
                    modifier = Modifier.testTag("confirm_quick_room_button")
                ) { Text("Create Room") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showQuickRoomDialog = false
                    pendingAttachDirection = null
                }) { Text("Cancel") }
            }
        )
    }

    // Rename Room Dialog
    roomToRename?.let { target ->
        var editedName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { roomToRename = null },
            title = { Text("Rename Room") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text("Room Name") },
                    singleLine = true,
                    modifier = Modifier.testTag("rename_room_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editedName.isNotBlank()) onRenameRoom(target, editedName.trim())
                        roomToRename = null
                    },
                    modifier = Modifier.testTag("confirm_rename_room_button")
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { roomToRename = null }) { Text("Cancel") }
            }
        )
    }

    // Independent Map Layers Bottom Sheet
    if (showLayersSheet) {
        ModalBottomSheet(onDismissRequest = { showLayersSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Map Layers & Reference Overlay", style = MaterialTheme.typography.titleLarge)
                LayerToggleRow("Structural Geometry (Walls/Rooms)", layers.structuralGeometry) { v ->
                    onUpdateLayers { it.copy(structuralGeometry = v) }
                }
                LayerToggleRow("Wi-Fi Devices", layers.wifiDevices) { v ->
                    onUpdateLayers { it.copy(wifiDevices = v) }
                }
                LayerToggleRow("Bluetooth / BLE Devices", layers.bluetoothDevices) { v ->
                    onUpdateLayers { it.copy(bluetoothDevices = v) }
                }
                LayerToggleRow("Unknown Transmitters", layers.unknownTransmitters) { v ->
                    onUpdateLayers { it.copy(unknownTransmitters = v) }
                }
                LayerToggleRow("Uncertainty Regions", layers.uncertaintyRegions) { v ->
                    onUpdateLayers { it.copy(uncertaintyRegions = v) }
                }
                LayerToggleRow("Survey Positions", layers.surveyPositions) { v ->
                    onUpdateLayers { it.copy(surveyPositions = v) }
                }
                LayerToggleRow("Signal Heatmaps", layers.signalHeatmaps) { v ->
                    onUpdateLayers { it.copy(signalHeatmaps = v) }
                }
                LayerToggleRow("User Annotations", layers.annotations) { v ->
                    onUpdateLayers { it.copy(annotations = v) }
                }
                LayerToggleRow("Magnetic Anomalies", layers.magneticAnomalies) { v ->
                    onUpdateLayers { it.copy(magneticAnomalies = v) }
                }
                LayerToggleRow("Optical Findings", layers.opticalFindings) { v ->
                    onUpdateLayers { it.copy(opticalFindings = v) }
                }
                if (activeFloor.backgroundImageUri != null) {
                    Text("Reference Image Opacity (${(bgOpacity * 100).toInt()}%)", style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = bgOpacity,
                        onValueChange = {
                            bgOpacity = it
                            onUpdateBackground(null, it)
                        },
                        valueRange = 0.1f..0.9f
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    pendingRoomRect?.let { (s, e) ->
        var roomName by remember { mutableStateOf("Room ${rooms.size + 1}") }
        AlertDialog(
            onDismissRequest = { pendingRoomRect = null },
            title = { Text("Name New Room") },
            text = {
                OutlinedTextField(value = roomName, onValueChange = { roomName = it }, label = { Text("Room Name") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    onAddRoom(
                        roomName.ifBlank { "Room" },
                        minOf(s.x, e.x),
                        minOf(s.y, e.y),
                        maxOf(s.x, e.x),
                        maxOf(s.y, e.y)
                    )
                    pendingRoomRect = null
                }) { Text("Create Room") }
            },
            dismissButton = { TextButton(onClick = { pendingRoomRect = null }) { Text("Cancel") } }
        )
    }

    pendingAnnotationPoint?.let { pt ->
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingAnnotationPoint = null },
            title = { Text("Add Structural Annotation") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Details") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank()) onAddAnnotation(title.trim(), body.trim(), pt)
                    pendingAnnotationPoint = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { pendingAnnotationPoint = null }) { Text("Cancel") } }
        )
    }

    if (showCalibrationDialog && calPoints.size >= 2) {
        var realMeters by remember { mutableStateOf("5.0") }
        AlertDialog(
            onDismissRequest = {
                showCalibrationDialog = false
                calPoints.clear()
            },
            title = { Text("Calibrate Floor Scale") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Straighten, contentDescription = null)
                    Text("Current distance between Cal 1 & Cal 2: %.2f m".format(calPoints[0].distance2D(calPoints[1])))
                    OutlinedTextField(
                        value = realMeters,
                        onValueChange = { realMeters = it },
                        label = { Text("Measured Real Distance (m)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val m = realMeters.toFloatOrNull()
                    if (m != null && m > 0.1f) {
                        onCalibrateScale(calPoints[0], calPoints[1], m)
                    }
                    showCalibrationDialog = false
                    calPoints.clear()
                }) { Text("Apply Scale") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCalibrationDialog = false
                    calPoints.clear()
                }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LayerToggleRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}
