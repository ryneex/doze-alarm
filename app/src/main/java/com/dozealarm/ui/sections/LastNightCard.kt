package com.dozealarm.ui.sections

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dozealarm.domain.SleepHistory
import com.dozealarm.domain.SleepNight
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.ui.components.SectionCard
import com.dozealarm.ui.components.rememberMinuteTicker
import java.time.Instant
import java.time.ZoneId

/**
 * Summary of the most recent finished night (shown for 18 h after the alarm was dismissed)
 * plus a small bar chart of the last nights' sleep duration.
 */
@Composable
fun LastNightCard(history: List<SleepNight>) {
    val nowMs by rememberMinuteTicker()
    val night = SleepHistory.lastNight(history, nowMs) ?: return
    val zone = ZoneId.systemDefault()
    val fellAsleep = SleepWindowCalculator.formatTime(Instant.ofEpochMilli(night.sleepMs).atZone(zone))
    val woke = SleepWindowCalculator.formatTime(Instant.ofEpochMilli(night.dismissedMs!!).atZone(zone))
    val slept = SleepWindowCalculator.formatDuration(night.sleptMinutes ?: 0)
    val snoozeText = when (night.snoozes) {
        0 -> "no snooze"
        1 -> "1 snooze"
        else -> "${night.snoozes} snoozes"
    }

    SectionCard(
        title = "Last night",
        accentColor = MaterialTheme.colorScheme.secondary
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = slept,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Fell asleep $fellAsleep · Woke $woke",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = snoozeText.replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SleepBars(history = history)
        }
    }
}

@Composable
private fun SleepBars(history: List<SleepNight>) {
    val finished = history.filter { it.dismissedMs != null }
    if (finished.size < 2) return

    val minutes = finished.map { it.sleptMinutes ?: 0 }
    val scaleMax = maxOf(600, minutes.max()).toFloat()
    val barColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
    val lastColor = MaterialTheme.colorScheme.secondary

    Canvas(
        modifier = Modifier
            .height(44.dp)
            .fillMaxWidth(0.4f)
            .semantics {
                contentDescription = "Sleep per night, last ${minutes.size} nights: " +
                    minutes.joinToString { SleepWindowCalculator.formatDuration(it) }
            }
    ) {
        val gap = 4.dp.toPx()
        val barWidth = (size.width - gap * (SleepHistory.MAX_NIGHTS - 1)) / SleepHistory.MAX_NIGHTS
        // Right-align so the newest night is always the right-most bar.
        val offsetSlots = SleepHistory.MAX_NIGHTS - minutes.size
        minutes.forEachIndexed { i, m ->
            val h = (size.height * (m / scaleMax)).coerceIn(4.dp.toPx(), size.height)
            drawRoundRect(
                color = if (i == minutes.lastIndex) lastColor else barColor,
                topLeft = Offset((offsetSlots + i) * (barWidth + gap), size.height - h),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
        }
    }
}
