package com.phantomshield.app.ui.compose

import com.phantomshield.app.R
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.phantomshield.app.BuildConfig
import com.phantomshield.app.shizuku.ShizukuManager
import com.phantomshield.app.utils.LogManager
import com.phantomshield.app.utils.PreferencesManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val prefsManager = remember { PreferencesManager(context) }
    
    var ghostTouchThreshold by remember { mutableStateOf(prefsManager.ghostTouchThreshold.toFloat()) }
    var detectionDuration by remember { mutableStateOf(prefsManager.detectionDuration.toFloat()) }
    var sensitivity by remember { mutableStateOf(prefsManager.sensitivity.toFloat()) }
    var showOverlayVisual by remember { mutableStateOf(prefsManager.showOverlayVisual) }
    var samplingInterval by remember { mutableStateOf(prefsManager.samplingIntervalMs.toFloat()) }
    var samplingWindow by remember { mutableStateOf(prefsManager.samplingWindowMs.toFloat()) }
    var stylusTimeout by remember { mutableStateOf(prefsManager.stylusTimeoutMs.toFloat()) }
    var enablePeriodicSampling by remember { mutableStateOf(prefsManager.enablePeriodicSampling) }
    var showClearDialog by remember { mutableStateOf(false) }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            ShizukuSection()

            // Overlay Settings
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Overlay Settings",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    Divider()
                    
                    // Show Overlay Visual Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Show Overlay Visual")
                            Text(
                                text = "Display red color on blocked areas",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = showOverlayVisual,
                            onCheckedChange = {
                                showOverlayVisual = it
                                prefsManager.showOverlayVisual = it
                                LogManager.i("Settings", "Show overlay visual: $it")
                                // Notify service to reload overlays immediately
                                val reloadIntent = android.content.Intent(context, com.phantomshield.app.service.TouchBlockerService::class.java)
                                reloadIntent.action = com.phantomshield.app.service.TouchBlockerService.ACTION_RELOAD_SETTINGS
                                context.startService(reloadIntent)
                            }
                        )
                    }
                }
            }
            
            // Ghost Touch Detection Settings
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Detection Settings",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    Divider()
                    
                    // Ghost Touch Threshold
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Ghost Touch Threshold")
                            Text("${ghostTouchThreshold.toInt()} ms")
                        }
                        Slider(
                            value = ghostTouchThreshold,
                            onValueChange = { ghostTouchThreshold = it },
                            onValueChangeFinished = {
                                prefsManager.ghostTouchThreshold = ghostTouchThreshold.toLong()
                                LogManager.i("Settings", "Ghost touch threshold: ${ghostTouchThreshold.toInt()}ms")
                            },
                            valueRange = 50f..500f,
                            steps = 45
                        )
                        Text(
                            text = "Time between touches to be considered a ghost touch",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    
                    // Detection Duration
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Detection Duration")
                            Text("${detectionDuration.toInt()} s")
                        }
                        Slider(
                            value = detectionDuration,
                            onValueChange = { detectionDuration = it },
                            onValueChangeFinished = {
                                prefsManager.detectionDuration = detectionDuration.toInt()
                                LogManager.i("Settings", "Detection duration: ${detectionDuration.toInt()}s")
                            },
                            valueRange = 10f..300f,
                            steps = 29
                        )
                        Text(
                            text = "Default duration for detection sessions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    
                    // Sensitivity
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Sensitivity")
                            Text("${sensitivity.toInt()}/10")
                        }
                        Slider(
                            value = sensitivity,
                            onValueChange = { sensitivity = it },
                            onValueChangeFinished = {
                                prefsManager.sensitivity = sensitivity.toInt()
                                LogManager.i("Settings", "Sensitivity: ${sensitivity.toInt()}")
                            },
                            valueRange = 1f..10f,
                            steps = 8
                        )
                        Text(
                            text = "Touch detection sensitivity level",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            
            // Dynamic Mode Timing Settings
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Dynamic Mode Timing",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    Text(
                        text = "These settings control how Dynamic modes work. The app defaults to BLOCKING, then temporarily allows stylus touches, and automatically reverts to blocking after a timeout.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    Divider()
                    
                    // Detection Method Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Detection Method")
                            Text(
                                text = if (enablePeriodicSampling) "Timeout + Periodic Sampling (Advanced)" else "Timeout Only (Simple)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = enablePeriodicSampling,
                            onCheckedChange = {
                                enablePeriodicSampling = it
                                prefsManager.enablePeriodicSampling = it
                                LogManager.i("Settings", "Periodic sampling enabled: $it")
                                // Notify service to reload settings
                                val reloadIntent = android.content.Intent(context, com.phantomshield.app.service.TouchBlockerService::class.java)
                                reloadIntent.action = com.phantomshield.app.service.TouchBlockerService.ACTION_RELOAD_SETTINGS
                                context.startService(reloadIntent)
                            }
                        )
                    }
                    
                    Text(
                        text = if (enablePeriodicSampling) {
                            "Advanced: Periodically checks for finger touches during stylus sessions. More secure but with brief interruptions."
                        } else {
                            "Simple: Only uses timeout. Smoother stylus experience but won't detect finger touches until timeout expires."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    // Stylus Timeout
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Stylus Session Timeout")
                            Text("${(stylusTimeout / 1000).toInt()} s")
                        }
                        Slider(
                            value = stylusTimeout,
                            onValueChange = { stylusTimeout = it },
                            onValueChangeFinished = {
                                prefsManager.stylusTimeoutMs = stylusTimeout.toLong()
                                LogManager.i("Settings", "Stylus timeout: ${stylusTimeout.toInt()}ms")
                                // Notify service to reload settings
                                val reloadIntent = android.content.Intent(context, com.phantomshield.app.service.TouchBlockerService::class.java)
                                reloadIntent.action = com.phantomshield.app.service.TouchBlockerService.ACTION_RELOAD_SETTINGS
                                context.startService(reloadIntent)
                            },
                            valueRange = 1000f..10000f,
                            steps = 8
                        )
                        Text(
                            text = "After this duration of no stylus activity, automatically revert to blocking mode (secure default)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    
                    // Sampling settings - only show if enabled
                    if (enablePeriodicSampling) {
                        // Sampling Interval
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Check Interval")
                                Text("${samplingInterval.toInt()} ms")
                            }
                            Slider(
                                value = samplingInterval,
                                onValueChange = { samplingInterval = it },
                                onValueChangeFinished = {
                                    prefsManager.samplingIntervalMs = samplingInterval.toLong()
                                    LogManager.i("Settings", "Sampling interval: ${samplingInterval.toInt()}ms")
                                    // Notify service to reload settings
                                    val reloadIntent = android.content.Intent(context, com.phantomshield.app.service.TouchBlockerService::class.java)
                                    reloadIntent.action = com.phantomshield.app.service.TouchBlockerService.ACTION_RELOAD_SETTINGS
                                    context.startService(reloadIntent)
                                },
                                valueRange = 100f..2000f,
                                steps = 18
                            )
                            Text(
                                text = "How often to check for touch type (lower = faster detection, more frequent interruptions)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        
                        // Sampling Window
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Detection Window")
                                Text("${samplingWindow.toInt()} ms")
                            }
                            Slider(
                                value = samplingWindow,
                                onValueChange = { samplingWindow = it },
                                onValueChangeFinished = {
                                    prefsManager.samplingWindowMs = samplingWindow.toLong()
                                    LogManager.i("Settings", "Sampling window: ${samplingWindow.toInt()}ms")
                                    // Notify service to reload settings
                                    val reloadIntent = android.content.Intent(context, com.phantomshield.app.service.TouchBlockerService::class.java)
                                    reloadIntent.action = com.phantomshield.app.service.TouchBlockerService.ACTION_RELOAD_SETTINGS
                                    context.startService(reloadIntent)
                                },
                                valueRange = 50f..500f,
                                steps = 8
                            )
                            Text(
                                text = "Duration of each detection check (longer = better detection, more interruption)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    
                    // Preset buttons - only show if periodic sampling enabled
                    if (enablePeriodicSampling) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    samplingInterval = 1200f
                                    samplingWindow = 150f
                                    stylusTimeout = 5000f
                                    prefsManager.samplingIntervalMs = 1200L
                                    prefsManager.samplingWindowMs = 150L
                                    prefsManager.stylusTimeoutMs = 5000L
                                    val reloadIntent = android.content.Intent(context, com.phantomshield.app.service.TouchBlockerService::class.java)
                                    reloadIntent.action = com.phantomshield.app.service.TouchBlockerService.ACTION_RELOAD_SETTINGS
                                    context.startService(reloadIntent)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Smooth", style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    samplingInterval = 800f
                                    samplingWindow = 250f
                                    stylusTimeout = 3000f
                                    prefsManager.samplingIntervalMs = 800L
                                    prefsManager.samplingWindowMs = 250L
                                    prefsManager.stylusTimeoutMs = 3000L
                                    val reloadIntent = android.content.Intent(context, com.phantomshield.app.service.TouchBlockerService::class.java)
                                    reloadIntent.action = com.phantomshield.app.service.TouchBlockerService.ACTION_RELOAD_SETTINGS
                                    context.startService(reloadIntent)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Balanced", style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    samplingInterval = 400f
                                    samplingWindow = 150f
                                    stylusTimeout = 2000f
                                    prefsManager.samplingIntervalMs = 400L
                                    prefsManager.samplingWindowMs = 150L
                                    prefsManager.stylusTimeoutMs = 2000L
                                    val reloadIntent = android.content.Intent(context, com.phantomshield.app.service.TouchBlockerService::class.java)
                                    reloadIntent.action = com.phantomshield.app.service.TouchBlockerService.ACTION_RELOAD_SETTINGS
                                    context.startService(reloadIntent)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Fast", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            
            // Data Management
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Data Management",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    Divider()
                    
                    Button(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Text("Clear All Data")
                    }
                    
                    Text(
                        text = "This will reset all settings, clear dead zones, and remove detection data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            
            // App Information
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "About",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    Divider()
                    
                    InfoRow("Version", BuildConfig.VERSION_NAME)
                    InfoRow("Build", BuildConfig.BUILD_TYPE)
                }
            }
        }
    }
    
    // Clear all confirmation dialog
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear All Data") },
            text = { Text("Are you sure you want to clear all data? This action cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        prefsManager.clearAll()
                        // Reset to defaults
                        ghostTouchThreshold = PreferencesManager.DEFAULT_GHOST_TOUCH_THRESHOLD.toFloat()
                        detectionDuration = PreferencesManager.DEFAULT_DETECTION_DURATION.toFloat()
                        sensitivity = PreferencesManager.DEFAULT_SENSITIVITY.toFloat()
                        samplingInterval = PreferencesManager.DEFAULT_SAMPLING_INTERVAL.toFloat()
                        samplingWindow = PreferencesManager.DEFAULT_SAMPLING_WINDOW.toFloat()
                        stylusTimeout = PreferencesManager.DEFAULT_STYLUS_TIMEOUT.toFloat()
                        LogManager.i("Settings", "All data cleared")
                        showClearDialog = false
                    }
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}


@Composable
private fun ShizukuSection() {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var output by remember { mutableStateOf("") }
    val installed = remember(refresh) { ShizukuManager.isInstalled(context) }
    val ready = remember(refresh) { ShizukuManager.isReady() }
    val granted = remember(refresh) { ShizukuManager.hasPermission() }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.ic_shield),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.width(8.dp))
                Text("Privileged access (Shizuku)", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                "Shizuku lends Phantom Shield the permissions of an ADB shell. It cannot filter " +
                    "input events - the overlay does that - but it removes the manual steps: granting " +
                    "WRITE_SECURE_SETTINGS and enabling the accessibility service.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                when {
                    !installed -> "Shizuku is not installed"
                    !ready -> "Shizuku is installed but not running"
                    !granted -> "Shizuku is running - permission not granted"
                    else -> "Connected (API v${ShizukuManager.version()})"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (granted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
            )

            when {
                !installed -> {
                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://shizuku.rikka.app/download/")
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Get Shizuku") }
                }
                !ready -> {
                    OutlinedButton(
                        onClick = { refresh++ },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Re-check") }
                }
                !granted -> {
                    Button(
                        onClick = {
                            ShizukuManager.requestPermission { ok ->
                                output = if (ok) "Permission granted" else "Permission denied"
                                refresh++
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Allow Phantom Shield") }
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { output = ShizukuManager.grantWriteSecureSettings(context).summary() },
                            modifier = Modifier.weight(1f)
                        ) { Text("Grant secure settings", style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = {
                                output = ShizukuManager.enableAccessibilityService(
                                    context,
                                    com.phantomshield.app.service.TouchDetectorAccessibilityService::class.java
                                ).summary()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Enable accessibility", style = MaterialTheme.typography.labelSmall) }
                    }
                    OutlinedButton(
                        onClick = {
                            val devices = ShizukuManager.touchDevices()
                            output = if (devices.isEmpty()) "No touch device reported" else devices.joinToString("\n")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Inspect touch devices") }
                }
            }

            if (output.isNotBlank()) {
                Text(
                    output,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
