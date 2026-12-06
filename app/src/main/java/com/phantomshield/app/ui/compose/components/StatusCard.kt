package com.phantomshield.app.ui.compose.components

import com.phantomshield.app.R
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.phantomshield.app.ui.theme.StatusActive
import com.phantomshield.app.ui.theme.StatusPaused
import com.phantomshield.app.ui.theme.StatusStopped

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
    val icon: androidx.compose.ui.graphics.painter.Painter
    val color: androidx.compose.ui.graphics.Color
    val statusText: String
    when (status) {
        ServiceStatus.ACTIVE -> { icon = painterResource(R.drawable.ic_check_circle); color = StatusActive; statusText = "Active" }
        ServiceStatus.PAUSED -> { icon = painterResource(R.drawable.ic_pause); color = StatusPaused; statusText = "Paused" }
        ServiceStatus.STOPPED -> { icon = painterResource(R.drawable.ic_alert_circle); color = StatusStopped; statusText = "Stopped" }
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
                painter = icon,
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

