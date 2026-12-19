package com.dozealarm

import android.Manifest
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.dozealarm.alarm.AlarmScheduler
import com.dozealarm.alarm.NotificationHelper
import com.dozealarm.data.SettingsRepository
import com.dozealarm.domain.AlarmRuntimeState
import com.dozealarm.domain.AlarmSettings
import com.dozealarm.service.MonitoringController
import com.dozealarm.service.NightMonitorService
import com.dozealarm.ui.DozeAlarmScreen
import com.dozealarm.ui.onboarding.OnboardingScreen
import com.dozealarm.ui.theme.DozeAlarmTheme
import com.dozealarm.util.PermissionChecker
import com.dozealarm.util.PermissionSnapshot
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var repository: SettingsRepository
    private lateinit var scheduler: AlarmScheduler

    private var permissions by mutableStateOf(PermissionSnapshot())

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
        enableEdgeToEdge()
        repository = SettingsRepository(applicationContext)
        lifecycleScope.launch { repository.ensureOnboardingState() }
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

            val history by repository.historyFlow.collectAsStateWithLifecycle(
                initialValue = emptyList()
            )

            val onboardingDone: Boolean? by repository.onboardingDoneFlow.collectAsStateWithLifecycle(
                initialValue = null
            )

            DozeAlarmTheme(themeMode = settings.themeMode) {
              when (onboardingDone) {
                null -> {
                    // Still reading preferences: show a blank themed surface instead of flashing the wrong screen.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                }
                false -> OnboardingScreen(
                    settings = settings,
                    permissions = permissions,
                    onRequestNotificationPermission = ::requestNotificationPermission,
                    onRequestExactAlarmPermission = ::requestExactAlarmPermission,
                    onRequestFullScreenIntentPermission = ::requestFullScreenIntentPermission,
                    onOpenAccessibilitySettings = ::openAccessibilitySettings,
                    onOpenMiuiPermissions = ::openMiuiPermissions,
                    onOpenAppInfo = ::openAppInfo,
                    onUpdateSettings = { transform ->
                        lifecycleScope.launch { repository.updateSettings(transform) }
                    },
                    onTestAlarm = { scheduler.scheduleTestAlarm(5_000L) },
                    onFinish = { lifecycleScope.launch { repository.setOnboardingDone() } }
                )
                true -> DozeAlarmScreen(
                    settings = settings,
                    runtimeState = runtimeState,
                    history = history,
                    permissions = permissions,
                    onRequestNotificationPermission = ::requestNotificationPermission,
                    onRequestExactAlarmPermission = ::requestExactAlarmPermission,
                    onRequestFullScreenIntentPermission = ::requestFullScreenIntentPermission,
                    onOpenAccessibilitySettings = ::openAccessibilitySettings,
                    onOpenMiuiPermissions = ::openMiuiPermissions,
                    onOpenAppInfo = ::openAppInfo,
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
                            MonitoringController.setEnabled(applicationContext, enabled)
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
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:$packageName")
                }
            )
        }
    }

    private fun requestFullScreenIntentPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivity(
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                    data = Uri.parse("package:$packageName")
                }
            )
        }
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun openMiuiPermissions() {
        startActivity(PermissionChecker.createMiuiOtherPermissionsIntent(this))
    }

    private fun openAppInfo() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            }
        )
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
    }

    private fun refreshPermissions() {
        permissions = PermissionChecker.check(this, scheduler)
    }
}
