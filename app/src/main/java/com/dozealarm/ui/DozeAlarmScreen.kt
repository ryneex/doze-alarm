package com.dozealarm.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dozealarm.domain.AlarmRuntimeState
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.MonitorPhase
import com.dozealarm.domain.MonitorStatus
import com.dozealarm.domain.ScreenOnDetectionMode
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.domain.WakeMode
import kotlinx.coroutines.delay
import java.time.Instant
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
    monitorStatus: MonitorStatus,
    needsNotificationPermission: Boolean,
    needsExactAlarmPermission: Boolean,
    isAccessibilityEnabled: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "DozeAlarm",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (settings.isMonitoringEnabled) {
                            "Auto-alarm armed for your night window"
                        } else {
                            "Monitoring paused"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.isMonitoringEnabled,
                    onCheckedChange = onToggleMonitoring
                )
            }

            // Permission prompts if needed
            if (needsNotificationPermission || needsExactAlarmPermission) {
                PermissionCard(
                    needsNotificationPermission = needsNotificationPermission,
                    needsExactAlarmPermission = needsExactAlarmPermission,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onRequestExactAlarmPermission = onRequestExactAlarmPermission
                )
            }

            // Hero status / scheduled alarm card
            StatusHeroCard(
                settings = settings,
                runtimeState = runtimeState,
                monitorStatus = monitorStatus,
                onResetTimer = onResetTimer,
                onCancelScheduledAlarm = onCancelScheduledAlarm
            )

            // Wake-up calculation settings
            SectionCard(title = "Wake-Up Calculation") {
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
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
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

            // Night window & inactivity detection settings
            SectionCard(title = "Night Window & Detection") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Active window",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "Only detect sleep during these hours",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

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

            // Screen-on video sleep detection (e.g. Melolo / YouTube auto-play)
            SectionCard(title = "Watching Videos (Screen-On)") {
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
                    if (!isAccessibilityEnabled) {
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
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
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

            // Alarm Sound, Snooze & Test card
            SectionCard(title = "Alarm Sound & Snooze") {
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
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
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

            // Quick App Info / Battery shortcut for MIUI/OEM reliability
            SectionCard(title = "Background Reliability") {
                Text(
                    text = "For reliable overnight alarms on MIUI/HyperOS, set Battery saver to No restrictions and allow Autostart & Lock screen notifications.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onOpenAppInfo,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open App Info & Battery Settings")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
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
    monitorStatus: MonitorStatus,
    onResetTimer: () -> Unit,
    onCancelScheduledAlarm: () -> Unit
) {
    val zone = ZoneId.systemDefault()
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

    val remainingSeconds = monitorStatus.triggerAtEpochMillis
        ?.let { ((it - nowMs) / 1_000L).coerceAtLeast(0L) }
    val countdownLabel = if (isCountdownActive && remainingSeconds != null) {
        val m = remainingSeconds / 60
        val s = remainingSeconds % 60
        String.format("%02d:%02d", m, s)
    } else {
        null
    }

    val scheduledMs = runtimeState.scheduledAlarmEpochMillis?.takeIf { it > nowMs }
    val dotColor = when (monitorStatus.phase) {
        MonitorPhase.PAUSED -> Color(0xFF64748B)
        MonitorPhase.OUTSIDE_NIGHT_WINDOW -> Color(0xFF818CF8)
        MonitorPhase.WATCHING_SCREEN_ON -> Color(0xFF34D399)
        MonitorPhase.GRACE_PERIOD -> Color(0xFFFBBF24)
        MonitorPhase.WAITING_SCREEN_OFF_CONFIRM -> Color(0xFF60A5FA)
        MonitorPhase.ALARM_SCHEDULED -> Color(0xFFF59E0B)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (scheduledMs != null) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (scheduledMs != null) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outline
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            // Live "What DozeAlarm thinks right now" strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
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
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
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
            }

            Spacer(modifier = Modifier.height(16.dp))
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
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = alarmTime,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (sleepTime != null) {
                    Text(
                        text = "Fell asleep around $sleepTime",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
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
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = previewText,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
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
private fun PermissionCard(
    needsNotificationPermission: Boolean,
    needsExactAlarmPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Permissions needed for reliable alarms",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (needsNotificationPermission) {
                    Button(
                        onClick = onRequestNotificationPermission,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text("Allow Notifications")
                    }
                }
                if (needsExactAlarmPermission) {
                    Button(
                        onClick = onRequestExactAlarmPermission,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary
                        )
                    ) {
                        Text("Allow Exact Alarms")
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
