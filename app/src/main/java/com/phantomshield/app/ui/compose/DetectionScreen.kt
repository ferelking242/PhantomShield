package com.phantomshield.app.ui.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.phantomshield.app.R
import com.phantomshield.app.data.BlockingMode
import com.phantomshield.app.monitor.TouchMonitor
import com.phantomshield.app.monitor.ZoneAnalyzer
import com.phantomshield.app.service.TouchBlockerService
import com.phantomshield.app.ui.compose.components.TouchHeatmap
import com.phantomshield.app.ui.theme.Amber
import com.phantomshield.app.ui.theme.Coral
import com.phantomshield.app.ui.theme.Mint
import com.phantomshield.app.utils.AppStateManager
import com.phantomshield.app.utils.PreferencesManager
import kotlinx.coroutines.delay

@Composable
fun DetectionScreen(onStartDetection: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { PreferencesManager(context) }
    val appState = remember { AppStateManager.getInstance(context) }
    val state by TouchMonitor.state.collectAsState()

    var threshold by remember { mutableFloatStateOf(prefs.ghostScoreThreshold) }
    var autoBlock by remember { mutableStateOf(prefs.autoBlockAfterAnalysis) }
    var showSensitivity by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(state.running) {
        while (state.running) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }
    val elapsed = if (state.startedAt == 0L) 0L else (now - state.startedAt).coerceAtLeast(0L)

    val pulse = rememberInfiniteTransition(label = "pulse")
    val pulseScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (state.running) 1.12f else 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseScale"
    )
    val touches by animateIntAsState(state.total, tween(320), label = "touches")
    val ghosts by animateIntAsState(state.ghosts, tween(320), label = "ghosts")
    val suspects by animateIntAsState(state.suspects, tween(320), label = "suspects")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                    )
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // No app bar: the map owns the whole width and runs under the status bar.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                TouchHeatmap(
                    state = state,
                    zones = prefs.loadDeadZones(),
                    modifier = Modifier.fillMaxSize()
                )

                if (!state.running) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_radar),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f),
                            modifier = Modifier.size(46.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Nothing recorded yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Start a session and leave the phone on a table. Every touch the screen " +
                                "receives is drawn on the overlay, ghost or not.",
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Stats strip, painted on the gradient - no card, no header.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Stat("Touches", touches.toString(), MaterialTheme.colorScheme.onSurface)
                Stat("Ghost", ghosts.toString(), Coral)
                Stat("Suspect", suspects.toString(), Amber)
                Stat("Events", TouchMonitor.rawEvents.toString(), Mint)
                Stat("Time", formatElapsed(elapsed), MaterialTheme.colorScheme.secondary)
            }

            AnimatedVisibility(
                visible = state.running && TouchMonitor.rawEvents == 0L,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Text(
                    "The overlay has not received a single event yet. If you are touching the screen " +
                        "and this stays at 0, the overlay is being hidden - check 'Display over other apps'.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Amber,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }

            // Secondary actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Pill(
                    icon = R.drawable.ic_sliders,
                    label = "Sensitivity",
                    onClick = { showSensitivity = !showSensitivity }
                )
                Pill(
                    icon = R.drawable.ic_zap,
                    label = if (autoBlock) "Auto-block on" else "Auto-block off",
                    active = autoBlock,
                    onClick = {
                        autoBlock = !autoBlock
                        prefs.autoBlockAfterAnalysis = autoBlock
                    }
                )
                Spacer(Modifier.weight(1f))
                if (!state.running && state.total > 0) {
                    Pill(
                        icon = R.drawable.ic_target,
                        label = "Analyse",
                        onClick = {
                            val zones = TouchMonitor.analyze(
                                context.resources.configuration.orientation,
                                prefs.ghostScoreThreshold * 0.75f
                            )
                            if (zones.isEmpty()) {
                                android.widget.Toast.makeText(
                                    context, "No stable ghost area in this session",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                prefs.saveDeadZones(ZoneAnalyzer.merge(prefs.loadDeadZones(), zones))
                                appState.updateState()
                                android.widget.Toast.makeText(
                                    context, "${zones.size} zone(s) created",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = showSensitivity,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Ghost sensitivity", style = MaterialTheme.typography.labelMedium)
                        Text(
                            "%.2f".format(threshold),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Slider(
                        value = threshold,
                        onValueChange = {
                            threshold = it
                            prefs.ghostScoreThreshold = it
                        },
                        valueRange = 0.2f..0.9f
                    )
                }
            }

            // The one control that matters, floating at the bottom.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 26.dp, top = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                if (state.running) listOf(Coral, Color(0xFFB3123A))
                                else listOf(Color(0xFF8A6BFF), Color(0xFF4B2FD6))
                            )
                        )
                        .clickable { onStartDetection() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painterResource(if (state.running) R.drawable.ic_stop else R.drawable.ic_play),
                        contentDescription = if (state.running) "Stop" else "Start",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            if (!state.running && state.ghosts > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Pill(
                        icon = R.drawable.ic_block,
                        label = "Block what was found",
                        active = true,
                        onClick = {
                            val zones = TouchMonitor.analyze(
                                context.resources.configuration.orientation,
                                prefs.ghostScoreThreshold * 0.75f
                            )
                            if (zones.isNotEmpty()) {
                                prefs.saveDeadZones(ZoneAnalyzer.merge(prefs.loadDeadZones(), zones))
                            }
                            appState.setBlockingMode(BlockingMode.DYNAMIC_ZONES)
                            appState.setServiceEnabled(true)
                            appState.updateState()
                            TouchBlockerService.start(context)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
            color = color
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Pill(
    icon: Int,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (active) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (active) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = if (active) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatElapsed(millis: Long): String {
    val seconds = millis / 1000
    val minutes = seconds / 60
    return if (minutes > 0) "%d:%02d".format(minutes, seconds % 60) else "${seconds}s"
}
