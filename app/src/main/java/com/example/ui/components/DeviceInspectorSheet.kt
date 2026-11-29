package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.entities.AddressIdentityEntity
import com.example.data.db.entities.AuditHistoryEntity
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.ExtractedStringEntity
import com.example.data.db.entities.FloorEntity
import com.example.data.db.entities.RawMetadataEntity
import com.example.data.db.entities.RoomEntity
import com.example.data.db.entities.SpatialEstimateEntity
import com.example.data.db.entities.UserAnnotationEntity
import com.example.data.db.entities.UserQuestionAnswerEntity
import com.example.domain.model.Coordinate3D
import com.example.domain.model.DataProvenance
import com.example.domain.model.DeviceCategory
import com.example.domain.model.DirectionalPolarBin
import com.example.domain.model.MacAddressAnalysis
import com.example.domain.model.RssiStats
import com.example.engine.intelligence.IdentificationQuestion
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ProvenanceUserConfirmedColor
import com.example.ui.theme.SignalWeakCoral
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeviceInspectorSheet(
    candidate: DeviceCandidateEntity,
    allCandidates: List<DeviceCandidateEntity>,
    addresses: List<AddressIdentityEntity>,
    observations: List<DeviceObservationEntity>,
    rawMetadata: List<RawMetadataEntity>,
    extractedStrings: List<ExtractedStringEntity>,
    userAnswers: List<UserQuestionAnswerEntity>,
    spatialEstimates: List<SpatialEstimateEntity>,
    auditHistory: List<AuditHistoryEntity>,
    annotations: List<UserAnnotationEntity>,
    floors: List<FloorEntity>,
    rooms: List<RoomEntity>,
    rssiStats: RssiStats?,
    polarBins: List<DirectionalPolarBin>,
    questions: List<IdentificationQuestion>,
    analyzeMac: (String) -> MacAddressAnalysis,
    onRename: (String) -> Unit,
    onChangeCategory: (DeviceCategory, String?) -> Unit,
    onToggleLock: (Boolean) -> Unit,
    onToggleHide: (Boolean) -> Unit,
    onMarkUnknown: (Boolean) -> Unit,
    onRemoveFromPlot: () -> Unit,
    onPermanentDelete: () -> Unit,
    onUpdateManualCoordinates: (Coordinate3D) -> Unit,
    onConfirmPosition: () -> Unit,
    onRestoreEstimatedPosition: () -> Unit,
    onAssignFloorRoom: (Long?, Long?) -> Unit,
    onAnswerQuestion: (IdentificationQuestion, String) -> Unit,
    onAddAnnotation: (String, String, Coordinate3D) -> Unit,
    onSeparateAddress: (Long) -> Unit,
    onMergeWithCandidate: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tabIndex by remember { mutableIntStateOf(0) }
    var showPermanentDeleteDialog by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }

    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.US) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.fillMaxHeight(0.92f).testTag("device_inspector_sheet")
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = candidate.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        ProvenanceChip(if (candidate.isUserConfirmed) DataProvenance.USER_CONFIRMED else candidate.categoryProvenance)
                    }
                    Text(
                        text = "Candidate #${candidate.id} • ${candidate.primaryTechnology.label} • ${candidate.totalObservations} obs",
                        style = MonoTelemetryStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close Inspector")
                }
            }

            Spacer(Modifier.height(8.dp))

            TabRow(selectedTabIndex = tabIndex) {
                listOf("Identity", "RF & Spatial", "Raw & ASCII", "History").forEachIndexed { idx, title ->
                    Tab(
                        selected = tabIndex == idx,
                        onClick = { tabIndex = idx },
                        text = { Text(title, maxLines = 1) },
                        modifier = Modifier.testTag("inspector_tab_$idx")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (tabIndex) {
                    0 -> IdentityTab(
                        candidate = candidate,
                        addresses = addresses,
                        userAnswers = userAnswers,
                        questions = questions,
                        floors = floors,
                        rooms = rooms,
                        analyzeMac = analyzeMac,
                        onRename = onRename,
                        onChangeCategory = onChangeCategory,
                        onToggleLock = onToggleLock,
                        onToggleHide = onToggleHide,
                        onMarkUnknown = onMarkUnknown,
                        onRemoveFromPlot = onRemoveFromPlot,
                        onRequestPermanentDelete = { showPermanentDeleteDialog = true },
                        onRequestMerge = { showMergeDialog = true },
                        onSeparateAddress = onSeparateAddress,
                        onAssignFloorRoom = onAssignFloorRoom,
                        onAnswerQuestion = onAnswerQuestion
                    )
                    1 -> RfSpatialTab(
                        candidate = candidate,
                        observations = observations,
                        rssiStats = rssiStats,
                        polarBins = polarBins,
                        dateFmt = dateFmt,
                        onUpdateManualCoordinates = onUpdateManualCoordinates,
                        onConfirmPosition = onConfirmPosition,
                        onRestoreEstimatedPosition = onRestoreEstimatedPosition
                    )
                    2 -> RawAsciiTab(
                        rawMetadata = rawMetadata,
                        extractedStrings = extractedStrings,
                        addresses = addresses
                    )
                    3 -> HistoryTab(
                        candidate = candidate,
                        addresses = addresses,
                        spatialEstimates = spatialEstimates,
                        annotations = annotations,
                        auditHistory = auditHistory,
                        dateFmt = dateFmt,
                        onAddAnnotation = onAddAnnotation
                    )
                }
            }
        }
    }

    if (showPermanentDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showPermanentDeleteDialog = false },
            title = { Text("Permanently Delete Records?") },
            text = {
                Text("This permanently deletes '${candidate.displayName}' and all ${candidate.totalObservations} underlying observations. To hide or remove only the map marker while preserving measurements, use 'Hide' or 'Remove Marker' instead.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermanentDeleteDialog = false
                        onPermanentDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalWeakCoral)
                ) { Text("Delete Permanently") }
            },
            dismissButton = {
                TextButton(onClick = { showPermanentDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showMergeDialog) {
        val others = allCandidates.filter { it.id != candidate.id && !it.markerRemovedFromPlot }
        AlertDialog(
            onDismissRequest = { showMergeDialog = false },
            title = { Text("Merge Another Candidate Into #${candidate.id}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Merging preserves all historical MAC addresses and observations non-destructively.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    others.take(12).forEach { other ->
                        OutlinedButton(
                            onClick = {
                                showMergeDialog = false
                                onMergeWithCandidate(other.id)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("#${other.id} ${other.displayName} (${other.totalObservations} obs)")
                        }
                    }
                    if (others.isEmpty()) Text("No other active candidates available.")
                }
            },
            confirmButton = {
                TextButton(onClick = { showMergeDialog = false }) { Text("Close") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdentityTab(
    candidate: DeviceCandidateEntity,
    addresses: List<AddressIdentityEntity>,
    userAnswers: List<UserQuestionAnswerEntity>,
    questions: List<IdentificationQuestion>,
    floors: List<FloorEntity>,
    rooms: List<RoomEntity>,
    analyzeMac: (String) -> MacAddressAnalysis,
    onRename: (String) -> Unit,
    onChangeCategory: (DeviceCategory, String?) -> Unit,
    onToggleLock: (Boolean) -> Unit,
    onToggleHide: (Boolean) -> Unit,
    onMarkUnknown: (Boolean) -> Unit,
    onRemoveFromPlot: () -> Unit,
    onRequestPermanentDelete: () -> Unit,
    onRequestMerge: () -> Unit,
    onSeparateAddress: (Long) -> Unit,
    onAssignFloorRoom: (Long?, Long?) -> Unit,
    onAnswerQuestion: (IdentificationQuestion, String) -> Unit
) {
    var nameDraft by remember(candidate.id, candidate.displayName) { mutableStateOf(candidate.displayName) }
    var customCatDraft by remember(candidate.id) { mutableStateOf(candidate.customCategoryName.orEmpty()) }
    var catMenuOpen by remember { mutableStateOf(false) }

    // Name & Category Editor
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Device Label") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { if (nameDraft.isNotBlank()) onRename(nameDraft.trim()) }) {
                    Text("Save")
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { catMenuOpen = true }, modifier = Modifier.weight(1f)) {
                    Text("Category: ${candidate.customCategoryName ?: candidate.category.label}")
                }
                DropdownMenu(expanded = catMenuOpen, onDismissRequest = { catMenuOpen = false }) {
                    DeviceCategory.entries.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat.label) },
                            onClick = {
                                catMenuOpen = false
                                onChangeCategory(cat, null)
                            }
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = customCatDraft,
                    onValueChange = { customCatDraft = it },
                    label = { Text("Custom Category (Optional)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = {
                    if (customCatDraft.isNotBlank()) onChangeCategory(candidate.category, customCatDraft.trim())
                }) { Text("Set") }
            }

            // Floor & Room Assignment
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                floors.forEach { f ->
                    FilterChip(
                        selected = candidate.assignedFloorId == f.id,
                        onClick = { onAssignFloorRoom(f.id, candidate.assignedRoomId) },
                        label = { Text(f.name) }
                    )
                }
                rooms.forEach { r ->
                    FilterChip(
                        selected = candidate.assignedRoomId == r.id,
                        onClick = { onAssignFloorRoom(candidate.assignedFloorId, r.id) },
                        label = { Text("Room: ${r.name}") }
                    )
                }
            }
        }
    }

    // Marker & Lifecycle Controls
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(
            selected = candidate.positionLocked,
            onClick = { onToggleLock(!candidate.positionLocked) },
            leadingIcon = { Icon(if (candidate.positionLocked) Icons.Default.Lock else Icons.Default.LockOpen, null) },
            label = { Text(if (candidate.positionLocked) "Locked" else "Lock Pos") }
        )
        FilterChip(
            selected = candidate.markerHidden,
            onClick = { onToggleHide(!candidate.markerHidden) },
            leadingIcon = { Icon(if (candidate.markerHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility, null) },
            label = { Text(if (candidate.markerHidden) "Hidden" else "Hide Marker") }
        )
        FilterChip(
            selected = candidate.isMarkedUnknown,
            onClick = { onMarkUnknown(!candidate.isMarkedUnknown) },
            label = { Text("Mark Unknown") }
        )
        OutlinedButton(onClick = onRequestMerge) {
            Icon(Icons.Default.MergeType, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("Merge")
        }
        OutlinedButton(onClick = onRemoveFromPlot) {
            Text("Remove Plot Marker")
        }
        OutlinedButton(
            onClick = onRequestPermanentDelete,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalWeakCoral)
        ) {
            Icon(Icons.Default.DeleteForever, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("Delete Records")
        }
    }

    // MAC Address Analysis (Section 8)
    Text("Observed MAC Addresses & Bit-Level Analysis (${addresses.size})", style = MaterialTheme.typography.titleMedium)
    addresses.forEach { addr ->
        val analysis = remember(addr.macAddress) { analyzeMac(addr.macAddress) }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(addr.macAddress, style = MonoTelemetryStyle.copy(fontWeight = FontWeight.Bold), color = CyanPrimary)
                    ProvenanceChip(DataProvenance.OBSERVED_TECHNICAL)
                }
                Text(
                    "Octets: ${analysis.octetHexStrings.joinToString(" | ")}",
                    style = MonoTelemetryStyle
                )
                Text(
                    "U/L Bit=${analysis.ulBit} (${analysis.administrationType.label}) • I/G Bit=${analysis.igBit} (${analysis.transmissionType.label})",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "OUI=${analysis.ouiHex} | NIC=${analysis.nicSpecificHex} | Vendor=${analysis.ouiResult.manufacturerName ?: "Not resolved"}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "OUI Provenance: ${analysis.ouiResult.provenance.label} — ${analysis.ouiResult.confidenceNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (addresses.size > 1) {
                    OutlinedButton(onClick = { onSeparateAddress(addr.id) }) {
                        Icon(Icons.Default.CallSplit, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Separate Into Independent Candidate")
                    }
                }
            }
        }
    }

    // User-Assisted Identification Q&A (Section 13)
    Text("User-Assisted Identification Q&A (Optional)", style = MaterialTheme.typography.titleMedium)
    questions.forEach { q ->
        val existingAnswer = userAnswers.firstOrNull { it.questionKey == q.key }?.answerValue
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(q.prompt, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                if (existingAnswer != null) ProvenanceChip(DataProvenance.USER_ENTERED)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                q.options.forEach { opt ->
                    FilterChip(
                        selected = existingAnswer == opt,
                        onClick = { onAnswerQuestion(q, opt) },
                        label = { Text(opt) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RfSpatialTab(
    candidate: DeviceCandidateEntity,
    observations: List<DeviceObservationEntity>,
    rssiStats: RssiStats?,
    polarBins: List<DirectionalPolarBin>,
    dateFmt: SimpleDateFormat,
    onUpdateManualCoordinates: (Coordinate3D) -> Unit,
    onConfirmPosition: () -> Unit,
    onRestoreEstimatedPosition: () -> Unit
) {
    val activeX = candidate.userConfirmedX ?: candidate.userAdjustedX ?: candidate.estimatedX ?: 0f
    val activeY = candidate.userConfirmedY ?: candidate.userAdjustedY ?: candidate.estimatedY ?: 0f
    var editX by remember(candidate.id, activeX) { mutableStateOf("%.2f".format(Locale.US, activeX)) }
    var editY by remember(candidate.id, activeY) { mutableStateOf("%.2f".format(Locale.US, activeY)) }

    if (rssiStats != null) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("RSSI Telemetry Summary", style = MaterialTheme.typography.titleMedium)
                    ProvenanceChip(DataProvenance.OBSERVED_TECHNICAL)
                }
                Text(
                    "Latest: ${observations.firstOrNull()?.rssi ?: "N/A"} dBm | Avg: ${"%.1f".format(rssiStats.avgRssi)} dBm | Median: ${"%.1f".format(rssiStats.medianRssi)} dBm",
                    style = MonoTelemetryStyle
                )
                Text(
                    "Min/Max: ${rssiStats.minRssi} / ${rssiStats.maxRssi} dBm | StdDev: ${"%.2f".format(rssiStats.stdDev)} dB | Var: ${"%.2f".format(rssiStats.variance)}",
                    style = MonoTelemetryStyle
                )
                observations.firstOrNull()?.let { latest ->
                    Text(
                        "Freq: ${latest.frequencyMhz} MHz (Ch ${latest.channel}) | First: ${dateFmt.format(Date(candidate.firstObservedMs))} | Last: ${dateFmt.format(Date(candidate.lastObservedMs))}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }

    // Signal History Sparkline
    if (observations.size >= 2) {
        val sortedObs = observations.sortedBy { it.timestampMs }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("RSSI History (${sortedObs.size} samples)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Canvas(modifier = Modifier.fillMaxWidth().height(90.dp)) {
                    val pts = sortedObs.takeLast(40)
                    val path = Path()
                    pts.forEachIndexed { idx, o ->
                        val x = if (pts.size <= 1) 0f else (idx.toFloat() / (pts.size - 1)) * size.width
                        val normY = 1f - ((o.rssi + 100f) / 70f).coerceIn(0f, 1f)
                        val y = normY * size.height
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        drawCircle(color = CyanPrimary, radius = 3f, center = Offset(x, y))
                    }
                    drawPath(path, color = CyanPrimary, style = Stroke(width = 2.5f))
                }
            }
        }
    }

    // Directional Polar Plot if samples span multiple headings
    if (polarBins.size >= 3) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("Directional Handset RSSI Polar Distribution", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                PolarSignalPlot(bins = polarBins)
            }
        }
    }

    // Coordinate Provenance Separation (Section 15 Critical Separation)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Spatial Coordinates (Provenance-Separated)", style = MaterialTheme.typography.titleMedium)

            Text(
                "1. Algorithmic Estimate [INFERRED]: " + if (candidate.estimatedX != null) {
                    "(%.2f, %.2f)m ± %.1fm | Z=${candidate.estimatedZ?.let { "%.2fm".format(it) } ?: "Unknown"}".format(
                        candidate.estimatedX, candidate.estimatedY, candidate.estimatedUncertaintyMeters ?: 0f
                    )
                } else "Not yet estimated",
                style = MonoTelemetryStyle,
                color = AmberTertiary
            )
            Text(
                "2. User-Adjusted [USER]: " + if (candidate.userAdjustedX != null) {
                    "(%.2f, %.2f)m".format(candidate.userAdjustedX, candidate.userAdjustedY)
                } else "None",
                style = MonoTelemetryStyle
            )
            Text(
                "3. User-Confirmed [CONFIRMED]: " + if (candidate.userConfirmedX != null) {
                    "(%.2f, %.2f)m".format(candidate.userConfirmedX, candidate.userConfirmedY)
                } else "Not confirmed",
                style = MonoTelemetryStyle,
                color = ProvenanceUserConfirmedColor
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = editX,
                    onValueChange = { editX = it },
                    label = { Text("X (m)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = editY,
                    onValueChange = { editY = it },
                    label = { Text("Y (m)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    val nx = editX.toFloatOrNull()
                    val ny = editY.toFloatOrNull()
                    if (nx != null && ny != null) onUpdateManualCoordinates(Coordinate3D(nx, ny, 0f))
                }) { Text("Move") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onConfirmPosition, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.CheckCircle, null)
                    Spacer(Modifier.width(4.dp))
                    Text("Confirm Pos")
                }
                OutlinedButton(onClick = onRestoreEstimatedPosition, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Restore, null)
                    Spacer(Modifier.width(4.dp))
                    Text("Restore Est")
                }
            }
        }
    }
}

@Composable
private fun RawAsciiTab(
    rawMetadata: List<RawMetadataEntity>,
    extractedStrings: List<ExtractedStringEntity>,
    addresses: List<AddressIdentityEntity>
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("OS API Scope & Packet Capture Disclosure", style = MaterialTheme.typography.titleSmall)
            Text(
                "Standard Android Wi-Fi & BLE APIs expose ScanResult fields, Information Elements (API 30+), and BLE ScanRecord bytes. Arbitrary raw 802.11 monitor-mode packet capture is NOT supported on standard Android.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Text("Extracted Printable ASCII / UTF-8 Strings (${extractedStrings.size})", style = MaterialTheme.typography.titleMedium)
    if (extractedStrings.isEmpty()) {
        Text("No printable ASCII/UTF-8 runs extracted yet.", style = MaterialTheme.typography.bodySmall)
    } else {
        extractedStrings.take(30).forEach { s ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(s.sourceField, style = MaterialTheme.typography.labelMedium, color = CyanPrimary)
                        Text(s.decodingMethod, style = MaterialTheme.typography.labelSmall)
                    }
                    Text("\"${s.decodedText}\"", style = MonoTelemetryStyle.copy(fontWeight = FontWeight.Bold))
                    Text(
                        "Offset=${s.byteOffset} Len=${s.byteLength} | Hex: ${s.rawHex}",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    )
                }
            }
        }
    }

    Text("Raw Scan Metadata & Payloads (${rawMetadata.size})", style = MaterialTheme.typography.titleMedium)
    rawMetadata.take(25).forEach { rm ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("${rm.sourceField} (${rm.byteCount} B)", style = MaterialTheme.typography.labelMedium)
                Text("API: ${rm.apiOrigin}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(rm.decodedSummary, style = MaterialTheme.typography.bodySmall)
                Text(
                    rm.rawHex,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
            }
        }
    }

    Text("Historical Address Records (${addresses.size})", style = MaterialTheme.typography.titleMedium)
    addresses.forEach { a ->
        Text("${a.macAddress} (${a.technology.label}, obs=${a.observationCount})", style = MonoTelemetryStyle)
    }
}

@Composable
private fun HistoryTab(
    candidate: DeviceCandidateEntity,
    addresses: List<AddressIdentityEntity>,
    spatialEstimates: List<SpatialEstimateEntity>,
    annotations: List<UserAnnotationEntity>,
    auditHistory: List<AuditHistoryEntity>,
    dateFmt: SimpleDateFormat,
    onAddAnnotation: (String, String, Coordinate3D) -> Unit
) {
    var annTitle by remember { mutableStateOf("") }
    var annBody by remember { mutableStateOf("") }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Add Annotation", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(value = annTitle, onValueChange = { annTitle = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = annBody, onValueChange = { annBody = it }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                if (annTitle.isNotBlank()) {
                    val x = candidate.userConfirmedX ?: candidate.userAdjustedX ?: candidate.estimatedX ?: 0f
                    val y = candidate.userConfirmedY ?: candidate.userAdjustedY ?: candidate.estimatedY ?: 0f
                    onAddAnnotation(annTitle.trim(), annBody.trim(), Coordinate3D(x, y, 0f))
                    annTitle = ""
                    annBody = ""
                }
            }) { Text("Save Annotation") }
        }
    }

    val candAnnotations = annotations.filter { it.candidateId == candidate.id }
    if (candAnnotations.isNotEmpty()) {
        Text("Annotations (${candAnnotations.size})", style = MaterialTheme.typography.titleMedium)
        candAnnotations.forEach { ann ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(ann.title, style = MaterialTheme.typography.titleSmall)
                        ProvenanceChip(ann.provenance)
                    }
                    Text(ann.body, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    Text("Location Estimates Over Time (${spatialEstimates.size})", style = MaterialTheme.typography.titleMedium)
    spatialEstimates.take(10).forEach { est ->
        Text(
            "${dateFmt.format(Date(est.computedAtMs))} | ${est.algorithm.label}: (%.2f, %.2f)m ± %.1fm".format(
                est.estimatedX, est.estimatedY, est.uncertaintyRadiusMeters
            ),
            style = MonoTelemetryStyle
        )
    }

    HorizontalDivider()
    Text("Audit Trail (${auditHistory.size})", style = MaterialTheme.typography.titleMedium)
    auditHistory.take(20).forEach { ah ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            ProvenanceChip(ah.provenance)
            Column(modifier = Modifier.weight(1f)) {
                Text("${ah.actionType} • ${dateFmt.format(Date(ah.timestampMs))}", style = MaterialTheme.typography.labelMedium)
                Text(ah.details, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
