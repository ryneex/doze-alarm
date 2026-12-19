package com.dozealarm.ui.sections

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dozealarm.R
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.AppThemeMode
import com.dozealarm.ui.components.rememberSelectionHaptic

@Composable
fun HeaderSection(
    settings: AlarmSettings,
    onToggleMonitoring: (Boolean) -> Unit,
    onUpdateSettings: ((AlarmSettings) -> AlarmSettings) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "DozeAlarm",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = if (settings.isMonitoringEnabled) {
                    "Passive night-window sleep alarm"
                } else {
                    "Monitoring paused"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ThemeModeMenu(
                current = settings.themeMode,
                onSelect = { mode -> onUpdateSettings { it.copy(themeMode = mode) } }
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val tick = rememberSelectionHaptic()
                Switch(
                    checked = settings.isMonitoringEnabled,
                    onCheckedChange = {
                        tick()
                        onToggleMonitoring(it)
                    }
                )
                Text(
                    text = "Monitoring",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class ThemeChoice(val mode: AppThemeMode, val label: String, val iconRes: Int)

private val themeChoices = buildList {
    add(ThemeChoice(AppThemeMode.SYSTEM, "Auto (follow system)", R.drawable.ic_theme_auto))
    add(ThemeChoice(AppThemeMode.DARK, "Dark", R.drawable.ic_theme_dark))
    add(ThemeChoice(AppThemeMode.LIGHT, "Light", R.drawable.ic_theme_light))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        add(ThemeChoice(AppThemeMode.DYNAMIC, "Material You (wallpaper colors)", R.drawable.ic_theme_dynamic))
    }
}

@Composable
private fun ThemeModeMenu(
    current: AppThemeMode,
    onSelect: (AppThemeMode) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val currentChoice = themeChoices.firstOrNull { it.mode == current } ?: themeChoices.first()

    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(currentChoice.iconRes),
                contentDescription = "Theme: ${currentChoice.label}. Tap to change.",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            themeChoices.forEach { choice ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = choice.label,
                            fontWeight = if (choice.mode == current) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(choice.iconRes),
                            contentDescription = null,
                            tint = if (choice.mode == current) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(choice.mode)
                    }
                )
            }
        }
    }
}
