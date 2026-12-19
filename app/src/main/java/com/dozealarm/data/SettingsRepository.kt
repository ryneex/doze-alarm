package com.dozealarm.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dozealarm.domain.AlarmRuntimeState
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.AppThemeMode
import com.dozealarm.domain.SleepHistory
import com.dozealarm.domain.SleepNight
import com.dozealarm.domain.ScreenOnDetectionMode
import com.dozealarm.domain.WakeMode
import com.dozealarm.service.MonitorTileService
import com.dozealarm.widget.DozeWidgetProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "doze_alarm_prefs")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val MONITORING_ENABLED = booleanPreferencesKey("monitoring_enabled")
        val NIGHT_START_MINUTE = intPreferencesKey("night_start_minute")
        val NIGHT_END_MINUTE = intPreferencesKey("night_end_minute")
        val INACTIVITY_MINUTES = intPreferencesKey("inactivity_minutes")
        val WAKE_MODE = stringPreferencesKey("wake_mode")
        val FIXED_SLEEP_MINUTES = intPreferencesKey("fixed_sleep_minutes")
        val SLEEP_CYCLES = intPreferencesKey("sleep_cycles")
        val FALL_ASLEEP_BUFFER_MINUTES = intPreferencesKey("fall_asleep_buffer_minutes")
        val LATEST_WAKE_CAP_ENABLED = booleanPreferencesKey("latest_wake_cap_enabled")
        val LATEST_WAKE_CAP_MINUTE = intPreferencesKey("latest_wake_cap_minute")

        val SCREEN_ON_DETECTION_ENABLED = booleanPreferencesKey("screen_on_detection_enabled")
        val SCREEN_ON_DETECTION_MODE = stringPreferencesKey("screen_on_detection_mode")
        val SCREEN_ON_INACTIVITY_MINUTES = intPreferencesKey("screen_on_inactivity_minutes")
        val AUTO_PAUSE_MEDIA = booleanPreferencesKey("auto_pause_media")
        val AUTO_LOCK_SCREEN = booleanPreferencesKey("auto_lock_screen")
        val ALARM_SOUND_URI = stringPreferencesKey("alarm_sound_uri")
        val ALARM_SOUND_TITLE = stringPreferencesKey("alarm_sound_title")
        val GENTLE_FADE_IN = booleanPreferencesKey("gentle_fade_in")
        val VIBRATE_ON_ALARM = booleanPreferencesKey("vibrate_on_alarm")
        val SNOOZE_MINUTES = intPreferencesKey("snooze_minutes")
        val THEME_MODE = stringPreferencesKey("theme_mode")

        val PENDING_SCREEN_OFF_MS = longPreferencesKey("pending_screen_off_ms")
        val DETECTED_SLEEP_MS = longPreferencesKey("detected_sleep_ms")
        val SCHEDULED_ALARM_MS = longPreferencesKey("scheduled_alarm_ms")
        val SLEEP_HISTORY = stringPreferencesKey("sleep_history")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }

    val settingsFlow: Flow<AlarmSettings> = context.dataStore.data.map { prefs ->
        val mode = prefs[Keys.WAKE_MODE]?.let {
            runCatching { WakeMode.valueOf(it) }.getOrNull()
        } ?: WakeMode.FIXED_DURATION

        val screenOnMode = prefs[Keys.SCREEN_ON_DETECTION_MODE]?.let {
            runCatching { ScreenOnDetectionMode.valueOf(it) }.getOrNull()
        } ?: ScreenOnDetectionMode.TOUCH_ONLY

        val themeMode = prefs[Keys.THEME_MODE]?.let {
            runCatching { AppThemeMode.valueOf(it) }.getOrNull()
        } ?: AppThemeMode.SYSTEM

        AlarmSettings(
            isMonitoringEnabled = prefs[Keys.MONITORING_ENABLED] ?: true,
            nightWindowStartMinute = prefs[Keys.NIGHT_START_MINUTE] ?: (23 * 60),
            nightWindowEndMinute = prefs[Keys.NIGHT_END_MINUTE] ?: (4 * 60),
            inactivityMinutes = prefs[Keys.INACTIVITY_MINUTES] ?: 10,
            wakeMode = mode,
            fixedSleepMinutes = prefs[Keys.FIXED_SLEEP_MINUTES] ?: (7 * 60 + 30),
            sleepCycles = prefs[Keys.SLEEP_CYCLES] ?: 5,
            fallAsleepBufferMinutes = prefs[Keys.FALL_ASLEEP_BUFFER_MINUTES] ?: 15,
            latestWakeCapEnabled = prefs[Keys.LATEST_WAKE_CAP_ENABLED] ?: false,
            latestWakeCapMinute = prefs[Keys.LATEST_WAKE_CAP_MINUTE] ?: (9 * 60),
            screenOnDetectionEnabled = prefs[Keys.SCREEN_ON_DETECTION_ENABLED] ?: true,
            screenOnDetectionMode = screenOnMode,
            screenOnInactivityMinutes = prefs[Keys.SCREEN_ON_INACTIVITY_MINUTES] ?: 20,
            autoPauseMedia = prefs[Keys.AUTO_PAUSE_MEDIA] ?: true,
            autoLockScreen = prefs[Keys.AUTO_LOCK_SCREEN] ?: true,
            alarmSoundUri = prefs[Keys.ALARM_SOUND_URI],
            alarmSoundTitle = prefs[Keys.ALARM_SOUND_TITLE] ?: "System default",
            gentleFadeIn = prefs[Keys.GENTLE_FADE_IN] ?: true,
            vibrateOnAlarm = prefs[Keys.VIBRATE_ON_ALARM] ?: true,
            snoozeMinutes = prefs[Keys.SNOOZE_MINUTES] ?: 10,
            themeMode = themeMode
        )
    }

    val runtimeStateFlow: Flow<AlarmRuntimeState> = context.dataStore.data.map { prefs ->
        AlarmRuntimeState(
            pendingScreenOffEpochMillis = prefs[Keys.PENDING_SCREEN_OFF_MS],
            detectedSleepEpochMillis = prefs[Keys.DETECTED_SLEEP_MS],
            scheduledAlarmEpochMillis = prefs[Keys.SCHEDULED_ALARM_MS]
        )
    }

    val historyFlow: Flow<List<SleepNight>> = context.dataStore.data.map { prefs ->
        SleepHistory.parse(prefs[Keys.SLEEP_HISTORY])
    }

    /**
     * Whether first-run onboarding was completed; null until [ensureOnboardingState] has run.
     * Only the explicit flag is read here: saved settings change while onboarding is in progress.
     */
    val onboardingDoneFlow: Flow<Boolean?> = context.dataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_DONE]
    }

    /**
     * Decides once, at launch, whether this install predates onboarding. Installs that already
     * had saved settings count as done so updating never replays it; fresh installs get an
     * explicit false that only [setOnboardingDone] clears.
     */
    suspend fun ensureOnboardingState() {
        context.dataStore.edit { prefs ->
            if (prefs[Keys.ONBOARDING_DONE] == null) {
                prefs[Keys.ONBOARDING_DONE] =
                    prefs[Keys.NIGHT_START_MINUTE] != null || prefs[Keys.MONITORING_ENABLED] != null
            }
        }
    }

    suspend fun setOnboardingDone() {
        context.dataStore.edit { prefs -> prefs[Keys.ONBOARDING_DONE] = true }
    }

    suspend fun recordSnooze() {
        context.dataStore.edit { prefs ->
            prefs[Keys.SLEEP_HISTORY] =
                SleepHistory.serialize(SleepHistory.recordSnooze(SleepHistory.parse(prefs[Keys.SLEEP_HISTORY])))
        }
    }

    suspend fun recordDismissed(nowMs: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SLEEP_HISTORY] = SleepHistory.serialize(
                SleepHistory.recordDismissed(SleepHistory.parse(prefs[Keys.SLEEP_HISTORY]), nowMs)
            )
        }
    }

    suspend fun getSettings(): AlarmSettings = settingsFlow.first()

    suspend fun getRuntimeState(): AlarmRuntimeState = runtimeStateFlow.first()

    /** Refreshes the Quick Settings tile and home-screen widget after state they display changed. */
    private suspend fun notifySurfaces() {
        MonitorTileService.requestRefresh(context)
        DozeWidgetProvider.refresh(context)
    }

    suspend fun updateSettings(transform: (AlarmSettings) -> AlarmSettings) {
        val current = getSettings()
        val updated = transform(current)
        context.dataStore.edit { prefs ->
            prefs[Keys.MONITORING_ENABLED] = updated.isMonitoringEnabled
            prefs[Keys.NIGHT_START_MINUTE] = updated.nightWindowStartMinute
            prefs[Keys.NIGHT_END_MINUTE] = updated.nightWindowEndMinute
            prefs[Keys.INACTIVITY_MINUTES] = updated.inactivityMinutes
            prefs[Keys.WAKE_MODE] = updated.wakeMode.name
            prefs[Keys.FIXED_SLEEP_MINUTES] = updated.fixedSleepMinutes
            prefs[Keys.SLEEP_CYCLES] = updated.sleepCycles
            prefs[Keys.FALL_ASLEEP_BUFFER_MINUTES] = updated.fallAsleepBufferMinutes
            prefs[Keys.LATEST_WAKE_CAP_ENABLED] = updated.latestWakeCapEnabled
            prefs[Keys.LATEST_WAKE_CAP_MINUTE] = updated.latestWakeCapMinute
            prefs[Keys.SCREEN_ON_DETECTION_ENABLED] = updated.screenOnDetectionEnabled
            prefs[Keys.SCREEN_ON_DETECTION_MODE] = updated.screenOnDetectionMode.name
            prefs[Keys.SCREEN_ON_INACTIVITY_MINUTES] = updated.screenOnInactivityMinutes
            prefs[Keys.AUTO_PAUSE_MEDIA] = updated.autoPauseMedia
            prefs[Keys.AUTO_LOCK_SCREEN] = updated.autoLockScreen
            if (updated.alarmSoundUri == null) {
                prefs.remove(Keys.ALARM_SOUND_URI)
            } else {
                prefs[Keys.ALARM_SOUND_URI] = updated.alarmSoundUri
            }
            prefs[Keys.ALARM_SOUND_TITLE] = updated.alarmSoundTitle
            prefs[Keys.GENTLE_FADE_IN] = updated.gentleFadeIn
            prefs[Keys.VIBRATE_ON_ALARM] = updated.vibrateOnAlarm
            prefs[Keys.SNOOZE_MINUTES] = updated.snoozeMinutes
            prefs[Keys.THEME_MODE] = updated.themeMode.name
        }
        if (updated.isMonitoringEnabled != current.isMonitoringEnabled ||
            updated.nightWindowStartMinute != current.nightWindowStartMinute ||
            updated.nightWindowEndMinute != current.nightWindowEndMinute
        ) {
            notifySurfaces()
        }
    }

    suspend fun setPendingScreenOff(epochMillis: Long?) {
        context.dataStore.edit { prefs ->
            if (epochMillis == null) {
                prefs.remove(Keys.PENDING_SCREEN_OFF_MS)
            } else {
                prefs[Keys.PENDING_SCREEN_OFF_MS] = epochMillis
            }
        }
    }

    /**
     * @param recordHistory true when this is a freshly detected sleep (starts a new history
     * entry); false for snooze / extend, which only move the existing alarm.
     */
    suspend fun setScheduledAlarm(
        detectedSleepMillis: Long?,
        alarmEpochMillis: Long?,
        recordHistory: Boolean = true
    ) {
        context.dataStore.edit { prefs ->
            if (recordHistory && detectedSleepMillis != null && alarmEpochMillis != null) {
                prefs[Keys.SLEEP_HISTORY] = SleepHistory.serialize(
                    SleepHistory.recordScheduled(
                        SleepHistory.parse(prefs[Keys.SLEEP_HISTORY]),
                        detectedSleepMillis,
                        alarmEpochMillis
                    )
                )
            }
            prefs.remove(Keys.PENDING_SCREEN_OFF_MS)
            if (detectedSleepMillis == null) {
                prefs.remove(Keys.DETECTED_SLEEP_MS)
            } else {
                prefs[Keys.DETECTED_SLEEP_MS] = detectedSleepMillis
            }
            if (alarmEpochMillis == null) {
                prefs.remove(Keys.SCHEDULED_ALARM_MS)
            } else {
                prefs[Keys.SCHEDULED_ALARM_MS] = alarmEpochMillis
            }
        }
        notifySurfaces()
    }

    suspend fun clearAllRuntimeState() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.PENDING_SCREEN_OFF_MS)
            prefs.remove(Keys.DETECTED_SLEEP_MS)
            prefs.remove(Keys.SCHEDULED_ALARM_MS)
        }
        notifySurfaces()
    }
}
