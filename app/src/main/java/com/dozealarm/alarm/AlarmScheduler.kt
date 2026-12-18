package com.dozealarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.dozealarm.MainActivity

class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    /**
     * Schedules a single lightweight wake-up check after [delayMillis] of screen-off inactivity.
     * Avoids background polling or wake locks.
     */
    fun scheduleInactivityCheck(triggerAtMillis: Long) {
        val pendingIntent = inactivityCheckPendingIntent()
        alarmManager.cancel(pendingIntent)

        if (canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    fun cancelInactivityCheck() {
        alarmManager.cancel(inactivityCheckPendingIntent())
    }

    /**
     * Schedules the actual morning wake-up alarm using setAlarmClock() so Android treats it
     * as a real user alarm (exempt from Doze throttling and shown in the status bar).
     */
    fun scheduleWakeAlarm(triggerAtMillis: Long) {
        val showIntent = PendingIntent.getActivity(
            context,
            REQ_SHOW_APP,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerIntent = wakeAlarmPendingIntent()
        alarmManager.cancel(triggerIntent)

        if (canScheduleExactAlarms()) {
            val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
            alarmManager.setAlarmClock(info, triggerIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                triggerIntent
            )
        }
    }

    fun cancelWakeAlarm() {
        alarmManager.cancel(wakeAlarmPendingIntent())
    }

    /**
     * Schedules a one-off 5-second test alarm without disturbing any real scheduled alarm.
     */
    fun scheduleTestAlarm(delayMillis: Long = 5_000L) {
        val triggerAtMillis = System.currentTimeMillis() + delayMillis
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            putExtra(AlarmTriggerReceiver.EXTRA_IS_TEST, true)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQ_TEST_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
        if (canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun inactivityCheckPendingIntent(): PendingIntent {
        val intent = Intent(context, InactivityCheckReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            REQ_INACTIVITY_CHECK,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun wakeAlarmPendingIntent(): PendingIntent {
        val intent = Intent(context, AlarmTriggerReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            REQ_WAKE_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val REQ_INACTIVITY_CHECK = 2001
        private const val REQ_WAKE_ALARM = 2002
        private const val REQ_SHOW_APP = 2003
        private const val REQ_TEST_ALARM = 2004
    }
}
