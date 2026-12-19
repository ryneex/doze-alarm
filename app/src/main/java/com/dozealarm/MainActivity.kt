package com.dozealarm

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.dozealarm.alarm.AlarmScheduler
import com.dozealarm.alarm.NotificationHelper
import com.dozealarm.data.SettingsRepository
import com.dozealarm.domain.AlarmRuntimeState
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.service.DozeAccessibilityService
import com.dozealarm.service.NightMonitorService
import com.dozealarm.ui.DozeAlarmScreen
import com.dozealarm.ui.theme.DozeAlarmTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var repository: SettingsRepository
    private lateinit var scheduler: AlarmScheduler

    private var needsNotificationPermission by mutableStateOf(false)
    private var needsExactAlarmPermission by mutableStateOf(false)
    private var needsFullScreenIntentPermission by mutableStateOf(false)
    private var isAccessibilityEnabled by mutableStateOf(false)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshPermissions()
    }

    private val ringtonePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val data = result.data ?: return@registerForActivityResult
        val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }

        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val isDefault = pickedUri == null || pickedUri == defaultUri
        val title = if (isDefault) {
            "System default"
        } else {
            runCatching {
                RingtoneManager.getRingtone(this, pickedUri)?.getTitle(this)
            }.getOrNull() ?: "Custom alarm sound"
        }

        lifecycleScope.launch {
            repository.updateSettings {
                it.copy(
                    alarmSoundUri = if (isDefault) null else pickedUri?.toString(),
                    alarmSoundTitle = title
                )
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = SettingsRepository(applicationContext)
        scheduler = AlarmScheduler(applicationContext)

        refreshPermissions()

        lifecycleScope.launch {
            if (repository.getSettings().isMonitoringEnabled) {
                NightMonitorService.start(applicationContext)
            }
        }

        setContent {
            val settings by repository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AlarmSettings()
            )
            val runtimeState by repository.runtimeStateFlow.collectAsStateWithLifecycle(
                initialValue = AlarmRuntimeState()
            )

            DozeAlarmTheme(themeMode = settings.themeMode) {
                DozeAlarmScreen(
                    settings = settings,
                    runtimeState = runtimeState,
                    needsNotificationPermission = needsNotificationPermission,
                    needsExactAlarmPermission = needsExactAlarmPermission,
                    needsFullScreenIntentPermission = needsFullScreenIntentPermission,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onRequestExactAlarmPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                    data = Uri.parse("package:$packageName")
                                }
                            )
                        }
                    },
                    onRequestFullScreenIntentPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            startActivity(
                                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                    data = Uri.parse("package:$packageName")
                                }
                            )
                        }
                    },
                    onOpenAccessibilitySettings = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onOpenAppInfo = {
                        startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:$packageName")
                            }
                        )
                    },
                    onPickAlarmSound = { currentUriString ->
                        val existingUri = currentUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose Alarm Sound")
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                        }
                        ringtonePickerLauncher.launch(intent)
                    },
                    onTestAlarm = {
                        scheduler.scheduleTestAlarm(5_000L)
                    },
                    onResetTimer = {
                        NightMonitorService.notifyUserAwake()
                    },
                    onToggleMonitoring = { enabled ->
                        lifecycleScope.launch {
                            repository.updateSettings { it.copy(isMonitoringEnabled = enabled) }
                            if (enabled) {
                                NightMonitorService.start(applicationContext)
                            } else {
                                NightMonitorService.stop(applicationContext)
                                scheduler.cancelInactivityCheck()
                                repository.setPendingScreenOff(null)
                            }
                        }
                    },
                    onUpdateSettings = { transform ->
                        lifecycleScope.launch {
                            repository.updateSettings(transform)
                        }
                    },
                    onCancelScheduledAlarm = {
                        lifecycleScope.launch {
                            scheduler.cancelWakeAlarm()
                            scheduler.cancelInactivityCheck()
                            repository.clearAllRuntimeState()
                            NotificationHelper.cancelScheduledAlarmNotification(applicationContext)
                            NotificationHelper.cancelBackAwakePromptNotification(applicationContext)
                            NightMonitorService.refreshStatus()
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
    }

    private fun refreshPermissions() {
        needsNotificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        } else {
            false
        }
        needsExactAlarmPermission = !scheduler.canScheduleExactAlarms()
        needsFullScreenIntentPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            !getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        } else {
            false
        }
        isAccessibilityEnabled = DozeAccessibilityService.isEnabled()
    }
}
