package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

data class TutorialStep(
    val title: String,
    val subtitle: String,
    val bullets: List<String>,
    val proTip: String,
    val icon: ImageVector,
    val actionLabel: String? = null,
    val targetRoute: String? = null,
    val opensCameraMapping: Boolean = false
)

val RF_ATLAS_TUTORIAL_STEPS = listOf(
    TutorialStep(
        title = "1. Project & Multi-Floor Setup",
        subtitle = "Organize your survey site before collecting RF signals.",
        bullets = listOf(
            "Create a Site Environment in the Projects tab.",
            "Add multiple Floors with real elevation (Z meters) and ceiling height for 2.5D visualization.",
            "All walls, surveys, raw packets, and audit history remain strictly scoped to each Environment."
        ),
        proTip = "Export a JSON backup anytime in Reports to transfer full environments cleanly.",
        icon = Icons.Default.FolderOpen,
        actionLabel = "Open Projects",
        targetRoute = "projects"
    ),
    TutorialStep(
        title = "2. Phone-Only Camera Tape Measure",
        subtitle = "Measure real room dimensions with just your phone—no tape measure needed.",
        bullets = listOf(
            "Open Floor Plan → Cam Measure to launch the Camera Tape Measure.",
            "Set your Hold Height (e.g., 1.35m), aim the crosshair at the floor baseboard, and tap 1. Pin Pt A → pan to the other corner → 2. Pt B → Width (or Length).",
            "Or stand against one wall, aim at the opposite baseboard, and tap Feet → Width / Length, then Create Room Box."
        ),
        proTip = "On ARCore devices, 3D plane raycasting is used automatically; standard handsets use optical floor-plane trigonometry.",
        icon = Icons.Default.CameraAlt,
        actionLabel = "Launch Cam Measure",
        targetRoute = "floor_plan",
        opensCameraMapping = true
    ),
    TutorialStep(
        title = "3. Drag, Resize & Snap-Attach Rooms",
        subtitle = "Assemble whole spaces by snapping room boxes flush together.",
        bullets = listOf(
            "Tap + Room Box or switch to the Rooms tool to create and arrange rooms with 4 linked perimeter walls.",
            "Drag inside any room to reposition it—cyan snap guides automatically align edges flush with adjacent rooms.",
            "Drag any corner handle to resize a room, or tap + N / + E / + S / + W on a selected room to attach a neighbor in one tap."
        ),
        proTip = "More ▾ lets you import a PNG/JPEG blueprint and calibrate exact scale between any two points.",
        icon = Icons.Default.Image,
        actionLabel = "Open Floor Plan",
        targetRoute = "floor_plan"
    ),
    TutorialStep(
        title = "4. Zoomable 3D View & Fine-Tuning",
        subtitle = "Pinch-zoom anytime, orbit in 3D, and tune wall RF materials.",
        bullets = listOf(
            "Pinch with two fingers to zoom/pan on any tool, or tap the top-right + / - / Fit buttons.",
            "Toggle 3D View (2.5D) to inspect vertical wall geometry and orbit/tilt with one finger or rotate buttons.",
            "Use Edit Wall to drag individual wall endpoints or assign Drywall, Concrete, Brick, Glass, or Metal attenuation."
        ),
        proTip = "Wall materials directly adjust 2.4 GHz and 5/6 GHz attenuation in location estimates.",
        icon = Icons.Default.Edit,
        actionLabel = "Open Floor Plan",
        targetRoute = "floor_plan"
    ),
    TutorialStep(
        title = "5. Real RF Discovery (Wi-Fi / BLE / RTT)",
        subtitle = "Observe genuine local radio traffic with OS transparency.",
        bullets = listOf(
            "Go to RF Scan, enable Wi-Fi, BLE, and optional Bluetooth Classic, then tap Start Scan.",
            "RF Atlas logs real RSSI, frequency/channel, OUI universal vs U/L randomized MAC bits, and ASCII/IE bytes.",
            "Android 9+ throttles active Wi-Fi scans (4 per 2 min); freshness and cached status are shown honestly."
        ),
        proTip = "Run Wi-Fi RTT on IEEE 802.11mc responder APs for meter-accurate ranging.",
        icon = Icons.Default.Radar,
        actionLabel = "Open RF Scanner",
        targetRoute = "rf_scanner"
    ),
    TutorialStep(
        title = "6. 360° & Walkthrough Surveys",
        subtitle = "Capture multi-point observations for spatial localization.",
        bullets = listOf(
            "Set your handset height (h in meters) and mounted/handheld mode in the Survey tab.",
            "Walk between points during an active scan or tap Mark Checkpoint at known positions.",
            "Tap Estimate Pos to run Weighted Least Squares + wall-attenuation path-loss estimation."
        ),
        proTip = "Keep 2.5D mode on to see where transmitter vertical height [Z:?] remains uncertain.",
        icon = Icons.Default.Explore,
        actionLabel = "Open Survey",
        targetRoute = "survey"
    ),
    TutorialStep(
        title = "7. Device Inspector & Evidence Audit",
        subtitle = "Every label separates Measured Facts from User Edits.",
        bullets = listOf(
            "Tap any transmitter marker or row in Devices to open its Inspector Sheet.",
            "Inspect MAC bit analysis (U/L local randomization bit, I/G multicast bit), ASCII strings, and 360° polar plot.",
            "Review suggested address-rotation correlations—merges are always user-confirmed and reversible."
        ),
        proTip = "Dragging a device marker preserves its algorithmic estimate separately so you can restore anytime.",
        icon = Icons.Default.DevicesOther,
        actionLabel = "Open Devices",
        targetRoute = "devices"
    ),
    TutorialStep(
        title = "8. Heatmaps, Anomalies & Reports",
        subtitle = "Visualize signal density and export evidence-backed packages.",
        bullets = listOf(
            "Switch to Heatmap to view signal strength, observation density, or wall attenuation grids.",
            "Check Anomalies for heuristic signal shifts and MAC rotation alerts with clear measured evidence.",
            "Generate PDF, CSV, or complete JSON backups in the Reports tab."
        ),
        proTip = "Tap the Guide (?) button in the top bar anytime to reopen this walkthrough.",
        icon = Icons.Default.Whatshot,
        actionLabel = "Open Heatmap",
        targetRoute = "heatmap"
    )
)

@Composable
fun TutorialOverlayDialog(
    onNavigateAndClose: (route: String, openCameraMapping: Boolean) -> Unit,
    onDismiss: (markCompleted: Boolean) -> Unit
) {
    var stepIndex by remember { mutableIntStateOf(0) }
    val total = RF_ATLAS_TUTORIAL_STEPS.size
    val step = RF_ATLAS_TUTORIAL_STEPS[stepIndex]

    Dialog(
        onDismissRequest = { onDismiss(false) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("tutorial_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "RF Atlas Guided Tutorial (${stepIndex + 1}/$total)",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    IconButton(
                        onClick = { onDismiss(true) },
                        modifier = Modifier.testTag("tutorial_close_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close tutorial")
                    }
                }

                LinearProgressIndicator(
                    progress = { (stepIndex + 1).toFloat() / total.toFloat() },
                    modifier = Modifier.fillMaxWidth()
                )

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(step.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(step.title, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    step.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(Modifier.height(2.dp))

                        step.bullets.forEach { bullet ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("•", color = MaterialTheme.colorScheme.primary)
                                Text(bullet, style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            )
                        ) {
                            Text(
                                text = "Tip: ${step.proTip}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        if (step.actionLabel != null && step.targetRoute != null) {
                            OutlinedButton(
                                onClick = {
                                    onDismiss(false)
                                    onNavigateAndClose(step.targetRoute, step.opensCameraMapping)
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tutorial_try_step_button")
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(step.actionLabel)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { onDismiss(true) },
                        modifier = Modifier.testTag("tutorial_skip_button")
                    ) {
                        Text("Skip")
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { if (stepIndex > 0) stepIndex-- },
                            enabled = stepIndex > 0,
                            modifier = Modifier.height(48.dp).testTag("tutorial_prev_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Back")
                        }
                        if (stepIndex < total - 1) {
                            Button(
                                onClick = { stepIndex++ },
                                modifier = Modifier.height(48.dp).testTag("tutorial_next_button")
                            ) {
                                Text("Next")
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                            }
                        } else {
                            Button(
                                onClick = { onDismiss(true) },
                                modifier = Modifier.height(48.dp).testTag("tutorial_finish_button")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Finish")
                            }
                        }
                    }
                }
            }
        }
    }
}
