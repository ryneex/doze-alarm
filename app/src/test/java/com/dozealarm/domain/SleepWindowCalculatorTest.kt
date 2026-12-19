package com.dozealarm.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class SleepWindowCalculatorTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    @Test
    fun overnightWindow_matchesBeforeAndAfterMidnight() {
        val start = 23 * 60 // 11:00 PM
        val end = 4 * 60    // 4:00 AM

        assertTrue(SleepWindowCalculator.isWithinNightWindow(LocalTime.of(23, 0), start, end))
        assertTrue(SleepWindowCalculator.isWithinNightWindow(LocalTime.of(23, 45), start, end))
        assertTrue(SleepWindowCalculator.isWithinNightWindow(LocalTime.of(0, 0), start, end))
        assertTrue(SleepWindowCalculator.isWithinNightWindow(LocalTime.of(2, 15), start, end))
        assertTrue(SleepWindowCalculator.isWithinNightWindow(LocalTime.of(4, 0), start, end))

        assertFalse(SleepWindowCalculator.isWithinNightWindow(LocalTime.of(4, 1), start, end))
        assertFalse(SleepWindowCalculator.isWithinNightWindow(LocalTime.of(14, 0), start, end))
        assertFalse(SleepWindowCalculator.isWithinNightWindow(LocalTime.of(22, 59), start, end))
    }

    @Test
    fun sameDayWindow_matchesOnlyInsideRange() {
        val start = 1 * 60 // 1:00 AM
        val end = 5 * 60   // 5:00 AM

        assertTrue(SleepWindowCalculator.isWithinNightWindow(LocalTime.of(1, 0), start, end))
        assertTrue(SleepWindowCalculator.isWithinNightWindow(LocalTime.of(3, 30), start, end))
        assertFalse(SleepWindowCalculator.isWithinNightWindow(LocalTime.of(0, 59), start, end))
        assertFalse(SleepWindowCalculator.isWithinNightWindow(LocalTime.of(5, 1), start, end))
    }

    @Test
    fun calculateWakeUp_fixedDuration() {
        val sleepAt = ZonedDateTime.of(2026, 12, 19, 1, 10, 0, 0, zone)
        val settings = AlarmSettings(
            wakeMode = WakeMode.FIXED_DURATION,
            fixedSleepMinutes = 7 * 60 + 30
        )

        val wake = SleepWindowCalculator.calculateWakeUpTime(sleepAt, settings)
        assertEquals(ZonedDateTime.of(2026, 12, 19, 8, 40, 0, 0, zone), wake)
    }

    @Test
    fun calculateWakeUp_sleepCyclesWithBuffer() {
        val sleepAt = ZonedDateTime.of(2026, 12, 18, 23, 30, 0, 0, zone)
        val settings = AlarmSettings(
            wakeMode = WakeMode.SLEEP_CYCLES,
            sleepCycles = 5,            // 450 min = 7h 30m
            fallAsleepBufferMinutes = 15 // +15 min = 7h 45m
        )

        val wake = SleepWindowCalculator.calculateWakeUpTime(sleepAt, settings)
        assertEquals(ZonedDateTime.of(2026, 12, 19, 7, 15, 0, 0, zone), wake)
    }

    @Test
    fun calculateWakeUp_clampsToLatestWakeCap() {
        val sleepAt = ZonedDateTime.of(2026, 12, 19, 2, 30, 0, 0, zone)
        val settings = AlarmSettings(
            wakeMode = WakeMode.FIXED_DURATION,
            fixedSleepMinutes = 8 * 60, // raw wake = 10:30 AM
            latestWakeCapEnabled = true,
            latestWakeCapMinute = 9 * 60 // cap = 9:00 AM
        )

        val wake = SleepWindowCalculator.calculateWakeUpTime(sleepAt, settings)
        assertEquals(ZonedDateTime.of(2026, 12, 19, 9, 0, 0, 0, zone), wake)
    }

    @Test
    fun calculateWakeUp_doesNotClampWhenBeforeCap() {
        val sleepAt = ZonedDateTime.of(2026, 12, 18, 23, 0, 0, 0, zone)
        val settings = AlarmSettings(
            wakeMode = WakeMode.FIXED_DURATION,
            fixedSleepMinutes = 7 * 60 + 30, // raw wake = 6:30 AM
            latestWakeCapEnabled = true,
            latestWakeCapMinute = 9 * 60     // cap = 9:00 AM
        )

        val wake = SleepWindowCalculator.calculateWakeUpTime(sleepAt, settings)
        assertEquals(ZonedDateTime.of(2026, 12, 19, 6, 30, 0, 0, zone), wake)
    }

    @Test
    fun formatTime_respects24HourFlag() {
        val t = ZonedDateTime.of(2026, 12, 19, 21, 5, 0, 0, zone)
        assertEquals("21:05", SleepWindowCalculator.formatTime(t, is24Hour = true))
        assertEquals("00:30", SleepWindowCalculator.formatMinutesOfDay(30, is24Hour = true))
        assertTrue(SleepWindowCalculator.formatTime(t, is24Hour = false).startsWith("9:05"))
    }

    @Test
    fun wakeRange_outsideWindow_usesNextWindowStartAndEnd() {
        // 2:00 PM, window 11 PM -> 4 AM, fixed 7h30
        val now = ZonedDateTime.of(2026, 12, 19, 14, 0, 0, 0, zone)
        val settings = AlarmSettings(
            nightWindowStartMinute = 23 * 60,
            nightWindowEndMinute = 4 * 60,
            fixedSleepMinutes = 7 * 60 + 30
        )

        val (earliest, latest) = SleepWindowCalculator.wakeRangeForNextWindow(now, settings)!!
        assertEquals(ZonedDateTime.of(2026, 12, 20, 6, 30, 0, 0, zone), earliest)
        assertEquals(ZonedDateTime.of(2026, 12, 20, 11, 30, 0, 0, zone), latest)
    }

    @Test
    fun wakeRange_insideWindow_startsFromNow() {
        val now = ZonedDateTime.of(2026, 12, 20, 1, 0, 0, 0, zone)
        val settings = AlarmSettings(
            nightWindowStartMinute = 23 * 60,
            nightWindowEndMinute = 4 * 60,
            fixedSleepMinutes = 6 * 60
        )

        val (earliest, latest) = SleepWindowCalculator.wakeRangeForNextWindow(now, settings)!!
        assertEquals(ZonedDateTime.of(2026, 12, 20, 7, 0, 0, 0, zone), earliest)
        assertEquals(ZonedDateTime.of(2026, 12, 20, 10, 0, 0, 0, zone), latest)
    }

    @Test
    fun wakeRange_respectsLatestWakeCap() {
        val now = ZonedDateTime.of(2026, 12, 19, 14, 0, 0, 0, zone)
        val settings = AlarmSettings(
            nightWindowStartMinute = 23 * 60,
            nightWindowEndMinute = 4 * 60,
            fixedSleepMinutes = 7 * 60 + 30,
            latestWakeCapEnabled = true,
            latestWakeCapMinute = 9 * 60
        )

        val (earliest, latest) = SleepWindowCalculator.wakeRangeForNextWindow(now, settings)!!
        assertEquals(ZonedDateTime.of(2026, 12, 20, 6, 30, 0, 0, zone), earliest)
        assertEquals(ZonedDateTime.of(2026, 12, 20, 9, 0, 0, 0, zone), latest)
    }

    @Test
    fun wakeRange_allDayWindow_returnsNull() {
        val now = ZonedDateTime.of(2026, 12, 19, 14, 0, 0, 0, zone)
        val settings = AlarmSettings(nightWindowStartMinute = 0, nightWindowEndMinute = 0)
        assertEquals(null, SleepWindowCalculator.wakeRangeForNextWindow(now, settings))
    }

    @Test
    fun wakeMinuteOfDay_wrapsPastMidnightAndRespectsCap() {
        val settings = AlarmSettings(fixedSleepMinutes = 7 * 60 + 30)
        // Asleep at 11:00 PM -> 6:30 AM
        assertEquals(6 * 60 + 30, SleepWindowCalculator.wakeMinuteOfDayForSleepAt(23 * 60, settings))

        val capped = settings.copy(latestWakeCapEnabled = true, latestWakeCapMinute = 5 * 60)
        assertEquals(5 * 60, SleepWindowCalculator.wakeMinuteOfDayForSleepAt(23 * 60, capped))
    }
}
