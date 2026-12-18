package com.dozealarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.dozealarm.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SettingsRepository(appContext)
                repo.setScheduledAlarm(detectedSleepMillis = null, alarmEpochMillis = null)
                NotificationHelper.cancelScheduledAlarmNotification(appContext)

                val serviceIntent = Intent(appContext, AlarmRingService::class.java)
                ContextCompat.startForegroundService(appContext, serviceIntent)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
