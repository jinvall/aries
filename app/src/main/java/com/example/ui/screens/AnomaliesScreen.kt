package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AnomalyRecord
import com.example.domain.model.AnomalySeverity
import com.example.domain.model.AnomalyType
import com.example.domain.model.DataProvenance
import com.example.ui.components.EmptyInstrumentState
import com.example.ui.components.ProvenanceChip
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.SignalStrongEmerald
import com.example.ui.theme.SignalWeakCoral
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnomaliesScreen(
    anomalies: List<AnomalyRecord>,
    onInspectCandidate: (Long) -> Unit
) {
    var selectedSeverity by remember { mutableStateOf<AnomalySeverity?>(null) }
    var selectedType by remember { mutableStateOf<AnomalyType?>(null) }
    val dateFmt = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.US) }

    val filtered = remember(anomalies, selectedSeverity, selectedType) {
        anomalies.filter { a ->
            (selectedSeverity == null || a.severity == selectedSeverity) &&
                (selectedType == null || a.type == selectedType)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("RF & Temporal Anomalies", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Separates measured RF/MAC changes from suspected explanations. Unknown events are never auto-labeled as surveillance.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedSeverity == null,
                    onClick = { selectedSeverity = null },
                    label = { Text("All (${anomalies.size})") },
                    modifier = Modifier.testTag("anomaly_filter_all")
                )
                AnomalySeverity.entries.forEach { sev ->
                    val count = anomalies.count { it.severity == sev }
                    FilterChip(
                        selected = selectedSeverity == sev,
                        onClick = { selectedSeverity = if (selectedSeverity == sev) null else sev },
                        label = { Text("${sev.label} ($count)") },
                        modifier = Modifier.testTag("anomaly_filter_${sev.name.lowercase()}")
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnomalyType.entries.forEach { t ->
                    FilterChip(
                        selected = selectedType == t,
                        onClick = { selectedType = if (selectedType == t) null else t },
                        label = { Text(t.label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyInstrumentState(
                    icon = Icons.Default.WarningAmber,
                    title = "No Anomalies Flagged",
                    subtitle = "Conduct multiple scans or survey sessions across time to surface new transmitters, disappearances, RSSI shifts, or address rotation patterns."
                )
            }
        } else {
            items(filtered, key = { it.id }) { anomaly ->
                val sevColor = when (anomaly.severity) {
                    AnomalySeverity.HIGH -> SignalWeakCoral
                    AnomalySeverity.MEDIUM -> AmberTertiary
                    AnomalySeverity.LOW -> CyanPrimary
                    AnomalySeverity.INFO -> SignalStrongEmerald
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("anomaly_card_${anomaly.id}")
                        .then(
                            if (anomaly.candidateId != null) {
                                Modifier.clickable { onInspectCandidate(anomaly.candidateId) }
                            } else Modifier
                        ),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = sevColor.copy(alpha = 0.16f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    anomaly.severity.label.uppercase(),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = sevColor
                                )
                            }
                            Text(
                                dateFmt.format(Date(anomaly.detectedAtMs)),
                                style = MonoTelemetryStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(anomaly.type.label, style = MaterialTheme.typography.titleMedium)

                        if (anomaly.address != null) {
                            Text(
                                "Address: ${anomaly.address} • Candidate #${anomaly.candidateId ?: "?"}",
                                style = MonoTelemetryStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ProvenanceChip(DataProvenance.OBSERVED_TECHNICAL)
                            Text("Measured Change", style = MaterialTheme.typography.labelMedium)
                        }
                        Text(anomaly.measuredChange, style = MaterialTheme.typography.bodyMedium)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ProvenanceChip(DataProvenance.ALGORITHMIC_INFERENCE)
                            Text("Suspected Explanation", style = MaterialTheme.typography.labelMedium)
                        }
                        Text(
                            anomaly.suspectedExplanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            anomaly.provenanceNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (anomaly.candidateId != null) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Tap to open Device Inspector",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
