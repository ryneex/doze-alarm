package com.dozealarm.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.dozealarm.MainActivity
import com.dozealarm.R
import com.dozealarm.domain.MonitorPhase
import com.dozealarm.domain.MonitorStatus
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.ui.AlarmRingActivity
import java.time.Instant
import java.time.ZoneId

object NotificationHelper {

    private const val LEGACY_CHANNEL_MONITOR = "doze_monitor"
    private const val LEGACY_CHANNEL_MONITOR_V2 = "doze_monitor_v2"
    private const val LEGACY_CHANNEL_MONITOR_V3 = "doze_monitor_v3"
    private const val LEGACY_CHANNEL_SCHEDULED = "doze_scheduled"
    private const val LEGACY_CHANNEL_GRACE = "doze_grace"
    private const val LEGACY_CHANNEL_RINGING = "doze_ringing"
    const val CHANNEL_MONITOR = "doze_monitor_v4"
    const val CHANNEL_SCHEDULED = "doze_scheduled_v2"
    const val CHANNEL_RINGING = "doze_ringing_v2"
    const val CHANNEL_GRACE = "doze_grace_v2"
    const val CHANNEL_AWAKE_PROMPT = "doze_awake_prompt"
    const val CHANNEL_ATTENTION = "doze_attention"

    const val NOTIF_ID_MONITOR = 1001
    const val NOTIF_ID_SCHEDULED = 1002
    const val NOTIF_ID_RINGING = 1003
    const val NOTIF_ID_GRACE = 1004
    const val NOTIF_ID_AWAKE_PROMPT = 1005
    const val NOTIF_ID_ACCESSIBILITY = 1006

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // Remove legacy low-importance channels (Android/MIUI hides IMPORTANCE_LOW from lock screen)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_MONITOR)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_MONITOR_V2)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_MONITOR_V3)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_SCHEDULED)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_GRACE)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_RINGING)

        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR,
            "Live Sleep Status",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Silent live status in your notification shade and lock screen showing what DozeAlarm currently thinks."
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val scheduledChannel = NotificationChannel(
            CHANNEL_SCHEDULED,
            "Auto-Scheduled Alarms",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Silent confirmation when DozeAlarm automatically sets your wake-up alarm."
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val graceChannel = NotificationChannel(
            CHANNEL_GRACE,
            "Still Awake Check",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Floating 30-second banner before pausing video and locking the screen."
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 40)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val awakePromptChannel = NotificationChannel(
            CHANNEL_AWAKE_PROMPT,
            "Back Awake Prompt",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Floating banner after 3m of active phone use while an alarm is scheduled."
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 40)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val attentionChannel = NotificationChannel(
            CHANNEL_ATTENTION,
            "Needs Attention",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Warns you when something stops DozeAlarm from detecting sleep, such as Accessibility being stopped by the system."
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val ringingChannel = NotificationChannel(
            CHANNEL_RINGING,
            "Wake-Up Alarm",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Full-screen wake-up alarm alerts that stay pinned until dismissed or snoozed."
            setSound(null, null) // Audio is handled directly by AlarmRingService on USAGE_ALARM
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 40)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannels(
            listOf(monitorChannel, scheduledChannel, graceChannel, awakePromptChannel, attentionChannel, ringingChannel)
        )
    }

    fun buildMonitorNotification(context: Context, status: MonitorStatus): Notification {
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_moon)
            .setContentTitle("DozeAlarm · ${status.headline}")
            .setContentText(status.detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(status.detail))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)

        // Show Android's native zero-battery ticking countdown when a sleep check timer is active
        val triggerAt = status.triggerAtEpochMillis
        val isCountdownPhase = status.phase == MonitorPhase.WATCHING_SCREEN_ON ||
            status.phase == MonitorPhase.WAITING_SCREEN_OFF_CONFIRM ||
            status.phase == MonitorPhase.GRACE_PERIOD
        if (isCountdownPhase && triggerAt != null && triggerAt > System.currentTimeMillis()) {
            builder
                .setShowWhen(true)
                .setWhen(triggerAt)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else {
            builder.setShowWhen(false)
        }

        val awakeIntent = PendingIntent.getBroadcast(
            context,
            20,
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = AlarmActionReceiver.ACTION_IM_AWAKE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        when (status.phase) {
            MonitorPhase.ALARM_SCHEDULED -> {
                val cancelIntent = PendingIntent.getBroadcast(
                    context,
                    2,
                    Intent(context, AlarmActionReceiver::class.java).apply {
                        action = AlarmActionReceiver.ACTION_CANCEL_SCHEDULED
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "Cancel Alarm", cancelIntent)
            }

            MonitorPhase.GRACE_PERIOD -> {
                builder.addAction(0, "I'm Awake", awakeIntent)
            }

            MonitorPhase.WATCHING_SCREEN_ON,
            MonitorPhase.WAITING_SCREEN_OFF_CONFIRM -> {
                builder.addAction(0, "Reset Timer", awakeIntent)
            }

            else -> Unit
        }

        return builder.build()
    }

    fun updateMonitorNotification(context: Context, status: MonitorStatus) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(NOTIF_ID_MONITOR, buildMonitorNotification(context, status))
    }

    fun showAccessibilityStoppedNotification(context: Context) {
        val settingsIntent = PendingIntent.getActivity(
            context,
            40,
            Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = "Your phone stopped it, so touches are not detected and videos won't set an alarm. " +
            "Tap to fix. If it says \"malfunctioning\", restart the phone first."
        val notification = NotificationCompat.Builder(context, CHANNEL_ATTENTION)
            .setSmallIcon(R.drawable.ic_moon)
            .setContentTitle("DozeAlarm Accessibility stopped")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(settingsIntent)
            .build()
        context.getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID_ACCESSIBILITY, notification)
    }

    fun cancelAccessibilityStoppedNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)
            .cancel(NOTIF_ID_ACCESSIBILITY)
    }

    fun showStillAwakeGraceNotification(context: Context) {
        val awakeIntent = PendingIntent.getBroadcast(
            context,
            20,
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = AlarmActionReceiver.ACTION_IM_AWAKE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_GRACE)
            .setSmallIcon(R.drawable.ic_moon)
            .setContentTitle("Still awake?")
            .setContentText("Pausing video & setting sleep alarm in 30s — touch screen to cancel")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(0, "I'm Awake", awakeIntent)
            .build()

        context.getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID_GRACE, notification)
    }

    fun cancelStillAwakeGraceNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)
            .cancel(NOTIF_ID_GRACE)
    }

    fun showBackAwakePromptNotification(context: Context, alarmEpochMillis: Long) {
        val alarmText = SleepWindowCalculator.formatTime(
            Instant.ofEpochMilli(alarmEpochMillis).atZone(ZoneId.systemDefault())
        )

        val resetIntent = PendingIntent.getBroadcast(
            context,
            30,
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = AlarmActionReceiver.ACTION_AWAKE_PROMPT_RESET
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val extendIntent = PendingIntent.getBroadcast(
            context,
            31,
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = AlarmActionReceiver.ACTION_AWAKE_PROMPT_EXTEND
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val keepIntent = PendingIntent.getBroadcast(
            context,
            32,
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = AlarmActionReceiver.ACTION_AWAKE_PROMPT_KEEP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_AWAKE_PROMPT)
            .setSmallIcon(R.drawable.ic_moon)
            .setContentTitle("Back awake?")
            .setContentText("You've been using your phone for 3m · Alarm set for $alarmText")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(0, "Reset", resetIntent)
            .addAction(0, "Extend +30m", extendIntent)
            .addAction(0, "Keep", keepIntent)
            .build()

        context.getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID_AWAKE_PROMPT, notification)
    }

    fun cancelBackAwakePromptNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)
            .cancel(NOTIF_ID_AWAKE_PROMPT)
    }

    fun showScheduledAlarmNotification(
        context: Context,
        detectedSleepMillis: Long,
        alarmEpochMillis: Long
    ) {
        val zone = ZoneId.systemDefault()
        val alarmText = SleepWindowCalculator.formatTime(
            Instant.ofEpochMilli(alarmEpochMillis).atZone(zone)
        )
        val sleepText = SleepWindowCalculator.formatTime(
            Instant.ofEpochMilli(detectedSleepMillis).atZone(zone)
        )

        val openIntent = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = PendingIntent.getBroadcast(
            context,
            2,
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = AlarmActionReceiver.ACTION_CANCEL_SCHEDULED
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SCHEDULED)
            .setSmallIcon(R.drawable.ic_moon)
            .setContentTitle("Auto-alarm set for $alarmText")
            .setContentText("Detected sleep around $sleepText")
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)
            .addAction(0, "Cancel Alarm", cancelIntent)
            .build()

        context.getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID_SCHEDULED, notification)
    }

    fun cancelScheduledAlarmNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)
            .cancel(NOTIF_ID_SCHEDULED)
    }

    fun buildRingingNotification(context: Context, snoozeMinutes: Int = 10): Notification {
        val fullScreenIntent = PendingIntent.getActivity(
            context,
            10,
            Intent(context, AlarmRingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = PendingIntent.getBroadcast(
            context,
            11,
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = AlarmActionReceiver.ACTION_DISMISS_RINGING
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            12,
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = AlarmActionReceiver.ACTION_SNOOZE_RINGING
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_RINGING)
            .setSmallIcon(R.drawable.ic_moon)
            .setContentTitle("Time to wake up")
            .setContentText("Tap to open · Swipe or tap Dismiss / Snooze")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenIntent)
            .setFullScreenIntent(fullScreenIntent, true)
            .addAction(0, "Snooze ${snoozeMinutes}m", snoozeIntent)
            .addAction(0, "Dismiss", dismissIntent)
            .build()

        notification.flags = notification.flags or
            Notification.FLAG_INSISTENT or
            Notification.FLAG_NO_CLEAR or
            Notification.FLAG_ONGOING_EVENT
        return notification
    }
}
