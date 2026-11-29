package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.engine.mapping.ArMappingState
import com.example.engine.recon.OpticalInspectionAnalyzer
import com.example.engine.recon.OpticalInspectionState
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

/**
 * Live CameraX + Optional ARCore Floor-Plan Mapping & Optical Inspection Dialog (Sections 4.1, 17.2, 17.3).
 */
@Composable
fun CameraMappingDialog(
    arState: ArMappingState,
    opticalState: OpticalInspectionState,
    opticalAnalyzer: OpticalInspectionAnalyzer,
    isOpticalMode: Boolean,
    onStartAr: () -> Boolean,
    onPollAr: () -> Unit,
    onStopAr: () -> Unit,
    onCaptureCorner: () -> Unit,
    onCommitWalls: (closeLoop: Boolean) -> Unit,
    onLogOpticalFinding: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
    }

    LaunchedEffect(hasCameraPerm, isOpticalMode) {
        if (hasCameraPerm && !isOpticalMode) {
            val arStarted = onStartAr()
            if (arStarted) {
                while (true) {
                    onPollAr()
                    delay(120L)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { onStopAr() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isOpticalMode) "Optical Specular / LED Inspection" else "Camera-Assisted Spatial Mapping",
                        style = MaterialTheme.typography.titleLarge
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close camera mapping")
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (!hasCameraPerm) {
                    Column(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Camera permission is required for ARCore / CameraX mapping and optical inspection. You can still build floor plans manually without camera access.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.testTag("grant_camera_button")
                        ) {
                            Text("Grant Camera Permission")
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx)
                                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                cameraProviderFuture.addListener({
                                    runCatching {
                                        val provider = cameraProviderFuture.get()
                                        val preview = Preview.Builder().build().also {
                                            it.surfaceProvider = previewView.surfaceProvider
                                        }
                                        val analysis = ImageAnalysis.Builder()
                                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                            .build()
                                            .also { it.setAnalyzer(analysisExecutor, opticalAnalyzer) }
                                        provider.unbindAll()
                                        provider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analysis
                                        )
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Optical hotspot reticle overlay
                        if (isOpticalMode) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                opticalState.hotspots.forEach { spot ->
                                    val c = Offset(spot.normalizedX * size.width, spot.normalizedY * size.height)
                                    drawCircle(color = Color.Yellow, radius = 22f, center = c, style = Stroke(width = 3f))
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                if (isOpticalMode) {
                                    Text(
                                        text = "Hotspots: ${opticalState.hotspots.size} | Mean Lum: %.0f".format(opticalState.meanLuminance),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.Yellow
                                    )
                                    Text(
                                        text = opticalState.disclaimer,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White
                                    )
                                } else {
                                    Text(
                                        text = arState.arCoreStatusMessage,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.Cyan
                                    )
                                    Text(
                                        text = "Planes: ${arState.detectedPlaneCount} (H:${arState.horizontalPlaneCount} V:${arState.verticalPlaneCount}) | Drift ±%.2fm | Anchors: ${arState.capturedCorners.size}".format(
                                            arState.estimatedDriftMeters
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    if (isOpticalMode) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    onLogOpticalFinding("Optical inspection: ${opticalState.hotspots.size} bright reflection/LED candidate(s) observed.")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Log Optical Pin")
                            }
                            OutlinedButton(onClick = onDismiss) { Text("Done") }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = onCaptureCorner,
                                modifier = Modifier.weight(1f).testTag("ar_capture_corner_button")
                            ) {
                                Icon(Icons.Default.AddLocationAlt, contentDescription = null)
                                Text(" Mark Corner (${arState.capturedCorners.size})")
                            }
                            Button(
                                onClick = { onCommitWalls(true); onDismiss() },
                                enabled = arState.capturedCorners.size >= 2,
                                modifier = Modifier.weight(1f).testTag("ar_commit_walls_button")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null)
                                Text(" Build Walls")
                            }
                        }
                    }
                }
            }
        }
    }
}
