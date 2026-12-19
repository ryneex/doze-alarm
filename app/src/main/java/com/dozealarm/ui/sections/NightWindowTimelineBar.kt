package com.dozealarm.ui.sections

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.ui.components.rememberMinuteTicker
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MINUTES_PER_DAY = 1440
private const val SNAP_MINUTES = 15

private enum class Handle { START, END }

/**
 * 24 h timeline of the night window.
 *
 * - drag the round handles to move the window start/end (snaps to 15 min, committed on release),
 * - the primary tick marks the earliest projected wake-up ([wakeMinute]),
 * - the dashed tick marks the latest wake-up cap ([capMinute]) when enabled.
 */
@Composable
fun NightWindowTimelineBar(
    startMinute: Int,
    endMinute: Int,
    wakeMinute: Int? = null,
    capMinute: Int? = null,
    onWindowChange: ((start: Int, end: Int) -> Unit)? = null
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val windowColor = MaterialTheme.colorScheme.secondary
    val nowDotColor = MaterialTheme.colorScheme.onSurfaceVariant
    val wakeColor = MaterialTheme.colorScheme.tertiary
    val capColor = MaterialTheme.colorScheme.onSurfaceVariant
    val ringColor = MaterialTheme.colorScheme.surface
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    val nowMs by rememberMinuteTicker()
    val now = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault()).toLocalTime()
    val nowFraction = (now.hour * 60 + now.minute) / MINUTES_PER_DAY.toFloat()

    // Live values while dragging; null when idle (then the persisted values are used).
    var liveStart by remember { mutableStateOf<Int?>(null) }
    var liveEnd by remember { mutableStateOf<Int?>(null) }
    val shownStart = liveStart ?: startMinute
    val shownEnd = liveEnd ?: endMinute

    val latestStart by rememberUpdatedState(startMinute)
    val latestEnd by rememberUpdatedState(endMinute)
    val latestCallback by rememberUpdatedState(onWindowChange)

    val is24h = SleepWindowCalculator.is24Hour()
    val description = "Night window ${SleepWindowCalculator.formatMinutesOfDay(shownStart)} to " +
        SleepWindowCalculator.formatMinutesOfDay(shownEnd) +
        ", now ${SleepWindowCalculator.formatMinutesOfDay(now.hour * 60 + now.minute)}"

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .semantics { contentDescription = description }
                .pointerInput(onWindowChange != null) {
                    if (latestCallback == null) return@pointerInput
                    var active: Handle? = null
                    val grabRadius = 28.dp.toPx()

                    fun minuteAt(x: Float): Int {
                        val raw = (x / size.width).coerceIn(0f, 1f) * MINUTES_PER_DAY
                        return ((raw / SNAP_MINUTES).roundToInt() * SNAP_MINUTES) % MINUTES_PER_DAY
                    }

                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val sx = size.width * (latestStart.toFloat() / MINUTES_PER_DAY)
                            val ex = size.width * (latestEnd.toFloat() / MINUTES_PER_DAY)
                            val ds = abs(offset.x - sx)
                            val de = abs(offset.x - ex)
                            active = when {
                                ds <= de && ds <= grabRadius -> Handle.START
                                de < ds && de <= grabRadius -> Handle.END
                                else -> null
                            }
                            liveStart = null
                            liveEnd = null
                        },
                        onHorizontalDrag = { change, _ ->
                            val handle = active ?: return@detectHorizontalDragGestures
                            change.consume()
                            val minute = minuteAt(change.position.x)
                            val otherMinute = if (handle == Handle.START) {
                                liveEnd ?: latestEnd
                            } else {
                                liveStart ?: latestStart
                            }
                            // A zero-length window would mean "always on"; ignore that position.
                            if (minute != otherMinute) {
                                if (handle == Handle.START) liveStart = minute else liveEnd = minute
                            }
                        },
                        onDragEnd = {
                            val s = liveStart ?: latestStart
                            val e = liveEnd ?: latestEnd
                            if (active != null && (s != latestStart || e != latestEnd)) {
                                latestCallback?.invoke(s, e)
                            }
                            active = null
                            liveStart = null
                            liveEnd = null
                        },
                        onDragCancel = {
                            active = null
                            liveStart = null
                            liveEnd = null
                        }
                    )
                }
        ) {
            val barHeight = 6.dp.toPx()
            val barCenterY = 32.dp.toPx()
            val barTop = barCenterY - barHeight / 2f
            val radius = CornerRadius(barHeight / 2f, barHeight / 2f)
            val startFraction = shownStart.coerceIn(0, MINUTES_PER_DAY) / MINUTES_PER_DAY.toFloat()
            val endFraction = shownEnd.coerceIn(0, MINUTES_PER_DAY) / MINUTES_PER_DAY.toFloat()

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
                val left1 = size.width * startFraction
                drawRoundRect(
                    color = windowColor,
                    topLeft = Offset(left1, barTop),
                    size = Size((size.width - left1).coerceAtLeast(barHeight), barHeight),
                    cornerRadius = radius
                )
                if (endFraction > 0f) {
                    drawRoundRect(
                        color = windowColor,
                        topLeft = Offset(0f, barTop),
                        size = Size((size.width * endFraction).coerceAtLeast(barHeight), barHeight),
                        cornerRadius = radius
                    )
                }
            }

            // Latest wake-up cap: dashed tick
            if (capMinute != null) {
                val x = size.width * (capMinute.coerceIn(0, MINUTES_PER_DAY) / MINUTES_PER_DAY.toFloat())
                drawLine(
                    color = capColor,
                    start = Offset(x, barCenterY - 11.dp.toPx()),
                    end = Offset(x, barCenterY + 11.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                )
            }

            // Earliest projected wake-up: solid tick
            if (wakeMinute != null) {
                val x = size.width * (wakeMinute.coerceIn(0, MINUTES_PER_DAY) / MINUTES_PER_DAY.toFloat())
                drawLine(
                    color = wakeColor,
                    start = Offset(x, barCenterY - 11.dp.toPx()),
                    end = Offset(x, barCenterY + 11.dp.toPx()),
                    strokeWidth = 3.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }

            // Current time marker dot
            val dotX = (size.width * nowFraction).coerceIn(5.dp.toPx(), size.width - 5.dp.toPx())
            drawCircle(
                color = nowDotColor,
                radius = 3.5.dp.toPx(),
                center = Offset(dotX, barCenterY + 15.dp.toPx())
            )

            // Drag handles
            if (onWindowChange != null) {
                listOf(startFraction, endFraction).forEach { f ->
                    val cx = (size.width * f).coerceIn(9.dp.toPx(), size.width - 9.dp.toPx())
                    drawCircle(color = ringColor, radius = 10.dp.toPx(), center = Offset(cx, barCenterY))
                    drawCircle(color = windowColor, radius = 8.dp.toPx(), center = Offset(cx, barCenterY))
                }
            }

            // Start / end labels above the bar
            val startLabel = textMeasurer.measure(SleepWindowCalculator.formatMinutesOfDay(shownStart), labelStyle)
            val endLabel = textMeasurer.measure(SleepWindowCalculator.formatMinutesOfDay(shownEnd), labelStyle)
            val sx = size.width * startFraction
            val ex = size.width * endFraction
            val startLeft = (sx - startLabel.size.width / 2f).coerceIn(0f, size.width - startLabel.size.width)
            val endLeft = (ex - endLabel.size.width / 2f).coerceIn(0f, size.width - endLabel.size.width)
            drawText(startLabel, topLeft = Offset(startLeft, 0f))
            val overlap = endLeft < startLeft + startLabel.size.width + 6.dp.toPx() &&
                startLeft < endLeft + endLabel.size.width + 6.dp.toPx()
            if (!overlap) drawText(endLabel, topLeft = Offset(endLeft, 0f))
        }

        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val ticks = if (is24h) {
                listOf("00", "06", "12", "18", "24")
            } else {
                listOf("12a", "6a", "12p", "6p", "12a")
            }
            ticks.forEach { tick ->
                Text(
                    text = tick,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
            }
        }

        run {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendItem(
                    color = nowDotColor,
                    text = "Now ${SleepWindowCalculator.formatMinutesOfDay(now.hour * 60 + now.minute)}",
                    dot = true
                )
                if (wakeMinute != null) {
                    LegendItem(
                        color = wakeColor,
                        text = "Earliest wake-up ${SleepWindowCalculator.formatMinutesOfDay(wakeMinute)}"
                    )
                }
                if (capMinute != null) {
                    LegendItem(
                        color = capColor,
                        text = "Cap ${SleepWindowCalculator.formatMinutesOfDay(capMinute)}"
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, text: String, dot: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(width = if (dot) 8.dp else 3.dp, height = if (dot) 8.dp else 10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
