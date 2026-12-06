package com.phantomshield.app.ui.compose

import com.phantomshield.app.R
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.phantomshield.app.data.BlockingMode
import com.phantomshield.app.service.TouchBlockerService
import com.phantomshield.app.ui.compose.components.ModeSelector
import com.phantomshield.app.ui.theme.Cyan
import com.phantomshield.app.ui.theme.Indigo
import com.phantomshield.app.ui.theme.Mint
import com.phantomshield.app.utils.AppStateManager
import com.phantomshield.app.utils.LogManager
import com.phantomshield.app.utils.PermissionHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    onNavigateToDetection: () -> Unit,
    onNavigateToAreaManager: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLogs: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val appStateManager = remember { AppStateManager.getInstance(context) }
    val appState by appStateManager.state.collectAsState()

    var showOverlayPermissionDialog by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                scope.launch {
                    kotlinx.coroutines.delay(100)
                    appStateManager.updateState()
                }
            }
        }
        val filter = IntentFilter(TouchBlockerService.BROADCAST_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (e: Exception) {
                LogManager.e("MainScreen", "Error unregistering receiver", e)
            }
        }
    }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            appStateManager.updateState()
        }
    }

    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (!granted) LogManager.w("MainScreen", "Notification permission denied")
        }
    )

    val active = appState.isServiceEnabled && appState.isOverlayServiceRunning

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Phantom Shield", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Ghost touch blocker",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateToLogs) {
                        Icon(painterResource(R.drawable.ic_file_text), "View logs")
                    }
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
            HeroCard(
                active = active,
                enabled = appState.isServiceEnabled,
                onClick = {
                    if (!appState.isServiceEnabled) {
                        if (!appState.hasOverlayPermission) {
                            showOverlayPermissionDialog = true
                            return@HeroCard
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !PermissionHelper.hasNotificationPermission(context)
                        ) {
                            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                        enableBlocking(context, appState.blockingMode, appStateManager)
                    } else {
                        disableBlocking(context, appStateManager)
                    }
                }
            )

            if (!appState.hasOverlayPermission) {
                PermissionBanner(
                    text = "Overlay permission is required to intercept touches.",
                    action = "Grant"
                ) {
                    activity?.let { PermissionHelper.requestOverlayPermission(it, 1001) }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(
                    modifier = Modifier.weight(1f),
                    label = "Dead zones",
                    value = appState.deadZoneCount.toString()
                )
                StatTile(
                    modifier = Modifier.weight(1f),
                    label = "Mode",
                    value = modeShortName(appState.blockingMode)
                )
                StatTile(
                    modifier = Modifier.weight(1f),
                    label = "Overlay",
                    value = if (appState.hasOverlayPermission) "OK" else "Off",
                    highlight = appState.hasOverlayPermission
                )
            }

            Text("Blocking mode", style = MaterialTheme.typography.titleMedium)
            ModeSelector(
                selectedMode = appState.blockingMode,
                onModeSelected = { mode ->
                    appStateManager.setBlockingMode(mode)
                    if (appState.isServiceEnabled) {
                        disableBlocking(context, appStateManager)
                        scope.launch {
                            kotlinx.coroutines.delay(400)
                            enableBlocking(context, mode, appStateManager)
                        }
                    }
                }
            )

            Text("Quick actions", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionTile(
                    modifier = Modifier.weight(1f),
                    icon = painterResource(R.drawable.ic_ghost),
                    title = "Detect ghosts",
                    subtitle = "Full-screen session"
                ) { onNavigateToDetection() }
                ActionTile(
                    modifier = Modifier.weight(1f),
                    icon = painterResource(R.drawable.ic_grid),
                    title = "Dead zones",
                    subtitle = "${appState.deadZoneCount} defined"
                ) { onNavigateToAreaManager() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionTile(
                    modifier = Modifier.weight(1f),
                    icon = painterResource(R.drawable.ic_crop),
                    title = "Left edge guard",
                    subtitle = "One tap preset"
                ) {
                    applyLeftEdgeGuard(context, appStateManager)
                }
                ActionTile(
                    modifier = Modifier.weight(1f),
                    icon = painterResource(R.drawable.ic_settings),
                    title = "Settings",
                    subtitle = "Shizuku & tuning"
                ) { onNavigateToSettings() }
            }
        }
    }

    if (showOverlayPermissionDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showOverlayPermissionDialog = false },
            title = { Text("Overlay permission required") },
            text = { Text("Phantom Shield needs to draw over other apps to intercept touches.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    activity?.let { PermissionHelper.requestOverlayPermission(it, 1001) }
                    showOverlayPermissionDialog = false
                }) { Text("Grant") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showOverlayPermissionDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun HeroCard(active: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val accent = when {
        active -> Mint
        enabled -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }
    val statusText = when {
        active -> "Blocking"
        enabled -> "Starting…"
        else -> "Off"
    }
    val subtitle = when {
        active -> "Touches in dead zones are being swallowed."
        enabled -> "Service is enabled but the overlay is not running."
        else -> "Nothing is being blocked right now."
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
    ) {
        Column(modifier = Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Status",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        statusText,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusRing(active = active, alpha = if (active) pulse else 0.35f)
            }

            Spacer(Modifier.height(18.dp))

            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    contentColor = if (enabled) Color.White else MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    if (enabled) painterResource(R.drawable.ic_stop) else painterResource(R.drawable.ic_play),
                    contentDescription = null
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (enabled) "Stop blocking" else "Start blocking",
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.9f))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (active) "Foreground service running" else "Service idle",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatusRing(active: Boolean, alpha: Float) {
    Canvas(modifier = Modifier.size(84.dp)) {
        val stroke = 9.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(inset, inset)
        drawArc(
            color = Color.White.copy(alpha = 0.08f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round)
        )
        drawArc(
            brush = Brush.sweepGradient(listOf(Indigo, Cyan, Indigo)),
            startAngle = -90f,
            sweepAngle = if (active) 300f else 90f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round),
            alpha = alpha
        )
    }
}

@Composable
private fun StatTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    highlight: Boolean = true
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (highlight) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ActionTile(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.painter.Painter,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) 0.96f else 1f,
        androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 600f),
        label = "tileScale"
    )

    Card(
        modifier = modifier.scale(scale),
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (pressed) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PermissionBanner(text: String, action: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painterResource(R.drawable.ic_alert_triangle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            androidx.compose.material3.TextButton(onClick = onClick) { Text(action) }
        }
    }
}

private fun modeShortName(mode: BlockingMode): String = when (mode) {
    BlockingMode.DYNAMIC_ZONES -> "Smart"
    BlockingMode.STATIC_ZONES -> "Static"
    BlockingMode.DYNAMIC_GLOBAL -> "Finger"
    BlockingMode.STATIC_GLOBAL -> "All"
}

private fun enableBlocking(
    context: Context,
    mode: BlockingMode,
    appStateManager: AppStateManager
) {
    LogManager.i("MainScreen", "Enabling blocking with mode: $mode")
    appStateManager.setServiceEnabled(true)
    TouchBlockerService.start(context)
    appStateManager.updateState()
}

private fun disableBlocking(context: Context, appStateManager: AppStateManager) {
    LogManager.i("MainScreen", "Disabling blocking")
    appStateManager.setServiceEnabled(false)
    TouchBlockerService.stop(context)
    appStateManager.updateState()
}

/** One-tap dead zone over the left 12% of the screen - where most S21 digitiser faults show up. */
private fun applyLeftEdgeGuard(context: Context, appStateManager: AppStateManager) {
    val prefs = com.phantomshield.app.utils.PreferencesManager(context)
    val orientation = context.resources.configuration.orientation
    val existing = prefs.loadDeadZones()
    val guard = com.phantomshield.app.data.DeadZone(
        id = "left-edge-guard",
        leftPercent = 0f,
        topPercent = 0f,
        rightPercent = 0.12f,
        bottomPercent = 1f,
        blockAll = false,
        orientation = orientation
    )
    val merged = existing.filterNot { it.id == guard.id } + guard
    prefs.saveDeadZones(merged)
    appStateManager.setBlockingMode(BlockingMode.DYNAMIC_ZONES)
    appStateManager.setServiceEnabled(true)
    TouchBlockerService.start(context)
    appStateManager.updateState()
    LogManager.i("MainScreen", "Left edge guard applied")
}
