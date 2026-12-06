package com.phantomshield.app.ui.compose

import com.phantomshield.app.R
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.phantomshield.app.utils.LogManager
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogViewerScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val logs by LogManager.logsFlow.collectAsState()
    val listState = rememberLazyListState()
    
    var filterLevel by remember { mutableStateOf<LogManager.LogLevel?>(null) }
    var filterTag by remember { mutableStateOf("") }
    var showFilterDialog by remember { mutableStateOf(false) }
    var autoScroll by remember { mutableStateOf(true) }
    
    // Auto-scroll to bottom when new logs arrive
    LaunchedEffect(logs.size, autoScroll) {
        if (autoScroll && logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.size - 1)
        }
    }
    
    val filteredLogs = remember(logs, filterLevel, filterTag) {
        if (filterLevel == null && filterTag.isEmpty()) {
            logs
        } else {
            logs.filter { log ->
                val levelMatch = filterLevel == null || log.level == filterLevel
                val tagMatch = filterTag.isEmpty() || log.tag.contains(filterTag, ignoreCase = true)
                levelMatch && tagMatch
            }
        }
    }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Logs") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(painterResource(R.drawable.ic_arrow_left), "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showFilterDialog = true }) {
                        Icon(
                            painterResource(R.drawable.ic_filter),
                            "Filter",
                            tint = if (filterLevel != null || filterTag.isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    IconButton(onClick = { autoScroll = !autoScroll }) {
                        Icon(
                            if (autoScroll) painterResource(R.drawable.ic_arrow_down) else painterResource(R.drawable.ic_lock),
                            if (autoScroll) "Auto-scroll" else "Locked",
                            tint = if (autoScroll) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    IconButton(onClick = {
                        LogManager.clear()
                    }) {
                        Icon(painterResource(R.drawable.ic_trash), "Clear")
                    }
                    IconButton(onClick = {
                        exportLogs(context)
                    }) {
                        Icon(painterResource(R.drawable.ic_share), "Export")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Log count info
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.secondaryContainer,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${filteredLogs.size} logs" + 
                               if (filterLevel != null || filterTag.isNotEmpty()) " (filtered)" else "",
                        style = MaterialTheme.typography.labelMedium
                    )
                    if (filterLevel != null || filterTag.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                filterLevel = null
                                filterTag = ""
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Text("Clear filters", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            
            // Logs list
            if (filteredLogs.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = androidx.compose.ui.Alignment.Center
                ) {
                    Text(
                        text = if (logs.isEmpty()) "No logs available" else "No logs match the filter",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    items(
                        items = filteredLogs,
                        key = { log -> "${log.timestamp}_${log.tag}_${log.message.hashCode()}" }
                    ) { log ->
                        LogItem(log)
                    }
                }
            }
        }
    }
    
    // Filter dialog
    if (showFilterDialog) {
        AlertDialog(
            onDismissRequest = { showFilterDialog = false },
            title = { Text("Filter Logs") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Log level filter
                    Text("Log Level:", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = filterLevel == null,
                            onClick = { filterLevel = null },
                            label = { Text("All") }
                        )
                        LogManager.LogLevel.values().forEach { level ->
                            FilterChip(
                                selected = filterLevel == level,
                                onClick = { filterLevel = level },
                                label = { Text(level.name) }
                            )
                        }
                    }
                    
                    // Tag filter
                    Text("Tag:", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = filterTag,
                        onValueChange = { filterTag = it },
                        label = { Text("Filter by tag") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showFilterDialog = false }) {
                    Text("Done")
                }
            }
        )
    }
}

@Composable
private fun LogItem(log: LogManager.LogEntry) {
    val color = when (log.level) {
        LogManager.LogLevel.DEBUG -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        LogManager.LogLevel.INFO -> MaterialTheme.colorScheme.primary
        LogManager.LogLevel.WARN -> MaterialTheme.colorScheme.tertiary
        LogManager.LogLevel.ERROR -> MaterialTheme.colorScheme.error
    }
    
    val backgroundColor = when (log.level) {
        LogManager.LogLevel.ERROR -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
        LogManager.LogLevel.WARN -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.2f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    }
    
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        color = backgroundColor,
        shape = MaterialTheme.shapes.small
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    // Level badge
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = color.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = log.level.name.first().toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = color,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    
                    Text(
                        text = log.tag,
                        style = MaterialTheme.typography.labelMedium,
                        color = color,
                        maxLines = 1
                    )
                }
                
                Text(
                    text = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
                        .format(java.util.Date(log.timestamp)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Text(
                text = log.message,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
            )
        }
    }
}

private fun exportLogs(context: android.content.Context) {
    try {
        val logsText = LogManager.exportLogsAsString()
        val file = File(context.cacheDir, "ghost_touch_blocker_logs.txt")
        file.writeText(logsText)
        
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Phantom Shield Logs")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        
        context.startActivity(Intent.createChooser(shareIntent, "Export Logs"))
        LogManager.i("LogViewer", "Logs exported successfully")
    } catch (e: Exception) {
        LogManager.e("LogViewer", "Failed to export logs", e)
    }
}

