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
                        NotificationHelper.cancelBackAwakePromptNotification(appContext)
                        NightMonitorService.refreshStatus()
                    }

                    ACTION_IM_AWAKE -> {
                        NotificationHelper.cancelStillAwakeGraceNotification(appContext)
                        NightMonitorService.notifyUserAwake()
                    }

                    ACTION_AWAKE_PROMPT_RESET -> {
                        scheduler.cancelWakeAlarm()
                        scheduler.cancelInactivityCheck()
                        repo.clearAllRuntimeState()
                        NotificationHelper.cancelScheduledAlarmNotification(appContext)
                        NotificationHelper.cancelBackAwakePromptNotification(appContext)
                        NightMonitorService.notifyUserAwake()
                    }

                    ACTION_AWAKE_PROMPT_EXTEND -> {
                        NotificationHelper.cancelBackAwakePromptNotification(appContext)
                        val state = repo.getRuntimeState()
                        val currentAlarm = state.scheduledAlarmEpochMillis
                        if (currentAlarm != null && currentAlarm > System.currentTimeMillis()) {
                            val extendedAlarm = currentAlarm + EXTEND_DURATION_MS
                            scheduler.scheduleWakeAlarm(extendedAlarm)
                            repo.setScheduledAlarm(
                                detectedSleepMillis = state.detectedSleepEpochMillis,
                                alarmEpochMillis = extendedAlarm,
                                recordHistory = false
                            )
                            val sleepMs = state.detectedSleepEpochMillis ?: System.currentTimeMillis()
                            NotificationHelper.showScheduledAlarmNotification(
                                context = appContext,
                                detectedSleepMillis = sleepMs,
                                alarmEpochMillis = extendedAlarm
                            )
                            NightMonitorService.refreshStatus()
                        }
                    }

                    ACTION_AWAKE_PROMPT_KEEP -> {
                        NotificationHelper.cancelBackAwakePromptNotification(appContext)
                    }

                    ACTION_DISMISS_RINGING -> {
                        appContext.stopService(Intent(appContext, AlarmRingService::class.java))
                        repo.recordDismissed()
                    }

                    ACTION_SNOOZE_RINGING -> {
                        appContext.stopService(Intent(appContext, AlarmRingService::class.java))
                        val settings = repo.getSettings()
                        val now = System.currentTimeMillis()
                        val snoozeAt = now + settings.snoozeMinutes * 60L * 1000L
                        scheduler.scheduleWakeAlarm(snoozeAt)
                        repo.recordSnooze()
                        repo.setScheduledAlarm(
                            detectedSleepMillis = now,
                            alarmEpochMillis = snoozeAt,
                            recordHistory = false
                        )
                        NotificationHelper.showScheduledAlarmNotification(
                            context = appContext,
                            detectedSleepMillis = now,
                            alarmEpochMillis = snoozeAt
                        )
                        NightMonitorService.refreshStatus()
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
        const val ACTION_AWAKE_PROMPT_RESET = "com.dozealarm.ACTION_AWAKE_PROMPT_RESET"
        const val ACTION_AWAKE_PROMPT_EXTEND = "com.dozealarm.ACTION_AWAKE_PROMPT_EXTEND"
        const val ACTION_AWAKE_PROMPT_KEEP = "com.dozealarm.ACTION_AWAKE_PROMPT_KEEP"
        const val ACTION_DISMISS_RINGING = "com.dozealarm.ACTION_DISMISS_RINGING"
        const val ACTION_SNOOZE_RINGING = "com.dozealarm.ACTION_SNOOZE_RINGING"
        private const val SNOOZE_DURATION_MS = 10L * 60L * 1000L
        private const val EXTEND_DURATION_MS = 30L * 60L * 1000L
    }
}
