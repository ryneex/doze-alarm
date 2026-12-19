package com.dozealarm.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dozealarm.R
import com.dozealarm.alarm.AlarmActionReceiver
import com.dozealarm.alarm.AlarmRingService
import com.dozealarm.alarm.AlarmScheduler
import com.dozealarm.data.SettingsRepository
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.ui.components.rememberMinuteTicker
import com.dozealarm.ui.theme.DozeAlarmTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.PI
import androidx.compose.ui.graphics.lerp

class AlarmRingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Prevent accidental back-button dismissal while half-asleep
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        // Always keep the screen awake on top of the lock screen until dismissed/snoozed
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        val snoozeMinutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, 10)
        val isTest = intent.getBooleanExtra(EXTRA_IS_TEST, false)
        val detectedSleepMs = intent.getLongExtra(EXTRA_DETECTED_SLEEP_MS, -1L).takeIf { it > 0L }
        val repository = SettingsRepository(applicationContext)

        setContent {
            val settings by repository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AlarmSettings()
            )
            DozeAlarmTheme(themeMode = settings.themeMode) {
                val nowMs by rememberMinuteTicker()
                val nowTime = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault())
                val clock = SleepWindowCalculator.formatTime(nowTime)
                // "7:30 AM" -> "7:30" + "AM"; 24-hour times have no suffix.
                val clockMain = clock.substringBeforeLast(' ')
                val clockSuffix = clock.substringAfterLast(' ', missingDelimiterValue = "")
                val dateText = nowTime.format(DateTimeFormatter.ofPattern("EEEE, MMMM d"))
                val statusLine = when {
                    isTest -> "Test alarm · snooze rings again in 10s"
                    detectedSleepMs != null -> {
                        val mins = ((nowMs - detectedSleepMs) / 60_000L).toInt().coerceAtLeast(1)
                        "Slept ${SleepWindowCalculator.formatDuration(mins)}"
                    }
                    else -> null
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding()
                            .padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = clockMain,
                                    style = MaterialTheme.typography.displayLarge.copy(
                                        fontSize = 96.sp,
                                        fontWeight = FontWeight.Light,
                                        fontFeatureSettings = "tnum",
                                        letterSpacing = (-2).sp
                                    ),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                if (clockSuffix.isNotEmpty()) {
                                    Text(
                                        text = clockSuffix,
                                        modifier = Modifier.padding(start = 8.dp, bottom = 20.dp),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = dateText,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (statusLine != null) {
                                Spacer(modifier = Modifier.height(20.dp))
                                Text(
                                    text = statusLine,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }

                        SwipeActionTrack(
                            snoozeAccessibilityLabel = "Snooze $snoozeMinutes minutes",
                            onDismiss = {
                                sendBroadcast(
                                    Intent(this@AlarmRingActivity, AlarmActionReceiver::class.java).apply {
                                        action = AlarmActionReceiver.ACTION_DISMISS_RINGING
                                    }
                                )
                                finish()
                            },
                            onSnooze = {
                                if (isTest) {
                                    // Simulate snooze without touching the real alarm or history.
                                    stopService(Intent(this@AlarmRingActivity, AlarmRingService::class.java))
                                    AlarmScheduler(applicationContext).scheduleTestAlarm(10_000L)
                                } else {
                                    sendBroadcast(
                                        Intent(this@AlarmRingActivity, AlarmActionReceiver::class.java).apply {
                                            action = AlarmActionReceiver.ACTION_SNOOZE_RINGING
                                        }
                                    )
                                }
                                finish()
                            }
                        )
                        // Free space below the control keeps it in the thumb zone, off the gesture bar
                        Spacer(modifier = Modifier.weight(0.22f))
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_SNOOZE_MINUTES = "com.dozealarm.EXTRA_SNOOZE_MINUTES"
        const val EXTRA_IS_TEST = "com.dozealarm.EXTRA_IS_TEST"
        const val EXTRA_DETECTED_SLEEP_MS = "com.dozealarm.EXTRA_DETECTED_SLEEP_MS"
    }
}

/**
 * One handle, two directions: drag right to dismiss, left to snooze. The handle starts in the
 * middle and must travel most of the way to either side, so a stray touch can't trigger it.
 * Releasing early eases back with no bounce.
 */
@Composable
private fun SwipeActionTrack(
    snoozeAccessibilityLabel: String,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    // A clean surface-coloured pill with a hairline border; the amber handle is the only accent.
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    // The wake-up screen uses the amber wake accent (tertiary), not the app's indigo.
    val wakeAccent = MaterialTheme.colorScheme.tertiary
    val onHandle = MaterialTheme.colorScheme.onTertiary
    val snoozeColor = if (isLight) Color(0xFF475569) else Color(0xFFCBD5E1)
    val onSnoozeHandle = if (isLight) Color.White else Color(0xFF0F172A)
    val labelMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val dismissLabel = wakeAccent
    val trackColor = MaterialTheme.colorScheme.surface
    val trackBorder = MaterialTheme.colorScheme.outline

    val trackHeight = 80.dp
    val handleSize = 64.dp
    val shape = RoundedCornerShape(trackHeight / 2)

    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    var offsetPx by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableIntStateOf(0) } // 1 = dismiss, -1 = snooze
    var dragging by remember { mutableStateOf(false) }

    val travelPx = ((trackWidthPx - with(density) { handleSize.toPx() }) / 2f - with(density) { 8.dp.toPx() })
        .coerceAtLeast(1f)
    val thresholdPx = travelPx * 0.75f
    val rightProgress = (offsetPx / travelPx).coerceIn(0f, 1f)
    val leftProgress = (-offsetPx / travelPx).coerceIn(0f, 1f)

    val handleColor by animateColorAsState(
        targetValue = if (armed == -1) snoozeColor else wakeAccent,
        animationSpec = tween(160),
        label = "handleColor"
    )
    val handleScale by animateFloatAsState(if (dragging) 1.08f else 1f, tween(140), label = "handleScale")

    // Idle hints, both gone the moment the handle is touched:
    //  - a soft amber glow breathes out from the handle
    //  - a sheen slides across each label, outward from the handle, showing which way to swipe
    val restFade by animateFloatAsState(if (dragging) 0f else 1f, tween(200), label = "restFade")
    val idle = rememberInfiniteTransition(label = "idle")
    val glowPhase by idle.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "glowPhase"
    )
    val shimmerPhase by idle.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "shimmerPhase"
    )
    val labelWidthPx = with(density) { 84.dp.toPx() }
    val bandPx = with(density) { 24.dp.toPx() }
    // The sheen sweeps during the first 60% of the cycle, then rests.
    val sweep = (shimmerPhase / 0.6f).coerceIn(0f, 1f)
    fun shimmerBrush(base: Color, outwardRight: Boolean): Brush {
        val highlight = lerp(base, trackColor, 0.75f)
        val travel = labelWidthPx + 2 * bandPx
        val x = if (outwardRight) -bandPx + sweep * travel else labelWidthPx + bandPx - sweep * travel
        return Brush.linearGradient(
            colors = listOf(base, highlight, base),
            start = Offset(x - bandPx, 0f),
            end = Offset(x + bandPx, 0f)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(trackHeight)
            .shadow(
                elevation = if (isLight) 6.dp else 0.dp,
                shape = shape,
                clip = false,
                ambientColor = Color(0x22172036),
                spotColor = Color(0x22172036)
            )
            .background(trackColor, shape)
            .border(1.dp, trackBorder, shape)
            // A trail glows from the centre out to the handle, in the colour of the side being dragged
            .drawBehind {
                // Breathing glow: not clipped to the pill, so it can swell past its edges
                if (restFade > 0f) {
                    val v = sin(PI.toFloat() * glowPhase)
                    drawCircle(
                        color = wakeAccent.copy(alpha = 0.40f * (1f - v) * restFade),
                        radius = handleSize.toPx() / 2f * (1f + 0.6f * v),
                        center = Offset(size.width / 2f + offsetPx, size.height / 2f)
                    )
                }
                if (offsetPx != 0f) {
                    // A rounded capsule trails behind the handle and wraps around it
                    val side = if (offsetPx > 0f) wakeAccent else snoozeColor
                    val cx = size.width / 2f
                    val handleX = cx + offsetPx
                    val r = handleSize.toPx() / 2f + 6.dp.toPx()
                    val left = if (offsetPx > 0f) cx - r else handleX - r
                    val right = if (offsetPx > 0f) handleX + r else cx + r
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(side.copy(alpha = 0.04f), side.copy(alpha = 0.26f)),
                            startX = if (offsetPx > 0f) left else right,
                            endX = handleX
                        ),
                        topLeft = Offset(left, size.height / 2f - r),
                        size = Size(right - left, 2 * r),
                        cornerRadius = CornerRadius(r)
                    )
                }
            }
            .semantics {
                contentDescription = "Swipe right to dismiss alarm, swipe left to snooze"
                customActions = listOf(
                    CustomAccessibilityAction("Dismiss alarm") { onDismiss(); true },
                    CustomAccessibilityAction(snoozeAccessibilityLabel) { onSnooze(); true }
                )
            }
            .draggable(
                orientation = Orientation.Horizontal,
                onDragStarted = { dragging = true },
                state = rememberDraggableState { delta ->
                    offsetPx = (offsetPx + delta).coerceIn(-travelPx, travelPx)
                    val now = when {
                        offsetPx >= thresholdPx -> 1
                        offsetPx <= -thresholdPx -> -1
                        else -> 0
                    }
                    if (now != armed) {
                        armed = now
                        if (now != 0) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                },
                onDragStopped = {
                    dragging = false
                    when {
                        offsetPx >= thresholdPx -> onDismiss()
                        offsetPx <= -thresholdPx -> onSnooze()
                        else -> {
                            armed = 0
                            animate(
                                initialValue = offsetPx,
                                targetValue = 0f,
                                animationSpec = tween(200, easing = FastOutSlowInEasing)
                            ) { value, _ -> offsetPx = value }
                        }
                    }
                }
            )
            .onSizeChanged { trackWidthPx = it.width.toFloat() }
    ) {
        Text(
            text = "Snooze",
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 28.dp)
                .graphicsLayer { alpha = 1f - leftProgress * 1.6f },
            style = if (restFade == 1f) {
                MaterialTheme.typography.titleMedium.copy(brush = shimmerBrush(labelMuted, outwardRight = false))
            } else {
                MaterialTheme.typography.titleMedium.copy(color = labelMuted)
            }
        )
        Text(
            text = "Dismiss",
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 28.dp)
                .graphicsLayer { alpha = 1f - rightProgress * 1.6f },
            style = if (restFade == 1f) {
                MaterialTheme.typography.titleMedium.copy(brush = shimmerBrush(dismissLabel, outwardRight = true))
            } else {
                MaterialTheme.typography.titleMedium.copy(color = dismissLabel)
            },
            fontWeight = FontWeight.Medium
        )

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset { IntOffset(offsetPx.roundToInt(), 0) }
                .size(handleSize)
                .graphicsLayer {
                    scaleX = handleScale
                    scaleY = handleScale
                }
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(handleColor),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = armed,
                transitionSpec = {
                    (fadeIn(tween(140)) + scaleIn(tween(160), initialScale = 0.6f)) togetherWith
                        (fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.6f))
                },
                label = "handleIcon"
            ) { state ->
                when (state) {
                    1 -> Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = onHandle,
                        modifier = Modifier.size(30.dp)
                    )
                    -1 -> Icon(
                        painter = painterResource(R.drawable.ic_moon),
                        contentDescription = null,
                        tint = onSnoozeHandle,
                        modifier = Modifier.size(26.dp)
                    )
                    else -> Icon(
                        painter = painterResource(R.drawable.ic_alarm),
                        contentDescription = null,
                        tint = onHandle,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}
