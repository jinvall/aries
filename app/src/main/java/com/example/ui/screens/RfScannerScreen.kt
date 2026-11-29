package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.entities.AddressIdentityEntity
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.domain.model.DataProvenance
import com.example.domain.model.PermissionDiagnostic
import com.example.domain.model.RadioTechnology
import com.example.domain.model.ScanSessionState
import com.example.engine.rf.WifiRttMeasurement
import com.example.engine.rf.WifiScanBatchStatus
import com.example.ui.components.EmptyInstrumentState
import com.example.ui.components.ProvenanceChip
import com.example.ui.components.RssiBadge
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.SignalStrongEmerald
import com.example.ui.theme.SignalWeakCoral

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RfScannerScreen(
    scanState: ScanSessionState,
    wifiEnabled: Boolean,
    bleEnabled: Boolean,
    btClassicEnabled: Boolean,
    wifiStatus: WifiScanBatchStatus,
    bleStatusMessage: String,
    rttStatus: String,
    rttResults: List<WifiRttMeasurement>,
    permissions: List<PermissionDiagnostic>,
    candidates: List<DeviceCandidateEntity>,
    addresses: List<AddressIdentityEntity>,
    observations: List<DeviceObservationEntity>,
    onSetRadioToggles: (Boolean, Boolean, Boolean) -> Unit,
    onStartScan: () -> Unit,
    onPauseScan: () -> Unit,
    onResumeScan: () -> Unit,
    onStopScan: () -> Unit,
    onManualWifiRescan: () -> Unit,
    onRunRtt: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onInspectCandidate: (Long) -> Unit
) {
    val missingCorePerms = permissions.filter { it.requiredForCoreRf && !it.granted }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onRefreshPermissions()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("RF Discovery Scanner", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Real Android Wi-Fi, BLE, Bluetooth Classic & 802.11mc RTT observations.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (missingCorePerms.isNotEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f))) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = AmberTertiary)
                            Text("Radio Permissions Required", style = MaterialTheme.typography.titleSmall)
                        }
                        missingCorePerms.forEach { p ->
                            Text("• ${p.title}: ${p.rationale}", style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = { permLauncher.launch(missingCorePerms.map { it.permission }.toTypedArray()) },
                            modifier = Modifier.testTag("grant_rf_permissions_button")
                        ) {
                            Text("Grant Required Permissions")
                        }
                    }
                }
            }
        }

        // Session Controls & Radio Toggles
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Session State: ${scanState.label}", style = MaterialTheme.typography.titleMedium, color = CyanPrimary)
                        if (wifiStatus.isThrottled) {
                            Text("OS THROTTLED", style = MonoTelemetryStyle, color = AmberTertiary)
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = wifiEnabled,
                            onClick = { onSetRadioToggles(!wifiEnabled, bleEnabled, btClassicEnabled) },
                            leadingIcon = { Icon(Icons.Default.Wifi, null) },
                            label = { Text("Wi-Fi") }
                        )
                        FilterChip(
                            selected = bleEnabled,
                            onClick = { onSetRadioToggles(wifiEnabled, !bleEnabled, btClassicEnabled) },
                            leadingIcon = { Icon(Icons.Default.Bluetooth, null) },
                            label = { Text("BLE") }
                        )
                        FilterChip(
                            selected = btClassicEnabled,
                            onClick = { onSetRadioToggles(wifiEnabled, bleEnabled, !btClassicEnabled) },
                            label = { Text("BT Classic") }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        when (scanState) {
                            ScanSessionState.IDLE, ScanSessionState.STOPPED, ScanSessionState.ERROR -> {
                                Button(
                                    onClick = onStartScan,
                                    modifier = Modifier.weight(1f).testTag("start_scan_button")
                                ) {
                                    Icon(Icons.Default.PlayArrow, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Start Discovery")
                                }
                            }
                            ScanSessionState.SCANNING, ScanSessionState.THROTTLED -> {
                                OutlinedButton(onClick = onPauseScan, modifier = Modifier.weight(1f).testTag("pause_scan_button")) {
                                    Icon(Icons.Default.Pause, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pause")
                                }
                                Button(
                                    onClick = onStopScan,
                                    colors = ButtonDefaults.buttonColors(containerColor = SignalWeakCoral),
                                    modifier = Modifier.weight(1f).testTag("stop_scan_button")
                                ) {
                                    Icon(Icons.Default.Stop, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stop")
                                }
                            }
                            ScanSessionState.PAUSED -> {
                                Button(onClick = onResumeScan, modifier = Modifier.weight(1f).testTag("resume_scan_button")) {
                                    Icon(Icons.Default.PlayArrow, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Resume")
                                }
                                OutlinedButton(onClick = onStopScan, modifier = Modifier.weight(1f)) {
                                    Text("Stop")
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onManualWifiRescan, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Refresh, null)
                            Spacer(Modifier.width(4.dp))
                            Text("Wi-Fi Poll")
                        }
                        OutlinedButton(onClick = onRunRtt, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.WifiTethering, null)
                            Spacer(Modifier.width(4.dp))
                            Text("802.11mc RTT")
                        }
                    }

                    Text("Wi-Fi: ${wifiStatus.diagnosticMessage}", style = MaterialTheme.typography.bodySmall)
                    Text("BT/BLE: $bleStatusMessage", style = MaterialTheme.typography.bodySmall)
                    Text("RTT: $rttStatus", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (rttResults.isNotEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Wi-Fi RTT Ranging Results", style = MaterialTheme.typography.titleSmall)
                        rttResults.forEach { r ->
                            Text(
                                "${r.bssid}: ${r.distanceMm?.let { "%.2fm ± %.2fm".format(it / 1000f, (r.distanceStdDevMm ?: 0) / 1000f) } ?: r.note}",
                                style = MonoTelemetryStyle
                            )
                        }
                    }
                }
            }
        }

        item {
            Text("Live Observed Transmitters (${candidates.size})", style = MaterialTheme.typography.titleMedium)
        }

        if (candidates.isEmpty()) {
            item {
                EmptyInstrumentState(
                    icon = Icons.Default.Wifi,
                    title = "No Transmitters Recorded Yet",
                    subtitle = "Start a Wi-Fi / BLE discovery session on a physical Android device to collect real RF observations. No simulated packets are generated."
                )
            }
        } else {
            items(candidates.take(80), key = { it.id }) { cand ->
                val addrs = addresses.filter { it.candidateId == cand.id }
                val latestObs = observations.firstOrNull { it.candidateId == cand.id }
                val primaryAddr = addrs.firstOrNull()
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onInspectCandidate(cand.id) }
                        .testTag("scanner_device_${cand.id}"),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(cand.displayName, style = MaterialTheme.typography.titleMedium)
                                ProvenanceChip(DataProvenance.OBSERVED_TECHNICAL)
                            }
                            if (primaryAddr != null) {
                                Text(
                                    "${primaryAddr.macAddress} • U/L=${primaryAddr.ulBit} (${if (primaryAddr.ulBit == 1) "Local" else "Universal"})",
                                    style = MonoTelemetryStyle,
                                    color = CyanPrimary
                                )
                                Text(
                                    "Vendor: ${primaryAddr.resolvedManufacturer ?: "Unresolved"} | ${primaryAddr.ouiProvenance.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            latestObs?.let { obs ->
                                Text(
                                    "${obs.technology.label} • ${obs.frequencyMhz} MHz (Ch ${obs.channel}) • ${if (obs.isCachedScan) "CACHED" else "FRESH"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (obs.isCachedScan) AmberTertiary else SignalStrongEmerald
                                )
                            }
                        }
                        latestObs?.let { RssiBadge(it.rssi) }
                    }
                }
            }
        }
    }
}
