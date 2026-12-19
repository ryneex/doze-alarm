package com.dozealarm.ui.sections

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.dozealarm.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.ui.components.MinuteChipRow
import com.dozealarm.ui.components.SectionCard
import com.dozealarm.ui.components.SettingSwitchRow
import com.dozealarm.ui.components.TimePill

@Composable
fun SoundSection(
    settings: AlarmSettings,
    testAlarmArmed: Boolean,
    onPickAlarmSound: (String?) -> Unit,
    onTestAlarm: () -> Unit,
    onUpdateSettings: ((AlarmSettings) -> AlarmSettings) -> Unit
) {
    SectionCard(
        title = "Alarm Sound & Snooze",
        accentColor = Color(0xFFF97316),
        icon = painterResource(R.drawable.ic_volume)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onPickAlarmSound(settings.alarmSoundUri) }
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Alarm ringtone", style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = settings.alarmSoundTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            TimePill(label = "Change", onClick = { onPickAlarmSound(settings.alarmSoundUri) })
        }

        Spacer(modifier = Modifier.height(10.dp))

        SettingSwitchRow(
            title = "Gentle fade-in",
            subtitle = "Smoothly ramps volume over 20s",
            checked = settings.gentleFadeIn,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(gentleFadeIn = enabled) } }
        )
        SettingSwitchRow(
            title = "Vibrate",
            checked = settings.vibrateOnAlarm,
            onCheckedChange = { enabled -> onUpdateSettings { it.copy(vibrateOnAlarm = enabled) } }
        )

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Snooze duration",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        MinuteChipRow(
            options = listOf(5, 10, 15),
            selected = settings.snoozeMinutes,
            onSelect = { mins -> onUpdateSettings { it.copy(snoozeMinutes = mins) } }
        )

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        Spacer(modifier = Modifier.height(14.dp))

        OutlinedButton(
            onClick = onTestAlarm,
            enabled = !testAlarmArmed,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (testAlarmArmed) "Ringing in 5s — lock screen to test!" else "Test Alarm (5s)"
            )
        }
    }
}
