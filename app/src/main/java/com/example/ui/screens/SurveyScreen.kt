package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.ReconFindingEntity
import com.example.data.db.entities.SurveySessionEntity
import com.example.domain.model.AcousticSpectrumSnapshot
import com.example.domain.model.Coordinate3D
import com.example.domain.model.DirectionalPolarBin
import com.example.domain.model.LiveSensorTelemetry
import com.example.domain.model.LocationAlgorithm
import com.example.ui.components.PolarSignalPlot
import com.example.ui.components.TelemetryPill
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.MonoTelemetryStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SurveyScreen(
    handsetPosition: Coordinate3D,
    phoneHeightMeters: Float,
    isMountedMode: Boolean,
    telemetry: LiveSensorTelemetry,
    sessions: List<SurveySessionEntity>,
    candidates: List<DeviceCandidateEntity>,
    observations: List<DeviceObservationEntity>,
    reconFindings: List<ReconFindingEntity>,
    selectedAlgorithm: LocationAlgorithm,
    acousticSpectrum: AcousticSpectrumSnapshot?,
    acousticRunning: Boolean,
    thermalNotice: String,
    sdrNotice: String,
    computePolarBins: (List<DeviceObservationEntity>) -> List<DirectionalPolarBin>,
    onPhoneHeightChange: (Float) -> Unit,
    onMountedModeChange: (Boolean) -> Unit,
    onMarkCheckpoint: (String) -> Unit,
    onStartDirectionalSession: () -> Unit,
    onSelectAlgorithm: (LocationAlgorithm) -> Unit,
    onComputeLocations: (LocationAlgorithm) -> Unit,
    onCalibrateMagnetometer: () -> Unit,
    onRecordMagnetometer: () -> Unit,
    onOpenOpticalInspection: () -> Unit,
    onToggleAcoustic: (Boolean) -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) }
    var algoMenuOpen by remember { mutableStateOf(false) }
    var polarTargetId by remember { mutableStateOf<Long?>(candidates.firstOrNull()?.id) }
    val context = LocalContext.current
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onToggleAcoustic(true)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab) {
            listOf("Spatial Survey", "Directional 360°", "Recon Sensors").forEachIndexed { idx, label ->
                Tab(
                    selected = subTab == idx,
                    onClick = { subTab = idx },
                    text = { Text(label) },
                    modifier = Modifier.testTag("survey_tab_$idx")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (subTab) {
                0 -> {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Handset Survey Configuration", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Position: (%.2f, %.2f)m | Heading: %.0f° | Steps: ${telemetry.stepCountSinceReset}".format(
                                        handsetPosition.x, handsetPosition.y, telemetry.headingDeg
                                    ),
                                    style = MonoTelemetryStyle
                                )
                                Text(
                                    "Phone Height Above Floor: %.2f m (stored per observation; never assumed as transmitter Z height)".format(phoneHeightMeters),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Slider(
                                    value = phoneHeightMeters,
                                    onValueChange = onPhoneHeightChange,
                                    valueRange = 0.2f..2.6f
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Mounted / Tripod Operation", style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = isMountedMode, onCheckedChange = onMountedModeChange)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onMarkCheckpoint("Point #${sessions.sumOf { it.observationCount } + 1}") },
                                        modifier = Modifier.weight(1f).testTag("mark_checkpoint_button")
                                    ) {
                                        Icon(Icons.Default.AddLocationAlt, null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Mark Survey Point")
                                    }
                                    OutlinedButton(onClick = onStartDirectionalSession, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Default.Explore, null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("360° Session")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Transmitter Location Estimation", style = MaterialTheme.typography.titleMedium)
                                OutlinedButton(onClick = { algoMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Algorithm: ${selectedAlgorithm.label}")
                                }
                                DropdownMenu(expanded = algoMenuOpen, onDismissRequest = { algoMenuOpen = false }) {
                                    LocationAlgorithm.entries.forEach { alg ->
                                        DropdownMenuItem(
                                            text = { Text(alg.label) },
                                            onClick = {
                                                algoMenuOpen = false
                                                onSelectAlgorithm(alg)
                                            }
                                        )
                                    }
                                }
                                Button(
                                    onClick = { onComputeLocations(selectedAlgorithm) },
                                    modifier = Modifier.fillMaxWidth().testTag("run_location_estimator_button")
                                ) {
                                    Icon(Icons.Default.Radar, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Compute Locations & Uncertainty")
                                }
                                Text(
                                    "Multi-position RSSI estimates include uncertainty radii and wall attenuation. Single-position measurements cannot resolve exact range.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item {
                        Text("Survey Sessions (${sessions.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    items(sessions.size) { idx ->
                        val s = sessions[idx]
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("${s.name} [${s.surveyMode}]", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Started: ${dateFmt.format(Date(s.startedAtMs))} | Phone h=${s.phoneHeightMeters}m | Mounted=${s.isMounted}",
                                    style = MonoTelemetryStyle
                                )
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Stationary 360° Directional Sampling", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Stand at a fixed floor-plan point, rotate slowly through 360°, and observe handset-shielded RSSI variation by compass heading (${telemetry.headingDeg.toInt()}°).",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    candidates.take(8).forEach { c ->
                                        FilterChip(
                                            selected = polarTargetId == c.id,
                                            onClick = { polarTargetId = c.id },
                                            label = { Text(c.displayName.take(14)) }
                                        )
                                    }
                                }
                                val targetObs = observations.filter { it.candidateId == polarTargetId }
                                val bins = remember(targetObs) { computePolarBins(targetObs) }
                                PolarSignalPlot(bins = bins)
                            }
                        }
                    }
                }

                2 -> {
                    // Magnetometer Survey (Section 17.1)
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Magnetometer Survey", style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TelemetryPill("LIVE", "%.1f µT".format(telemetry.magneticFieldUt), CyanPrimary)
                                    TelemetryPill("BASE", "%.1f µT".format(telemetry.baselineMagneticUt), AmberTertiary)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = onCalibrateMagnetometer, modifier = Modifier.weight(1f)) {
                                        Text("Zero Baseline")
                                    }
                                    Button(onClick = onRecordMagnetometer, modifier = Modifier.weight(1f)) {
                                        Text("Log Mag Sample")
                                    }
                                }
                                Text(
                                    "Magnetic anomalies reflect ferromagnetic structures or DC/AC currents; never classified as definitive electronic device detections.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Optical Inspection (Section 17.2 & 17.3)
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Optical & Specular Reflection Inspection", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Uses CameraX live luminance analysis to highlight specular glints or LED hotspots. Cannot reliably detect all concealed cameras; standard camera IR-cut filters limit IR sensitivity.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Button(onClick = onOpenOpticalInspection) {
                                    Icon(Icons.Default.CameraAlt, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Launch Optical Inspection")
                                }
                            }
                        }
                    }

                    // Acoustic FFT Analysis (Section 17.4)
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Acoustic Frequency Spectrum (Optional)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Computes live in-memory FFT spectrum only. Does NOT record audio files or capture speech.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Button(onClick = {
                                    if (acousticRunning) {
                                        onToggleAcoustic(false)
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                        if (granted) onToggleAcoustic(true) else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }) {
                                    Icon(Icons.Default.GraphicEq, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (acousticRunning) "Stop Acoustic FFT" else "Start Acoustic FFT")
                                }
                                acousticSpectrum?.let { spec ->
                                    Text(
                                        "Peak: %.0f Hz (%.1f dBFS)".format(spec.peakFrequencyHz, spec.peakDbFs),
                                        style = MonoTelemetryStyle,
                                        color = CyanPrimary
                                    )
                                    Canvas(modifier = Modifier.fillMaxWidth().height(80.dp)) {
                                        val bars = spec.magnitudesDb
                                        if (bars.isNotEmpty()) {
                                            val bw = size.width / bars.size
                                            bars.forEachIndexed { idx, db ->
                                                val norm = ((db + 90f) / 90f).coerceIn(0.05f, 1f)
                                                val h = norm * size.height
                                                drawRect(
                                                    color = CyanPrimary,
                                                    topLeft = Offset(idx * bw, size.height - h),
                                                    size = Size((bw - 1.5f).coerceAtLeast(1f), h)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // External Thermal & SDR Hardware Modules (Sections 17.5 & 17.7)
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Optional External Hardware Adapters", style = MaterialTheme.typography.titleMedium)
                                Text("• Thermal Camera: $thermalNotice", style = MaterialTheme.typography.bodySmall)
                                Text("• Software-Defined Radio (SDR): $sdrNotice", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    if (reconFindings.isNotEmpty()) {
                        item { Text("Logged Recon Findings (${reconFindings.size})", style = MaterialTheme.typography.titleMedium) }
                        items(reconFindings.take(15).size) { idx ->
                            val rf = reconFindings[idx]
                            Text("[${rf.moduleType}] (${rf.x}, ${rf.y}) ${rf.summary}", style = MonoTelemetryStyle)
                        }
                    }
                }
            }
        }
    }
}
