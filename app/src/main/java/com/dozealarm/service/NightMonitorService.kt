package com.dozealarm.service

import android.app.KeyguardManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.dozealarm.alarm.AlarmScheduler
import com.dozealarm.alarm.MediaPauser
import com.dozealarm.alarm.NotificationHelper
import com.dozealarm.data.SettingsRepository
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.domain.ScreenOnDetectionMode
import com.dozealarm.domain.SleepWindowCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Ultra-lightweight foreground service that coordinates:
 * 1. Screen-off sleep detection (via OS broadcasts + AlarmManager, zero polling).
 * 2. Screen-on video sleep detection (Touch Only or Touch + Orientation-Agnostic Motion)
 *    strictly while unlocked inside the night window when no alarm is scheduled yet.
 */
class NightMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repository: SettingsRepository
    private lateinit var scheduler: AlarmScheduler
    private lateinit var motionMonitor: MotionMonitor

    @Volatile
    private var currentSettings: AlarmSettings = AlarmSettings()

    @Volatile
    private var lastActivityMs: Long = 0L

    private var screenOnWatchJob: Job? = null

    private val touchListener: (Long) -> Unit = { timestampMs ->
        onUserActivityDetected(timestampMs)
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> handleScreenOff()
                Intent.ACTION_USER_PRESENT -> handleUserUnlocked()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = WeakReference(this)
        repository = SettingsRepository(applicationContext)
        scheduler = AlarmScheduler(applicationContext)
        motionMonitor = MotionMonitor(applicationContext) { timestampMs ->
            if (currentSettings.screenOnDetectionMode == ScreenOnDetectionMode.TOUCH_AND_MOTION) {
                onUserActivityDetected(timestampMs)
            }
        }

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

        DozeAccessibilityService.addTouchListener(touchListener)

        serviceScope.launch {
            repository.settingsFlow.collectLatest { settings ->
                currentSettings = settings
                syncScreenOnWatcher()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationHelper.buildMonitorNotification(
            context = this,
            subtitle = "Watching night window for accidental sleep"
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

        serviceScope.launch { syncScreenOnWatcher() }
        return START_STICKY
    }

    private fun handleScreenOff() {
        stopScreenOnWatcher()
        serviceScope.launch {
            val settings = repository.getSettings()
            if (!settings.isMonitoringEnabled) return@launch

            val state = repository.getRuntimeState()
            val nowMs = System.currentTimeMillis()
            // Never overwrite an alarm already scheduled for tonight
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

    private fun handleUserUnlocked() {
        serviceScope.launch {
            val state = repository.getRuntimeState()
            if (state.pendingScreenOffEpochMillis != null) {
                scheduler.cancelInactivityCheck()
                repository.setPendingScreenOff(null)
            }
            lastActivityMs = System.currentTimeMillis()
            syncScreenOnWatcher()
        }
    }

    private fun onUserActivityDetected(timestampMs: Long) {
        lastActivityMs = timestampMs
        NotificationHelper.cancelStillAwakeGraceNotification(applicationContext)
        if (screenOnWatchJob?.isActive == true) {
            scheduleScreenOnInactivityTimer()
        }
    }

    private suspend fun syncScreenOnWatcher() {
        val settings = repository.getSettings()
        if (!settings.isMonitoringEnabled || !settings.screenOnDetectionEnabled) {
            stopScreenOnWatcher()
            return
        }

        val powerManager = getSystemService(PowerManager::class.java)
        val keyguardManager = getSystemService(KeyguardManager::class.java)
        val isUnlockedAndOn = powerManager.isInteractive && !keyguardManager.isKeyguardLocked
        if (!isUnlockedAndOn) {
            stopScreenOnWatcher()
            return
        }

        val state = repository.getRuntimeState()
        val nowMs = System.currentTimeMillis()
        // If an alarm is already scheduled for tonight, do not interrupt quick phone checks
        if (state.scheduledAlarmEpochMillis != null && state.scheduledAlarmEpochMillis > nowMs) {
            stopScreenOnWatcher()
            return
        }

        val withinWindow = SleepWindowCalculator.isWithinNightWindow(
            time = LocalTime.now(),
            startMinute = settings.nightWindowStartMinute,
            endMinute = settings.nightWindowEndMinute
        )
        if (!withinWindow) {
            stopScreenOnWatcher()
            return
        }

        if (lastActivityMs == 0L) {
            lastActivityMs = nowMs
        }

        if (settings.screenOnDetectionMode == ScreenOnDetectionMode.TOUCH_AND_MOTION) {
            motionMonitor.start()
        } else {
            motionMonitor.stop()
        }

        if (screenOnWatchJob?.isActive != true) {
            scheduleScreenOnInactivityTimer()
        }
    }

    private fun scheduleScreenOnInactivityTimer() {
        screenOnWatchJob?.cancel()
        screenOnWatchJob = serviceScope.launch {
            val settings = repository.getSettings()
            val delayMs = settings.screenOnInactivityMinutes * 60L * 1000L
            delay(delayMs)

            // Re-verify preconditions before showing grace prompt
            if (!shouldTriggerScreenOnSleep(settings)) return@launch

            NotificationHelper.showStillAwakeGraceNotification(applicationContext)
            delay(GRACE_PERIOD_MS)

            NotificationHelper.cancelStillAwakeGraceNotification(applicationContext)
            if (!shouldTriggerScreenOnSleep(settings)) return@launch

            triggerScreenOnSleepConfirmed(settings)
        }
    }

    private suspend fun shouldTriggerScreenOnSleep(settings: AlarmSettings): Boolean {
        if (!settings.isMonitoringEnabled || !settings.screenOnDetectionEnabled) return false

        val powerManager = getSystemService(PowerManager::class.java)
        if (!powerManager.isInteractive) return false

        val state = repository.getRuntimeState()
        val nowMs = System.currentTimeMillis()
        if (state.scheduledAlarmEpochMillis != null && state.scheduledAlarmEpochMillis > nowMs) {
            return false
        }

        return SleepWindowCalculator.isWithinNightWindow(
            time = LocalTime.now(),
            startMinute = settings.nightWindowStartMinute,
            endMinute = settings.nightWindowEndMinute
        )
    }

    private suspend fun triggerScreenOnSleepConfirmed(settings: AlarmSettings) {
        val zone = ZoneId.systemDefault()
        val sleepStartMs = lastActivityMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        val detectedSleepAt = Instant.ofEpochMilli(sleepStartMs).atZone(zone)
        val now = ZonedDateTime.now(zone)

        val wakeUpAt = SleepWindowCalculator.calculateWakeUpTime(
            detectedSleepAt = detectedSleepAt,
            settings = settings,
            minAlarmTime = now.plusMinutes(1)
        )
        val wakeEpochMillis = wakeUpAt.toInstant().toEpochMilli()

        scheduler.scheduleWakeAlarm(wakeEpochMillis)
        repository.setScheduledAlarm(
            detectedSleepMillis = sleepStartMs,
            alarmEpochMillis = wakeEpochMillis
        )
        NotificationHelper.showScheduledAlarmNotification(
            context = applicationContext,
            detectedSleepMillis = sleepStartMs,
            alarmEpochMillis = wakeEpochMillis
        )

        if (settings.autoPauseMedia) {
            MediaPauser.pauseActiveMedia(applicationContext)
        }
        if (settings.autoLockScreen) {
            DozeAccessibilityService.lockScreen()
        }

        stopScreenOnWatcher()
    }

    private fun stopScreenOnWatcher() {
        screenOnWatchJob?.cancel()
        screenOnWatchJob = null
        motionMonitor.stop()
        NotificationHelper.cancelStillAwakeGraceNotification(applicationContext)
    }

    override fun onDestroy() {
        stopScreenOnWatcher()
        DozeAccessibilityService.removeTouchListener(touchListener)
        runCatching { unregisterReceiver(screenReceiver) }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val GRACE_PERIOD_MS = 30_000L
        private var activeInstance: WeakReference<NightMonitorService>? = null

        fun notifyUserAwake() {
            activeInstance?.get()?.onUserActivityDetected(System.currentTimeMillis())
        }

        fun start(context: Context) {
            val intent = Intent(context, NightMonitorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, NightMonitorService::class.java))
        }
    }
}
