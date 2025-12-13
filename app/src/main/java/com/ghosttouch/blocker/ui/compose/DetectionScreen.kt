package com.ghosttouch.blocker.ui.compose

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghosttouch.blocker.data.TouchEvent
import com.ghosttouch.blocker.ui.compose.components.HeatmapCanvas
import com.ghosttouch.blocker.ui.compose.components.HeatmapData
import com.ghosttouch.blocker.utils.LogManager
import com.ghosttouch.blocker.utils.PreferencesManager
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectionScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val prefsManager = remember { PreferencesManager(context) }
    
    var detectionMode by remember { mutableStateOf(DetectionMode.GHOST_TOUCH) }
    var isDetecting by remember { mutableStateOf(false) }
    val touchEvents = remember { mutableStateListOf<TouchEvent>() }
    val heatmapData = remember { HeatmapData() }
    val untouchedCells = remember { HeatmapData() }
    var startTime by remember { mutableStateOf(0L) }
    var elapsedTime by remember { mutableStateOf(0L) }
    var showUI by remember { mutableStateOf(true) }
    
    // Update elapsed time while detecting
    LaunchedEffect(isDetecting) {
        while (isDetecting) {
            delay(1000)
            elapsedTime = System.currentTimeMillis() - startTime
        }
    }
    
    // Initialize untouched cells grid in touch test mode
    LaunchedEffect(detectionMode, isDetecting) {
        if (detectionMode == DetectionMode.TOUCH_TEST && isDetecting) {
            // Mark all cells as untouched initially
            val displayMetrics = context.resources.displayMetrics
            val screenWidth = displayMetrics.widthPixels.toFloat()
            val screenHeight = displayMetrics.heightPixels.toFloat()
            
            for (x in 0 until untouchedCells.gridCellsX) {
                for (y in 0 until untouchedCells.gridCellsY) {
                    untouchedCells.addTouch(
                        x * screenWidth / untouchedCells.gridCellsX + 1,
                        y * screenHeight / untouchedCells.gridCellsY + 1,
                        screenWidth,
                        screenHeight
                    )
                }
            }
        }
    }
    
    Box(modifier = Modifier.fillMaxSize()) {
        // Heatmap canvas (full screen for touch detection)
        HeatmapCanvas(
            isDetecting = isDetecting,
            heatmapData = if (detectionMode == DetectionMode.TOUCH_TEST) untouchedCells else heatmapData,
            onTouchDetected = { touch ->
                touchEvents.add(touch)
                LogManager.d("DetectionScreen", "Touch detected: ${touchEvents.size} total")
            },
            isTouchTestMode = detectionMode == DetectionMode.TOUCH_TEST
        )
        
        // Top bar overlay (hidden when UI is collapsed)
        if (showUI) {
            TopAppBar(
                title = { Text("Ghost Touch Detection") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showUI = false }) {
                        Icon(Icons.Default.FullscreenExit, "Hide UI")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f)
                )
            )
        }
        
        // Floating button to show UI when hidden (at bottom to avoid blocking top area)
        if (!showUI) {
            FloatingActionButton(
                onClick = { showUI = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f)
            ) {
                Icon(Icons.Default.Fullscreen, "Show UI")
            }
        }
        
        // Stats overlay at bottom (hidden when UI is collapsed)
        if (showUI) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shadowElevation = 8.dp
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Mode selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = detectionMode == DetectionMode.GHOST_TOUCH,
                        onClick = {
                            if (!isDetecting) {
                                detectionMode = DetectionMode.GHOST_TOUCH
                                touchEvents.clear()
                                heatmapData.clear()
                                untouchedCells.clear()
                            }
                        },
                        label = { Text("Ghost Touch") },
                        leadingIcon = { Icon(Icons.Default.Warning, null, modifier = Modifier.size(16.dp)) },
                        enabled = !isDetecting
                    )
                    FilterChip(
                        selected = detectionMode == DetectionMode.TOUCH_TEST,
                        onClick = {
                            if (!isDetecting) {
                                detectionMode = DetectionMode.TOUCH_TEST
                                touchEvents.clear()
                                heatmapData.clear()
                                untouchedCells.clear()
                            }
                        },
                        label = { Text("Touch Test") },
                        leadingIcon = { Icon(Icons.Default.TouchApp, null, modifier = Modifier.size(16.dp)) },
                        enabled = !isDetecting
                    )
                }
                
                Divider(modifier = Modifier.padding(vertical = 8.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (detectionMode == DetectionMode.GHOST_TOUCH) "Ghost Touch Detection" else "Touch Test",
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    // Color legend
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (detectionMode == DetectionMode.GHOST_TOUCH) {
                            ColorLegendItem(Color(0xFF00FF00), "Normal")
                            ColorLegendItem(Color(0xFFFF0000), "Ghost")
                        } else {
                            ColorLegendItem(Color(0xFF00FF00), "Working")
                            ColorLegendItem(Color(0xFFFF0000), "Not Working")
                        }
                    }
                }
                
                Divider(modifier = Modifier.padding(vertical = 8.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatItem(
                        label = "Total Touches",
                        value = touchEvents.size.toString()
                    )
                    
                    StatItem(
                        label = "Ghost Touches",
                        value = detectGhostTouches(touchEvents, prefsManager.ghostTouchThreshold).toString()
                    )
                    
                    StatItem(
                        label = "Duration",
                        value = formatDuration(elapsedTime)
                    )
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            touchEvents.clear()
                            heatmapData.clear()
                            startTime = System.currentTimeMillis()
                            elapsedTime = 0
                            LogManager.i("DetectionScreen", "Data cleared")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Delete, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
                    
                    Button(
                        onClick = {
                            isDetecting = !isDetecting
                            if (isDetecting) {
                                startTime = System.currentTimeMillis()
                                LogManager.i("DetectionScreen", "Detection started")
                            } else {
                                LogManager.i("DetectionScreen", "Detection stopped, total touches: ${touchEvents.size}")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            if (isDetecting) Icons.Default.Pause else Icons.Default.PlayArrow,
                            null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isDetecting) "Stop" else "Start")
                    }
                }
                
                // Save as Dead Zones button (show only when detection stopped and has data)
                if (!isDetecting && touchEvents.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (detectionMode == DetectionMode.GHOST_TOUCH) {
                                saveHotspotsAsDeadZones(context, heatmapData, prefsManager, isGhostMode = true)
                                LogManager.i("DetectionScreen", "Ghost touch hotspots saved as dead zones")
                            } else {
                                saveUntouchedAreasAsDeadZones(context, untouchedCells, prefsManager)
                                LogManager.i("DetectionScreen", "Untouched areas saved as dead zones")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary
                        )
                    ) {
                        Icon(Icons.Default.Save, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (detectionMode == DetectionMode.GHOST_TOUCH)
                                "Save High-Touch Areas as Dead Zones"
                            else
                                "Save Non-Working Areas as Dead Zones"
                        )
                    }
                }
            }
            }
        }
        
        // Detection indicator (always visible, position depends on UI state)
        if (isDetecting) {
            // Header removed as requested by user to avoid blocking detection
        } else if (touchEvents.isEmpty() && showUI) {
            // Instructions
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                shape = MaterialTheme.shapes.medium,
                shadowElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.TouchApp,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Tap Start to begin detection",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Touch the screen to detect ghost touches",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun StatItem(
    label: String,
    value: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun detectGhostTouches(touches: List<TouchEvent>, threshold: Long): Int {
    var ghostCount = 0
    for (i in 1 until touches.size) {
        val prev = touches[i - 1]
        val curr = touches[i]
        val timeDiff = curr.timestamp - prev.timestamp
        if (timeDiff < threshold) {
            ghostCount++
        }
    }
    return ghostCount
}

private fun formatDuration(millis: Long): String {
    val seconds = millis / 1000
    val minutes = seconds / 60
    val hours = minutes / 60
    
    return when {
        hours > 0 -> String.format("%d:%02d:%02d", hours, minutes % 60, seconds % 60)
        minutes > 0 -> String.format("%d:%02d", minutes, seconds % 60)
        else -> "${seconds}s"
    }
}

@Composable
private fun ColorLegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        androidx.compose.foundation.Canvas(
            modifier = Modifier.size(12.dp)
        ) {
            drawRect(color = color.copy(alpha = 0.7f))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp
        )
    }
}

enum class DetectionMode {
    GHOST_TOUCH,  // Detect areas with repeated touches (ghost touches)
    TOUCH_TEST    // Detect areas that don't respond to touch
}

private fun saveHotspotsAsDeadZones(
    context: android.content.Context,
    heatmapData: HeatmapData,
    prefsManager: PreferencesManager,
    isGhostMode: Boolean = true
) {
    // Get hotspots with at least 3 touches (configurable threshold)
    val hotspots = heatmapData.getHotspots(minTouchCount = 3)
    
    if (hotspots.isEmpty()) {
        android.widget.Toast.makeText(
            context,
            "No ghost touch areas found. Try longer detection or touch same area multiple times.",
            android.widget.Toast.LENGTH_SHORT
        ).show()
        return
    }
    
    LogManager.i("DetectionScreen", "Found ${hotspots.size} hotspot cells, merging nearby cells...")
    
    // Merge nearby hotspots into larger zones
    val mergedZones = mergeHotspots(hotspots)
    
    LogManager.i("DetectionScreen", "Merged into ${mergedZones.size} zones")
    
    // Get screen dimensions
    val displayMetrics = context.resources.displayMetrics
    val screenWidth = displayMetrics.widthPixels.toFloat()
    val screenHeight = displayMetrics.heightPixels.toFloat()
    
    // Convert grid cells to pixel coordinates and create dead zones
    val cellWidth = screenWidth / heatmapData.gridCellsX
    val cellHeight = screenWidth / heatmapData.gridCellsY
    
    val existingZones = prefsManager.loadDeadZones().toMutableList()
    var addedCount = 0
    
    mergedZones.forEach { zone ->
        val left = zone.minX * cellWidth
        val top = zone.minY * cellHeight
        val right = (zone.maxX + 1) * cellWidth
        val bottom = (zone.maxY + 1) * cellHeight
        
        // Create zone from absolute coordinates
        val newZone = com.ghosttouch.blocker.data.DeadZone.fromAbsoluteCoordinates(
            x1 = left,
            y1 = top,
            x2 = right,
            y2 = bottom,
            screenWidth = screenWidth.toInt(),
            screenHeight = screenHeight.toInt(),
            blockAll = false, // Block finger only, allow stylus
            orientation = context.resources.configuration.orientation
        )
        
        // Use a unique ID with count
        val zoneWithId = newZone.copy(
            id = "${System.currentTimeMillis()}_ghost_$addedCount"
        )
        
        existingZones.add(zoneWithId)
        addedCount++
        
        LogManager.i("DetectionScreen", "Created merged zone: cells(${zone.cells.size}), area: ${zone.minX},${zone.minY} -> ${zone.maxX},${zone.maxY}")
    }
    
    prefsManager.saveDeadZones(existingZones)
    
    // Reload zones in the service
    val intent = android.content.Intent(context, com.ghosttouch.blocker.service.TouchBlockerService::class.java)
    intent.action = com.ghosttouch.blocker.service.TouchBlockerService.ACTION_RELOAD_ZONES
    context.startService(intent)
    
    android.widget.Toast.makeText(
        context,
        "✓ Added $addedCount ghost touch zones!\n(Merged from ${hotspots.size} cells)\nGo to Area Manager to review.",
        android.widget.Toast.LENGTH_LONG
    ).show()
    
    LogManager.i("DetectionScreen", "Saved $addedCount merged zones from ${hotspots.size} hotspot cells")
}

// Data class for merged zones
private data class MergedZone(
    val cells: MutableSet<Pair<Int, Int>> = mutableSetOf(),
    var minX: Int = Int.MAX_VALUE,
    var minY: Int = Int.MAX_VALUE,
    var maxX: Int = Int.MIN_VALUE,
    var maxY: Int = Int.MIN_VALUE
) {
    fun addCell(x: Int, y: Int) {
        cells.add(Pair(x, y))
        minX = kotlin.math.min(minX, x)
        minY = kotlin.math.min(minY, y)
        maxX = kotlin.math.max(maxX, x)
        maxY = kotlin.math.max(maxY, y)
    }
    
    fun isNearby(x: Int, y: Int, maxDistance: Int = 1): Boolean {
        // Check if this cell is adjacent or within maxDistance of any cell in this zone
        return cells.any { (cx, cy) ->
            kotlin.math.abs(cx - x) <= maxDistance && kotlin.math.abs(cy - y) <= maxDistance
        }
    }
}

private fun mergeHotspots(hotspots: List<com.ghosttouch.blocker.ui.compose.components.HotspotCell>): List<MergedZone> {
    val zones = mutableListOf<MergedZone>()
    
    // Sort hotspots by touch count (descending) to prioritize merging high-frequency areas
    val sortedHotspots = hotspots.sortedByDescending { it.touchCount }
    
    sortedHotspots.forEach { hotspot ->
        // Find a nearby zone to add this cell to
        val nearbyZone = zones.firstOrNull { zone ->
            zone.isNearby(hotspot.x, hotspot.y, maxDistance = 1)
        }
        
        if (nearbyZone != null) {
            // Add to existing zone
            nearbyZone.addCell(hotspot.x, hotspot.y)
        } else {
            // Create new zone
            val newZone = MergedZone()
            newZone.addCell(hotspot.x, hotspot.y)
            zones.add(newZone)
        }
    }
    
    // Second pass: merge zones that are now adjacent after growing
    var merged = true
    while (merged) {
        merged = false
        for (i in zones.indices) {
            for (j in i + 1 until zones.size) {
                val zone1 = zones[i]
                val zone2 = zones[j]
                
                // Check if zones overlap or are adjacent
                val xOverlap = zone1.maxX >= zone2.minX - 1 && zone1.minX <= zone2.maxX + 1
                val yOverlap = zone1.maxY >= zone2.minY - 1 && zone1.minY <= zone2.maxY + 1
                
                if (xOverlap && yOverlap) {
                    // Merge zone2 into zone1
                    zone2.cells.forEach { (x, y) -> zone1.addCell(x, y) }
                    zones.removeAt(j)
                    merged = true
                    break
                }
            }
            if (merged) break
        }
    }
    
    return zones
}

private fun saveUntouchedAreasAsDeadZones(
    context: android.content.Context,
    untouchedCells: HeatmapData,
    prefsManager: PreferencesManager
) {
    // Get cells that still have touch count (meaning they were NOT touched)
    val untouched = untouchedCells.getHotspots(minTouchCount = 1)
    
    if (untouched.isEmpty()) {
        android.widget.Toast.makeText(
            context,
            "Great! All areas are working. No dead zones needed.",
            android.widget.Toast.LENGTH_SHORT
        ).show()
        return
    }
    
    LogManager.i("DetectionScreen", "Found ${untouched.size} untouched cells, merging...")
    
    // Merge nearby untouched cells into larger zones
    val mergedZones = mergeHotspots(untouched)
    
    LogManager.i("DetectionScreen", "Merged into ${mergedZones.size} non-working zones")
    
    // Get screen dimensions
    val displayMetrics = context.resources.displayMetrics
    val screenWidth = displayMetrics.widthPixels.toFloat()
    val screenHeight = displayMetrics.heightPixels.toFloat()
    
    // Convert grid cells to pixel coordinates
    val cellWidth = screenWidth / untouchedCells.gridCellsX
    val cellHeight = screenHeight / untouchedCells.gridCellsY
    
    val existingZones = prefsManager.loadDeadZones().toMutableList()
    var addedCount = 0
    
    mergedZones.forEach { zone ->
        val left = zone.minX * cellWidth
        val top = zone.minY * cellHeight
        val right = (zone.maxX + 1) * cellWidth
        val bottom = (zone.maxY + 1) * cellHeight
        
        // Create zone from absolute coordinates
        val newZone = com.ghosttouch.blocker.data.DeadZone.fromAbsoluteCoordinates(
            x1 = left,
            y1 = top,
            x2 = right,
            y2 = bottom,
            screenWidth = screenWidth.toInt(),
            screenHeight = screenHeight.toInt(),
            blockAll = true, // Block all touches in non-working areas
            orientation = context.resources.configuration.orientation
        )
        
        val zoneWithId = newZone.copy(
            id = "${System.currentTimeMillis()}_dead_$addedCount"
        )
        
        existingZones.add(zoneWithId)
        addedCount++
        
        LogManager.i("DetectionScreen", "Created dead zone: cells(${zone.cells.size}), area: ${zone.minX},${zone.minY} -> ${zone.maxX},${zone.maxY}")
    }
    
    prefsManager.saveDeadZones(existingZones)
    
    // Reload zones in the service
    val intent = android.content.Intent(context, com.ghosttouch.blocker.service.TouchBlockerService::class.java)
    intent.action = com.ghosttouch.blocker.service.TouchBlockerService.ACTION_RELOAD_ZONES
    context.startService(intent)
    
    android.widget.Toast.makeText(
        context,
        "✓ Added $addedCount non-working zones!\n(Merged from ${untouched.size} cells)\nGo to Area Manager to review.",
        android.widget.Toast.LENGTH_LONG
    ).show()
    
    LogManager.i("DetectionScreen", "Saved $addedCount non-working zones from ${untouched.size} untouched cells")
}

