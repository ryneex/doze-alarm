package com.dozealarm.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dozealarm.alarm.AlarmActionReceiver
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.ui.theme.DozeAlarmTheme
import java.time.ZonedDateTime

class AlarmRingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Prevent accidental back-button dismissal while half-asleep
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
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

        setContent {
            DozeAlarmTheme {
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
                        Text(
                            text = if (isTest) "TEST ALARM" else "DOZEALARM",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = currentTime,
                            fontSize = 60.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when {
                                isTest -> "Testing your alarm sound & lock screen"
                                sleptDurationText != null -> "Time to wake up · $sleptDurationText"
                                else -> "Time to wake up"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(56.dp))
                        Button(
                            onClick = {
                                sendBroadcast(
                                    Intent(this@AlarmRingActivity, AlarmActionReceiver::class.java).apply {
                                        action = AlarmActionReceiver.ACTION_DISMISS_RINGING
                                    }
                                )
                                finish()
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                        ) {
                            Text("Dismiss", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (!isTest) {
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedButton(
                                onClick = {
                                    sendBroadcast(
                                        Intent(this@AlarmRingActivity, AlarmActionReceiver::class.java).apply {
                                            action = AlarmActionReceiver.ACTION_SNOOZE_RINGING
                                        }
                                    )
                                    finish()
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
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
