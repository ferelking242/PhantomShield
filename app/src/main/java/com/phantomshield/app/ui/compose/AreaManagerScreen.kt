package com.phantomshield.app.ui.compose

import com.phantomshield.app.R
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.phantomshield.app.data.DeadZone
import com.phantomshield.app.service.TouchBlockerService
import com.phantomshield.app.ui.compose.components.DeadZoneCanvas
import com.phantomshield.app.utils.LogManager
import com.phantomshield.app.utils.PreferencesManager

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AreaManagerScreen() {
    val context = LocalContext.current
    val prefsManager = remember { PreferencesManager(context) }
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    
    // Get actual screen dimensions
    val screenWidth = remember(configuration) { configuration.screenWidthDp }
    val screenHeight = remember(configuration) { configuration.screenHeightDp }
    
    var deadZones by remember { mutableStateOf(prefsManager.loadDeadZones()) }
    var isDrawingMode by remember { mutableStateOf(false) }
    var showBottomSheet by remember { mutableStateOf(true) }
    var zoneToConfig by remember { mutableStateOf<DeadZone?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }
    
    var zoneToEdit by remember { mutableStateOf<DeadZone?>(null) }
    
    Box(modifier = Modifier.fillMaxSize()) {
        // Full-screen canvas for drawing zones
        DeadZoneCanvas(
            deadZones = deadZones,
            isDrawingEnabled = isDrawingMode,
            activeZone = zoneToEdit, // Show the zone currently being edited
            onZoneCreated = { zone ->
                LogManager.d("AreaManagerScreen", "Zone created, showing config dialog")
                zoneToConfig = zone
                isDrawingMode = false
            }
        )
        
        // Translucent top bar overlay - HIDE when drawing
        if (!isDrawingMode) {
            TopAppBar(
                title = { Text("Dead zones", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                )
            )
        }
        
        // Bottom sheet for zone list
        if (showBottomSheet && zoneToEdit == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Dead Zones (${deadZones.size})",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                val currentOrientationName = if (configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT) "Portrait" else "Landscape"
                                val currentOrientationZones = deadZones.filter { it.matchesOrientation(configuration.orientation) }
                                Text(
                                    text = "$currentOrientationName: ${currentOrientationZones.size} zones",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row {
                                IconButton(onClick = { showClearDialog = true }) {
                                    Icon(painterResource(R.drawable.ic_trash), "Clear All")
                                }
                                IconButton(onClick = { showBottomSheet = false }) {
                                    Icon(painterResource(R.drawable.ic_chevron_down), "Collapse")
                                }
                            }
                        }
                        
                        Divider(modifier = Modifier.padding(vertical = 8.dp))
                        
                        if (deadZones.isEmpty()) {
                            Text(
                                text = "No dead zones defined. Tap the + button to create one.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(deadZones) { zone ->
                                    DeadZoneItem(
                                        zone = zone,
                                        onEdit = {
                                            zoneToEdit = zone
                                            showBottomSheet = false
                                        },
                                        onDelete = {
                                            deadZones = deadZones.filter { it.id != zone.id }
                                            saveZones(context, deadZones, prefsManager)
                                        },
                                        onToggleBlockAll = {
                                            deadZones = deadZones.map {
                                                if (it.id == zone.id) it.copy(blockAll = !it.blockAll) else it
                                            }
                                            saveZones(context, deadZones, prefsManager)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (!isDrawingMode && zoneToEdit == null) {
            // Show expand button when collapsed
            FloatingActionButton(
                onClick = { showBottomSheet = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Icon(painterResource(R.drawable.ic_chevron_up), "Expand zone list")
            }
        }
        
        // Drawing mode FAB
        if (zoneToEdit == null) {
            FloatingActionButton(
                onClick = {
                    isDrawingMode = !isDrawingMode
                    if (isDrawingMode) {
                        showBottomSheet = false // Auto-collapse when entering drawing mode
                        LogManager.d("AreaManagerScreen", "Drawing mode enabled")
                    } else {
                        LogManager.d("AreaManagerScreen", "Drawing mode disabled")
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .padding(bottom = if (showBottomSheet) 300.dp else 80.dp)
            ) {
                Icon(
                    if (isDrawingMode) painterResource(R.drawable.ic_close) else painterResource(R.drawable.ic_plus),
                    if (isDrawingMode) "Cancel drawing" else "Draw zone"
                )
            }
        }
        
        // Manual Edit Interface (Bottom Sheet style)
        zoneToEdit?.let { zone ->
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Edit Zone Coordinates",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    
                    val absZone = zone.toAbsoluteCoordinates(screenWidth, screenHeight)
                    var x by remember(zone) { mutableStateOf(absZone.left.toInt().toString()) }
                    var y by remember(zone) { mutableStateOf(absZone.top.toInt().toString()) }
                    var w by remember(zone) { mutableStateOf(absZone.getWidth().toInt().toString()) }
                    var h by remember(zone) { mutableStateOf(absZone.getHeight().toInt().toString()) }
                    
                    // Update preview as user types
                    LaunchedEffect(x, y, w, h) {
                        val newX = x.toFloatOrNull() ?: 0f
                        val newY = y.toFloatOrNull() ?: 0f
                        val newW = w.toFloatOrNull() ?: 0f
                        val newH = h.toFloatOrNull() ?: 0f
                        
                        if (newW > 0 && newH > 0) {
                            zoneToEdit = com.phantomshield.app.data.DeadZone.fromAbsoluteCoordinates(
                                x1 = newX,
                                y1 = newY,
                                x2 = newX + newW,
                                y2 = newY + newH,
                                screenWidth = screenWidth,
                                screenHeight = screenHeight,
                                blockAll = zone.blockAll,
                                orientation = zone.orientation
                            ).copy(id = zone.id) // Keep ID to identify it's the same zone
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = x,
                            onValueChange = { x = it },
                            label = { Text("X (px)") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = y,
                            onValueChange = { y = it },
                            label = { Text("Y (px)") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = w,
                            onValueChange = { w = it },
                            label = { Text("Width") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                        )
                        OutlinedTextField(
                            value = h,
                            onValueChange = { h = it },
                            label = { Text("Height") },
                            modifier = Modifier.weight(1f),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { zoneToEdit = null }, // Cancel
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                // Save changes
                                zoneToEdit?.let { newZone ->
                                    deadZones = deadZones.map { if (it.id == newZone.id) newZone else it }
                                    saveZones(context, deadZones, prefsManager)
                                }
                                zoneToEdit = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
        
        // Hint text when drawing
        if (isDrawingMode) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                shape = MaterialTheme.shapes.medium,
                shadowElevation = 4.dp
            ) {
                Text(
                    text = "Drag on the screen to draw a dead zone rectangle",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
    
    // Zone configuration dialog
    zoneToConfig?.let { zone ->
        AlertDialog(
            onDismissRequest = { zoneToConfig = null },
            title = { Text("Configure Dead Zone") },
            text = {
                Column {
                    Text("Choose blocking behavior for this zone:")
                    Spacer(modifier = Modifier.height(8.dp))
                    var blockAll by remember { mutableStateOf(zone.blockAll) }
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = !blockAll,
                            onClick = { blockAll = false }
                        )
                        Text("Block finger touches only")
                    }
                    
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = blockAll,
                            onClick = { blockAll = true }
                        )
                        Text("Block all touches")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val blockAll = zoneToConfig?.blockAll ?: false
                    deadZones = deadZones + zone.copy(blockAll = blockAll)
                    saveZones(context, deadZones, prefsManager)
                    LogManager.i("AreaManagerScreen", "Zone added with blockAll=$blockAll")
                    zoneToConfig = null
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { zoneToConfig = null }) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Clear all dialog
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear All Zones") },
            text = { Text("Are you sure you want to delete all dead zones? This action cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    deadZones = emptyList()
                    saveZones(context, deadZones, prefsManager)
                    LogManager.i("AreaManagerScreen", "All zones cleared")
                    showClearDialog = false
                }) {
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
private fun DeadZoneItem(
    zone: DeadZone,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleBlockAll: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Zone ${zone.id.takeLast(4)}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = zone.getOrientationName(),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "${(zone.getWidthPercent() * 100).toInt()}% × ${(zone.getHeightPercent() * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (zone.blockAll) "Blocks all touches" else "Blocks finger only",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            
            Row {
                IconButton(onClick = onEdit) {
                    Icon(painterResource(R.drawable.ic_edit), "Edit zone")
                }
                IconButton(onClick = onToggleBlockAll) {
                    Icon(
                        if (zone.blockAll) painterResource(R.drawable.ic_block) else painterResource(R.drawable.ic_ghost),
                        "Toggle block mode",
                        tint = if (zone.blockAll) MaterialTheme.colorScheme.error 
                               else MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(painterResource(R.drawable.ic_trash), "Delete zone")
                }
            }
        }
    }
}

private fun saveZones(
    context: android.content.Context,
    zones: List<DeadZone>,
    prefsManager: PreferencesManager
) {
    prefsManager.saveDeadZones(zones)
    LogManager.d("AreaManagerScreen", "Saved ${zones.size} zones")
    
    // Notify service to reload zones
    if (TouchBlockerService.isRunning) {
        val intent = Intent(context, TouchBlockerService::class.java).apply {
            action = TouchBlockerService.ACTION_RELOAD_ZONES
        }
        context.startService(intent)
    }
}

