package com.dozealarm.ui.onboarding

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dozealarm.R
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.domain.WakeMode
import com.dozealarm.ui.components.ChipRow
import com.dozealarm.ui.components.TimePickerModal
import com.dozealarm.ui.components.TimePill
import com.dozealarm.ui.sections.NightWindowTimelineBar
import com.dozealarm.ui.sections.PermissionItemRow
import com.dozealarm.ui.sections.buildPermissionItems
import com.dozealarm.util.PermissionSnapshot
import kotlinx.coroutines.launch

private const val PAGE_COUNT = 4
private val QUICK_DURATIONS = listOf(6 * 60, 7 * 60, 7 * 60 + 30, 8 * 60, 9 * 60)

private enum class OnboardingPicker { START, END }

/**
 * First-run walkthrough: what the app does, a quick night-window / sleep-length setup,
 * the permissions it needs, and a test alarm. Skippable at any time.
 */
@Composable
fun OnboardingScreen(
    settings: AlarmSettings,
    permissions: PermissionSnapshot,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onRequestFullScreenIntentPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenMiuiPermissions: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onUpdateSettings: ((AlarmSettings) -> AlarmSettings) -> Unit,
    onTestAlarm: () -> Unit,
    onFinish: () -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { PAGE_COUNT })
    val scope = rememberCoroutineScope()
    var picker by remember { mutableStateOf<OnboardingPicker?>(null) }
    val isLast = pagerState.currentPage == PAGE_COUNT - 1

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isLast) {
                    TextButton(onClick = onFinish) { Text("Skip") }
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f)
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (page) {
                        0 -> WelcomePage()
                        1 -> SetupPage(settings, onUpdateSettings) { picker = it }
                        2 -> PermissionsPage(
                            permissions = permissions,
                            screenOnEnabled = settings.screenOnDetectionEnabled,
                            onRequestNotificationPermission = onRequestNotificationPermission,
                            onRequestExactAlarmPermission = onRequestExactAlarmPermission,
                            onRequestFullScreenIntentPermission = onRequestFullScreenIntentPermission,
                            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                            onOpenMiuiPermissions = onOpenMiuiPermissions,
                            onOpenAppInfo = onOpenAppInfo
                        )
                        else -> ReadyPage(settings, onTestAlarm)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (pagerState.currentPage > 0) {
                        TextButton(onClick = {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        }) { Text("Back") }
                    }
                }
                PageDots(count = PAGE_COUNT, current = pagerState.currentPage)
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Button(onClick = {
                        if (isLast) {
                            onFinish()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    }) { Text(if (isLast) "Get started" else "Next") }
                }
            }
        }
    }

    picker?.let { which ->
        val minute = if (which == OnboardingPicker.START) {
            settings.nightWindowStartMinute
        } else {
            settings.nightWindowEndMinute
        }
        TimePickerModal(
            title = if (which == OnboardingPicker.START) "Night window start" else "Night window end",
            initialHour = minute / 60,
            initialMinute = minute % 60,
            onDismiss = { picker = null },
            onConfirm = { hour, min ->
                val total = hour * 60 + min
                onUpdateSettings {
                    if (which == OnboardingPicker.START) {
                        it.copy(nightWindowStartMinute = total)
                    } else {
                        it.copy(nightWindowEndMinute = total)
                    }
                }
                picker = null
            }
        )
    }
}

@Composable
private fun PageHeader(iconRes: Int, title: String, subtitle: String) {
    Spacer(modifier = Modifier.height(16.dp))
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp)
        )
    }
    Spacer(modifier = Modifier.height(20.dp))
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onBackground
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(24.dp))
}

@Composable
private fun Bullet(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp, end = 12.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun WelcomePage() {
    PageHeader(
        iconRes = R.drawable.ic_theme_dark,
        title = "Fall asleep anywhere.\nWake up on time.",
        subtitle = "DozeAlarm sets your morning alarm for you when you doze off with your phone."
    )
    Bullet("It only watches during your night window, and only to notice that you stopped using the phone.")
    Bullet("Works when the screen turns off, and even when a video keeps it awake.")
    Bullet("Pauses the video, locks the screen and schedules an alarm based on when you actually fell asleep.")
    Bullet("100% offline: no internet permission, no analytics, no screen reading.")
}

@Composable
private fun SetupPage(
    settings: AlarmSettings,
    onUpdateSettings: ((AlarmSettings) -> AlarmSettings) -> Unit,
    onPick: (OnboardingPicker) -> Unit
) {
    PageHeader(
        iconRes = R.drawable.ic_theme_auto,
        title = "Your night",
        subtitle = "When might you fall asleep, and how long do you want to sleep?"
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TimePill(
            label = "From ${SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowStartMinute)}",
            onClick = { onPick(OnboardingPicker.START) },
            modifier = Modifier.weight(1f)
        )
        TimePill(
            label = "To ${SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowEndMinute)}",
            onClick = { onPick(OnboardingPicker.END) },
            modifier = Modifier.weight(1f)
        )
    }
    Spacer(modifier = Modifier.height(14.dp))
    NightWindowTimelineBar(
        startMinute = settings.nightWindowStartMinute,
        endMinute = settings.nightWindowEndMinute,
        onWindowChange = { start, end ->
            onUpdateSettings { it.copy(nightWindowStartMinute = start, nightWindowEndMinute = end) }
        }
    )
    Spacer(modifier = Modifier.height(24.dp))
    Text(
        text = "Sleep for",
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(8.dp))
    Box(modifier = Modifier.fillMaxWidth()) {
        ChipRow(
            options = QUICK_DURATIONS,
            selected = settings.fixedSleepMinutes,
            label = { SleepWindowCalculator.formatDuration(it) },
            onSelect = { minutes ->
                onUpdateSettings { it.copy(wakeMode = WakeMode.FIXED_DURATION, fixedSleepMinutes = minutes) }
            }
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "You can fine-tune this later, including sleep-cycle mode.",
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun PermissionsPage(
    permissions: PermissionSnapshot,
    screenOnEnabled: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onRequestFullScreenIntentPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenMiuiPermissions: () -> Unit,
    onOpenAppInfo: () -> Unit
) {
    PageHeader(
        iconRes = R.drawable.ic_volume,
        title = "Allow what it needs",
        subtitle = "These keep the alarm reliable overnight. Tap Allow on anything that's missing."
    )
    val items = buildPermissionItems(
        permissions = permissions,
        screenOnEnabled = screenOnEnabled,
        onRequestNotificationPermission = onRequestNotificationPermission,
        onRequestExactAlarmPermission = onRequestExactAlarmPermission,
        onRequestFullScreenIntentPermission = onRequestFullScreenIntentPermission,
        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
        onOpenMiuiPermissions = onOpenMiuiPermissions,
        onOpenAppInfo = onOpenAppInfo
    )
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items.forEach { PermissionItemRow(it) }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "You can finish these later from the main screen.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun ReadyPage(
    settings: AlarmSettings,
    onTestAlarm: () -> Unit
) {
    var testArmed by remember { mutableStateOf(false) }
    PageHeader(
        iconRes = R.drawable.ic_moon,
        title = "You're all set",
        subtitle = "If you doze off between " +
            "${SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowStartMinute)} and " +
            "${SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowEndMinute)}, " +
            "your alarm will be set for ${SleepWindowCalculator.formatDuration(settings.targetSleepMinutes())} later."
    )
    OutlinedButton(
        onClick = {
            testArmed = true
            onTestAlarm()
        },
        enabled = !testArmed,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(if (testArmed) "Ringing in 5s, lock your screen to test!" else "Try a test alarm (5s)")
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = "Lock the screen after tapping to see how the alarm takes over.",
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun PageDots(count: Int, current: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            val width by animateDpAsState(if (index == current) 20.dp else 8.dp, label = "dotWidth")
            Box(
                modifier = Modifier
                    .size(width = width, height = 8.dp)
                    .clip(CircleShape)
                    .background(
                        if (index == current) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                    )
            )
        }
    }
}
