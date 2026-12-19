package com.dozealarm.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.widget.RemoteViews
import com.dozealarm.MainActivity
import com.dozealarm.R
import com.dozealarm.data.SettingsRepository
import com.dozealarm.domain.SleepWindowCalculator
import com.dozealarm.service.MonitoringController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/**
 * Home-screen widget built on plain RemoteViews (no Glance) to keep the APK tiny.
 * Shows the next auto-alarm or status; tapping opens the app, the button toggles monitoring.
 */
class DozeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        runAsync { render(context, manager, appWidgetIds) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TOGGLE) {
            runAsync {
                val enabled = !SettingsRepository(context).getSettings().isMonitoringEnabled
                MonitoringController.setEnabled(context, enabled)
                refresh(context)
            }
        } else {
            super.onReceive(context, intent)
        }
    }

    private fun runAsync(block: suspend () -> Unit) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                block()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_TOGGLE = "com.dozealarm.widget.ACTION_TOGGLE_MONITORING"

        /** Re-render every placed widget instance (no-op if none are placed). */
        suspend fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DozeWidgetProvider::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids)
        }

        private suspend fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val repository = SettingsRepository(context)
            val settings = repository.getSettings()
            val alarmMs = repository.getRuntimeState().scheduledAlarmEpochMillis
                ?.takeIf { it > System.currentTimeMillis() }

            val headline: String
            val detail: String
            when {
                !settings.isMonitoringEnabled -> {
                    headline = "Paused"
                    detail = "Monitoring is off"
                }
                alarmMs != null -> {
                    headline = SleepWindowCalculator.formatTime(
                        Instant.ofEpochMilli(alarmMs).atZone(ZoneId.systemDefault())
                    )
                    detail = "Auto-alarm scheduled"
                }
                else -> {
                    headline = "Standby"
                    detail = "Night window " +
                        SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowStartMinute) + " – " +
                        SleepWindowCalculator.formatMinutesOfDay(settings.nightWindowEndMinute)
                }
            }

            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val openApp = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), flags
            )
            val toggle = PendingIntent.getBroadcast(
                context, 1,
                Intent(context, DozeWidgetProvider::class.java).setAction(ACTION_TOGGLE),
                flags
            )

            val views = RemoteViews(context.packageName, R.layout.widget_doze).apply {
                setTextViewText(R.id.widget_headline, headline)
                setTextViewText(R.id.widget_detail, detail)
                setTextViewText(
                    R.id.widget_toggle,
                    if (settings.isMonitoringEnabled) "Pause monitoring" else "Resume monitoring"
                )
                setOnClickPendingIntent(R.id.widget_root, openApp)
                setOnClickPendingIntent(R.id.widget_toggle, toggle)
            }
            manager.updateAppWidget(ids, views)
        }
    }
}
