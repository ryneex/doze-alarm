package com.dozealarm.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SleepHistoryTest {

    private val min = 60_000L
    private val hour = 60 * min

    @Test
    fun serializeThenParse_roundTrips() {
        val history = listOf(
            SleepNight(1_000, 2_000, 3_000, 2),
            SleepNight(4_000, 5_000, null, 0)
        )
        assertEquals(history, SleepHistory.parse(SleepHistory.serialize(history)))
    }

    @Test
    fun parse_skipsMalformedEntriesAndHandlesEmpty() {
        assertEquals(emptyList<SleepNight>(), SleepHistory.parse(null))
        assertEquals(emptyList<SleepNight>(), SleepHistory.parse(""))
        val parsed = SleepHistory.parse("garbage;1,2,-,0;1,2,x,0;5,6")
        assertEquals(listOf(SleepNight(1, 2, null, 0)), parsed)
    }

    @Test
    fun recordScheduled_capsAtSevenNights() {
        var history = emptyList<SleepNight>()
        repeat(10) { i ->
            history = SleepHistory.recordScheduled(history, i * 100L, i * 100L + 50)
            history = SleepHistory.recordDismissed(history, i * 100L + 60)
        }
        assertEquals(SleepHistory.MAX_NIGHTS, history.size)
        assertEquals(300L, history.first().sleepMs)
        assertEquals(900L, history.last().sleepMs)
    }

    @Test
    fun recordScheduled_replacesUnfinishedEntry() {
        var history = SleepHistory.recordScheduled(emptyList(), 100, 200)
        history = SleepHistory.recordScheduled(history, 300, 400)
        assertEquals(listOf(SleepNight(300, 400)), history)
    }

    @Test
    fun recordScheduled_keepsFinishedEntry() {
        var history = SleepHistory.recordScheduled(emptyList(), 100, 200)
        history = SleepHistory.recordDismissed(history, 250)
        history = SleepHistory.recordScheduled(history, 300, 400)
        assertEquals(2, history.size)
    }

    @Test
    fun snoozeThenDismiss_countsSnoozesAndKeepsOriginalSleep() {
        var history = SleepHistory.recordScheduled(emptyList(), 0, 7 * hour)
        history = SleepHistory.recordSnooze(history)
        history = SleepHistory.recordSnooze(history)
        history = SleepHistory.recordDismissed(history, 7 * hour + 20 * min)

        val night = history.single()
        assertEquals(2, night.snoozes)
        assertEquals(0L, night.sleepMs)
        assertEquals(7 * 60 + 20, night.sleptMinutes)
    }

    @Test
    fun dismissWellBeforeAlarm_isTreatedAsTestAndIgnored() {
        var history = SleepHistory.recordScheduled(emptyList(), 0, 7 * hour)
        history = SleepHistory.recordDismissed(history, 1 * hour)
        assertNull(history.single().dismissedMs)
    }

    @Test
    fun snoozeAndDismiss_noOpWithoutOpenEntry() {
        assertEquals(emptyList<SleepNight>(), SleepHistory.recordSnooze(emptyList()))
        assertEquals(emptyList<SleepNight>(), SleepHistory.recordDismissed(emptyList(), 1))
        val finished = listOf(SleepNight(0, 10, 12, 0))
        assertEquals(finished, SleepHistory.recordSnooze(finished))
        assertEquals(finished, SleepHistory.recordDismissed(finished, 99))
    }

    @Test
    fun lastNight_onlyWithinEighteenHours() {
        val history = listOf(SleepNight(0, 10, 20, 1))
        assertEquals(history.single(), SleepHistory.lastNight(history, 20 + 17 * hour))
        assertNull(SleepHistory.lastNight(history, 20 + 19 * hour))
        assertNull(SleepHistory.lastNight(listOf(SleepNight(0, 10)), 50))
    }
}
