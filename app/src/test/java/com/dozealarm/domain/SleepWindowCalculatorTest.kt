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
}
