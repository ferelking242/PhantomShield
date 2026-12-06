package com.phantomshield.app.ui.compose

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.phantomshield.app.data.BlockingMode
import com.phantomshield.app.monitor.HotspotZones
import com.phantomshield.app.monitor.TouchMonitor
import com.phantomshield.app.service.TouchBlockerService
import com.phantomshield.app.service.TouchMonitorService
import com.phantomshield.app.ui.compose.components.TouchHeatmap
import com.phantomshield.app.ui.theme.Coral
import com.phantomshield.app.ui.theme.Mint
import com.phantomshield.app.ui.theme.Amber
import com.phantomshield.app.utils.AppStateManager
import com.phantomshield.app.utils.PreferencesManager
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectionScreen() {
    val context = LocalContext.current
    val prefs = remember { PreferencesManager(context) }
    val appStateManager = remember { AppStateManager.getInstance(context) }
    val state by TouchMonitor.state.collectAsState()
    val startMonitoring = {
        if (!android.provider.Settings.canDrawOverlays(context)) {
            toast(context, "Allow 'Display over other apps' first")
            (context as? android.app.Activity)?.let {
                com.phantomshield.app.utils.PermissionHelper.requestOverlayPermission(it, 2001)
            }
        } else {
            TouchMonitorService.start(context)
        }
        Unit
    }

    var threshold by remember { mutableFloatStateOf(prefs.ghostScoreThreshold) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(state.running) {
        while (state.running) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    val elapsed = if (state.startedAt == 0L) 0L else (now - state.startedAt).coerceAtLeast(0L)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Ghost detection", fontWeight = FontWeight.Bold)
                        Text(
                            "Every touch that reaches the screen",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { shareSession(context) },
                        enabled = state.total > 0
                    ) { Icon(Icons.Default.Share, "Export session") }
                    IconButton(
                        onClick = { TouchMonitor.clear() },
                        enabled = !state.running && state.total > 0
                    ) { Icon(Icons.Default.Delete, "Clear") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!state.running && state.total == 0) {
                StartCard(onStart = { startMonitoring() })
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Metric(
                        modifier = Modifier.weight(1f),
                        label = "Touches",
                        value = state.total.toString(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Metric(
                        modifier = Modifier.weight(1f),
                        label = "Ghost",
                        value = state.ghosts.toString(),
                        color = Coral
                    )
                    Metric(
                        modifier = Modifier.weight(1f),
                        label = "Suspect",
                        value = state.suspects.toString(),
                        color = Amber
                    )
                    Metric(
                        modifier = Modifier.weight(1f),
                        label = "Time",
                        value = formatElapsed(elapsed),
                        color = Mint
                    )
                }
            }

            TouchHeatmap(
                state = state,
                zones = prefs.loadDeadZones(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
            )

            if (state.running) {
                Text(
                    "The overlay is capturing the screen. Taps do not reach the app underneath - " +
                        "that is exactly why phantom touches can be recorded.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.running) {
                    Button(
                        onClick = { TouchMonitorService.stop(context) },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Stop, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Stop", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Button(
                        onClick = { startMonitoring() },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Start", fontWeight = FontWeight.SemiBold)
                    }
                }
                OutlinedButton(
                    onClick = {
                        val zones = HotspotZones.toZones(
                            TouchMonitor.hotspots(3),
                            context.resources.configuration.orientation
                        )
                        if (zones.isEmpty()) {
                            toast(context, "No hotspot yet - let the ghost touches accumulate.")
                        } else {
                            val existing = prefs.loadDeadZones()
                            prefs.saveDeadZones(existing + zones)
                            appStateManager.updateState()
                            toast(context, "${zones.size} dead zone(s) created")
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Text("Save zones")
                }
            }

            if (!state.running && state.ghosts > 0) {
                Button(
                    onClick = {
                        val zones = HotspotZones.toZones(
                            TouchMonitor.hotspots(3),
                            context.resources.configuration.orientation
                        )
                        if (zones.isNotEmpty()) {
                            prefs.saveDeadZones(prefs.loadDeadZones() + zones)
                        }
                        appStateManager.setBlockingMode(BlockingMode.DYNAMIC_ZONES)
                        appStateManager.setServiceEnabled(true)
                        TouchBlockerService.start(context)
                        appStateManager.updateState()
                        toast(context, "Ghost areas blocked")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Text("Block the detected areas now", fontWeight = FontWeight.SemiBold)
                }
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Ghost sensitivity", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "%.2f".format(threshold),
                            style = MaterialTheme.typography.titleSmall,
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
                    Text(
                        "Lower = more touches flagged. A tap with no travel, zero pressure and no " +
                            "contact size scores high; a real finger swipe scores low.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (state.samples.isNotEmpty()) {
                Text("Recent touches", style = MaterialTheme.typography.titleMedium)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.samples.takeLast(12).reversed().forEach { sample ->
                        TouchRow(sample)
                    }
                }
            }
        }
    }
}

@Composable
private fun StartCard(onStart: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Icon(
                Icons.Default.TouchApp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
            Spacer(Modifier.height(12.dp))
            Text("Record the phantom taps", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Start a session, then leave the phone alone on a table. Phantom touches land on " +
                    "the recorder instead of your launcher, and the heatmap shows exactly where the " +
                    "digitiser is failing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                Icon(Icons.Default.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text("Start recording", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Metric(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    color: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TouchRow(sample: TouchMonitor.Sample) {
    val color = when (sample.verdict) {
        TouchMonitor.Verdict.GHOST -> Coral
        TouchMonitor.Verdict.SUSPECT -> Amber
        TouchMonitor.Verdict.NORMAL -> Mint
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "${sample.toolLabel} · ${(sample.xPercent * 100).toInt()}% , ${(sample.yPercent * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "${sample.durationMs} ms · ${sample.moveCount} moves · p=%.2f · size=%.2f".format(
                        sample.pressure, sample.size
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                "%.2f".format(sample.score),
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun formatElapsed(millis: Long): String {
    val seconds = millis / 1000
    val minutes = seconds / 60
    return when {
        minutes > 0 -> "%d:%02d".format(minutes, seconds % 60)
        else -> "${seconds}s"
    }
}

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

private fun shareSession(context: Context) {
    val text = TouchMonitor.sessionSummary()
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Phantom Shield session")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Export session"))
}
