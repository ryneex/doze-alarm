package com.dozealarm.domain

enum class WakeMode {
    FIXED_DURATION,
    SLEEP_CYCLES
}

data class AlarmSettings(
    val isMonitoringEnabled: Boolean = true,
    /** Minutes since midnight, e.g. 23 * 60 = 11:00 PM */
    val nightWindowStartMinute: Int = 23 * 60,
    /** Minutes since midnight, e.g. 4 * 60 = 4:00 AM */
    val nightWindowEndMinute: Int = 4 * 60,
    /** Minutes screen must stay off before assuming the user fell asleep */
    val inactivityMinutes: Int = 20,
    val wakeMode: WakeMode = WakeMode.FIXED_DURATION,
    /** Total sleep duration in minutes when wakeMode == FIXED_DURATION (default 7h 30m) */
    val fixedSleepMinutes: Int = 7 * 60 + 30,
    /** Number of 90-minute sleep cycles when wakeMode == SLEEP_CYCLES (default 5) */
    val sleepCycles: Int = 5,
    /** Extra buffer added in SLEEP_CYCLES mode for drifting off (default 15m) */
    val fallAsleepBufferMinutes: Int = 15,
    /** Optional safety cap: never schedule wake-up later than this time */
    val latestWakeCapEnabled: Boolean = false,
    /** Minutes since midnight, e.g. 9 * 60 = 9:00 AM */
    val latestWakeCapMinute: Int = 9 * 60
) {
    fun targetSleepMinutes(): Int = when (wakeMode) {
        WakeMode.FIXED_DURATION -> fixedSleepMinutes
        WakeMode.SLEEP_CYCLES -> sleepCycles * CYCLE_MINUTES + fallAsleepBufferMinutes
    }

    companion object {
        const val CYCLE_MINUTES = 90
    }
}

data class AlarmRuntimeState(
    val pendingScreenOffEpochMillis: Long? = null,
    val detectedSleepEpochMillis: Long? = null,
    val scheduledAlarmEpochMillis: Long? = null
)
