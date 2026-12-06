package com.phantomshield.app.ui.compose.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.phantomshield.app.data.DeadZone
import com.phantomshield.app.monitor.TouchMonitor
import com.phantomshield.app.ui.theme.HeatHigh
import com.phantomshield.app.ui.theme.HeatLow
import com.phantomshield.app.ui.theme.HeatMid

/**
 * Renders the live touch grid recorded by [TouchMonitor], optionally with the dead zones that are
 * currently enforced so the user can see whether the ghost area is actually covered.
 */
@Composable
fun TouchHeatmap(
    state: TouchMonitor.State,
    zones: List<DeadZone> = emptyList(),
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0E0B1C))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellW = size.width / TouchMonitor.GRID_X
            val cellH = size.height / TouchMonitor.GRID_Y
            val maxCell = state.maxCell.coerceAtLeast(1)

            // Faint grid so an empty screen still reads as a screen
            val gridColor = Color.White.copy(alpha = 0.04f)
            for (x in 1 until TouchMonitor.GRID_X) {
                drawLine(gridColor, Offset(x * cellW, 0f), Offset(x * cellW, size.height), 1f)
            }
            for (y in 1 until TouchMonitor.GRID_Y) {
                drawLine(gridColor, Offset(0f, y * cellH), Offset(size.width, y * cellH), 1f)
            }

            for (y in 0 until TouchMonitor.GRID_Y) {
                for (x in 0 until TouchMonitor.GRID_X) {
                    val count = state.cell(x, y)
                    if (count == 0) continue
                    val t = (count.toFloat() / maxCell).coerceIn(0f, 1f)
                    val color = when {
                        t < 0.5f -> lerp(HeatLow, HeatMid, t * 2f)
                        else -> lerp(HeatMid, HeatHigh, (t - 0.5f) * 2f)
                    }
                    drawRect(
                        color = color.copy(alpha = 0.25f + 0.6f * t),
                        topLeft = Offset(x * cellW, y * cellH),
                        size = Size(cellW, cellH)
                    )
                }
            }

            zones.forEach { zone ->
                drawRect(
                    color = Color(0xFFFF4D6D),
                    topLeft = Offset(zone.leftPercent * size.width, zone.topPercent * size.height),
                    size = Size(
                        (zone.rightPercent - zone.leftPercent) * size.width,
                        (zone.bottomPercent - zone.topPercent) * size.height
                    ),
                    style = Stroke(width = 3f)
                )
            }
        }
    }
}

private fun lerp(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f
)
