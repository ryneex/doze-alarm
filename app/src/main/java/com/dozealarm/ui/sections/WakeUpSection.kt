package com.dozealarm.ui.sections

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.domain.WakeMode
import com.dozealarm.ui.components.ChipRow
import com.dozealarm.ui.components.MinuteChipRow
import com.dozealarm.ui.components.SectionCard
import com.dozealarm.ui.components.TimePill
import com.dozealarm.ui.components.rememberMinuteTicker
import com.dozealarm.ui.components.rememberSelectionHaptic
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

@Composable
fun WakeUpSection(
    settings: AlarmSettings,
    onUpdateSettings: ((AlarmSettings) -> AlarmSettings) -> Unit,
    onEditWakeCap: () -> Unit
) {
    val tick = rememberSelectionHaptic()
    SectionCard(
        title = "Wake-Up Calculation",
        accentColor = MaterialTheme.colorScheme.primary,
        icon = rememberVectorPainter(Icons.Default.Notifications)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = settings.wakeMode == WakeMode.FIXED_DURATION,
                onClick = {
                    if (settings.wakeMode != WakeMode.FIXED_DURATION) tick()
                    onUpdateSettings { it.copy(wakeMode = WakeMode.FIXED_DURATION) }
                },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
            ) { Text("Fixed Hours") }
            SegmentedButton(
                selected = settings.wakeMode == WakeMode.SLEEP_CYCLES,
                onClick = {
                    if (settings.wakeMode != WakeMode.SLEEP_CYCLES) tick()
                    onUpdateSettings { it.copy(wakeMode = WakeMode.SLEEP_CYCLES) }
                },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
            ) { Text("Sleep Cycles") }
        }

        Spacer(modifier = Modifier.height(16.dp))

        AnimatedContent(
            targetState = settings.wakeMode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "wakeModeContent"
        ) { mode ->
            Column {
                if (mode == WakeMode.FIXED_DURATION) {
                    FixedDurationContent(settings, onUpdateSettings)
                } else {
                    SleepCyclesContent(settings, onUpdateSettings)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Latest wake-up cap", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = if (settings.latestWakeCapEnabled) {
                        "Never wake later than ${SleepWindowCalculator.formatMinutesOfDay(settings.latestWakeCapMinute)}"
                    } else {
                        "Optional safety deadline"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (settings.latestWakeCapEnabled) {
                TimePill(
                    label = SleepWindowCalculator.formatMinutesOfDay(settings.latestWakeCapMinute),
                    onClick = onEditWakeCap,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }
            Switch(
                checked = settings.latestWakeCapEnabled,
                onCheckedChange = { enabled ->
                    tick()
                    onUpdateSettings { it.copy(latestWakeCapEnabled = enabled) }
                }
            )
        }
    }
}

@Composable
private fun FixedDurationContent(
    settings: AlarmSettings,
    onUpdateSettings: ((AlarmSettings) -> AlarmSettings) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = "Sleep duration", style = MaterialTheme.typography.bodyLarge)
        Text(
            text = SleepWindowCalculator.formatDuration(settings.fixedSleepMinutes),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
    val tick = rememberSelectionHaptic()
    // Continuous slider; values snap to 15 minutes in onValueChange (no noisy tick dots).
    Slider(
        value = settings.fixedSleepMinutes.toFloat(),
        onValueChange = { raw ->
            val snapped = ((raw / 15f).roundToInt() * 15).coerceIn(240, 600)
            if (snapped != settings.fixedSleepMinutes) {
                tick()
                onUpdateSettings { it.copy(fixedSleepMinutes = snapped) }
            }
        },
        valueRange = 240f..600f
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "4h",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "10h",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SleepCyclesContent(
    settings: AlarmSettings,
    onUpdateSettings: ((AlarmSettings) -> AlarmSettings) -> Unit
) {
    val nowMs by rememberMinuteTicker()
    val now = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
    // Reference sleep moment: now when inside the night window, otherwise the next window start.
    val reference = SleepWindowCalculator.earliestSleepMoment(now, settings)

    Text(
        text = "Cycles (90 min each) · wake-up if asleep at " +
            SleepWindowCalculator.formatTime(reference),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    ChipRow(
        options = listOf(3, 4, 5, 6),
        selected = settings.sleepCycles,
        label = { count ->
            val wake = SleepWindowCalculator.calculateWakeUpTime(
                reference,
                settings.copy(sleepCycles = count)
            )
            "$count · ${SleepWindowCalculator.formatTime(wake)}"
        },
        onSelect = { count -> onUpdateSettings { it.copy(sleepCycles = count) } }
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "${settings.sleepCycles} cycles = " +
            SleepWindowCalculator.formatDuration(settings.sleepCycles * AlarmSettings.CYCLE_MINUTES) +
            " of sleep",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = "Fall-asleep buffer",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    MinuteChipRow(
        options = listOf(0, 10, 15, 20, 30),
        selected = settings.fallAsleepBufferMinutes,
        onSelect = { mins -> onUpdateSettings { it.copy(fallAsleepBufferMinutes = mins) } }
    )
}
