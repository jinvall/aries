package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.entities.CalibrationSettingsEntity
import com.example.data.preferences.AppSettings
import com.example.domain.model.HardwareDiagnostics
import com.example.domain.model.PermissionDiagnostic
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.SignalModerateAmber
import com.example.ui.theme.SignalStrongEmerald
import com.example.ui.theme.SignalWeakCoral

@Composable
fun SettingsScreen(
    appSettings: AppSettings,
    calibration: CalibrationSettingsEntity?,
    ouiEntryCount: Int,
    hardwareDiagnostics: HardwareDiagnostics?,
    permissionDiagnostics: List<PermissionDiagnostic>,
    onDarkThemeChange: (Boolean) -> Unit,
    onBatteryAwareChange: (Boolean) -> Unit,
    onWifiIntervalChange: (Int) -> Unit,
    onUpdateCalibration: (CalibrationSettingsEntity) -> Unit,
    onImportOuiText: (String) -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onOpenTutorial: () -> Unit
) {
    val context = LocalContext.current

    var n24 by remember(calibration?.id, calibration?.updatedAtMs) {
        mutableStateOf((calibration?.pathLossExponent24Ghz ?: 2.7f).toString())
    }
    var n5 by remember(calibration?.id, calibration?.updatedAtMs) {
        mutableStateOf((calibration?.pathLossExponent5Ghz ?: 3.2f).toString())
    }
    var nBle by remember(calibration?.id, calibration?.updatedAtMs) {
        mutableStateOf((calibration?.pathLossExponentBle ?: 2.5f).toString())
    }
    var refWifi by remember(calibration?.id, calibration?.updatedAtMs) {
        mutableStateOf((calibration?.referenceRssiAt1mWifi ?: -42f).toString())
    }
    var refBle by remember(calibration?.id, calibration?.updatedAtMs) {
        mutableStateOf((calibration?.referenceRssiAt1mBle ?: -59f).toString())
    }
    var defaultHeight by remember(calibration?.id, calibration?.updatedAtMs) {
        mutableStateOf((calibration?.defaultPhoneHeightMeters ?: appSettings.defaultPhoneHeightMeters).toString())
    }
    var declination by remember(calibration?.id, calibration?.updatedAtMs) {
        mutableStateOf((calibration?.compassDeclinationDeg ?: 0f).toString())
    }
    var floorAtten by remember(calibration?.id, calibration?.updatedAtMs) {
        mutableStateOf((calibration?.floorAttenuationDb ?: 15f).toString())
    }
    var wifiIntervalSlider by remember(appSettings.wifiScanIntervalSec) {
        mutableFloatStateOf(appSettings.wifiScanIntervalSec.toFloat())
    }
    var customOuiInput by remember { mutableStateOf("") }

    val ouiFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            }.getOrNull()?.let { text ->
                onImportOuiText(text)
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Settings, Calibration & Diagnostics", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Propagation model parameters, offline OUI database management, and real Android hardware capability audit.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // General Preferences
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Instrument Preferences", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tactical Cartographic Dark Theme", style = MaterialTheme.typography.bodyMedium)
                            Text("High-contrast dark mode vs blueprint light theme", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = appSettings.darkThemeEnabled,
                            onCheckedChange = onDarkThemeChange,
                            modifier = Modifier.testTag("dark_theme_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Battery-Aware Scan Pacing", style = MaterialTheme.typography.bodyMedium)
                            Text("Honors Android Wi-Fi scan throttling (4 scans / 2 min)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = appSettings.batteryAwareScanning,
                            onCheckedChange = onBatteryAwareChange,
                            modifier = Modifier.testTag("battery_aware_switch")
                        )
                    }

                    Text("Wi-Fi Poll Interval: ${wifiIntervalSlider.toInt()}s", style = MonoTelemetryStyle)
                    Slider(
                        value = wifiIntervalSlider,
                        onValueChange = { wifiIntervalSlider = it },
                        valueRange = 10f..120f,
                        onValueChangeFinished = { onWifiIntervalChange(wifiIntervalSlider.toInt()) }
                    )

                    OutlinedButton(
                        onClick = onOpenTutorial,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_launch_tutorial_button")
                    ) {
                        Icon(Icons.Default.School, contentDescription = "Launch Interactive Tutorial")
                        Spacer(Modifier.width(6.dp))
                        Text("Launch Interactive Tutorial")
                    }
                }
            }
        }

        // Propagation Calibration
        if (calibration != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("RF Path-Loss & Sensor Calibration", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = n24, onValueChange = { n24 = it }, label = { Text("n (2.4 GHz)") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = n5, onValueChange = { n5 = it }, label = { Text("n (5/6 GHz)") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = nBle, onValueChange = { nBle = it }, label = { Text("n (BLE)") }, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = refWifi, onValueChange = { refWifi = it }, label = { Text("Ref 1m Wi-Fi dBm") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = refBle, onValueChange = { refBle = it }, label = { Text("Ref 1m BLE dBm") }, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = defaultHeight, onValueChange = { defaultHeight = it }, label = { Text("Phone Height (m)") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = declination, onValueChange = { declination = it }, label = { Text("Compass Decl (°)") }, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = floorAtten, onValueChange = { floorAtten = it }, label = { Text("Floor Loss (dB)") }, modifier = Modifier.weight(1f))
                        }
                        Button(
                            onClick = {
                                onUpdateCalibration(
                                    calibration.copy(
                                        pathLossExponent24Ghz = n24.toFloatOrNull() ?: calibration.pathLossExponent24Ghz,
                                        pathLossExponent5Ghz = n5.toFloatOrNull() ?: calibration.pathLossExponent5Ghz,
                                        pathLossExponentBle = nBle.toFloatOrNull() ?: calibration.pathLossExponentBle,
                                        referenceRssiAt1mWifi = refWifi.toFloatOrNull() ?: calibration.referenceRssiAt1mWifi,
                                        referenceRssiAt1mBle = refBle.toFloatOrNull() ?: calibration.referenceRssiAt1mBle,
                                        defaultPhoneHeightMeters = defaultHeight.toFloatOrNull() ?: calibration.defaultPhoneHeightMeters,
                                        compassDeclinationDeg = declination.toFloatOrNull() ?: calibration.compassDeclinationDeg,
                                        floorAttenuationDb = floorAtten.toFloatOrNull() ?: calibration.floorAttenuationDb
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_calibration_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = "Save Calibration")
                            Spacer(Modifier.width(6.dp))
                            Text("Save Calibration Settings")
                        }
                    }
                }
            }
        }

        // Offline OUI Database Management
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Offline IEEE OUI Registry", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Loaded prefixes: $ouiEntryCount (U/L=0 Universal lookups only; U/L=1 local MACs never resolve to hardware OUI).",
                        style = MonoTelemetryStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = customOuiInput,
                        onValueChange = { customOuiInput = it },
                        label = { Text("Paste OUI entries (e.g. AA:BB:CC,Vendor Name)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { ouiFilePicker.launch(arrayOf("text/*", "text/csv", "*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("import_oui_file_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = "Import OUI File")
                            Spacer(Modifier.width(4.dp))
                            Text("Import oui.txt / CSV")
                        }
                        Button(
                            onClick = {
                                if (customOuiInput.isNotBlank()) {
                                    onImportOuiText(customOuiInput)
                                    customOuiInput = ""
                                }
                            },
                            enabled = customOuiInput.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("import_oui_text_button")
                        ) {
                            Text("Add Entries")
                        }
                    }
                }
            }
        }

        // Hardware Capabilities & Sensor Diagnostics
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Hardware & Permission Diagnostics", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(onClick = onRefreshDiagnostics, modifier = Modifier.testTag("refresh_diagnostics_button")) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Diagnostics")
                    Spacer(Modifier.width(4.dp))
                    Text("Refresh")
                }
            }
        }

        if (hardwareDiagnostics != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Radio & Mapping Capabilities", style = MaterialTheme.typography.titleMedium)
                        DiagnosticRow("Wi-Fi Hardware", hardwareDiagnostics.wifiSupported)
                        DiagnosticRow("Wi-Fi 5 GHz", hardwareDiagnostics.wifi5GhzSupported)
                        DiagnosticRow("Wi-Fi 6 GHz", hardwareDiagnostics.wifi6GhzSupported)
                        DiagnosticRow("Wi-Fi RTT (802.11mc)", hardwareDiagnostics.wifiRttSupported)
                        DiagnosticRow("Bluetooth LE", hardwareDiagnostics.bleSupported)
                        DiagnosticRow("BLE Extended Adv", hardwareDiagnostics.bleExtendedAdvSupported)
                        DiagnosticRow("Bluetooth Classic", hardwareDiagnostics.bluetoothClassicSupported)
                        DiagnosticRow("Location Services Enabled", hardwareDiagnostics.locationServicesEnabled)
                        DiagnosticRow("Camera Available", hardwareDiagnostics.cameraAvailable)
                        DiagnosticRow("Microphone Available", hardwareDiagnostics.microphoneAvailable)
                        Text("ARCore: ${hardwareDiagnostics.arCoreStatus}", style = MonoTelemetryStyle)
                        Text(
                            hardwareDiagnostics.wifiScanThrottlingNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text("Device Sensors", style = MaterialTheme.typography.titleSmall)
                        hardwareDiagnostics.sensors.forEach { s ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(s.name, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    if (s.available) s.accuracyLabel else "Unavailable",
                                    style = MonoTelemetryStyle,
                                    color = if (s.available) SignalStrongEmerald else SignalWeakCoral
                                )
                            }
                        }
                    }
                }
            }
        }

        items(permissionDiagnostics, key = { it.permission }) { perm ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(perm.title, style = MaterialTheme.typography.titleSmall)
                        Text(perm.permission, style = MonoTelemetryStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(perm.rationale, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(
                        imageVector = if (perm.granted) Icons.Default.CheckCircle else Icons.Default.Build,
                        contentDescription = if (perm.granted) "Granted" else "Missing",
                        tint = if (perm.granted) SignalStrongEmerald else SignalModerateAmber
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, supported: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(
            if (supported) "Supported" else "Unavailable",
            style = MonoTelemetryStyle,
            color = if (supported) SignalStrongEmerald else SignalModerateAmber
        )
    }
}
