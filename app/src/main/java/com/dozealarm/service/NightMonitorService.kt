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
import com.dozealarm.util.AccessibilityHealth
import com.dozealarm.util.PermissionChecker
import com.dozealarm.domain.MonitorPhase
import com.dozealarm.domain.MonitorStatus
import com.dozealarm.domain.MonitorStatusHolder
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
 * 3. Live status updates for both the in-app dashboard and the swipe-down notification shade.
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

    @Volatile
    private var accessibilityAlertShown: Boolean = false

    @Volatile
    private var inGracePeriod: Boolean = false

    private var lastNotificationUpdateMs: Long = 0L
    private var lastUiStatusUpdateMs: Long = 0L
    private var lastPublishedPhase: MonitorPhase? = null
    private var screenOnWatchJob: Job? = null
    private var awakePromptJob: Job? = null
    private var promptedForCurrentUnlockSession: Boolean = false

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
                syncScreenOnWatcher(forceNotificationRefresh = true)
            }
        }

        serviceScope.launch {
            repository.runtimeStateFlow.collectLatest {
                syncScreenOnWatcher(forceNotificationRefresh = true)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initialStatus = MonitorStatus(
            phase = MonitorPhase.OUTSIDE_NIGHT_WINDOW,
            headline = "Starting monitor",
            detail = "Checking your night window..."
        )
        MonitorStatusHolder.update(initialStatus)
        val notification = NotificationHelper.buildMonitorNotification(this, initialStatus)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationHelper.NOTIF_ID_MONITOR,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NotificationHelper.NOTIF_ID_MONITOR, notification)
        }

        serviceScope.launch { syncScreenOnWatcher(forceNotificationRefresh = true) }
        return START_STICKY
    }

    private fun handleScreenOff() {
        stopScreenOnWatcher()
        cancelAwakePromptTimer(resetSessionFlag = true)
        serviceScope.launch {
            val settings = repository.getSettings()
            if (!settings.isMonitoringEnabled) {
                publishStatus(buildPausedStatus(), forceNotification = true)
                return@launch
            }

            val state = repository.getRuntimeState()
            val nowMs = System.currentTimeMillis()
            // Never overwrite an alarm already scheduled for tonight
            if (state.scheduledAlarmEpochMillis != null && state.scheduledAlarmEpochMillis > nowMs) {
                publishStatus(
                    buildScheduledStatus(state.detectedSleepEpochMillis, state.scheduledAlarmEpochMillis),
                    forceNotification = true
                )
                return@launch
            }

            // If a screen-off countdown is already running (e.g. user only lit up the lock screen
            // to check the time without unlocking), keep the original timer untouched!
            if (state.pendingScreenOffEpochMillis != null) {
                return@launch
            }

            val withinWindow = SleepWindowCalculator.isWithinNightWindow(
                time = LocalTime.now(),
                startMinute = settings.nightWindowStartMinute,
                endMinute = settings.nightWindowEndMinute
            )
            if (!withinWindow) {
                publishStatus(buildOutsideWindowStatus(settings), forceNotification = true)
                return@launch
            }

            repository.setPendingScreenOff(nowMs)
            val confirmAtMs = nowMs + settings.inactivityMinutes * 60L * 1000L
            scheduler.scheduleInactivityCheck(confirmAtMs)
            publishStatus(buildScreenOffPendingStatus(nowMs, confirmAtMs), forceNotification = true)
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
            syncScreenOnWatcher(forceNotificationRefresh = true)
        }
    }

    private fun onUserActivityDetected(timestampMs: Long, forceNotification: Boolean = false) {
        val wasInGrace = inGracePeriod
        inGracePeriod = false
        lastActivityMs = timestampMs
        NotificationHelper.cancelStillAwakeGraceNotification(applicationContext)

        if (wasInGrace) {
            // Cancel active 30s grace countdown immediately and restart the watch loop
            scheduleScreenOnInactivityTimer()
        }

        if (screenOnWatchJob?.isActive == true) {
            val triggerAt = timestampMs + currentSettings.screenOnInactivityMinutes * 60L * 1000L
            publishStatus(
                buildWatchingScreenOnStatus(currentSettings, timestampMs, triggerAt),
                forceNotification = forceNotification || wasInGrace
            )
        } else if (forceNotification) {
            serviceScope.launch {
                scheduler.cancelInactivityCheck()
                repository.setPendingScreenOff(null)
                syncScreenOnWatcher(forceNotificationRefresh = true)
            }
        }
    }

    /**
     * Warns once per stop when the system killed the Accessibility service while the user still
     * wants touch detection, so they are not surprised by a missing alarm in the morning.
     */
    private fun checkAccessibilityHealth(settings: AlarmSettings) {
        val connected = DozeAccessibilityService.isEnabled()
        val stopped = settings.screenOnDetectionEnabled &&
            AccessibilityHealth.isStopped(PermissionChecker.isAccessibilityListed(this), connected)
        if (stopped) {
            if (!accessibilityAlertShown) {
                accessibilityAlertShown = true
                NotificationHelper.showAccessibilityStoppedNotification(this)
            }
        } else {
            accessibilityAlertShown = false
            NotificationHelper.cancelAccessibilityStoppedNotification(this)
        }
    }

    private suspend fun syncScreenOnWatcher(forceNotificationRefresh: Boolean = false) {
        val settings = repository.getSettings()
        if (!settings.isMonitoringEnabled) {
            accessibilityAlertShown = false
            NotificationHelper.cancelAccessibilityStoppedNotification(this)
            stopScreenOnWatcher()
            publishStatus(buildPausedStatus(), forceNotification = forceNotificationRefresh)
            return
        }

        checkAccessibilityHealth(settings)

        val state = repository.getRuntimeState()
        val nowMs = System.currentTimeMillis()
        // If an alarm is already scheduled for tonight, do not interrupt quick phone checks.
        // Only if the user stays unlocked & active for 3+ minutes, offer Reset / Extend +30m / Keep.
        if (state.scheduledAlarmEpochMillis != null && state.scheduledAlarmEpochMillis > nowMs) {
            stopScreenOnWatcher()
            publishStatus(
                buildScheduledStatus(state.detectedSleepEpochMillis, state.scheduledAlarmEpochMillis),
                forceNotification = forceNotificationRefresh
            )
            val powerManager = getSystemService(PowerManager::class.java)
            val keyguardManager = getSystemService(KeyguardManager::class.java)
            if (powerManager.isInteractive && !keyguardManager.isKeyguardLocked) {
                startAwakePromptTimerIfNeeded(state.scheduledAlarmEpochMillis)
            } else {
                cancelAwakePromptTimer(resetSessionFlag = false)
            }
            return
        }

        cancelAwakePromptTimer(resetSessionFlag = true)

        val withinWindow = SleepWindowCalculator.isWithinNightWindow(
            time = LocalTime.now(),
            startMinute = settings.nightWindowStartMinute,
            endMinute = settings.nightWindowEndMinute
        )
        if (!withinWindow) {
            stopScreenOnWatcher()
            publishStatus(buildOutsideWindowStatus(settings), forceNotification = forceNotificationRefresh)
            return
        }

        val powerManager = getSystemService(PowerManager::class.java)
        val keyguardManager = getSystemService(KeyguardManager::class.java)
        val isUnlockedAndOn = powerManager.isInteractive && !keyguardManager.isKeyguardLocked
        if (!isUnlockedAndOn) {
            stopScreenOnWatcher()
            val pendingOff = state.pendingScreenOffEpochMillis
            if (pendingOff != null) {
                val confirmAt = pendingOff + settings.inactivityMinutes * 60L * 1000L
                publishStatus(
                    buildScreenOffPendingStatus(pendingOff, confirmAt),
                    forceNotification = forceNotificationRefresh
                )
            }
            return
        }

        if (!settings.screenOnDetectionEnabled) {
            stopScreenOnWatcher()
            publishStatus(
                MonitorStatus(
                    phase = MonitorPhase.WATCHING_SCREEN_ON,
                    headline = "Awake · Screen-off mode",
                    detail = "Will confirm sleep ${settings.inactivityMinutes}m after your screen turns off"
                ),
                forceNotification = forceNotificationRefresh
            )
            return
        }

        // If Touch Only mode is selected without Accessibility permission, warn clearly instead
        // of running a timer that cannot see user touches.
        if (settings.screenOnDetectionMode == ScreenOnDetectionMode.TOUCH_ONLY &&
            !DozeAccessibilityService.isEnabled()
        ) {
            stopScreenOnWatcher()
            publishStatus(
                MonitorStatus(
                    phase = MonitorPhase.OUTSIDE_NIGHT_WINDOW,
                    headline = "Touch permission needed",
                    detail = "Open DozeAlarm and enable Accessibility Service so touches reset the timer"
                ),
                forceNotification = true
            )
            return
        }

        if (lastActivityMs == 0L) {
            lastActivityMs = nowMs
        }

        DozeAccessibilityService.setTouchOverlayActive(true)
        if (settings.screenOnDetectionMode == ScreenOnDetectionMode.TOUCH_AND_MOTION) {
            motionMonitor.start()
        } else {
            motionMonitor.stop()
        }

        if (screenOnWatchJob?.isActive != true) {
            scheduleScreenOnInactivityTimer()
        }

        if (!inGracePeriod) {
            val triggerAt = lastActivityMs + settings.screenOnInactivityMinutes * 60L * 1000L
            publishStatus(
                buildWatchingScreenOnStatus(settings, lastActivityMs, triggerAt),
                forceNotification = forceNotificationRefresh
            )
        }
    }

    private fun scheduleScreenOnInactivityTimer() {
        screenOnWatchJob?.cancel()
        screenOnWatchJob = serviceScope.launch {
            while (true) {
                val settings = repository.getSettings()
                val delayMs = settings.screenOnInactivityMinutes * 60L * 1000L
                val deadlineMs = lastActivityMs + delayMs
                val remainingMs = deadlineMs - System.currentTimeMillis()
                if (remainingMs > 0L) {
                    delay(remainingMs)
                    continue
                }

                // Re-verify preconditions before showing grace prompt
                if (!shouldTriggerScreenOnSleep(settings)) return@launch

                inGracePeriod = true
                publishStatus(
                    MonitorStatus(
                        phase = MonitorPhase.GRACE_PERIOD,
                        headline = "Checking if asleep (30s)",
                        detail = "No activity detected — pausing video & setting alarm in 30s unless you touch screen",
                        lastActivityEpochMillis = lastActivityMs,
                        triggerAtEpochMillis = System.currentTimeMillis() + GRACE_PERIOD_MS
                    ),
                    forceNotification = true
                )
                NotificationHelper.showStillAwakeGraceNotification(applicationContext)
                delay(GRACE_PERIOD_MS)

                inGracePeriod = false
                NotificationHelper.cancelStillAwakeGraceNotification(applicationContext)
                if (!shouldTriggerScreenOnSleep(settings)) return@launch

                // Final check in case a touch landed right at the end of grace
                if (System.currentTimeMillis() - lastActivityMs < delayMs) {
                    continue
                }

                triggerScreenOnSleepConfirmed(settings)
                return@launch
            }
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
        publishStatus(
            buildScheduledStatus(sleepStartMs, wakeEpochMillis),
            forceNotification = true
        )

        if (settings.autoPauseMedia) {
            MediaPauser.pauseActiveMedia(applicationContext)
        }
        if (settings.autoLockScreen) {
            DozeAccessibilityService.lockScreen()
        }

        stopScreenOnWatcher()
    }

    private fun startAwakePromptTimerIfNeeded(scheduledAlarmMs: Long) {
        if (promptedForCurrentUnlockSession || awakePromptJob?.isActive == true) return
        awakePromptJob = serviceScope.launch {
            delay(ACTIVE_AWAKE_PROMPT_DELAY_MS)
            val powerManager = getSystemService(PowerManager::class.java)
            val keyguardManager = getSystemService(KeyguardManager::class.java)
            if (!powerManager.isInteractive || keyguardManager.isKeyguardLocked) return@launch

            val state = repository.getRuntimeState()
            val activeAlarm = state.scheduledAlarmEpochMillis ?: return@launch
            if (activeAlarm <= System.currentTimeMillis()) return@launch

            promptedForCurrentUnlockSession = true
            NotificationHelper.showBackAwakePromptNotification(
                context = applicationContext,
                alarmEpochMillis = activeAlarm
            )
        }
    }

    private fun cancelAwakePromptTimer(resetSessionFlag: Boolean) {
        awakePromptJob?.cancel()
        awakePromptJob = null
        if (resetSessionFlag) {
            promptedForCurrentUnlockSession = false
        }
        NotificationHelper.cancelBackAwakePromptNotification(applicationContext)
    }

    private fun stopScreenOnWatcher() {
        inGracePeriod = false
        screenOnWatchJob?.cancel()
        screenOnWatchJob = null
        motionMonitor.stop()
        DozeAccessibilityService.setTouchOverlayActive(false)
        NotificationHelper.cancelStillAwakeGraceNotification(applicationContext)
    }

    private fun publishStatus(status: MonitorStatus, forceNotification: Boolean) {
        val now = System.currentTimeMillis()
        val phaseChanged = status.phase != lastPublishedPhase
        if (forceNotification || phaseChanged || now - lastUiStatusUpdateMs >= 1_000L) {
            lastUiStatusUpdateMs = now
            MonitorStatusHolder.update(status)
        }
        if (forceNotification || phaseChanged || now - lastNotificationUpdateMs >= 2_000L) {
            lastPublishedPhase = status.phase
            lastNotificationUpdateMs = now
            NotificationHelper.updateMonitorNotification(applicationContext, status)
        }
    }

    private fun buildPausedStatus() = MonitorStatus(
        phase = MonitorPhase.PAUSED,
        headline = "Paused",
        detail = "Turn on monitoring to watch your night window"
    )

    private fun buildOutsideWindowStatus(settings: AlarmSettings): MonitorStatus {
        val start = SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowStartMinute)
        val end = SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowEndMinute)
        return MonitorStatus(
            phase = MonitorPhase.OUTSIDE_NIGHT_WINDOW,
            headline = "Standby",
            detail = "Outside night window (active $start – $end)"
        )
    }

    private fun buildScreenOffPendingStatus(screenOffMs: Long, confirmAtMs: Long): MonitorStatus {
        val zone = ZoneId.systemDefault()
        val offText = SleepWindowCalculator.formatTime(Instant.ofEpochMilli(screenOffMs).atZone(zone))
        val confirmText = SleepWindowCalculator.formatTime(Instant.ofEpochMilli(confirmAtMs).atZone(zone))
        return MonitorStatus(
            phase = MonitorPhase.WAITING_SCREEN_OFF_CONFIRM,
            headline = "Confirming sleep",
            detail = "Screen off since $offText · Setting alarm at $confirmText if untouched",
            lastActivityEpochMillis = screenOffMs,
            triggerAtEpochMillis = confirmAtMs
        )
    }

    private fun buildWatchingScreenOnStatus(
        settings: AlarmSettings,
        lastActiveMs: Long,
        triggerAtMs: Long
    ): MonitorStatus {
        val zone = ZoneId.systemDefault()
        val activeText = SleepWindowCalculator.formatTime(Instant.ofEpochMilli(lastActiveMs).atZone(zone))
        val triggerText = SleepWindowCalculator.formatTime(Instant.ofEpochMilli(triggerAtMs).atZone(zone))
        val modeLabel = when (settings.screenOnDetectionMode) {
            ScreenOnDetectionMode.TOUCH_ONLY -> "Touch Only"
            ScreenOnDetectionMode.TOUCH_AND_MOTION -> "Touch + Motion"
        }
        return MonitorStatus(
            phase = MonitorPhase.WATCHING_SCREEN_ON,
            headline = "Awake · $modeLabel",
            detail = "Last activity $activeText · Check at $triggerText",
            lastActivityEpochMillis = lastActiveMs,
            triggerAtEpochMillis = triggerAtMs
        )
    }

    private fun buildScheduledStatus(detectedSleepMs: Long?, alarmMs: Long): MonitorStatus {
        val zone = ZoneId.systemDefault()
        val alarmText = SleepWindowCalculator.formatTime(Instant.ofEpochMilli(alarmMs).atZone(zone))
        val sleepDetail = detectedSleepMs?.let {
            "Detected sleep around ${SleepWindowCalculator.formatTime(Instant.ofEpochMilli(it).atZone(zone))}"
        } ?: "Auto-scheduled morning wake-up"
        return MonitorStatus(
            phase = MonitorPhase.ALARM_SCHEDULED,
            headline = "Alarm set for $alarmText",
            detail = sleepDetail,
            lastActivityEpochMillis = detectedSleepMs,
            triggerAtEpochMillis = alarmMs
        )
    }

    override fun onDestroy() {
        stopScreenOnWatcher()
        cancelAwakePromptTimer(resetSessionFlag = true)
        DozeAccessibilityService.removeTouchListener(touchListener)
        runCatching { unregisterReceiver(screenReceiver) }
        MonitorStatusHolder.update(buildPausedStatus())
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val GRACE_PERIOD_MS = 30_000L
        private const val ACTIVE_AWAKE_PROMPT_DELAY_MS = 3L * 60L * 1000L
        private var activeInstance: WeakReference<NightMonitorService>? = null

        fun notifyUserAwake() {
            activeInstance?.get()?.onUserActivityDetected(
                timestampMs = System.currentTimeMillis(),
                forceNotification = true
            )
        }

        fun refreshStatus() {
            activeInstance?.get()?.let { svc ->
                svc.serviceScope.launch { svc.syncScreenOnWatcher(forceNotificationRefresh = true) }
            }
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
