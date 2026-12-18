package com.dozealarm.domain

import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object SleepWindowCalculator {

    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    /**
     * Returns true if [time] falls within [startMinute, endMinute].
     * Correctly handles overnight windows that cross midnight (e.g. 23:00 -> 04:00)
     * as well as same-day windows (e.g. 00:00 -> 05:00).
     */
    fun isWithinNightWindow(
        time: LocalTime,
        startMinute: Int,
        endMinute: Int
    ): Boolean {
        val currentMinute = time.hour * 60 + time.minute
        return if (startMinute == endMinute) {
            true
        } else if (startMinute < endMinute) {
            currentMinute in startMinute..endMinute
        } else {
            // Crosses midnight (e.g. 23:00 -> 04:00)
            currentMinute >= startMinute || currentMinute <= endMinute
        }
    }

    /**
     * Computes the wake-up alarm timestamp from [detectedSleepAt] (typically the timestamp
     * when the screen turned off and stayed off) using [settings].
     *
     * If [AlarmSettings.latestWakeCapEnabled] is true, clamps the wake time so it does
     * not exceed the next occurrence of [AlarmSettings.latestWakeCapMinute] after
     * [detectedSleepAt], while ensuring the result is at least [minAlarmTime].
     */
    fun calculateWakeUpTime(
        detectedSleepAt: ZonedDateTime,
        settings: AlarmSettings,
        minAlarmTime: ZonedDateTime = detectedSleepAt.plusMinutes(1)
    ): ZonedDateTime {
        val rawWake = detectedSleepAt.plusMinutes(settings.targetSleepMinutes().toLong())

        val cappedWake = if (settings.latestWakeCapEnabled) {
            val capTime = minutesToLocalTime(settings.latestWakeCapMinute)
            var candidateCap = detectedSleepAt
                .withHour(capTime.hour)
                .withMinute(capTime.minute)
                .withSecond(0)
                .withNano(0)
            if (!candidateCap.isAfter(detectedSleepAt)) {
                candidateCap = candidateCap.plusDays(1)
            }
            if (rawWake.isAfter(candidateCap)) candidateCap else rawWake
        } else {
            rawWake
        }

        return if (cappedWake.isBefore(minAlarmTime)) minAlarmTime else cappedWake
    }

    fun minutesToLocalTime(minutesSinceMidnight: Int): LocalTime {
        val normalized = ((minutesSinceMidnight % (24 * 60)) + 24 * 60) % (24 * 60)
        return LocalTime.of(normalized / 60, normalized % 60)
    }

    fun formatMinutesOfDay(minutesSinceMidnight: Int): String {
        return minutesToLocalTime(minutesSinceMidnight).format(timeFormatter)
    }

    fun formatDuration(totalMinutes: Int): String {
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours == 0 -> "${mins}m"
            mins == 0 -> "${hours}h"
            else -> "${hours}h ${mins}m"
        }
    }

    fun formatTime(zonedDateTime: ZonedDateTime): String {
        return zonedDateTime.format(timeFormatter)
    }
}
