package com.ghosttouch.blocker.ui.compose

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.ghosttouch.blocker.data.BlockingMode
import com.ghosttouch.blocker.service.TouchBlockerService
import com.ghosttouch.blocker.ui.compose.components.ModeSelector
import com.ghosttouch.blocker.ui.compose.components.ServiceStatus
import com.ghosttouch.blocker.ui.compose.components.StatusCard
import com.ghosttouch.blocker.utils.AppStateManager
import com.ghosttouch.blocker.utils.LogManager
import com.ghosttouch.blocker.utils.PermissionHelper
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
    
    // Register broadcast receiver for real-time service state updates
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                LogManager.d("MainScreen", "Received broadcast: service state changed")
                // Small delay to ensure service state is fully updated
                scope.launch {
                    kotlinx.coroutines.delay(100)
                    appStateManager.updateState()
                }
            }
        }
        
        val filter = IntentFilter(TouchBlockerService.BROADCAST_STATE_CHANGED)
        
        // Register receiver with proper flags for API 33+
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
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
    
    // Update state when screen resumes
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            appStateManager.updateState()
            LogManager.d("MainScreen", "State updated on resume")
        }
    }
    
    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            if (isGranted) {
                LogManager.i("MainScreen", "Notification permission granted")
                // Cannot immediately start because we might have been waiting for this
                // Ideally we'd chain this, but for now user can just click again
            } else {
                LogManager.w("MainScreen", "Notification permission denied")
            }
        }
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ghost Touch Blocker") },
                actions = {
                    IconButton(onClick = onNavigateToLogs) {
                        Icon(Icons.Default.Article, "View Logs")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    val enabled = !appState.isServiceEnabled
                    if (enabled) {
                        // Check overlay permission (required for all modes)
                        if (!appState.hasOverlayPermission) {
                            showOverlayPermissionDialog = true
                            return@ExtendedFloatingActionButton
                        }
                        
                        // Check notification permission (Android 13+)
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                            !PermissionHelper.hasNotificationPermission(context)) {
                            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            // We don't return here, we try to start anyway. 
                            // The system will handle the permission dialog and the service might just start silently if denied.
                            // But usually, it's better to request it.
                        }
                        
                        enableBlocking(context, appState.blockingMode, appStateManager)
                    } else {
                        disableBlocking(context, appStateManager)
                    }
                },
                icon = {
                    Icon(
                        if (appState.isServiceEnabled) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null
                    )
                },
                text = {
                    Text(if (appState.isServiceEnabled) "Stop Blocker" else "Start Blocker")
                },
                modifier = Modifier.padding(bottom = 16.dp) // Add padding to avoid overlap
            )
        },
        floatingActionButtonPosition = androidx.compose.material3.FabPosition.End
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .padding(bottom = 80.dp), // Extra padding at bottom for FAB
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Status Card
            val status = when {
                appState.isServiceEnabled && appState.isOverlayServiceRunning -> ServiceStatus.ACTIVE
                appState.isServiceEnabled -> ServiceStatus.PAUSED
                else -> ServiceStatus.STOPPED
            }
            
            StatusCard(
                status = status,
                title = "Touch Blocker Status",
                description = when {
                    appState.isServiceEnabled && appState.isOverlayServiceRunning -> "Touch blocker is enabled and active"
                    appState.isServiceEnabled -> "Touch blocker is enabled but overlay service is not running"
                    else -> "Touch blocker is disabled"
                }
            )
            
            // Mode Selector
            ModeSelector(
                selectedMode = appState.blockingMode,
                onModeSelected = { mode ->
                    LogManager.i("MainScreen", "Blocking mode changed to: $mode")
                    appStateManager.setBlockingMode(mode)
                    if (appState.isServiceEnabled) {
                        // Restart service with new mode
                        disableBlocking(context, appStateManager)
                        scope.launch {
                            kotlinx.coroutines.delay(500)
                            enableBlocking(context, mode, appStateManager)
                        }
                    }
                }
            )
            
            // Service Info Card
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Service Information",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Divider()
                    
                    InfoRow(
                        label = "Overlay Service",
                        value = if (appState.isOverlayServiceRunning) "Running" else "Stopped",
                        isPositive = appState.isOverlayServiceRunning
                    )
                    
                    InfoRow(
                        label = "Blocking Mode",
                        value = appState.blockingMode.name.replace('_', ' '),
                        isPositive = null
                    )
                    
                    InfoRow(
                        label = "Dead Zones",
                        value = "${appState.deadZoneCount} defined",
                        isPositive = appState.deadZoneCount > 0
                    )
                    
                    InfoRow(
                        label = "Overlay Permission",
                        value = if (appState.hasOverlayPermission) "Granted" else "Not granted",
                        isPositive = appState.hasOverlayPermission
                    )
                }
            }
            
            // Quick Actions
            Text(
                text = "Quick Actions",
                style = MaterialTheme.typography.titleMedium
            )
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedCard(
                    modifier = Modifier.weight(1f),
                    onClick = onNavigateToDetection
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.TouchApp,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Ghost Touch\nDetection", style = MaterialTheme.typography.bodySmall)
                    }
                }
                
                OutlinedCard(
                    modifier = Modifier.weight(1f),
                    onClick = onNavigateToAreaManager
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.GridOn,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Dead Zone\nManager", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedCard(
                    modifier = Modifier.weight(1f),
                    onClick = onNavigateToSettings
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Settings", style = MaterialTheme.typography.bodySmall)
                    }
                }
                
                OutlinedCard(
                    modifier = Modifier.weight(1f),
                    onClick = onNavigateToLogs
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Article,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("View Logs", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    
    // Dialogs
    if (showOverlayPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showOverlayPermissionDialog = false },
            title = { Text("Overlay Permission Required") },
            text = { Text("This mode requires overlay permission. Would you like to grant it now?") },
            confirmButton = {
                TextButton(onClick = {
                    activity?.let { PermissionHelper.requestOverlayPermission(it, 1001) }
                    showOverlayPermissionDialog = false
                }) {
                    Text("Grant Permission")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOverlayPermissionDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    isPositive: Boolean?
) {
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
            style = MaterialTheme.typography.bodyMedium,
            color = when (isPositive) {
                true -> MaterialTheme.colorScheme.primary
                false -> MaterialTheme.colorScheme.error
                null -> MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

private fun enableBlocking(
    context: android.content.Context,
    mode: BlockingMode,
    appStateManager: AppStateManager
) {
    LogManager.i("MainScreen", "Enabling blocking with mode: $mode")
    appStateManager.setServiceEnabled(true)
    
    // Start overlay service (all modes now use overlay)
    val intent = Intent(context, TouchBlockerService::class.java).apply {
        action = TouchBlockerService.ACTION_START
    }
    context.startService(intent)
    LogManager.i("MainScreen", "Started overlay service")
    
    appStateManager.updateState()
}

private fun disableBlocking(
    context: android.content.Context,
    appStateManager: AppStateManager
) {
    LogManager.i("MainScreen", "Disabling blocking")
    appStateManager.setServiceEnabled(false)
    
    // Stop overlay service if running
    if (TouchBlockerService.isRunning) {
        val stopIntent = Intent(context, TouchBlockerService::class.java).apply {
            action = TouchBlockerService.ACTION_STOP
        }
        context.stopService(stopIntent)
        LogManager.i("MainScreen", "Stopped overlay service")
    }
    
    appStateManager.updateState()
}

