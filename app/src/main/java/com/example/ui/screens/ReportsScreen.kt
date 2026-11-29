package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RestorePage
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.db.entities.EnvironmentEntity
import com.example.data.db.entities.ReportEntity
import com.example.engine.reporting.ReportScope
import com.example.ui.components.EmptyInstrumentState
import com.example.ui.theme.MonoTelemetryStyle
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
    activeEnvironment: EnvironmentEntity?,
    reports: List<ReportEntity>,
    selectedCandidateCount: Int,
    lastExportedFile: File?,
    onExportReport: (ReportScope, String) -> Unit,
    onExportJsonBackupUri: (Uri) -> Unit,
    onRestoreJsonBackupUri: (Uri) -> Unit
) {
    val context = LocalContext.current
    var selectedScope by remember { mutableStateOf(ReportScope.COMPLETE_ENVIRONMENT) }
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportJsonBackupUri(uri)
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onRestoreJsonBackupUri(uri)
    }

    fun shareFile(file: File, mime: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Reports & Project Backups", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Generate PDF and CSV reconnaissance reports with explicit provenance tags, or export/restore full JSON project archives.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (activeEnvironment == null) {
            item {
                EmptyInstrumentState(
                    icon = Icons.Default.Description,
                    title = "No Active Environment",
                    subtitle = "Select or create an environment in Projects to export reports or create a backup."
                )
            }
            return@LazyColumn
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Report Scope (${activeEnvironment.name})", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReportScope.entries.forEach { scope ->
                            FilterChip(
                                selected = selectedScope == scope,
                                onClick = { selectedScope = scope },
                                label = { Text(scope.label) },
                                modifier = Modifier.testTag("report_scope_${scope.name.lowercase()}")
                            )
                        }
                    }

                    if (selectedScope == ReportScope.SELECTED_DEVICES || selectedScope == ReportScope.INDIVIDUAL_DEVICE) {
                        Text(
                            "Currently selected candidates: $selectedCandidateCount (select devices in Floor Plan or Devices tab; defaults to all if none selected).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onExportReport(selectedScope, "PDF") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_pdf_button")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF")
                            Spacer(Modifier.width(6.dp))
                            Text("Export PDF")
                        }
                        OutlinedButton(
                            onClick = { onExportReport(selectedScope, "CSV") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_csv_button")
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = "Export CSV")
                            Spacer(Modifier.width(6.dp))
                            Text("Export CSV")
                        }
                    }

                    if (lastExportedFile != null && lastExportedFile.exists()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Latest: ${lastExportedFile.name}",
                                style = MonoTelemetryStyle,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    val mime = if (lastExportedFile.extension.equals("pdf", true)) "application/pdf" else "text/csv"
                                    shareFile(lastExportedFile, mime)
                                },
                                modifier = Modifier.testTag("share_latest_report_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share Report")
                                Spacer(Modifier.width(4.dp))
                                Text("Share")
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Full Project JSON Backup & Restore", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Preserves floor geometry, rooms, walls, calibration, survey sessions, all MAC address identities, observations, raw metadata, extracted ASCII strings, annotations, and audit logs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val slug = activeEnvironment.name.replace(Regex("[^A-Za-z0-9_-]"), "_")
                                createBackupLauncher.launch("rfatlas_${slug}_backup.json")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("backup_json_button")
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = "Export JSON Backup")
                            Spacer(Modifier.width(6.dp))
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = { openBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("restore_json_button")
                        ) {
                            Icon(Icons.Default.RestorePage, contentDescription = "Restore JSON Backup")
                            Spacer(Modifier.width(6.dp))
                            Text("Restore JSON")
                        }
                    }
                }
            }
        }

        item {
            Text("Generated Report History (${reports.size})", style = MaterialTheme.typography.titleMedium)
        }

        if (reports.isEmpty()) {
            item {
                Text(
                    "No reports generated yet for this environment.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(reports, key = { it.id }) { rep ->
                val f = File(rep.filePath)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${rep.format} • ${rep.reportScope}", style = MaterialTheme.typography.titleSmall)
                            Text(rep.summary, style = MaterialTheme.typography.bodySmall)
                            Text(dateFmt.format(Date(rep.generatedAtMs)), style = MonoTelemetryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (f.exists()) {
                            OutlinedButton(
                                onClick = {
                                    val mime = if (rep.format.equals("PDF", true)) "application/pdf" else "text/csv"
                                    shareFile(f, mime)
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share ${rep.reportScope}")
                            }
                        }
                    }
                }
            }
        }
    }
}
