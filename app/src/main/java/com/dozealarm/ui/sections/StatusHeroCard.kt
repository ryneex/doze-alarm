package com.dozealarm.ui.sections

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dozealarm.domain.AlarmRuntimeState
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.MonitorPhase
import com.dozealarm.domain.MonitorStatusHolder
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.domain.WakeMode
import com.dozealarm.ui.components.PulsingStatusDot
import com.dozealarm.ui.components.rememberMinuteTicker
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

@Composable
fun StatusHeroCard(
    settings: AlarmSettings,
    runtimeState: AlarmRuntimeState,
    onResetTimer: () -> Unit,
    onCancelScheduledAlarm: () -> Unit
) {
    val zone = ZoneId.systemDefault()
    val nowMs by rememberMinuteTicker()
    var showCancelConfirm by remember { mutableStateOf(false) }
    val scheduledMs = runtimeState.scheduledAlarmEpochMillis?.takeIf { it > nowMs }

    val heroGradient = if (scheduledMs != null) {
        Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f),
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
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
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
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

            AnimatedContent(
                targetState = scheduledMs != null,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "heroContent"
            ) { isScheduled ->
              Column {
            if (isScheduled && scheduledMs != null) {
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
                    color = MaterialTheme.colorScheme.tertiary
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
                OutlinedButton(onClick = { showCancelConfirm = true }) {
                    Text("Cancel Alarm")
                }
                if (showCancelConfirm) {
                    AlertDialog(
                        onDismissRequest = { showCancelConfirm = false },
                        title = { Text("Cancel the $alarmTime alarm?") },
                        text = {
                            Text("You won't be woken up unless you set another alarm or fall asleep again during the night window.")
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showCancelConfirm = false
                                onCancelScheduledAlarm()
                            }) { Text("Cancel alarm") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showCancelConfirm = false }) { Text("Keep it") }
                        }
                    )
                }
            } else {
                val now = Instant.ofEpochMilli(nowMs).atZone(zone)
                val insideWindow = SleepWindowCalculator.isWithinNightWindow(
                    now.toLocalTime(),
                    settings.nightWindowStartMinute,
                    settings.nightWindowEndMinute
                )
                val summary = when (settings.wakeMode) {
                    WakeMode.FIXED_DURATION ->
                        "Fixed ${SleepWindowCalculator.formatDuration(settings.fixedSleepMinutes)}"
                    WakeMode.SLEEP_CYCLES ->
                        "${settings.sleepCycles} cycles + ${settings.fallAsleepBufferMinutes}m buffer (${
                            SleepWindowCalculator.formatDuration(settings.targetSleepMinutes())
                        })"
                }

                if (insideWindow) {
                    val previewWake = SleepWindowCalculator.calculateWakeUpTime(
                        detectedSleepAt = now,
                        settings = settings
                    )
                    Text(
                        text = "IF YOU FELL ASLEEP NOW",
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.2.sp,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = SleepWindowCalculator.formatTime(previewWake),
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
                } else {
                    // Outside the night window "if you fell asleep now" is meaningless:
                    // show the wake-up range for the upcoming window instead.
                    val range = SleepWindowCalculator.wakeRangeForNextWindow(now, settings)
                    Text(
                        text = "TONIGHT'S WAKE-UP",
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.2.sp,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (range != null) {
                        val first = SleepWindowCalculator.formatTime(range.first)
                        val last = SleepWindowCalculator.formatTime(range.second)
                        Text(
                            text = if (first == last) first else "$first – $last",
                            style = TextStyle(
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum",
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "If you doze off between " +
                                "${SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowStartMinute)} and " +
                                "${SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowEndMinute)} · $summary",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
              }
            }
        }
    }
}

@Composable
internal fun LiveStatusStrip(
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
        MonitorPhase.ALARM_SCHEDULED -> MaterialTheme.colorScheme.tertiary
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
                Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (countdownProgress != null) {
                        val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 3.dp.toPx()
                            val inset = stroke / 2f
                            val arcSize = Size(size.width - stroke, size.height - stroke)
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke)
                            )
                            drawArc(
                                color = dotColor,
                                startAngle = -90f,
                                sweepAngle = 360f * countdownProgress,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                    }
                    PulsingStatusDot(color = dotColor, pulse = shouldPulse)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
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
                                modifier = Modifier.semantics {
                                    val total = (remainingMs ?: 0L) / 1_000L
                                    contentDescription =
                                        "${total / 60} minutes ${total % 60} seconds remaining"
                                },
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
        }
    }
}
