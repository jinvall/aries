package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.RestorePage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.entities.EnvironmentEntity
import com.example.data.db.entities.FloorEntity
import com.example.ui.components.EmptyInstrumentState
import com.example.ui.theme.MonoTelemetryStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectsScreen(
    environments: List<EnvironmentEntity>,
    activeEnvironmentId: Long?,
    floors: List<FloorEntity>,
    activeFloorId: Long?,
    onSelectEnvironment: (Long) -> Unit,
    onCreateEnvironment: (String, String, String) -> Unit,
    onDeleteEnvironment: (EnvironmentEntity) -> Unit,
    onSelectFloor: (Long) -> Unit,
    onAddFloor: (String, Int, Float, Float, Float, Float) -> Unit,
    onRestoreBackupUri: (Uri) -> Unit,
    onOpenFloorPlan: () -> Unit,
    onOpenScanner: () -> Unit
) {
    var showCreateEnvDialog by remember { mutableStateOf(false) }
    var showAddFloorDialog by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onRestoreBackupUri(uri)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Environments & Projects", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Persistent multi-floor RF reconnaissance profiles.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.testTag("restore_project_button")
                    ) {
                        Icon(Icons.Default.RestorePage, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Restore")
                    }
                    Button(
                        onClick = { showCreateEnvDialog = true },
                        modifier = Modifier.testTag("new_environment_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            }
        }

        if (environments.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyInstrumentState(
                            icon = Icons.Default.FolderOpen,
                            title = "No Environments Yet",
                            subtitle = "Create a physical site profile (office, residence, lab) to map floor plans and survey Wi-Fi / BLE transmitters."
                        )
                        Button(
                            onClick = { showCreateEnvDialog = true },
                            modifier = Modifier.testTag("empty_create_env_button")
                        ) {
                            Text("Create First Environment")
                        }
                    }
                }
            }
        } else {
            items(environments, key = { it.id }) { env ->
                val isSelected = env.id == activeEnvironmentId
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectEnvironment(env.id) }
                        .testTag("env_card_${env.id}"),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isSelected) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "Active", tint = MaterialTheme.colorScheme.primary)
                                }
                                Text(env.name, style = MaterialTheme.typography.titleLarge)
                            }
                            IconButton(onClick = { onDeleteEnvironment(env) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete environment")
                            }
                        }
                        if (env.description.isNotBlank()) {
                            Text(env.description, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            "Location: ${env.locationLabel.ifBlank { "Unspecified" }} • Updated ${dateFmt.format(Date(env.updatedAtMs))}",
                            style = MonoTelemetryStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (isSelected) {
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Floors (${floors.size})", style = MaterialTheme.typography.titleSmall)
                                TextButton(onClick = { showAddFloorDialog = true }) {
                                    Icon(Icons.Default.Layers, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Floor")
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                floors.forEach { f ->
                                    val floorActive = f.id == activeFloorId
                                    FilledTonalButton(onClick = { onSelectFloor(f.id) }) {
                                        Text("${if (floorActive) "● " else ""}${f.name} (${f.elevationMeters}m)")
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onOpenFloorPlan, modifier = Modifier.weight(1f)) {
                                    Text("Open Floor Plan")
                                }
                                OutlinedButton(onClick = onOpenScanner, modifier = Modifier.weight(1f)) {
                                    Text("Open RF Scanner")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateEnvDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var loc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateEnvDialog = false },
            title = { Text("New Environment Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Environment Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("env_name_input")
                    )
                    OutlinedTextField(
                        value = loc,
                        onValueChange = { loc = it },
                        label = { Text("Site / Address / Building") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Notes") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateEnvironment(name, desc, loc)
                            showCreateEnvDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_create_env_button")
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateEnvDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddFloorDialog) {
        var name by remember { mutableStateOf("Floor ${floors.size + 1}") }
        var levelIdx by remember { mutableStateOf("${floors.size}") }
        var elev by remember { mutableStateOf("${floors.size * 3.2f}") }
        var ceiling by remember { mutableStateOf("2.8") }
        var width by remember { mutableStateOf("18.0") }
        var height by remember { mutableStateOf("14.0") }
        AlertDialog(
            onDismissRequest = { showAddFloorDialog = false },
            title = { Text("Add Floor Level") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Floor Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = levelIdx, onValueChange = { levelIdx = it }, label = { Text("Level #") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = elev, onValueChange = { elev = it }, label = { Text("Elev (m)") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = ceiling, onValueChange = { ceiling = it }, label = { Text("Ceiling (m)") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = width, onValueChange = { width = it }, label = { Text("Width (m)") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = height, onValueChange = { height = it }, label = { Text("Depth (m)") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddFloor(
                        name.ifBlank { "Floor" },
                        levelIdx.toIntOrNull() ?: floors.size,
                        elev.toFloatOrNull() ?: 0f,
                        ceiling.toFloatOrNull() ?: 2.8f,
                        width.toFloatOrNull() ?: 18f,
                        height.toFloatOrNull() ?: 14f
                    )
                    showAddFloorDialog = false
                }) { Text("Add Floor") }
            },
            dismissButton = {
                TextButton(onClick = { showAddFloorDialog = false }) { Text("Cancel") }
            }
        )
    }
}
