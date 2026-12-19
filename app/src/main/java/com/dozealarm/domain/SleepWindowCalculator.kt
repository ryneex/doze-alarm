package com.dozealarm.domain

import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object SleepWindowCalculator {

    private val time12Formatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val time24Formatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

    /**
     * Supplies the system 12/24-hour preference. Installed by the Android layer
     * (see DozeAlarmApp) so this object stays free of Android dependencies and unit-testable.
     */
    @Volatile
    var hourFormatProvider: () -> Boolean = { false }

    fun is24Hour(): Boolean = hourFormatProvider()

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

    fun formatMinutesOfDay(minutesSinceMidnight: Int, is24Hour: Boolean = is24Hour()): String {
        return minutesToLocalTime(minutesSinceMidnight).format(formatterFor(is24Hour))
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

    fun formatTime(zonedDateTime: ZonedDateTime, is24Hour: Boolean = is24Hour()): String {
        return zonedDateTime.format(formatterFor(is24Hour))
    }

    private fun formatterFor(is24Hour: Boolean) = if (is24Hour) time24Formatter else time12Formatter

    /**
     * Next moment at or after [from] when the clock reads [minuteOfDay].
     */
    private fun nextOccurrence(from: ZonedDateTime, minuteOfDay: Int): ZonedDateTime {
        val t = minutesToLocalTime(minuteOfDay)
        val candidate = from.withHour(t.hour).withMinute(t.minute).withSecond(0).withNano(0)
        return if (candidate.isBefore(from)) candidate.plusDays(1) else candidate
    }

    /**
     * The earliest moment the user could plausibly fall asleep for the current/upcoming night
     * window: [now] when already inside the window, otherwise the next window start.
     */
    fun earliestSleepMoment(now: ZonedDateTime, settings: AlarmSettings): ZonedDateTime {
        val inside = isWithinNightWindow(
            now.toLocalTime(),
            settings.nightWindowStartMinute,
            settings.nightWindowEndMinute
        )
        return if (inside) now else nextOccurrence(now, settings.nightWindowStartMinute)
    }

    /**
     * The range of possible wake-up times for the upcoming (or current) night window:
     * falling asleep at the earliest moment (now if already inside the window, otherwise
     * the window start) versus the latest moment (the window end).
     *
     * Returns null when the window covers the whole day (start == end).
     */
    fun wakeRangeForNextWindow(
        now: ZonedDateTime,
        settings: AlarmSettings
    ): Pair<ZonedDateTime, ZonedDateTime>? {
        if (settings.nightWindowStartMinute == settings.nightWindowEndMinute) return null
        val earliestSleep = earliestSleepMoment(now, settings)
        val latestSleep = nextOccurrence(earliestSleep, settings.nightWindowEndMinute)
        return calculateWakeUpTime(earliestSleep, settings) to calculateWakeUpTime(latestSleep, settings)
    }

    /**
     * Minute-of-day of the wake-up time if the user falls asleep at [sleepMinuteOfDay].
     * Uses a fixed UTC reference day so DST never skews the result.
     */
    fun wakeMinuteOfDayForSleepAt(sleepMinuteOfDay: Int, settings: AlarmSettings): Int {
        val sleepAt = ZonedDateTime.of(2001, 1, 1, 0, 0, 0, 0, java.time.ZoneOffset.UTC)
            .plusMinutes(((sleepMinuteOfDay % 1440) + 1440L) % 1440L)
        val wake = calculateWakeUpTime(sleepAt, settings)
        return wake.hour * 60 + wake.minute
    }
}
