package com.dozealarm.alarm

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.dozealarm.data.SettingsRepository
import com.dozealarm.ui.AlarmRingActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AlarmRingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var fadeJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val isTest = intent?.getBooleanExtra(EXTRA_IS_TEST, false) ?: false
        val detectedSleepMs = intent?.getLongExtra(EXTRA_DETECTED_SLEEP_MS, -1L)?.takeIf { it > 0L }

        acquireWakeLock()

        // Start foreground immediately with default notification to satisfy Android's 5s rule
        val initialNotification = NotificationHelper.buildRingingNotification(this, snoozeMinutes = 10)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NotificationHelper.NOTIF_ID_RINGING,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NotificationHelper.NOTIF_ID_RINGING, initialNotification)
        }

        serviceScope.launch {
            val settings = SettingsRepository(applicationContext).getSettings()

            // Refresh ringing notification with configured snooze length
            val updatedNotif = NotificationHelper.buildRingingNotification(
                context = this@AlarmRingService,
                snoozeMinutes = settings.snoozeMinutes
            )
            getSystemService(android.app.NotificationManager::class.java)
                .notify(NotificationHelper.NOTIF_ID_RINGING, updatedNotif)

            startAudioAndVibration(
                soundUriString = settings.alarmSoundUri,
                gentleFadeIn = settings.gentleFadeIn,
                vibrate = settings.vibrateOnAlarm
            )

            val activityIntent = Intent(this@AlarmRingService, AlarmRingActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_USER_ACTION
                )
                putExtra(AlarmRingActivity.EXTRA_SNOOZE_MINUTES, settings.snoozeMinutes)
                putExtra(AlarmRingActivity.EXTRA_IS_TEST, isTest)
                if (detectedSleepMs != null) {
                    putExtra(AlarmRingActivity.EXTRA_DETECTED_SLEEP_MS, detectedSleepMs)
                }
            }
            runCatching { startActivity(activityIntent) }
        }

        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun acquireWakeLock() {
        releaseWakeLock()
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
            "dozealarm:alarm_ring_wakeup"
        ).apply {
            setReferenceCounted(false)
            acquire(2 * 60 * 1000L) // Keep awake up to 2 min while ringing
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun startAudioAndVibration(
        soundUriString: String?,
        gentleFadeIn: Boolean,
        vibrate: Boolean
    ) {
        stopAudioAndVibration()

        val alarmUri = soundUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val startedMediaPlayer = runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(audioAttrs)
                setDataSource(this@AlarmRingService, alarmUri)
                isLooping = true
                prepare()
                val startVolume = if (gentleFadeIn) 0.08f else 1.0f
                setVolume(startVolume, startVolume)
                start()
            }
            mediaPlayer = player
            if (gentleFadeIn) {
                fadeJob = serviceScope.launch {
                    val steps = 20
                    for (step in 1..steps) {
                        delay(1_000L)
                        val vol = (0.08f + (0.92f * step / steps)).coerceAtMost(1.0f)
                        runCatching { player.setVolume(vol, vol) }
                    }
                }
            }
            true
        }.getOrDefault(false)

        if (!startedMediaPlayer) {
            fallbackRingtone = RingtoneManager.getRingtone(this, alarmUri)?.apply {
                audioAttributes = audioAttrs
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                play()
            }
        }

        if (vibrate) {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
            }
            vibrator?.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0, 600, 400), 0)
            )
        }
    }

    private fun stopAudioAndVibration() {
        fadeJob?.cancel()
        fadeJob = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { fallbackRingtone?.stop() }
        fallbackRingtone = null
        vibrator?.cancel()
        vibrator = null
    }

    override fun onDestroy() {
        stopAudioAndVibration()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_IS_TEST = "com.dozealarm.EXTRA_IS_TEST"
        const val EXTRA_DETECTED_SLEEP_MS = "com.dozealarm.EXTRA_DETECTED_SLEEP_MS"
    }
}
