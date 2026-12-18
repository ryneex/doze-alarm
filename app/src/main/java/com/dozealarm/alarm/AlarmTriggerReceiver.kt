package com.dozealarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.dozealarm.data.SettingsRepository
import com.dozealarm.service.NightMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val isTest = intent?.getBooleanExtra(EXTRA_IS_TEST, false) ?: false
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SettingsRepository(appContext)
                val state = repo.getRuntimeState()
                val detectedSleepMs = if (isTest) null else state.detectedSleepEpochMillis

                if (!isTest) {
                    repo.setScheduledAlarm(detectedSleepMillis = null, alarmEpochMillis = null)
                    NotificationHelper.cancelScheduledAlarmNotification(appContext)
                    NotificationHelper.cancelBackAwakePromptNotification(appContext)
                    NightMonitorService.refreshStatus()
                }

                val serviceIntent = Intent(appContext, AlarmRingService::class.java).apply {
                    putExtra(AlarmRingService.EXTRA_IS_TEST, isTest)
                    if (detectedSleepMs != null) {
                        putExtra(AlarmRingService.EXTRA_DETECTED_SLEEP_MS, detectedSleepMs)
                    }
                }
                ContextCompat.startForegroundService(appContext, serviceIntent)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_IS_TEST = "com.dozealarm.EXTRA_IS_TEST"
    }
}
