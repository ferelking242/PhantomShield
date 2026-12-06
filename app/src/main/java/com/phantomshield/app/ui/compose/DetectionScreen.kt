package com.phantomshield.app.ui.compose

import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.phantomshield.app.R
import com.phantomshield.app.data.BlockingMode
import com.phantomshield.app.monitor.TouchMonitor
import com.phantomshield.app.monitor.ZoneAnalyzer
import com.phantomshield.app.service.TouchBlockerService
import com.phantomshield.app.ui.compose.components.TouchHeatmap
import com.phantomshield.app.ui.theme.Coral
import com.phantomshield.app.utils.AppStateManager
import com.phantomshield.app.utils.PreferencesManager
import kotlinx.coroutines.delay

/**
 * The detection page is the map: edge to edge, no app bar, no dock. Everything else floats on top
 * of it in a single quiet palette - the only colour is the red that marks what was caught.
 */
@Composable
fun DetectionScreen(onStartDetection: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    val prefs = remember { PreferencesManager(context) }
    val appState = remember { AppStateManager.getInstance(context) }
    val state by TouchMonitor.state.collectAsState()

    var threshold by remember { mutableFloatStateOf(prefs.ghostScoreThreshold) }
    var autoBlock by remember { mutableStateOf(prefs.autoBlockAfterAnalysis) }
    var showTuning by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var dismissedReport by remember { mutableStateOf(false) }

    // Full screen here too: the map runs under the status and navigation bars.
    DisposableEffect(Unit) {
        val controller = activity?.let { WindowCompat.getInsetsController(it.window, it.window.decorView) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    LaunchedEffect(state.running, state.total) {
        while (state.running) {
            now = System.currentTimeMillis()
            delay(500)
        }
        now = System.currentTimeMillis()
        dismissedReport = false
    }

    val elapsed = if (state.startedAt == 0L) 0L else (now - state.startedAt).coerceAtLeast(0L)

    val report = remember(state.total, state.ghosts, state.running, threshold) {
        if (!state.running && state.total > 0) {
            ZoneAnalyzer.report(
                state.samples,
                context.resources.configuration.orientation,
                threshold * 0.75f
            )
        } else {
            null
        }
    }

    val pulse = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (state.running) 1.06f else 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulseScale"
    )
    val pulseAlpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        TouchHeatmap(
            state = state,
            zones = prefs.loadDeadZones(),
            modifier = Modifier.fillMaxSize()
        )

        // Top HUD: one pill, monochrome, no header.
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 26.dp, start = 16.dp, end = 16.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.42f))
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        if (state.running) Coral.copy(alpha = pulseAlpha)
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
            )
            Text(
                if (state.running) "REC ${formatElapsed(elapsed)}" else "IDLE",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            HudValue("touches", state.total.toString())
            HudValue("ghosts", state.ghosts.toString(), highlight = state.ghosts > 0)
            HudValue("events", TouchMonitor.rawEvents.toString())
        }

        if (!state.running && state.total == 0) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 44.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    painterResource(R.drawable.ic_radar),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(40.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "Nothing recorded yet",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Start a session and put the phone down. Every touch the screen receives is drawn " +
                        "here, ghost or not.",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Analysis sheet: what was found, before anything is blocked.
        AnimatedVisibility(
            visible = report != null && !report.isEmpty && !dismissedReport && !state.running,
            enter = fadeIn(tween(180)) + slideInVertically(tween(260)) { it / 2 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(200)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            if (report != null) {
                AnalysisSheet(
                    report = report,
                    autoBlock = autoBlock,
                    onAutoBlockChange = {
                        autoBlock = it
                        prefs.autoBlockAfterAnalysis = it
                    },
                    onBlock = {
                        val fresh = report.zones.map { it.zone }
                        prefs.saveDeadZones(ZoneAnalyzer.merge(prefs.loadDeadZones(), fresh))
                        appState.setBlockingMode(BlockingMode.DYNAMIC_ZONES)
                        appState.setServiceEnabled(true)
                        appState.updateState()
                        TouchBlockerService.start(context)
                        dismissedReport = true
                    },
                    onDismiss = { dismissedReport = true }
                )
            }
        }

        // Bottom controls, floating.
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedVisibility(visible = showTuning, enter = fadeIn(), exit = fadeOut()) {
                TuningSheet(
                    threshold = threshold,
                    onThresholdChange = {
                        threshold = it
                        prefs.ghostScoreThreshold = it
                    },
                    autoBlock = autoBlock,
                    onAutoBlockChange = {
                        autoBlock = it
                        prefs.autoBlockAfterAnalysis = it
                    }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(26.dp)
            ) {
                GhostButton(
                    icon = R.drawable.ic_sliders,
                    contentDescription = "Sensitivity",
                    active = showTuning,
                    onClick = { showTuning = !showTuning }
                )

                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable { onStartDetection() },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(
                                if (state.running) Coral.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painterResource(if (state.running) R.drawable.ic_stop else R.drawable.ic_play),
                            contentDescription = if (state.running) "Stop" else "Start",
                            tint = if (state.running) Coral else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                GhostButton(
                    icon = R.drawable.ic_zap,
                    contentDescription = "Auto-block",
                    active = autoBlock,
                    onClick = {
                        autoBlock = !autoBlock
                        prefs.autoBlockAfterAnalysis = autoBlock
                    }
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                when {
                    state.running && TouchMonitor.rawEvents == 0L -> "Overlay waiting for a touch"
                    state.running -> "Leave the phone idle - ghosts land here"
                    else -> "Tap to record"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HudValue(label: String, value: String, highlight: Boolean = false) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (highlight) Coral else MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.width(3.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun GhostButton(
    icon: Int,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(icon),
            contentDescription = contentDescription,
            modifier = Modifier.size(19.dp),
            tint = if (active) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TuningSheet(
    threshold: Float,
    onThresholdChange: (Float) -> Unit,
    autoBlock: Boolean,
    onAutoBlockChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Black.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Ghost sensitivity",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "%.2f".format(threshold),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Slider(value = threshold, onValueChange = onThresholdChange, valueRange = 0.2f..0.9f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Block as soon as the session ends",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(checked = autoBlock, onCheckedChange = onAutoBlockChange)
            }
        }
    }
}

@Composable
private fun AnalysisSheet(
    report: ZoneAnalyzer.AnalysisReport,
    autoBlock: Boolean,
    onAutoBlockChange: (Boolean) -> Unit,
    onBlock: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 108.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Analysis",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${report.totalTouches} touches · ${report.ghostTouches} ghosts",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                report.headline(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .heightIn(max = 190.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                report.zones.forEachIndexed { index, zone ->
                    ZoneRow(index + 1, zone)
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = autoBlock, onCheckedChange = onAutoBlockChange)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Auto-block",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Dismiss",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onDismiss() }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onBlock() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_block),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.surface
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Block ${report.zones.size}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.surface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoneRow(index: Int, zone: ZoneAnalyzer.ZoneInsight) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Coral.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                index.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Coral
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    zone.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "%.1f%% of screen".format(zone.coveragePercent),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                "${zone.touches} touches · ${zone.ghosts} ghost" + if (zone.burst > 1) " · ${zone.burst} in a burst" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(zone.confidence)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Coral.copy(alpha = 0.85f))
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            "${(zone.confidence * 100).toInt()}%",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatElapsed(millis: Long): String {
    val seconds = millis / 1000
    val minutes = seconds / 60
    return if (minutes > 0) "%d:%02d".format(minutes, seconds % 60) else "${seconds}s"
}
