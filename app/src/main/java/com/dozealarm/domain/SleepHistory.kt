package com.dozealarm.domain

/**
 * One detected night of sleep.
 *
 * @property sleepMs when sleep was first detected (never changes on snooze / extend)
 * @property alarmMs the wake-up time that was first scheduled
 * @property dismissedMs when the user dismissed the ringing alarm; null while still pending
 * @property snoozes how many times the alarm was snoozed before it was dismissed
 */
data class SleepNight(
    val sleepMs: Long,
    val alarmMs: Long,
    val dismissedMs: Long? = null,
    val snoozes: Int = 0
) {
    /** Minutes between falling asleep and dismissing the alarm, or null if not finished yet. */
    val sleptMinutes: Int?
        get() = dismissedMs?.let { ((it - sleepMs) / 60_000L).toInt().coerceAtLeast(0) }
}

/**
 * Pure helpers for the rolling "last nights" history. The list is oldest -> newest and
 * capped at [MAX_NIGHTS]. Stored as `sleep,alarm,dismissed|-,snoozes` entries joined by `;`
 * (plain text on purpose: no JSON dependency, trivially unit-testable).
 */
object SleepHistory {
    const val MAX_NIGHTS = 7

    /** Dismissals earlier than this before the alarm time are treated as test alarms. */
    private const val EARLY_DISMISS_TOLERANCE_MS = 2L * 60_000L
    private const val LAST_NIGHT_MAX_AGE_MS = 18L * 60L * 60_000L

    /**
     * A new sleep was detected and an alarm scheduled. An unfinished previous entry
     * (alarm cancelled / user woke up) is replaced rather than kept.
     */
    fun recordScheduled(history: List<SleepNight>, sleepMs: Long, alarmMs: Long): List<SleepNight> {
        val base = if (history.lastOrNull()?.dismissedMs == null) history.dropLast(1) else history
        return (base + SleepNight(sleepMs, alarmMs)).takeLast(MAX_NIGHTS)
    }

    fun recordSnooze(history: List<SleepNight>): List<SleepNight> {
        val last = history.lastOrNull() ?: return history
        if (last.dismissedMs != null) return history
        return history.dropLast(1) + last.copy(snoozes = last.snoozes + 1)
    }

    fun recordDismissed(history: List<SleepNight>, nowMs: Long): List<SleepNight> {
        val last = history.lastOrNull() ?: return history
        if (last.dismissedMs != null) return history
        // Ignore dismissals of the 5 s test alarm while a real alarm is still pending.
        if (nowMs < last.alarmMs - EARLY_DISMISS_TOLERANCE_MS) return history
        return history.dropLast(1) + last.copy(dismissedMs = nowMs)
    }

    /** Most recent finished night that ended within the last 18 hours, or null. */
    fun lastNight(history: List<SleepNight>, nowMs: Long): SleepNight? =
        history.lastOrNull { it.dismissedMs != null }
            ?.takeIf { nowMs - it.dismissedMs!! in 0..LAST_NIGHT_MAX_AGE_MS }

    fun serialize(history: List<SleepNight>): String =
        history.joinToString(";") { "${it.sleepMs},${it.alarmMs},${it.dismissedMs ?: "-"},${it.snoozes}" }

    fun parse(raw: String?): List<SleepNight> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(';').mapNotNull { entry ->
            runCatching {
                val p = entry.split(',')
                SleepNight(
                    sleepMs = p[0].toLong(),
                    alarmMs = p[1].toLong(),
                    dismissedMs = p[2].takeIf { it != "-" }?.toLong(),
                    snoozes = p[3].toInt()
                )
            }.getOrNull()
        }.takeLast(MAX_NIGHTS)
    }
}
