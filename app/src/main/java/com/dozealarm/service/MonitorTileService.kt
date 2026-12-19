package com.dozealarm.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.dozealarm.MainActivity
import com.dozealarm.R
import com.dozealarm.data.SettingsRepository
import com.dozealarm.domain.SleepWindowCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** Quick Settings tile: toggles night monitoring and shows the scheduled alarm. */
class MonitorTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        renderTile()
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            val enabled = !SettingsRepository(applicationContext).getSettings().isMonitoringEnabled
            val started = MonitoringController.setEnabled(applicationContext, enabled)
            // Android may refuse to start the foreground service from here; open the app instead
            // so monitoring actually comes up.
            if (enabled && !started) openApp()
            renderTile()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun renderTile() {
        scope.launch {
            val repository = SettingsRepository(applicationContext)
            val settings = repository.getSettings()
            val alarmMs = repository.getRuntimeState().scheduledAlarmEpochMillis
                ?.takeIf { it > System.currentTimeMillis() }
            val tile = qsTile ?: return@launch

            tile.label = getString(R.string.app_name)
            tile.icon = Icon.createWithResource(applicationContext, R.drawable.ic_moon)
            tile.state = if (settings.isMonitoringEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = when {
                    !settings.isMonitoringEnabled -> "Off"
                    alarmMs != null -> "Alarm " + SleepWindowCalculator.formatTime(
                        Instant.ofEpochMilli(alarmMs).atZone(ZoneId.systemDefault())
                    )
                    else -> "Watching"
                }
            }
            tile.updateTile()
        }
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        /** Ask the system to re-render the tile (no-op if the user hasn't added it). */
        fun requestRefresh(context: Context) {
            runCatching {
                requestListeningState(context, ComponentName(context, MonitorTileService::class.java))
            }
        }
    }
}
