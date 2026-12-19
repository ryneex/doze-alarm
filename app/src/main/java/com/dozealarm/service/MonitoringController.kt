package com.dozealarm.service

import android.content.Context
import com.dozealarm.alarm.AlarmScheduler
import com.dozealarm.data.SettingsRepository

/**
 * Single place that turns night monitoring on/off, shared by the app UI,
 * the Quick Settings tile and the home-screen widget.
 */
object MonitoringController {

    /**
     * Persists the new state and starts/stops [NightMonitorService].
     *
     * @return false if Android refused to start the foreground service (e.g. started from the
     * background); the setting is still saved and the service starts next time the app opens.
     */
    suspend fun setEnabled(context: Context, enabled: Boolean): Boolean {
        val appContext = context.applicationContext
        val repository = SettingsRepository(appContext)
        repository.updateSettings { it.copy(isMonitoringEnabled = enabled) }
        return if (enabled) {
            runCatching { NightMonitorService.start(appContext) }.isSuccess
        } else {
            NightMonitorService.stop(appContext)
            AlarmScheduler(appContext).cancelInactivityCheck()
            repository.setPendingScreenOff(null)
            true
        }
    }
}
