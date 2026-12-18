package com.dozealarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dozealarm.data.SettingsRepository
import com.dozealarm.service.NightMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SettingsRepository(appContext)
                val settings = repo.getSettings()
                val state = repo.getRuntimeState()

                if (settings.isMonitoringEnabled) {
                    NightMonitorService.start(appContext)
                }

                // Re-schedule any future alarm that survived reboot
                val scheduledAt = state.scheduledAlarmEpochMillis
                if (scheduledAt != null && scheduledAt > System.currentTimeMillis()) {
                    AlarmScheduler(appContext).scheduleWakeAlarm(scheduledAt)
                    state.detectedSleepEpochMillis?.let { sleepAt ->
                        NotificationHelper.showScheduledAlarmNotification(
                            context = appContext,
                            detectedSleepMillis = sleepAt,
                            alarmEpochMillis = scheduledAt
                        )
                    }
                } else if (scheduledAt != null) {
                    repo.clearAllRuntimeState()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
