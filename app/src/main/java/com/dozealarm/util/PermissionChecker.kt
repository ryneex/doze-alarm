package com.dozealarm.util

import android.Manifest
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.dozealarm.alarm.AlarmScheduler
import com.dozealarm.service.DozeAccessibilityService

data class PermissionSnapshot(
    val notificationsGranted: Boolean = true,
    val exactAlarmsGranted: Boolean = true,
    val fullScreenIntentGranted: Boolean = true,
    val accessibilityGranted: Boolean = false,
    val accessibilityStopped: Boolean = false,
    val batteryUnrestricted: Boolean = true,
    val isXiaomiDevice: Boolean = false,
    val miuiShowOnLockScreenGranted: Boolean? = null,
    val miuiBackgroundPopupGranted: Boolean? = null
) {
    val miuiAlarmPopupsGranted: Boolean
        get() = !isXiaomiDevice ||
            (miuiShowOnLockScreenGranted != false && miuiBackgroundPopupGranted != false)
}

object PermissionChecker {

    private const val MIUI_OP_SHOW_ON_LOCK_SCREEN = 10020
    private const val MIUI_OP_BACKGROUND_START_ACTIVITY = 10021

    fun check(context: Context, scheduler: AlarmScheduler): PermissionSnapshot {
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val exactAlarmsGranted = scheduler.canScheduleExactAlarms()

        val fullScreenIntentGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        } else {
            true
        }

        val accessibilityGranted = DozeAccessibilityService.isEnabled()
        val accessibilityStopped = AccessibilityHealth.isStopped(
            listed = isAccessibilityListed(context),
            connected = accessibilityGranted
        )
        val batteryUnrestricted = context.getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        val isXiaomi = isXiaomiFamily()

        val miuiLockScreen = if (isXiaomi) checkMiuiOp(context, MIUI_OP_SHOW_ON_LOCK_SCREEN) else null
        val miuiBgPopup = if (isXiaomi) checkMiuiOp(context, MIUI_OP_BACKGROUND_START_ACTIVITY) else null

        return PermissionSnapshot(
            notificationsGranted = notificationsGranted,
            exactAlarmsGranted = exactAlarmsGranted,
            fullScreenIntentGranted = fullScreenIntentGranted,
            accessibilityGranted = accessibilityGranted,
            accessibilityStopped = accessibilityStopped,
            batteryUnrestricted = batteryUnrestricted,
            isXiaomiDevice = isXiaomi,
            miuiShowOnLockScreenGranted = miuiLockScreen,
            miuiBackgroundPopupGranted = miuiBgPopup
        )
    }

    fun isAccessibilityListed(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )
        return AccessibilityHealth.isListed(
            enabled,
            context.packageName,
            DozeAccessibilityService::class.java.name
        )
    }

    fun isXiaomiFamily(): Boolean {
        val brand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        return brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco")
    }

    /**
     * Reads Xiaomi/HyperOS proprietary AppOps (10020 = Show on Lock screen,
     * 10021 = Display pop-up windows while running in the background).
     * Returns null if unavailable on this ROM/Android version.
     */
    private fun checkMiuiOp(context: Context, opCode: Int): Boolean? {
        return runCatching {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val method = AppOpsManager::class.java.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java
            )
            val result = method.invoke(appOps, opCode, Process.myUid(), context.packageName) as Int
            result == AppOpsManager.MODE_ALLOWED
        }.getOrNull()
    }

    fun createMiuiOtherPermissionsIntent(context: Context): Intent {
        val miuiIntent = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            putExtra("extra_pkgname", context.packageName)
        }
        return if (miuiIntent.resolveActivity(context.packageManager) != null) {
            miuiIntent
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
    }
}
