package com.dozealarm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dozealarm.domain.AlarmRuntimeState
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.SleepNight
import com.dozealarm.ui.components.TimePickerModal
import com.dozealarm.ui.sections.HeaderSection
import com.dozealarm.ui.sections.LastNightCard
import com.dozealarm.ui.sections.NightWindowSection
import com.dozealarm.ui.sections.PermissionsStatusCard
import com.dozealarm.ui.sections.ScreenOnSection
import com.dozealarm.ui.sections.SoundSection
import com.dozealarm.ui.sections.StatusHeroCard
import com.dozealarm.ui.sections.WakeUpSection
import com.dozealarm.util.PermissionSnapshot
import kotlinx.coroutines.delay

private enum class ActiveTimePicker {
    NIGHT_START,
    NIGHT_END,
    LATEST_WAKE_CAP
}

@Composable
fun DozeAlarmScreen(
    settings: AlarmSettings,
    runtimeState: AlarmRuntimeState,
    history: List<SleepNight>,
    permissions: PermissionSnapshot,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onRequestFullScreenIntentPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenMiuiPermissions: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onPickAlarmSound: (String?) -> Unit,
    onTestAlarm: () -> Unit,
    onResetTimer: () -> Unit,
    onToggleMonitoring: (Boolean) -> Unit,
    onUpdateSettings: ((AlarmSettings) -> AlarmSettings) -> Unit,
    onCancelScheduledAlarm: () -> Unit
) {
    var activePicker by remember { mutableStateOf<ActiveTimePicker?>(null) }
    var testAlarmArmed by remember { mutableStateOf(false) }

    LaunchedEffect(testAlarmArmed) {
        if (testAlarmArmed) {
            delay(5_500L)
            testAlarmArmed = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "header") {
                HeaderSection(
                    settings = settings,
                    onToggleMonitoring = onToggleMonitoring,
                    onUpdateSettings = onUpdateSettings
                )
            }

            // Permissions & readiness checklist (collapses when everything is granted)
            item(key = "permissions") {
                PermissionsStatusCard(
                    permissions = permissions,
                    screenOnEnabled = settings.screenOnDetectionEnabled,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onRequestExactAlarmPermission = onRequestExactAlarmPermission,
                    onRequestFullScreenIntentPermission = onRequestFullScreenIntentPermission,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onOpenMiuiPermissions = onOpenMiuiPermissions,
                    onOpenAppInfo = onOpenAppInfo
                )
            }

            item(key = "hero") {
                StatusHeroCard(
                    settings = settings,
                    runtimeState = runtimeState,
                    onResetTimer = onResetTimer,
                    onCancelScheduledAlarm = onCancelScheduledAlarm
                )
            }

            item(key = "last_night") {
                LastNightCard(history = history)
            }

            item(key = "wakeup") {
                WakeUpSection(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onEditWakeCap = { activePicker = ActiveTimePicker.LATEST_WAKE_CAP }
                )
            }

            item(key = "night_window") {
                NightWindowSection(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onEditStart = { activePicker = ActiveTimePicker.NIGHT_START },
                    onEditEnd = { activePicker = ActiveTimePicker.NIGHT_END }
                )
            }

            item(key = "screen_on") {
                ScreenOnSection(
                    settings = settings,
                    accessibilityGranted = permissions.accessibilityGranted,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onUpdateSettings = onUpdateSettings
                )
            }

            item(key = "sound_snooze") {
                SoundSection(
                    settings = settings,
                    testAlarmArmed = testAlarmArmed,
                    onPickAlarmSound = onPickAlarmSound,
                    onTestAlarm = {
                        testAlarmArmed = true
                        onTestAlarm()
                    },
                    onUpdateSettings = onUpdateSettings
                )
            }

            item(key = "spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    activePicker?.let { picker ->
        val initialMinutes = when (picker) {
            ActiveTimePicker.NIGHT_START -> settings.nightWindowStartMinute
            ActiveTimePicker.NIGHT_END -> settings.nightWindowEndMinute
            ActiveTimePicker.LATEST_WAKE_CAP -> settings.latestWakeCapMinute
        }
        val title = when (picker) {
            ActiveTimePicker.NIGHT_START -> "Night window start"
            ActiveTimePicker.NIGHT_END -> "Night window end"
            ActiveTimePicker.LATEST_WAKE_CAP -> "Latest wake-up cap"
        }

        TimePickerModal(
            title = title,
            initialHour = initialMinutes / 60,
            initialMinute = initialMinutes % 60,
            onDismiss = { activePicker = null },
            onConfirm = { hour, minute ->
                val totalMinutes = hour * 60 + minute
                onUpdateSettings { current ->
                    when (picker) {
                        ActiveTimePicker.NIGHT_START -> current.copy(nightWindowStartMinute = totalMinutes)
                        ActiveTimePicker.NIGHT_END -> current.copy(nightWindowEndMinute = totalMinutes)
                        ActiveTimePicker.LATEST_WAKE_CAP -> current.copy(latestWakeCapMinute = totalMinutes)
                    }
                }
                activePicker = null
            }
        )
    }
}
