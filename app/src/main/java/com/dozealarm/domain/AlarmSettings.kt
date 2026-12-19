package com.dozealarm.domain

enum class WakeMode {
    FIXED_DURATION,
    SLEEP_CYCLES
}

enum class ScreenOnDetectionMode {
    /** Resets timer only on physical screen touches/holds/scrolls (great for Melolo 2x/rewind). */
    TOUCH_ONLY,
    /** Combines no-touch with orientation-agnostic low motion (ignores gentle breathing). */
    TOUCH_AND_MOTION
}

enum class AppThemeMode {
    SYSTEM,
    DARK,
    LIGHT,
    /** Material You wallpaper colors (Android 12+); follows the system dark/light setting. */
    DYNAMIC
}

data class AlarmSettings(
    val isMonitoringEnabled: Boolean = true,
    /** Minutes since midnight, e.g. 23 * 60 = 11:00 PM */
    val nightWindowStartMinute: Int = 23 * 60,
    /** Minutes since midnight, e.g. 4 * 60 = 4:00 AM */
    val nightWindowEndMinute: Int = 4 * 60,
    /** Minutes screen must stay off before assuming the user fell asleep */
    val inactivityMinutes: Int = 10,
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
    val latestWakeCapMinute: Int = 9 * 60,
    /** Detect falling asleep even when a video app keeps the screen awake */
    val screenOnDetectionEnabled: Boolean = true,
    val screenOnDetectionMode: ScreenOnDetectionMode = ScreenOnDetectionMode.TOUCH_ONLY,
    /** Minutes of screen-on inactivity before triggering sleep confirmation */
    val screenOnInactivityMinutes: Int = 20,
    /** Pause playing video/audio when screen-on sleep is confirmed */
    val autoPauseMedia: Boolean = true,
    /** Lock/turn off the screen via Accessibility Service when screen-on sleep is confirmed */
    val autoLockScreen: Boolean = true,
    /** Custom alarm ringtone URI string; null uses the system default alarm tone */
    val alarmSoundUri: String? = null,
    /** Human-readable name of the chosen alarm ringtone */
    val alarmSoundTitle: String = "System default",
    /** Gradually ramp alarm volume over 20 seconds instead of blasting immediately */
    val gentleFadeIn: Boolean = true,
    /** Vibrate while the alarm is ringing */
    val vibrateOnAlarm: Boolean = true,
    /** Snooze length in minutes (5, 10, or 15) */
    val snoozeMinutes: Int = 10,
    /** App theme preference: follow system, always dark, or always light */
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM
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
