package com.phantomshield.app.ui.compose.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.phantomshield.app.R
import com.phantomshield.app.data.BlockingMode

data class ModeOption(
    val mode: BlockingMode,
    val title: String,
    val description: String,
    val warning: Boolean = false
)

private val options = listOf(
    ModeOption(
        BlockingMode.DYNAMIC_ZONES,
        "Smart zones",
        "Block fingers inside dead zones, keep S Pen and scrcpy working.",
        warning = false
    ),
    ModeOption(
        BlockingMode.STATIC_ZONES,
        "Strict zones",
        "Block everything inside dead zones, stylus included. Most reliable.",
        warning = false
    ),
    ModeOption(
        BlockingMode.DYNAMIC_GLOBAL,
        "Smart global",
        "Block every finger on the whole screen. The phone becomes stylus-only.",
        warning = true
    ),
    ModeOption(
        BlockingMode.STATIC_GLOBAL,
        "Strict global",
        "Block the entire screen. Emergency use only.",
        warning = true
    )
)

@Composable
fun ModeSelector(
    selectedMode: BlockingMode,
    onModeSelected: (BlockingMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        options.forEach { option ->
            ModeRow(
                option = option,
                selected = selectedMode == option.mode,
                onClick = { onModeSelected(option.mode) }
            )
        }
    }
}

@Composable
private fun ModeRow(option: ModeOption, selected: Boolean, onClick: () -> Unit) {
    val container by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surface,
        tween(240),
        label = "modeContainer"
    )
    val border by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondary else Color.Transparent,
        tween(240),
        label = "modeBorder"
    )
    val scale by animateFloatAsState(
        if (selected) 1f else 0.985f,
        spring(dampingRatio = 0.55f, stiffness = 400f),
        label = "modeScale"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(20.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        color = container,
        border = BorderStroke(1.4.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        option.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                    if (option.warning) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            painterResource(R.drawable.ic_alert_triangle),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    option.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
