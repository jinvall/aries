package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.domain.model.DirectionalPolarBin
import com.example.ui.theme.CyanPrimary
import kotlin.math.cos
import kotlin.math.sin

/**
 * Polar RSSI distribution chart for stationary 360-degree handset rotation surveys (Section 11.4).
 * Explicitly disclaims that this represents handset directional sampling, not antenna-array DF.
 */
@Composable
fun PolarSignalPlot(
    bins: List<DirectionalPolarBin>,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(modifier = Modifier.size(210.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = minOf(size.width, size.height) * 0.43f

            listOf(0.33f, 0.66f, 1.0f).forEach { frac ->
                drawCircle(color = gridColor, radius = maxR * frac, center = center, style = Stroke(width = 1.2f))
            }
            for (deg in 0 until 360 step 45) {
                val rad = Math.toRadians(deg.toDouble())
                val end = Offset(
                    center.x + (sin(rad) * maxR).toFloat(),
                    center.y - (cos(rad) * maxR).toFloat()
                )
                drawLine(color = gridColor, start = center, end = end, strokeWidth = 1f)
            }

            if (bins.isNotEmpty()) {
                val sorted = bins.sortedBy { it.headingCenterDeg }
                val path = Path()
                sorted.forEachIndexed { idx, bin ->
                    val norm = ((bin.avgRssi + 100f) / 65f).coerceIn(0.08f, 1f)
                    val r = maxR * norm
                    val rad = Math.toRadians(bin.headingCenterDeg.toDouble())
                    val pt = Offset(
                        center.x + (sin(rad) * r).toFloat(),
                        center.y - (cos(rad) * r).toFloat()
                    )
                    if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                    drawCircle(color = CyanPrimary, radius = 4f, center = pt)
                }
                path.close()
                drawPath(path, color = CyanPrimary.copy(alpha = 0.22f))
                drawPath(path, color = CyanPrimary, style = Stroke(width = 2.5f))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Handset directional RSSI sampling (N/E/S/W). Not antenna-array direction finding.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
