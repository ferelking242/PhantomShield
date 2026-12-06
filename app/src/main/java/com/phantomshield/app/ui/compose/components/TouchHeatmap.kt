package com.phantomshield.app.ui.compose.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.phantomshield.app.data.DeadZone
import com.phantomshield.app.monitor.TouchMonitor
import com.phantomshield.app.ui.theme.HeatHigh
import com.phantomshield.app.ui.theme.HeatLow
import com.phantomshield.app.ui.theme.HeatMid

/**
 * Live map of what the digitiser reported, with the zones that are currently enforced.
 *
 * The last touch is marked with a ring that keeps pulsing, so an idle session still shows that the
 * screen is being watched rather than frozen.
 */
@Composable
fun TouchHeatmap(
    state: TouchMonitor.State,
    zones: List<DeadZone> = emptyList(),
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "heatmap")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "sweep"
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF120E24), Color(0xFF0A0714))
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellW = size.width / TouchMonitor.GRID_X
            val cellH = size.height / TouchMonitor.GRID_Y
            val maxCell = state.maxCell.coerceAtLeast(1)

            val gridColor = Color.White.copy(alpha = 0.035f)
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
                    val color = if (t < 0.5f) lerp(HeatLow, HeatMid, t * 2f)
                    else lerp(HeatMid, HeatHigh, (t - 0.5f) * 2f)
                    val inset = 0.6f
                    drawRoundRect(
                        color = color.copy(alpha = 0.18f + 0.62f * t),
                        topLeft = Offset(x * cellW + inset, y * cellH + inset),
                        size = Size(cellW - inset * 2, cellH - inset * 2),
                        cornerRadius = CornerRadius(cellW * 0.35f)
                    )
                }
            }

            // Scanline: a slow vertical sweep that makes the empty map feel alive.
            val sweepY = sweep * size.height
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, Color(0x337C5CFF), Color.Transparent),
                    startY = sweepY - size.height * 0.12f,
                    endY = sweepY + size.height * 0.12f
                ),
                topLeft = Offset(0f, sweepY - size.height * 0.12f),
                size = Size(size.width, size.height * 0.24f)
            )

            zones.forEach { zone ->
                val topLeft = Offset(zone.leftPercent * size.width, zone.topPercent * size.height)
                val zoneSize = Size(
                    (zone.rightPercent - zone.leftPercent) * size.width,
                    (zone.bottomPercent - zone.topPercent) * size.height
                )
                drawRoundRect(
                    color = Color(0xFFFF4D6D).copy(alpha = 0.10f),
                    topLeft = topLeft,
                    size = zoneSize,
                    cornerRadius = CornerRadius(12f)
                )
                drawRoundRect(
                    color = Color(0xFFFF4D6D),
                    topLeft = topLeft,
                    size = zoneSize,
                    cornerRadius = CornerRadius(12f),
                    style = Stroke(
                        width = 3f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                    )
                )
            }

            val last = state.samples.lastOrNull()
            if (last != null) {
                val center = Offset(last.xPercent * size.width, last.yPercent * size.height)
                val ringRadius = 10f + 26f * sweep
                drawCircle(
                    color = verdictColor(last.verdict).copy(alpha = (1f - sweep) * 0.6f),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = 3f)
                )
                drawCircle(verdictColor(last.verdict), radius = 7f, center = center)
                drawCircle(Color.White, radius = 3f, center = center)
            }
        }
    }
}

private fun verdictColor(verdict: TouchMonitor.Verdict): Color = when (verdict) {
    TouchMonitor.Verdict.GHOST -> Color(0xFFFF4D6D)
    TouchMonitor.Verdict.SUSPECT -> Color(0xFFFFC24B)
    TouchMonitor.Verdict.NORMAL -> Color(0xFF38E8B0)
}

private fun lerp(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = 1f
)
