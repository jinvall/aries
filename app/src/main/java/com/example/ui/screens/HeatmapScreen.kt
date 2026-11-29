package com.example.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DoorEntity
import com.example.data.db.entities.FloorEntity
import com.example.data.db.entities.ReconFindingEntity
import com.example.data.db.entities.RoomEntity
import com.example.data.db.entities.SurveyPositionEntity
import com.example.data.db.entities.SurveySessionEntity
import com.example.data.db.entities.UserAnnotationEntity
import com.example.data.db.entities.WallEntity
import com.example.data.db.entities.WindowEntity
import com.example.domain.model.Coordinate3D
import com.example.domain.model.FloorPlanLayerVisibility
import com.example.domain.model.FloorPlanTool
import com.example.domain.model.HeatmapGrid
import com.example.domain.model.HeatmapMetric
import com.example.domain.model.SpatialViewMode
import com.example.ui.components.EmptyInstrumentState
import com.example.ui.components.FloorPlanCanvas
import com.example.ui.theme.MonoTelemetryStyle

@Composable
fun HeatmapScreen(
    floor: FloorEntity?,
    rooms: List<RoomEntity>,
    walls: List<WallEntity>,
    doors: List<DoorEntity>,
    windows: List<WindowEntity>,
    candidates: List<DeviceCandidateEntity>,
    sessions: List<SurveySessionEntity>,
    surveyPositions: List<SurveyPositionEntity>,
    annotations: List<UserAnnotationEntity>,
    reconFindings: List<ReconFindingEntity>,
    heatmapGrid: HeatmapGrid?,
    selectedMetric: HeatmapMetric,
    targetCandidateId: Long?,
    targetSessionId: Long?,
    handsetPosition: Coordinate3D,
    handsetHeadingDeg: Float,
    phoneHeightMeters: Float,
    onSelectMetric: (HeatmapMetric) -> Unit,
    onSelectTargetCandidate: (Long?) -> Unit,
    onSelectSession: (Long?) -> Unit,
    onInspectCandidate: (Long) -> Unit
) {
    if (floor == null) {
        EmptyInstrumentState(
            icon = Icons.Default.Whatshot,
            title = "No Active Floor",
            subtitle = "Create an environment and collect RF observations to render spatial heatmaps."
        )
        return
    }

    var deviceMenuOpen by remember { mutableStateOf(false) }
    var sessionMenuOpen by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("RF & Magnetic Heatmap", style = MaterialTheme.typography.headlineMedium)

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HeatmapMetric.entries.forEach { metric ->
                FilterChip(
                    selected = selectedMetric == metric,
                    onClick = { onSelectMetric(metric) },
                    label = { Text(metric.label) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.weight(1f)) {
                val label = candidates.find { it.id == targetCandidateId }?.displayName ?: "All Transmitters"
                OutlinedButton(onClick = { deviceMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Device: ${label.take(16)}")
                }
                DropdownMenu(expanded = deviceMenuOpen, onDismissRequest = { deviceMenuOpen = false }) {
                    DropdownMenuItem(text = { Text("All Transmitters") }, onClick = {
                        deviceMenuOpen = false
                        onSelectTargetCandidate(null)
                    })
                    candidates.take(20).forEach { c ->
                        DropdownMenuItem(text = { Text("${c.displayName} (${c.primaryTechnology.label})") }, onClick = {
                            deviceMenuOpen = false
                            onSelectTargetCandidate(c.id)
                        })
                    }
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                val sessName = sessions.find { it.id == targetSessionId }?.name ?: "All Sessions"
                OutlinedButton(onClick = { sessionMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Session: ${sessName.take(14)}")
                }
                DropdownMenu(expanded = sessionMenuOpen, onDismissRequest = { sessionMenuOpen = false }) {
                    DropdownMenuItem(text = { Text("All Sessions") }, onClick = {
                        sessionMenuOpen = false
                        onSelectSession(null)
                    })
                    sessions.forEach { s ->
                        DropdownMenuItem(text = { Text(s.name) }, onClick = {
                            sessionMenuOpen = false
                            onSelectSession(s.id)
                        })
                    }
                }
            }
        }

        // Intensity Legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendSwatch("Low", Color(0xFF00B0FF))
                LegendSwatch("Mod", Color(0xFF00E676))
                LegendSwatch("High", Color(0xFFFFB300))
                LegendSwatch("Peak", Color(0xFFFF5252))
            }
            if (heatmapGrid != null && heatmapGrid.cells.isNotEmpty()) {
                Text(
                    "Range %.1f..%.1f (%d cells)".format(heatmapGrid.minValue, heatmapGrid.maxValue, heatmapGrid.cells.size),
                    style = MonoTelemetryStyle
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            FloorPlanCanvas(
                floor = floor,
                rooms = rooms,
                walls = walls,
                doors = doors,
                windows = windows,
                candidates = candidates,
                surveyPositions = surveyPositions,
                annotations = annotations,
                reconFindings = reconFindings,
                heatmapGrid = heatmapGrid,
                layers = FloorPlanLayerVisibility(
                    signalHeatmaps = true,
                    surveyPositions = true,
                    uncertaintyRegions = false,
                    magneticAnomalies = selectedMetric == HeatmapMetric.MAGNETIC_ANOMALY
                ),
                viewMode = SpatialViewMode.MODE_2D,
                activeTool = FloorPlanTool.SELECT,
                handsetPosition = handsetPosition,
                handsetHeadingDeg = handsetHeadingDeg,
                phoneHeightMeters = phoneHeightMeters,
                selectedCandidateIds = emptySet(),
                calibrationPoints = emptyList(),
                onTapWorld = {},
                onDrawWallComplete = { _, _ -> },
                onAddRoomRect = { _, _ -> },
                onSelectCandidate = onInspectCandidate,
                onDragCandidate = { _, _ -> }
            )
        }
    }
}

@Composable
private fun LegendSwatch(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(10.dp).background(color, RoundedCornerShape(2.dp)))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
