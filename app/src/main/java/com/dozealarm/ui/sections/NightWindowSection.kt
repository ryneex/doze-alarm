package com.dozealarm.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.dozealarm.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.ui.components.MinuteChipRow
import com.dozealarm.ui.components.SectionCard
import com.dozealarm.ui.components.TimePill

@Composable
fun NightWindowSection(
    settings: AlarmSettings,
    onUpdateSettings: ((AlarmSettings) -> AlarmSettings) -> Unit,
    onEditStart: () -> Unit,
    onEditEnd: () -> Unit
) {
    SectionCard(
        title = "Night Window & Screen-Off",
        accentColor = MaterialTheme.colorScheme.secondary,
        icon = painterResource(R.drawable.ic_theme_dark)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TimePill(
                label = "From ${SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowStartMinute)}",
                onClick = onEditStart,
                modifier = Modifier.weight(1f)
            )
            TimePill(
                label = "To ${SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowEndMinute)}",
                onClick = onEditEnd,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        NightWindowTimelineBar(
            startMinute = settings.nightWindowStartMinute,
            endMinute = settings.nightWindowEndMinute,
            wakeMinute = SleepWindowCalculator.wakeMinuteOfDayForSleepAt(
                settings.nightWindowStartMinute,
                settings
            ),
            capMinute = settings.latestWakeCapMinute.takeIf { settings.latestWakeCapEnabled },
            onWindowChange = { start, end ->
                onUpdateSettings {
                    it.copy(nightWindowStartMinute = start, nightWindowEndMinute = end)
                }
            }
        )

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Confirm sleep after screen stays off for",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        MinuteChipRow(
            options = listOf(10, 15, 20, 30, 45),
            selected = settings.inactivityMinutes,
            onSelect = { mins -> onUpdateSettings { it.copy(inactivityMinutes = mins) } }
        )
    }
}
