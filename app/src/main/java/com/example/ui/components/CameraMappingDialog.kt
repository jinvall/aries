package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.model.Coordinate3D
import com.example.engine.mapping.ArMappingState
import com.example.engine.mapping.DiscoveredWallCandidate
import com.example.engine.recon.OpticalInspectionAnalyzer
import com.example.engine.recon.OpticalInspectionState
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ProvenanceUserConfirmedColor
import com.example.ui.theme.SignalStrongEmerald
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import kotlin.math.max

private enum class CameraMappingTab(val label: String) {
    TAPE_MEASURE("Camera Tape Measure"),
    PERIMETER_WALK("Perimeter Walk")
}

/**
 * Phone-Only Camera Tape Measure, ARCore Vertical-Plane / Corner Plotter & Optical Inspection Dialog.
 *
 * - Camera Tape Measure: Aims viewport center crosshair at floor/baseboard via ARCore 3D Plane `hitTest`
 *   (on ARCore devices) or CameraX + IMU RotationVector optical floor-plane raycast (`h / tan(tilt)`)
 *   on standard Android handsets so users measure Room Width × Length with zero extra tools.
 * - Perimeter Walk: Corner plotter mini-map + step/compass & nudge pad + AR vertical wall acceptance.
 */
@Composable
fun CameraMappingDialog(
    arState: ArMappingState,
    opticalState: OpticalInspectionState,
    opticalAnalyzer: OpticalInspectionAnalyzer,
    isOpticalMode: Boolean,
    nextRoomIndex: Int = 1,
    onStartAr: () -> Boolean,
    onPollAr: () -> Unit,
    onStopAr: () -> Unit,
    onUpdateViewport: (Int, Int) -> Unit,
    onSetCameraHoldHeight: (Float) -> Unit,
    onPinMeasureA: () -> Unit,
    onPinMeasureB: (assignToWidth: Boolean?) -> Unit,
    onCaptureFromFeet: (assignToWidth: Boolean?) -> Unit,
    onClearMeasure: () -> Unit,
    onCreateMeasuredRoom: (roomName: String, widthM: Float, lengthM: Float) -> Unit,
    onBuildMeasuredWall: (lengthM: Float) -> Unit,
    onCaptureCorner: () -> Unit,
    onUndoCorner: () -> Unit,
    onClearCorners: () -> Unit,
    onNudgeForward: (Float) -> Unit,
    onNudgeCartesian: (Float, Float) -> Unit,
    onResetOrigin: () -> Unit,
    onCommitWalls: (closeLoop: Boolean) -> Unit,
    onAcceptDiscoveredWalls: () -> Unit,
    onLogOpticalFinding: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var useSensorOnlyFallback by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(CameraMappingTab.TAPE_MEASURE) }
    var closeLoop by remember { mutableStateOf(true) }

    var roomName by remember(nextRoomIndex) { mutableStateOf("Room $nextRoomIndex") }
    var widthInput by remember { mutableStateOf("4.50") }
    var lengthInput by remember { mutableStateOf("3.50") }

    // Sync camera-captured Width/Length straight into editable fields
    LaunchedEffect(arState.measuredWidthMeters) {
        arState.measuredWidthMeters?.let { w ->
            widthInput = "%.2f".format(w)
        }
    }
    LaunchedEffect(arState.measuredLengthMeters) {
        arState.measuredLengthMeters?.let { l ->
            lengthInput = "%.2f".format(l)
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
    }

    LaunchedEffect(hasCameraPerm, useSensorOnlyFallback, isOpticalMode) {
        if (!isOpticalMode && (hasCameraPerm || useSensorOnlyFallback)) {
            val arStarted = onStartAr()
            if (arStarted) {
                while (true) {
                    onPollAr()
                    delay(120L)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { onStopAr() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isOpticalMode) "Optical Specular / LED Inspection" else "Camera Measure & Auto-Plot",
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (!isOpticalMode) {
                            Text(
                                text = if (activeTab == CameraMappingTab.TAPE_MEASURE) arState.measureSourceLabel else arState.poseSourceLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (arState.arCoreAvailable) SignalStrongEmerald else CyanPrimary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_camera_mapping_button")) {
                        Icon(Icons.Default.Close, contentDescription = "Close camera mapping")
                    }
                }

                if (!isOpticalMode && (hasCameraPerm || useSensorOnlyFallback)) {
                    TabRow(selectedTabIndex = activeTab.ordinal) {
                        CameraMappingTab.entries.forEach { tab ->
                            Tab(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                text = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("camera_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                if (!hasCameraPerm && !useSensorOnlyFallback) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (isOpticalMode) {
                                "Camera access is needed for live optical lens/LED glint inspection."
                            } else {
                                "Grant Camera permission to aim and measure room dimensions directly from baseboard angles, or continue with Sensor-Only mode."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("grant_camera_button")
                        ) {
                            Text("Grant Camera Permission")
                        }
                        if (!isOpticalMode) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { useSensorOnlyFallback = true },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sensor_only_mapping_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.DirectionsWalk, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Use Sensor / IMU Mode (No Camera)")
                            }
                        }
                    }
                } else {
                    // CameraX Viewfinder + Optical Crosshair / Hotspots Overlay
                    if (hasCameraPerm) {
                        Box(
                            modifier = Modifier
                                .weight(if (isOpticalMode) 1f else 0.42f)
                                .fillMaxWidth()
                                .onSizeChanged { sz -> onUpdateViewport(sz.width, sz.height) }
                        ) {
                            val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                            AndroidView(
                                factory = { ctx ->
                                    val previewView = PreviewView(ctx)
                                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                    cameraProviderFuture.addListener({
                                        runCatching {
                                            val provider = cameraProviderFuture.get()
                                            val preview = Preview.Builder().build().also {
                                                it.surfaceProvider = previewView.surfaceProvider
                                            }
                                            val analysis = ImageAnalysis.Builder()
                                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                                .build()
                                                .also { it.setAnalyzer(analysisExecutor, opticalAnalyzer) }
                                            provider.unbindAll()
                                            provider.bindToLifecycle(
                                                lifecycleOwner,
                                                CameraSelector.DEFAULT_BACK_CAMERA,
                                                preview,
                                                analysis
                                            )
                                        }
                                    }, ContextCompat.getMainExecutor(ctx))
                                    previewView
                                },
                                modifier = Modifier.fillMaxSize()
                            )

                            if (isOpticalMode) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    opticalState.hotspots.forEach { spot ->
                                        val c = Offset(spot.normalizedX * size.width, spot.normalizedY * size.height)
                                        drawCircle(color = Color.Yellow, radius = 22f, center = c, style = Stroke(width = 3f))
                                    }
                                }
                            } else if (activeTab == CameraMappingTab.TAPE_MEASURE) {
                                // Laser Aim Crosshair Reticle
                                val hasValidFloorHit = arState.liveAimDistanceFromPhoneM != null
                                val reticleColor = if (hasValidFloorHit) CyanPrimary else AmberTertiary
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    drawCircle(
                                        color = reticleColor,
                                        radius = 28f,
                                        center = Offset(cx, cy),
                                        style = Stroke(width = 3f)
                                    )
                                    drawCircle(color = reticleColor, radius = 4.5f, center = Offset(cx, cy))
                                    drawLine(reticleColor, Offset(cx - 46f, cy), Offset(cx - 16f, cy), strokeWidth = 2.5f)
                                    drawLine(reticleColor, Offset(cx + 16f, cy), Offset(cx + 46f, cy), strokeWidth = 2.5f)
                                    drawLine(reticleColor, Offset(cx, cy - 46f), Offset(cx, cy - 16f), strokeWidth = 2.5f)
                                    drawLine(reticleColor, Offset(cx, cy + 16f), Offset(cx, cy + 46f), strokeWidth = 2.5f)
                                }
                            }

                            // Top-Left Live HUD
                            Surface(
                                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                                color = Color.Black.copy(alpha = 0.70f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    if (isOpticalMode) {
                                        Text(
                                            text = "Hotspots: ${opticalState.hotspots.size} | Mean Lum: %.0f".format(opticalState.meanLuminance),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.Yellow
                                        )
                                        Text(
                                            text = opticalState.disclaimer,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White
                                        )
                                    } else if (activeTab == CameraMappingTab.TAPE_MEASURE) {
                                        val aimDistText = arState.liveAimDistanceFromPhoneM?.let {
                                            "Aim Dist: %.2f m".format(it)
                                        } ?: "Tilt camera slightly down toward floor baseboard (%.0f°)".format(arState.cameraDownTiltDeg)
                                        Text(
                                            text = aimDistText,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (arState.liveAimDistanceFromPhoneM != null) CyanPrimary else AmberTertiary
                                        )
                                        val spanText = arState.liveSpanABMeters?.let {
                                            "Span A→B: %.2f m".format(it)
                                        } ?: "Point A: ${if (arState.measurePointA != null) "Pinned" else "Not set"} | Tilt %.0f° | Hdg %.0f°".format(
                                            arState.cameraDownTiltDeg, arState.currentHeadingDeg
                                        )
                                        Text(
                                            text = spanText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White
                                        )
                                    } else {
                                        Text(
                                            text = arState.arCoreStatusMessage,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (arState.arCoreAvailable) CyanPrimary else AmberTertiary
                                        )
                                        Text(
                                            text = "Pose (%.1f, %.1f)m | Hdg %.0f° | Steps %d | Drift ±%.2fm".format(
                                                arState.currentPose.x,
                                                arState.currentPose.y,
                                                arState.currentHeadingDeg,
                                                arState.stepCountInSession,
                                                arState.estimatedDriftMeters
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!isOpticalMode && activeTab == CameraMappingTab.TAPE_MEASURE) {
                        Spacer(Modifier.height(8.dp))
                        Column(
                            modifier = Modifier
                                .weight(if (hasCameraPerm) 0.58f else 1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Clear 2-Step Instructions Card
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Phone-Only Tape Measure: Aim crosshair at the floor baseboard. Either pin Corner A → pan to Corner B → Lock Width/Length, OR stand against one wall, aim at the opposite baseboard, and tap Feet → Width / Length.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }

                            // Camera Hold Height Calibration Slider
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Hold Height: %.2fm".format(arState.cameraHoldHeightMeters),
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.width(116.dp)
                                )
                                Slider(
                                    value = arState.cameraHoldHeightMeters,
                                    onValueChange = onSetCameraHoldHeight,
                                    valueRange = 0.9f..1.9f,
                                    modifier = Modifier.weight(1f).testTag("camera_hold_height_slider")
                                )
                                AssistChip(
                                    onClick = { onSetCameraHoldHeight(1.35f) },
                                    label = { Text("1.35m") }
                                )
                            }

                            // 2-Corner Pinning Row (from 1 spot)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = onPinMeasureA,
                                    enabled = arState.liveAimFloorPoint != null,
                                    modifier = Modifier.height(48.dp).testTag("pin_measure_a_button")
                                ) {
                                    Icon(Icons.Default.MyLocation, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (arState.measurePointA != null) "Re-Pin A" else "1. Pin Pt A")
                                }
                                FilledTonalButton(
                                    onClick = { onPinMeasureB(true) },
                                    enabled = arState.measurePointA != null && arState.liveAimFloorPoint != null,
                                    modifier = Modifier.height(48.dp).testTag("pin_b_width_button")
                                ) {
                                    Text("2. Pt B → Width")
                                }
                                FilledTonalButton(
                                    onClick = { onPinMeasureB(false) },
                                    enabled = arState.measurePointA != null && arState.liveAimFloorPoint != null,
                                    modifier = Modifier.height(48.dp).testTag("pin_b_length_button")
                                ) {
                                    Text("2. Pt B → Length")
                                }
                                if (arState.measurePointA != null) {
                                    TextButton(onClick = onClearMeasure, modifier = Modifier.height(48.dp)) {
                                        Text("Reset Pts")
                                    }
                                }
                            }

                            // Wall-to-Wall From Feet Row
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onCaptureFromFeet(true) },
                                    enabled = arState.liveAimDistanceFromPhoneM != null,
                                    modifier = Modifier.height(48.dp).testTag("feet_to_width_button")
                                ) {
                                    Icon(Icons.Default.Straighten, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Feet → Width")
                                }
                                OutlinedButton(
                                    onClick = { onCaptureFromFeet(false) },
                                    enabled = arState.liveAimDistanceFromPhoneM != null,
                                    modifier = Modifier.height(48.dp).testTag("feet_to_length_button")
                                ) {
                                    Icon(Icons.Default.Straighten, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Feet → Length")
                                }
                                val spanForWall = arState.liveSpanABMeters ?: arState.liveAimDistanceFromPhoneM
                                OutlinedButton(
                                    onClick = {
                                        if (spanForWall != null) {
                                            onBuildMeasuredWall(spanForWall)
                                            onDismiss()
                                        }
                                    },
                                    enabled = spanForWall != null && spanForWall >= 0.3f,
                                    modifier = Modifier.height(48.dp).testTag("add_measured_wall_button")
                                ) {
                                    Text(if (spanForWall != null) "+ Wall (%.2fm)".format(spanForWall) else "+ Wall")
                                }
                            }

                            // Room Name + Editable Measured Width / Length Fields
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = roomName,
                                    onValueChange = { roomName = it },
                                    label = { Text("Room Name") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.2f).testTag("measured_room_name_input")
                                )
                                OutlinedTextField(
                                    value = widthInput,
                                    onValueChange = { widthInput = it },
                                    label = { Text("Width (m)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("measured_width_input")
                                )
                                OutlinedTextField(
                                    value = lengthInput,
                                    onValueChange = { lengthInput = it },
                                    label = { Text("Length (m)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("measured_length_input")
                                )
                            }

                            val parsedW = widthInput.toFloatOrNull() ?: 4.5f
                            val parsedL = lengthInput.toFloatOrNull() ?: 3.5f
                            Button(
                                onClick = {
                                    onCreateMeasuredRoom(roomName, parsedW, parsedL)
                                    onDismiss()
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_measured_room_button")
                            ) {
                                Icon(Icons.Default.CheckBoxOutlineBlank, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Create Room Box (%.2fm × %.2fm)".format(parsedW, parsedL))
                            }
                        }
                    } else if (!isOpticalMode && activeTab == CameraMappingTab.PERIMETER_WALK) {
                        Spacer(Modifier.height(8.dp))

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Perimeter Walk: Stand at Corner 1 → Mark Corner → walk along wall (IMU/AR tracks steps) → Mark Corner → Build Walls.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        Box(
                            modifier = Modifier
                                .weight(if (hasCameraPerm) 0.58f else 1f)
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(12.dp))
                                .padding(4.dp)
                        ) {
                            CornerMiniMapCanvas(
                                corners = arState.capturedCorners,
                                discoveredWalls = arState.autoDiscoveredWalls,
                                currentPose = arState.currentPose,
                                headingDeg = arState.currentHeadingDeg,
                                closeLoop = closeLoop,
                                modifier = Modifier.fillMaxSize().testTag("mapping_minimap_canvas")
                            )
                            Text(
                                text = "Corners: ${arState.capturedCorners.size} | AR Planes: ${arState.verticalPlaneCount}V/${arState.horizontalPlaneCount}H",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AssistChip(
                                onClick = { onNudgeForward(1.0f) },
                                label = { Text("+1m Ahead") },
                                modifier = Modifier.testTag("nudge_forward_1m_button")
                            )
                            AssistChip(onClick = { onNudgeCartesian(1.0f, 0f) }, label = { Text("+1m E") })
                            AssistChip(onClick = { onNudgeCartesian(-1.0f, 0f) }, label = { Text("+1m W") })
                            AssistChip(onClick = { onNudgeCartesian(0f, -1.0f) }, label = { Text("+1m N") })
                            AssistChip(onClick = { onNudgeCartesian(0f, 1.0f) }, label = { Text("+1m S") })
                            FilterChip(
                                selected = closeLoop,
                                onClick = { closeLoop = !closeLoop },
                                label = { Text("Close Loop") },
                                modifier = Modifier.testTag("toggle_close_loop_chip")
                            )
                            IconButton(onClick = onResetOrigin, modifier = Modifier.testTag("reset_pose_origin_button")) {
                                Icon(Icons.Default.RestartAlt, contentDescription = "Reset origin pose")
                            }
                        }

                        if (arState.autoDiscoveredWalls.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = { onAcceptDiscoveredWalls(); onDismiss() },
                                modifier = Modifier.fillMaxWidth().testTag("accept_ar_walls_button")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Accept ${arState.autoDiscoveredWalls.size} Auto-Discovered AR Wall(s)")
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = onCaptureCorner,
                                modifier = Modifier.weight(1.2f).height(48.dp).testTag("ar_capture_corner_button")
                            ) {
                                Icon(Icons.Default.AddLocationAlt, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Mark Corner (${arState.capturedCorners.size})")
                            }
                            OutlinedButton(
                                onClick = onUndoCorner,
                                enabled = arState.capturedCorners.isNotEmpty(),
                                modifier = Modifier.height(48.dp).testTag("ar_undo_corner_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo last corner")
                            }
                            if (arState.capturedCorners.isNotEmpty()) {
                                TextButton(onClick = onClearCorners, modifier = Modifier.height(48.dp)) {
                                    Text("Clear")
                                }
                            }
                            Button(
                                onClick = { onCommitWalls(closeLoop); onDismiss() },
                                enabled = arState.capturedCorners.size >= 2,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("ar_commit_walls_button")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Build")
                            }
                        }
                    } else {
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    onLogOpticalFinding("Optical inspection: ${opticalState.hotspots.size} bright reflection/LED candidate(s) observed.")
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Log Optical Pin")
                            }
                            OutlinedButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("Done") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CornerMiniMapCanvas(
    corners: List<Coordinate3D>,
    discoveredWalls: List<DiscoveredWallCandidate>,
    currentPose: Coordinate3D,
    headingDeg: Float,
    closeLoop: Boolean,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

    Canvas(modifier = modifier) {
        val allPts = buildList {
            addAll(corners)
            discoveredWalls.forEach {
                add(it.start)
                add(it.end)
            }
            add(currentPose)
        }
        val minX = (allPts.minOfOrNull { it.x } ?: 0f) - 2.0f
        val maxX = (allPts.maxOfOrNull { it.x } ?: 6f) + 2.0f
        val minY = (allPts.minOfOrNull { it.y } ?: 0f) - 2.0f
        val maxY = (allPts.maxOfOrNull { it.y } ?: 6f) + 2.0f
        val spanX = max(4.0f, maxX - minX)
        val spanY = max(4.0f, maxY - minY)
        val scale = minOf(size.width / spanX, size.height / spanY) * 0.88f
        val padX = (size.width - spanX * scale) / 2f
        val padY = (size.height - spanY * scale) / 2f

        fun toPt(c: Coordinate3D): Offset = Offset(
            x = padX + (c.x - minX) * scale,
            y = padY + (c.y - minY) * scale
        )

        val startGridX = kotlin.math.floor(minX.toDouble()).toInt()
        val endGridX = kotlin.math.ceil(maxX.toDouble()).toInt()
        val startGridY = kotlin.math.floor(minY.toDouble()).toInt()
        val endGridY = kotlin.math.ceil(maxY.toDouble()).toInt()
        for (gx in startGridX..endGridX) {
            val sx = padX + (gx - minX) * scale
            drawLine(gridColor, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1f)
        }
        for (gy in startGridY..endGridY) {
            val sy = padY + (gy - minY) * scale
            drawLine(gridColor, Offset(0f, sy), Offset(size.width, sy), strokeWidth = 1f)
        }

        discoveredWalls.forEach { dw ->
            val a = toPt(dw.start)
            val b = toPt(dw.end)
            drawLine(
                color = CyanPrimary,
                start = a,
                end = b,
                strokeWidth = 4f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
            )
            drawText(
                textMeasurer = textMeasurer,
                text = "AR %.1fm".format(dw.lengthMeters),
                topLeft = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f - 14f),
                style = TextStyle(color = CyanPrimary, fontSize = 9.sp, fontFamily = JetBrainsMonoFamily)
            )
        }

        for (i in 0 until corners.size - 1) {
            val a = toPt(corners[i])
            val b = toPt(corners[i + 1])
            drawLine(color = ProvenanceUserConfirmedColor, start = a, end = b, strokeWidth = 5f)
            val dist = corners[i].distance2D(corners[i + 1])
            drawText(
                textMeasurer = textMeasurer,
                text = "%.1fm".format(dist),
                topLeft = Offset((a.x + b.x) / 2f + 4f, (a.y + b.y) / 2f - 12f),
                style = TextStyle(color = ProvenanceUserConfirmedColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFamily)
            )
        }
        if (closeLoop && corners.size >= 3) {
            val a = toPt(corners.last())
            val b = toPt(corners.first())
            drawLine(
                color = ProvenanceUserConfirmedColor.copy(alpha = 0.7f),
                start = a,
                end = b,
                strokeWidth = 3.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
            )
        }

        if (corners.isNotEmpty()) {
            val lastPt = toPt(corners.last())
            val curPt = toPt(currentPose)
            drawLine(
                color = AmberTertiary.copy(alpha = 0.7f),
                start = lastPt,
                end = curPt,
                strokeWidth = 2.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
        }

        corners.forEachIndexed { idx, c ->
            val p = toPt(c)
            drawCircle(color = Color.White, radius = 9f, center = p)
            drawCircle(color = ProvenanceUserConfirmedColor, radius = 6.5f, center = p)
            drawText(
                textMeasurer = textMeasurer,
                text = "${idx + 1}",
                topLeft = Offset(p.x + 8f, p.y - 10f),
                style = TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFamily)
            )
        }

        val cur = toPt(currentPose)
        rotate(degrees = headingDeg, pivot = cur) {
            val cone = Path().apply {
                moveTo(cur.x, cur.y)
                lineTo(cur.x - 14f, cur.y - 28f)
                lineTo(cur.x + 14f, cur.y - 28f)
                close()
            }
            drawPath(cone, color = CyanPrimary.copy(alpha = 0.30f))
        }
        drawCircle(color = Color.White, radius = 8f, center = cur)
        drawCircle(color = AmberTertiary, radius = 5f, center = cur)
    }
}
