package com.dozealarm.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dozealarm.alarm.AlarmActionReceiver
import com.dozealarm.data.SettingsRepository
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.ui.theme.DozeAlarmTheme
import java.time.ZonedDateTime
import kotlin.math.roundToInt

class AlarmRingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Prevent accidental back-button dismissal while half-asleep
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        // Always keep the screen brightly awake on top of the lock screen until dismissed/snoozed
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
        val sleptDurationText = detectedSleepMs?.let {
            val mins = ((System.currentTimeMillis() - it) / 60_000L).toInt().coerceAtLeast(1)
            "Slept ~${SleepWindowCalculator.formatDuration(mins)}"
        }

        val currentTime = SleepWindowCalculator.formatTime(ZonedDateTime.now())
        val repository = SettingsRepository(applicationContext)

        setContent {
            val settings by repository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AlarmSettings()
            )
            DozeAlarmTheme(themeMode = settings.themeMode) {
                val pulseTransition = rememberInfiniteTransition(label = "alarmHalo")
                val haloScale by pulseTransition.animateFloat(
                    initialValue = 0.88f,
                    targetValue = 1.12f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "haloScale"
                )
                val primaryColor = MaterialTheme.colorScheme.primary

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(230.dp)
                                    .graphicsLayer {
                                        scaleX = haloScale
                                        scaleY = haloScale
                                    }
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                primaryColor.copy(alpha = 0.28f),
                                                primaryColor.copy(alpha = 0.08f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (isTest) "TEST ALARM" else "DOZEALARM",
                                    style = MaterialTheme.typography.labelLarge,
                                    letterSpacing = 2.sp,
                                    color = primaryColor
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = currentTime,
                                    style = TextStyle(
                                        fontSize = 62.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = when {
                                        isTest -> "Testing sound & lock-screen wakeup"
                                        sleptDurationText != null -> "Time to wake up · $sleptDurationText"
                                        else -> "Time to wake up"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(52.dp))

                        SlideToDismissBar(
                            onDismissed = {
                                sendBroadcast(
                                    Intent(this@AlarmRingActivity, AlarmActionReceiver::class.java).apply {
                                        action = AlarmActionReceiver.ACTION_DISMISS_RINGING
                                    }
                                )
                                finish()
                            }
                        )

                        if (!isTest) {
                            Spacer(modifier = Modifier.height(18.dp))
                            OutlinedButton(
                                onClick = {
                                    sendBroadcast(
                                        Intent(this@AlarmRingActivity, AlarmActionReceiver::class.java).apply {
                                            action = AlarmActionReceiver.ACTION_SNOOZE_RINGING
                                        }
                                    )
                                    finish()
                                },
                                shape = RoundedCornerShape(32.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                            ) {
                                Text("Snooze $snoozeMinutes min", fontSize = 16.sp)
                            }
                        }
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

@Composable
private fun SlideToDismissBar(
    onDismissed: () -> Unit
) {
    val thumbSize = 56.dp
    val trackPadding = 4.dp
    val density = LocalDensity.current

    Surface(
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(trackPadding),
            contentAlignment = Alignment.CenterStart
        ) {
            val maxDragPx = with(density) { (maxWidth - thumbSize).toPx().coerceAtLeast(1f) }
            var dragOffsetPx by remember { mutableFloatStateOf(0f) }
            val progress = (dragOffsetPx / maxDragPx).coerceIn(0f, 1f)

            Text(
                text = "Slide to dismiss  >>>",
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer { alpha = (1f - progress * 1.4f).coerceIn(0f, 1f) },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Box(
                modifier = Modifier
                    .offset { IntOffset(dragOffsetPx.roundToInt(), 0) }
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta ->
                            dragOffsetPx = (dragOffsetPx + delta).coerceIn(0f, maxDragPx)
                        },
                        onDragStopped = {
                            if (dragOffsetPx >= maxDragPx * 0.80f) {
                                onDismissed()
                            } else {
                                dragOffsetPx = 0f
                            }
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "✕",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}
