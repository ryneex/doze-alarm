package com.dozealarm.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dozealarm.domain.AlarmRuntimeState
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.AppThemeMode
import com.dozealarm.domain.MonitorPhase
import com.dozealarm.domain.MonitorStatusHolder
import com.dozealarm.domain.ScreenOnDetectionMode
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.domain.WakeMode
import com.dozealarm.util.PermissionSnapshot
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

private enum class ActiveTimePicker {
    NIGHT_START,
    NIGHT_END,
    LATEST_WAKE_CAP
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DozeAlarmScreen(
    settings: AlarmSettings,
    runtimeState: AlarmRuntimeState,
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
            // Header with quick theme toggle & master switch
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
                    val themeLabel = when (settings.themeMode) {
                        AppThemeMode.SYSTEM -> "Auto"
                        AppThemeMode.DARK -> "Dark"
                        AppThemeMode.LIGHT -> "Light"
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                        modifier = Modifier.clickable {
                            val next = when (settings.themeMode) {
                                AppThemeMode.SYSTEM -> AppThemeMode.DARK
                                AppThemeMode.DARK -> AppThemeMode.LIGHT
                                AppThemeMode.LIGHT -> AppThemeMode.SYSTEM
                            }
                            onUpdateSettings { it.copy(themeMode = next) }
                        }
                    ) {
                        Text(
                            text = themeLabel,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Switch(
                        checked = settings.isMonitoringEnabled,
                        onCheckedChange = onToggleMonitoring
                    )
                }
            }
            }

            // Top Permissions & Readiness checklist (always visible at top; collapses cleanly when all granted)
            item(key = "permissions") {
                PermissionsStatusCard(
                    permissions = permissions,
                    screenOnEnabled = settings.screenOnDetectionEnabled,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onRequestExactAlarmPermission = onRequestExactAlarmPermission,
                    onRequestFullScreenIntentPermission = onRequestFullScreenIntentPermission,
                    onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                    onOpenMiuiPermissions = onOpenMiuiPermissions
                )
            }

            // Atmospheric hero status / scheduled alarm card
            item(key = "hero") {
                StatusHeroCard(
                    settings = settings,
                    runtimeState = runtimeState,
                    onResetTimer = onResetTimer,
                    onCancelScheduledAlarm = onCancelScheduledAlarm
                )
            }

            // Wake-up calculation settings
            item(key = "wakeup") {
            SectionCard(
                title = "Wake-Up Calculation",
                accentColor = MaterialTheme.colorScheme.primary
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = settings.wakeMode == WakeMode.FIXED_DURATION,
                        onClick = {
                            onUpdateSettings { it.copy(wakeMode = WakeMode.FIXED_DURATION) }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Fixed Hours")
                    }
                    SegmentedButton(
                        selected = settings.wakeMode == WakeMode.SLEEP_CYCLES,
                        onClick = {
                            onUpdateSettings { it.copy(wakeMode = WakeMode.SLEEP_CYCLES) }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Sleep Cycles")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (settings.wakeMode == WakeMode.FIXED_DURATION) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sleep duration",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = SleepWindowCalculator.formatDuration(settings.fixedSleepMinutes),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.fixedSleepMinutes.toFloat(),
                        onValueChange = { raw ->
                            val snapped = (raw / 15f).roundToInt() * 15
                            onUpdateSettings { it.copy(fixedSleepMinutes = snapped.coerceIn(240, 600)) }
                        },
                        valueRange = 240f..600f,
                        steps = 23
                    )
                } else {
                    Text(
                        text = "Cycles (90 min each)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 4, 5, 6).forEach { count ->
                            FilterChip(
                                selected = settings.sleepCycles == count,
                                onClick = {
                                    onUpdateSettings { it.copy(sleepCycles = count) }
                                },
                                label = {
                                    Text("$count (${SleepWindowCalculator.formatDuration(count * 90)})")
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Fall-asleep buffer",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 10, 15, 20, 30).forEach { mins ->
                            FilterChip(
                                selected = settings.fallAsleepBufferMinutes == mins,
                                onClick = {
                                    onUpdateSettings { it.copy(fallAsleepBufferMinutes = mins) }
                                },
                                label = { Text("${mins}m") }
                            )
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
                        Text(
                            text = "Latest wake-up cap",
                            style = MaterialTheme.typography.bodyLarge
                        )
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
                            onClick = { activePicker = ActiveTimePicker.LATEST_WAKE_CAP },
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                    Switch(
                        checked = settings.latestWakeCapEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(latestWakeCapEnabled = enabled) }
                        }
                    )
                }
            }
            }

            // Night window & screen-off detection settings
            item(key = "night_window") {
            SectionCard(
                title = "Night Window & Screen-Off",
                accentColor = MaterialTheme.colorScheme.secondary
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TimePill(
                        label = "From ${SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowStartMinute)}",
                        onClick = { activePicker = ActiveTimePicker.NIGHT_START },
                        modifier = Modifier.weight(1f)
                    )
                    TimePill(
                        label = "To ${SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowEndMinute)}",
                        onClick = { activePicker = ActiveTimePicker.NIGHT_END },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                NightWindowTimelineBar(
                    startMinute = settings.nightWindowStartMinute,
                    endMinute = settings.nightWindowEndMinute
                )

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Confirm sleep after screen stays off for",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10, 15, 20, 30, 45).forEach { mins ->
                        FilterChip(
                            selected = settings.inactivityMinutes == mins,
                            onClick = {
                                onUpdateSettings { it.copy(inactivityMinutes = mins) }
                            },
                            label = { Text("${mins}m") }
                        )
                    }
                }
            }
            }

            // Screen-on video sleep detection (e.g. Melolo / YouTube auto-play)
            item(key = "screen_on") {
            SectionCard(
                title = "Watching Videos (Screen-On)",
                accentColor = Color(0xFF10B981)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Detect sleep while video plays",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "Handles apps that keep the screen awake",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.screenOnDetectionEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(screenOnDetectionEnabled = enabled) }
                        }
                    )
                }

                if (settings.screenOnDetectionEnabled) {
                    if (!permissions.accessibilityGranted) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Enable DozeAlarm Accessibility Service for touch detection & auto-lock (never reads screen content).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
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

                    Spacer(modifier = Modifier.height(14.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = settings.screenOnDetectionMode == ScreenOnDetectionMode.TOUCH_ONLY,
                            onClick = {
                                onUpdateSettings {
                                    it.copy(screenOnDetectionMode = ScreenOnDetectionMode.TOUCH_ONLY)
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                        ) {
                            Text("Touch Only")
                        }
                        SegmentedButton(
                            selected = settings.screenOnDetectionMode == ScreenOnDetectionMode.TOUCH_AND_MOTION,
                            onClick = {
                                onUpdateSettings {
                                    it.copy(screenOnDetectionMode = ScreenOnDetectionMode.TOUCH_AND_MOTION)
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                        ) {
                            Text("Touch + Motion")
                        }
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
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10, 15, 20, 30, 45).forEach { mins ->
                            FilterChip(
                                selected = settings.screenOnInactivityMinutes == mins,
                                onClick = {
                                    onUpdateSettings { it.copy(screenOnInactivityMinutes = mins) }
                                },
                                label = { Text("${mins}m") }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Auto-pause video",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Switch(
                            checked = settings.autoPauseMedia,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(autoPauseMedia = enabled) }
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Auto-lock screen",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Switch(
                            checked = settings.autoLockScreen,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(autoLockScreen = enabled) }
                            }
                        )
                    }
                }
            }
            }

            // Alarm Sound, Snooze & Test card
            item(key = "sound_snooze") {
            SectionCard(
                title = "Alarm Sound & Snooze",
                accentColor = Color(0xFFF97316)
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
                        Text(
                            text = "Alarm ringtone",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = settings.alarmSoundTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    TimePill(
                        label = "Change",
                        onClick = { onPickAlarmSound(settings.alarmSoundUri) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gentle fade-in",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "Smoothly ramps volume over 20s",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.gentleFadeIn,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(gentleFadeIn = enabled) }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Vibrate",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Switch(
                        checked = settings.vibrateOnAlarm,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(vibrateOnAlarm = enabled) }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Snooze duration",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15).forEach { mins ->
                        FilterChip(
                            selected = settings.snoozeMinutes == mins,
                            onClick = {
                                onUpdateSettings { it.copy(snoozeMinutes = mins) }
                            },
                            label = { Text("${mins}m") }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedButton(
                    onClick = {
                        testAlarmArmed = true
                        onTestAlarm()
                    },
                    enabled = !testAlarmArmed,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (testAlarmArmed) {
                            "Ringing in 5s — lock screen to test!"
                        } else {
                            "Test Alarm (5s)"
                        }
                    )
                }
            }
            }

            // Compact Background Reliability footer strip
            item(key = "reliability") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Battery & Autostart",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Allow unrestricted battery & lock-screen popups",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    TextButton(onClick = onOpenAppInfo) {
                        Text("Open")
                    }
                }
            }
            }

            item(key = "spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Time picker modal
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

@Composable
private fun StatusHeroCard(
    settings: AlarmSettings,
    runtimeState: AlarmRuntimeState,
    onResetTimer: () -> Unit,
    onCancelScheduledAlarm: () -> Unit
) {
    val zone = ZoneId.systemDefault()
    val scheduledMs = runtimeState.scheduledAlarmEpochMillis?.takeIf { it > System.currentTimeMillis() }

    val heroGradient = if (scheduledMs != null) {
        Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                MaterialTheme.colorScheme.surface
            )
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (scheduledMs != null) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroGradient)
                .padding(20.dp)
        ) {
            // Isolated composable so live countdown/touch updates NEVER recompose the rest of the screen
            LiveStatusStrip(
                inactivityMinutes = settings.inactivityMinutes,
                screenOnInactivityMinutes = settings.screenOnInactivityMinutes,
                onResetTimer = onResetTimer
            )

            Spacer(modifier = Modifier.height(18.dp))

            if (scheduledMs != null) {
                val alarmTime = SleepWindowCalculator.formatTime(
                    Instant.ofEpochMilli(scheduledMs).atZone(zone)
                )
                val sleepTime = runtimeState.detectedSleepEpochMillis?.let {
                    SleepWindowCalculator.formatTime(Instant.ofEpochMilli(it).atZone(zone))
                }

                Text(
                    text = "AUTO-ALARM SCHEDULED",
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = alarmTime,
                    style = TextStyle(
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onSurface
                    )
                )
                if (sleepTime != null) {
                    Text(
                        text = "Fell asleep around $sleepTime",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedButton(onClick = onCancelScheduledAlarm) {
                    Text("Cancel Alarm")
                }
            } else {
                val previewWake = SleepWindowCalculator.calculateWakeUpTime(
                    detectedSleepAt = ZonedDateTime.now(zone),
                    settings = settings
                )
                val previewText = SleepWindowCalculator.formatTime(previewWake)
                val summary = when (settings.wakeMode) {
                    WakeMode.FIXED_DURATION ->
                        "Fixed ${SleepWindowCalculator.formatDuration(settings.fixedSleepMinutes)}"
                    WakeMode.SLEEP_CYCLES ->
                        "${settings.sleepCycles} cycles + ${settings.fallAsleepBufferMinutes}m buffer (${
                            SleepWindowCalculator.formatDuration(settings.targetSleepMinutes())
                        })"
                }

                Text(
                    text = "IF YOU FELL ASLEEP NOW",
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = previewText,
                    style = TextStyle(
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        color = MaterialTheme.colorScheme.onSurface
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LiveStatusStrip(
    inactivityMinutes: Int,
    screenOnInactivityMinutes: Int,
    onResetTimer: () -> Unit
) {
    val monitorStatus by MonitorStatusHolder.status.collectAsStateWithLifecycle()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val isCountdownActive = (monitorStatus.phase == MonitorPhase.WATCHING_SCREEN_ON ||
        monitorStatus.phase == MonitorPhase.WAITING_SCREEN_OFF_CONFIRM ||
        monitorStatus.phase == MonitorPhase.GRACE_PERIOD) &&
        monitorStatus.triggerAtEpochMillis != null

    LaunchedEffect(isCountdownActive, monitorStatus.triggerAtEpochMillis) {
        nowMs = System.currentTimeMillis()
        while (isCountdownActive) {
            delay(1_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val remainingMs = monitorStatus.triggerAtEpochMillis?.let { (it - nowMs).coerceAtLeast(0L) }
    val totalWindowMs = when (monitorStatus.phase) {
        MonitorPhase.GRACE_PERIOD -> 30_000L
        MonitorPhase.WAITING_SCREEN_OFF_CONFIRM -> inactivityMinutes * 60_000L
        MonitorPhase.WATCHING_SCREEN_ON -> screenOnInactivityMinutes * 60_000L
        else -> null
    }
    val countdownProgress = if (isCountdownActive && remainingMs != null && totalWindowMs != null && totalWindowMs > 0L) {
        (remainingMs.toFloat() / totalWindowMs.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }
    val countdownLabel = if (isCountdownActive && remainingMs != null) {
        val totalSec = remainingMs / 1_000L
        String.format("%02d:%02d", totalSec / 60, totalSec % 60)
    } else {
        null
    }

    val dotColor = when (monitorStatus.phase) {
        MonitorPhase.PAUSED -> Color(0xFF64748B)
        MonitorPhase.OUTSIDE_NIGHT_WINDOW -> MaterialTheme.colorScheme.secondary
        MonitorPhase.WATCHING_SCREEN_ON -> Color(0xFF10B981)
        MonitorPhase.GRACE_PERIOD -> Color(0xFFF59E0B)
        MonitorPhase.WAITING_SCREEN_OFF_CONFIRM -> Color(0xFF3B82F6)
        MonitorPhase.ALARM_SCHEDULED -> MaterialTheme.colorScheme.primary
    }
    val shouldPulse = monitorStatus.phase == MonitorPhase.WATCHING_SCREEN_ON ||
        monitorStatus.phase == MonitorPhase.GRACE_PERIOD ||
        monitorStatus.phase == MonitorPhase.WAITING_SCREEN_OFF_CONFIRM

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PulsingStatusDot(color = dotColor, pulse = shouldPulse)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = monitorStatus.headline,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (countdownLabel != null) {
                            Text(
                                text = countdownLabel,
                                style = TextStyle(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                    color = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                    Text(
                        text = monitorStatus.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isCountdownActive) {
                    TextButton(onClick = onResetTimer) {
                        Text("Reset")
                    }
                }
            }

            if (countdownProgress != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(countdownProgress)
                            .height(3.dp)
                            .background(dotColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun PulsingStatusDot(color: Color, pulse: Boolean) {
    if (!pulse) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color)
        )
        return
    }
    val pulseTransition = rememberInfiniteTransition(label = "statusPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    // graphicsLayer animates on the GPU render thread with zero recomposition
    Box(
        modifier = Modifier
            .size(9.dp)
            .graphicsLayer { alpha = pulseAlpha }
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
private fun NightWindowTimelineBar(
    startMinute: Int,
    endMinute: Int
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val windowColor = MaterialTheme.colorScheme.secondary
    val nowDotColor = MaterialTheme.colorScheme.primary
    val now = LocalTime.now()
    val nowFraction = (now.hour * 60 + now.minute) / 1440f
    val startFraction = (startMinute.coerceIn(0, 1440)) / 1440f
    val endFraction = (endMinute.coerceIn(0, 1440)) / 1440f

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
        ) {
            val barHeight = 6.dp.toPx()
            val barTop = (size.height - barHeight) / 2f
            val radius = CornerRadius(barHeight / 2f, barHeight / 2f)

            // Full 24h track
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barHeight),
                cornerRadius = radius
            )

            // Highlighted night window (supports overnight wrap-around)
            if (startFraction <= endFraction) {
                val left = size.width * startFraction
                val width = (size.width * (endFraction - startFraction)).coerceAtLeast(barHeight)
                drawRoundRect(
                    color = windowColor,
                    topLeft = Offset(left, barTop),
                    size = Size(width, barHeight),
                    cornerRadius = radius
                )
            } else {
                // Late night segment: start -> midnight
                val left1 = size.width * startFraction
                drawRoundRect(
                    color = windowColor,
                    topLeft = Offset(left1, barTop),
                    size = Size((size.width - left1).coerceAtLeast(barHeight), barHeight),
                    cornerRadius = radius
                )
                // Early morning segment: midnight -> end
                if (endFraction > 0f) {
                    drawRoundRect(
                        color = windowColor,
                        topLeft = Offset(0f, barTop),
                        size = Size((size.width * endFraction).coerceAtLeast(barHeight), barHeight),
                        cornerRadius = radius
                    )
                }
            }

            // Current time marker dot
            val dotX = (size.width * nowFraction).coerceIn(5.dp.toPx(), size.width - 5.dp.toPx())
            drawCircle(
                color = nowDotColor,
                radius = 5.dp.toPx(),
                center = Offset(dotX, size.height / 2f)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("12a", "6a", "12p", "6p", "12a").forEach { tick ->
                Text(
                    text = tick,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
            }
        }
    }
}

private data class PermissionItemUi(
    val title: String,
    val granted: Boolean,
    val impactIfMissing: String,
    val actionLabel: String,
    val onFix: () -> Unit
)

@Composable
private fun PermissionsStatusCard(
    permissions: PermissionSnapshot,
    screenOnEnabled: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onRequestFullScreenIntentPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenMiuiPermissions: () -> Unit
) {
    val items = buildList {
        add(
            PermissionItemUi(
                title = "Notifications",
                granted = permissions.notificationsGranted,
                impactIfMissing = "No live countdown bar, 3m prompts, or wake-up alerts.",
                actionLabel = "Allow",
                onFix = onRequestNotificationPermission
            )
        )
        add(
            PermissionItemUi(
                title = "Exact Alarms",
                granted = permissions.exactAlarmsGranted,
                impactIfMissing = "Morning alarm may be delayed by Android Doze mode.",
                actionLabel = "Allow",
                onFix = onRequestExactAlarmPermission
            )
        )
        add(
            PermissionItemUi(
                title = "Full-Screen Alarms",
                granted = permissions.fullScreenIntentGranted,
                impactIfMissing = "Alarm appears only as a small notification instead of taking over the screen.",
                actionLabel = "Allow",
                onFix = onRequestFullScreenIntentPermission
            )
        )
        if (screenOnEnabled) {
            add(
                PermissionItemUi(
                    title = "Touch & Auto-Lock (Accessibility)",
                    granted = permissions.accessibilityGranted,
                    impactIfMissing = "Cannot detect touches while watching videos or auto-lock the screen.",
                    actionLabel = "Enable",
                    onFix = onOpenAccessibilitySettings
                )
            )
        }
        if (permissions.isXiaomiDevice) {
            val missingParts = buildList {
                if (permissions.miuiShowOnLockScreenGranted == false) add("Show on Lock screen")
                if (permissions.miuiBackgroundPopupGranted == false) add("Background pop-up windows")
            }
            val impact = if (missingParts.isNotEmpty()) {
                "Missing ${missingParts.joinToString(" & ")} — HyperOS/MIUI will block full-screen alarm takeover."
            } else {
                "Allows full-screen alarm takeover on both lock screen and normal screen."
            }
            add(
                PermissionItemUi(
                    title = "MIUI Lock-Screen & Pop-up",
                    granted = permissions.miuiAlarmPopupsGranted,
                    impactIfMissing = impact,
                    actionLabel = "Open",
                    onFix = onOpenMiuiPermissions
                )
            )
        }
    }

    val grantedCount = items.count { it.granted }
    val allGranted = grantedCount == items.size
    var expanded by remember(allGranted) { mutableStateOf(!allGranted) }

    val statusGreen = Color(0xFF10B981)
    val statusAmber = Color(0xFFF59E0B)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (allGranted) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (allGranted) {
                statusGreen.copy(alpha = 0.45f)
            } else {
                statusAmber.copy(alpha = 0.6f)
            }
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row (always visible; tap to expand/collapse)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (allGranted) statusGreen else statusAmber)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (allGranted) {
                                "All permissions ready ($grantedCount/${items.size})"
                            } else {
                                "Permissions ($grantedCount/${items.size} granted)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!allGranted && !expanded) {
                            Text(
                                text = "Tap to see what won't work without missing permissions",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = if (expanded) "Hide" else "Details",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = if (item.granted) "✓" else "!",
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.granted) statusGreen else statusAmber,
                                    modifier = Modifier.padding(end = 10.dp, top = 1.dp)
                                )
                                Column {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (item.granted) "Granted" else item.impactIfMissing,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (item.granted) {
                                            statusGreen.copy(alpha = 0.9f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            if (!item.granted) {
                                Spacer(modifier = Modifier.width(8.dp))
                                TextButton(onClick = item.onFix) {
                                    Text(item.actionLabel)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun TimePill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerModal(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = false
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
