package com.ghosttouch.blocker.ui.compose.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ghosttouch.blocker.data.BlockingMode

data class ModeOption(
    val mode: BlockingMode,
    val title: String,
    val description: String
)

@Composable
fun ModeSelector(
    selectedMode: BlockingMode,
    onModeSelected: (BlockingMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val modes = listOf(
        ModeOption(
            BlockingMode.DYNAMIC_ZONES,
            "Smart - Block Fingers in Dead Zones (Recommended)",
            "✓ Blocks only finger touches in dead zones\n✓ Allows stylus and virtual inputs\n✓ Best for drawing/note-taking apps\n✓ Only needs overlay permission"
        ),
        ModeOption(
            BlockingMode.STATIC_ZONES,
            "Static - Block All in Dead Zones",
            "✓ Blocks ALL touches in dead zones\n⚠ Blocks stylus too\n✓ Simplest and most reliable\n✓ Only needs overlay permission"
        ),
        ModeOption(
            BlockingMode.DYNAMIC_GLOBAL,
            "Smart - Block Fingers Globally",
            "✓ Blocks finger touches everywhere\n✓ Allows stylus and virtual inputs everywhere\n⚠ Your entire screen becomes stylus-only\n✓ Only needs overlay permission"
        ),
        ModeOption(
            BlockingMode.STATIC_GLOBAL,
            "Static - Block All Globally",
            "⚠ Blocks entire screen completely\n⚠ Blocks ALL input types\n⚠ Use with extreme caution\n✓ Only needs overlay permission"
        )
    )
    
    Card(
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .selectableGroup()
        ) {
            Text(
                text = "Blocking Mode",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            
            modes.forEachIndexed { index, option ->
                if (index > 0) {
                    Divider(modifier = Modifier.padding(vertical = 8.dp))
                }
                
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = (selectedMode == option.mode),
                            onClick = { onModeSelected(option.mode) },
                            role = Role.RadioButton
                        )
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    RadioButton(
                        selected = (selectedMode == option.mode),
                        onClick = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = option.title,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = option.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

