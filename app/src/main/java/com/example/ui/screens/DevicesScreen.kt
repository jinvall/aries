package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.entities.AddressIdentityEntity
import com.example.data.db.entities.CorrelationEvidenceEntity
import com.example.data.db.entities.DeviceCandidateEntity
import com.example.data.db.entities.DeviceCorrelationEntity
import com.example.data.db.entities.DeviceObservationEntity
import com.example.data.db.entities.ExtractedStringEntity
import com.example.domain.model.DeviceSortOption
import com.example.domain.model.RadioTechnology
import com.example.ui.components.EmptyInstrumentState
import com.example.ui.components.ProvenanceChip
import com.example.ui.components.RssiBadge
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.MonoTelemetryStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DevicesScreen(
    candidates: List<DeviceCandidateEntity>,
    addresses: List<AddressIdentityEntity>,
    observations: List<DeviceObservationEntity>,
    correlations: List<DeviceCorrelationEntity>,
    correlationEvidence: List<CorrelationEvidenceEntity>,
    searchQuery: String,
    asciiSearchResults: List<ExtractedStringEntity>,
    sortOption: DeviceSortOption,
    radioFilter: RadioTechnology?,
    onSearchChange: (String) -> Unit,
    onSortChange: (DeviceSortOption) -> Unit,
    onRadioFilterChange: (RadioTechnology?) -> Unit,
    onRunCorrelationPass: () -> Unit,
    onMergeCandidates: (Long, Long, Long) -> Unit,
    onRejectCorrelation: (Long) -> Unit,
    onInspectCandidate: (Long) -> Unit,
    onHighlightOnMap: (Long) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    val latestObsByCand = remember(observations) {
        observations.groupBy { it.candidateId }.mapValues { (_, list) -> list.maxByOrNull { it.timestampMs } }
    }
    val addrsByCand = remember(addresses) { addresses.groupBy { it.candidateId } }
    val asciiCandidateIds = remember(asciiSearchResults) { asciiSearchResults.map { it.candidateId }.toSet() }

    val filteredAndSorted = remember(candidates, searchQuery, asciiCandidateIds, sortOption, radioFilter, latestObsByCand, addrsByCand) {
        val q = searchQuery.trim().lowercase()
        candidates
            .filter { !it.markerRemovedFromPlot }
            .filter { radioFilter == null || it.primaryTechnology == radioFilter }
            .filter { c ->
                if (q.isEmpty()) true else {
                    val addrs = addrsByCand[c.id].orEmpty()
                    c.displayName.lowercase().contains(q) ||
                        c.category.label.lowercase().contains(q) ||
                        (c.manufacturerHint?.lowercase()?.contains(q) == true) ||
                        addrs.any {
                            it.macAddress.lowercase().contains(q) ||
                                (it.observedSsid?.lowercase()?.contains(q) == true) ||
                                (it.resolvedManufacturer?.lowercase()?.contains(q) == true)
                        } ||
                        c.id in asciiCandidateIds
                }
            }
            .let { list ->
                when (sortOption) {
                    DeviceSortOption.LAST_OBSERVED -> list.sortedByDescending { it.lastObservedMs }
                    DeviceSortOption.FIRST_OBSERVED -> list.sortedBy { it.firstObservedMs }
                    DeviceSortOption.RSSI_DESC -> list.sortedByDescending { latestObsByCand[it.id]?.rssi ?: -999 }
                    DeviceSortOption.DEVICE_TYPE -> list.sortedBy { it.category.label }
                    DeviceSortOption.MANUFACTURER -> list.sortedBy { it.manufacturerHint ?: "zzz" }
                    DeviceSortOption.ADDRESS -> list.sortedBy { addrsByCand[it.id]?.firstOrNull()?.macAddress ?: "zzz" }
                    DeviceSortOption.CONFIDENCE -> list.sortedByDescending { if (it.isUserConfirmed) 2 else if (it.estimatedX != null) 1 else 0 }
                    DeviceSortOption.OBSERVATION_COUNT -> list.sortedByDescending { it.totalObservations }
                    DeviceSortOption.ROOM -> list.sortedBy { it.assignedRoomId ?: Long.MAX_VALUE }
                    DeviceSortOption.FLOOR -> list.sortedBy { it.assignedFloorId ?: Long.MAX_VALUE }
                }
            }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Inventory (${filteredAndSorted.size})") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Correlations (${correlations.size})") })
        }

        if (tab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        label = { Text("Search name, MAC, vendor, SSID, or ASCII strings") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("device_search_input")
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box {
                            OutlinedButton(onClick = { sortMenuOpen = true }) {
                                Text("Sort: ${sortOption.label}")
                            }
                            DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                                DeviceSortOption.entries.forEach { opt ->
                                    DropdownMenuItem(
                                        text = { Text(opt.label) },
                                        onClick = {
                                            sortMenuOpen = false
                                            onSortChange(opt)
                                        }
                                    )
                                }
                            }
                        }
                        listOf(null to "All", RadioTechnology.WIFI to "Wi-Fi", RadioTechnology.BLE to "BLE", RadioTechnology.BLUETOOTH_CLASSIC to "BT").forEach { (tech, lbl) ->
                            FilterChip(
                                selected = radioFilter == tech,
                                onClick = { onRadioFilterChange(tech) },
                                label = { Text(lbl) }
                            )
                        }
                    }
                }

                if (filteredAndSorted.isEmpty()) {
                    item {
                        EmptyInstrumentState(
                            icon = Icons.Default.DevicesOther,
                            title = "No Matching Devices",
                            subtitle = "Run a Wi-Fi / BLE scan or clear active filters."
                        )
                    }
                } else {
                    items(filteredAndSorted, key = { it.id }) { cand ->
                        val candAddrs = addrsByCand[cand.id].orEmpty()
                        val latest = latestObsByCand[cand.id]
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onInspectCandidate(cand.id) }
                                .testTag("inventory_device_${cand.id}"),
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
                                        ProvenanceChip(cand.categoryProvenance)
                                    }
                                    Text(
                                        "${cand.customCategoryName ?: cand.category.label} • ${cand.totalObservations} obs • ${candAddrs.size} MAC(s)",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    candAddrs.firstOrNull()?.let { a ->
                                        Text(
                                            "${a.macAddress} (${if (a.ulBit == 1) "Local U/L=1" else "Univ U/L=0"})",
                                            style = MonoTelemetryStyle,
                                            color = CyanPrimary
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    latest?.let { RssiBadge(it.rssi) }
                                    IconButton(onClick = { onHighlightOnMap(cand.id) }) {
                                        Icon(Icons.Default.Map, contentDescription = "Show on Floor Plan")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Randomized MAC & Multi-Radio Correlation", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Evaluates independent evidence sources without assuming trailing MAC octets remain fixed or treating U/L=1 alone as proof.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Button(onClick = onRunCorrelationPass, modifier = Modifier.testTag("run_correlation_button")) {
                                Icon(Icons.Default.Hub, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Analyze Candidate Correlations")
                            }
                        }
                    }
                }

                items(correlations, key = { it.id }) { corr ->
                    val cA = candidates.find { it.id == corr.primaryCandidateId }
                    val cB = candidates.find { it.id == corr.secondaryCandidateId }
                    val evList = correlationEvidence.filter { it.correlationId == corr.id }
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "${cA?.displayName ?: "#${corr.primaryCandidateId}"} ↔ ${cB?.displayName ?: "#${corr.secondaryCandidateId}"}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(corr.confidence.label, style = MonoTelemetryStyle, color = AmberTertiary)
                            }
                            Text("Status: ${corr.status} | Heuristic Score: ${"%.2f".format(corr.compositeScore)}", style = MonoTelemetryStyle)
                            evList.forEach { ev ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ProvenanceChip(ev.provenance)
                                    Text("${ev.evidenceType.label}: ${ev.details}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (corr.status == "SUGGESTED") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onMergeCandidates(corr.primaryCandidateId, corr.secondaryCandidateId, corr.id) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.MergeType, null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Confirm & Merge")
                                    }
                                    OutlinedButton(
                                        onClick = { onRejectCorrelation(corr.id) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Reject")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
