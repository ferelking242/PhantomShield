package com.ghosttouch.blocker.ui.compose.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ghosttouch.blocker.ui.theme.StatusActive
import com.ghosttouch.blocker.ui.theme.StatusPaused
import com.ghosttouch.blocker.ui.theme.StatusStopped

enum class ServiceStatus {
    ACTIVE, PAUSED, STOPPED
}

@Composable
fun StatusCard(
    status: ServiceStatus,
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    val (icon, color, statusText) = when (status) {
        ServiceStatus.ACTIVE -> Triple(Icons.Default.CheckCircle, StatusActive, "Active")
        ServiceStatus.PAUSED -> Triple(Icons.Default.Pause, StatusPaused, "Paused")
        ServiceStatus.STOPPED -> Triple(Icons.Default.Error, StatusStopped, "Stopped")
    }
    
    Card(
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = statusText,
                tint = color,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelLarge,
                color = color
            )
        }
    }
}

