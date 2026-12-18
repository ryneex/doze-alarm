package com.dozealarm.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.dozealarm.alarm.AlarmScheduler
import com.dozealarm.alarm.NotificationHelper
import com.dozealarm.data.SettingsRepository
import com.dozealarm.domain.SleepWindowCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.LocalTime

/**
 * Ultra-lightweight foreground service that listens strictly for OS screen-off and unlock events.
 * Does zero polling and holds zero wake locks; delegates inactivity confirmation to AlarmManager.
 */
class NightMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: SettingsRepository
    private lateinit var scheduler: AlarmScheduler

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> handleScreenOff()
                Intent.ACTION_USER_PRESENT -> handleUserActive()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = SettingsRepository(applicationContext)
        scheduler = AlarmScheduler(applicationContext)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationHelper.buildMonitorNotification(
            context = this,
            subtitle = "Watching night window for screen-off sleep"
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationHelper.NOTIF_ID_MONITOR,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NotificationHelper.NOTIF_ID_MONITOR, notification)
        }

        return START_STICKY
    }

    private fun handleScreenOff() {
        serviceScope.launch {
            val settings = repository.getSettings()
            if (!settings.isMonitoringEnabled) return@launch

            val state = repository.getRuntimeState()
            val nowMs = System.currentTimeMillis()
            // Don't overwrite an alarm already scheduled for tonight
            if (state.scheduledAlarmEpochMillis != null && state.scheduledAlarmEpochMillis > nowMs) {
                return@launch
            }

            val withinWindow = SleepWindowCalculator.isWithinNightWindow(
                time = LocalTime.now(),
                startMinute = settings.nightWindowStartMinute,
                endMinute = settings.nightWindowEndMinute
            )
            if (!withinWindow) return@launch

            repository.setPendingScreenOff(nowMs)
            val confirmAtMs = nowMs + settings.inactivityMinutes * 60L * 1000L
            scheduler.scheduleInactivityCheck(confirmAtMs)
        }
    }

    private fun handleUserActive() {
        serviceScope.launch {
            val state = repository.getRuntimeState()
            if (state.pendingScreenOffEpochMillis != null) {
                scheduler.cancelInactivityCheck()
                repository.setPendingScreenOff(null)
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, NightMonitorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, NightMonitorService::class.java))
        }
    }
}
