package com.dozealarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dozealarm.data.SettingsRepository
import com.dozealarm.service.NightMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SettingsRepository(appContext)
                val scheduler = AlarmScheduler(appContext)

                when (action) {
                    ACTION_CANCEL_SCHEDULED -> {
                        scheduler.cancelWakeAlarm()
                        scheduler.cancelInactivityCheck()
                        repo.clearAllRuntimeState()
                        NotificationHelper.cancelScheduledAlarmNotification(appContext)
                        NightMonitorService.refreshStatus()
                    }

                    ACTION_IM_AWAKE -> {
                        NotificationHelper.cancelStillAwakeGraceNotification(appContext)
                        NightMonitorService.notifyUserAwake()
                    }

                    ACTION_DISMISS_RINGING -> {
                        appContext.stopService(Intent(appContext, AlarmRingService::class.java))
                    }

                    ACTION_SNOOZE_RINGING -> {
                        appContext.stopService(Intent(appContext, AlarmRingService::class.java))
                        val now = System.currentTimeMillis()
                        val snoozeAt = now + SNOOZE_DURATION_MS
                        scheduler.scheduleWakeAlarm(snoozeAt)
                        repo.setScheduledAlarm(
                            detectedSleepMillis = now,
                            alarmEpochMillis = snoozeAt
                        )
                        NotificationHelper.showScheduledAlarmNotification(
                            context = appContext,
                            detectedSleepMillis = now,
                            alarmEpochMillis = snoozeAt
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_CANCEL_SCHEDULED = "com.dozealarm.ACTION_CANCEL_SCHEDULED"
        const val ACTION_IM_AWAKE = "com.dozealarm.ACTION_IM_AWAKE"
        const val ACTION_DISMISS_RINGING = "com.dozealarm.ACTION_DISMISS_RINGING"
        const val ACTION_SNOOZE_RINGING = "com.dozealarm.ACTION_SNOOZE_RINGING"
        private const val SNOOZE_DURATION_MS = 10L * 60L * 1000L
    }
}
