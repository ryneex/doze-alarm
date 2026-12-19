package com.dozealarm.ui.sections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.Icons
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.ScreenOnDetectionMode
import com.dozealarm.ui.components.MinuteChipRow
import com.dozealarm.ui.components.SectionCard
import com.dozealarm.ui.components.SettingSwitchRow
import com.dozealarm.ui.components.rememberSelectionHaptic

@Composable
fun ScreenOnSection(
    settings: AlarmSettings,
    accessibilityGranted: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onUpdateSettings: ((AlarmSettings) -> AlarmSettings) -> Unit
) {
    val tick = rememberSelectionHaptic()
    SectionCard(
        title = "Watching Videos (Screen-On)",
        accentColor = Color(0xFF10B981),
        icon = rememberVectorPainter(Icons.Default.PlayArrow)
    ) {
        SettingSwitchRow(
            title = "Detect sleep while video plays",
            subtitle = "Handles apps that keep the screen awake",
            checked = settings.screenOnDetectionEnabled,
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(screenOnDetectionEnabled = enabled) }
            }
        )

        AnimatedVisibility(
            visible = settings.screenOnDetectionEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
          Column {
            AnimatedVisibility(
                visible = !accessibilityGranted,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
              Column {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Enable DozeAlarm Accessibility Service for touch detection & auto-lock (never reads screen content).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onOpenAccessibilitySettings,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            Text("Enable Touch & Auto-Lock")
                        }
                    }
                }
              }
            }

            Spacer(modifier = Modifier.height(14.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = settings.screenOnDetectionMode == ScreenOnDetectionMode.TOUCH_ONLY,
                    onClick = {
                        if (settings.screenOnDetectionMode != ScreenOnDetectionMode.TOUCH_ONLY) tick()
                        onUpdateSettings {
                            it.copy(screenOnDetectionMode = ScreenOnDetectionMode.TOUCH_ONLY)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) { Text("Touch Only") }
                SegmentedButton(
                    selected = settings.screenOnDetectionMode == ScreenOnDetectionMode.TOUCH_AND_MOTION,
                    onClick = {
                        if (settings.screenOnDetectionMode != ScreenOnDetectionMode.TOUCH_AND_MOTION) tick()
                        onUpdateSettings {
                            it.copy(screenOnDetectionMode = ScreenOnDetectionMode.TOUCH_AND_MOTION)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) { Text("Touch + Motion") }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (settings.screenOnDetectionMode == ScreenOnDetectionMode.TOUCH_ONLY) {
                    "Resets whenever you tap, hold (2x), or scroll."
                } else {
                    "Combines touches with phone movement at any angle (ignores breathing)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Trigger after no activity for",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            MinuteChipRow(
                options = listOf(10, 15, 20, 30, 45),
                selected = settings.screenOnInactivityMinutes,
                onSelect = { mins -> onUpdateSettings { it.copy(screenOnInactivityMinutes = mins) } }
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(10.dp))

            SettingSwitchRow(
                title = "Auto-pause video",
                checked = settings.autoPauseMedia,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoPauseMedia = enabled) } }
            )
            SettingSwitchRow(
                title = "Auto-lock screen",
                checked = settings.autoLockScreen,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoLockScreen = enabled) } }
            )
          }
        }
    }
}
