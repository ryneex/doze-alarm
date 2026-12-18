package com.dozealarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.dozealarm.data.SettingsRepository
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.service.NightMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Fires after the configured screen-off inactivity delay.
 * If the screen is still off and the pending screen-off timestamp wasn't cleared by a user unlock,
 * confirms sleep onset and schedules the morning wake-up alarm.
 */
class InactivityCheckReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SettingsRepository(appContext)
                val settings = repo.getSettings()
                val state = repo.getRuntimeState()

                if (!settings.isMonitoringEnabled) return@launch
                val screenOffMillis = state.pendingScreenOffEpochMillis ?: return@launch

                val powerManager = appContext.getSystemService(PowerManager::class.java)
                if (powerManager.isInteractive) {
                    // User woke the phone back up before confirmation fired.
                    repo.setPendingScreenOff(null)
                    return@launch
                }

                val zone = ZoneId.systemDefault()
                val detectedSleepAt = Instant.ofEpochMilli(screenOffMillis).atZone(zone)
                val now = ZonedDateTime.now(zone)

                val wakeUpAt = SleepWindowCalculator.calculateWakeUpTime(
                    detectedSleepAt = detectedSleepAt,
                    settings = settings,
                    minAlarmTime = now.plusMinutes(1)
                )
                val wakeEpochMillis = wakeUpAt.toInstant().toEpochMilli()

                val scheduler = AlarmScheduler(appContext)
                scheduler.scheduleWakeAlarm(wakeEpochMillis)
                repo.setScheduledAlarm(
                    detectedSleepMillis = screenOffMillis,
                    alarmEpochMillis = wakeEpochMillis
                )
                NotificationHelper.showScheduledAlarmNotification(
                    context = appContext,
                    detectedSleepMillis = screenOffMillis,
                    alarmEpochMillis = wakeEpochMillis
                )
                NightMonitorService.refreshStatus()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
