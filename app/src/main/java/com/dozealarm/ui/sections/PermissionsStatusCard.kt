package com.dozealarm.ui.sections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dozealarm.util.PermissionSnapshot

internal data class PermissionItemUi(
    val title: String,
    val granted: Boolean,
    val impactIfMissing: String,
    val actionLabel: String,
    val onFix: () -> Unit
)

internal fun buildPermissionItems(
    permissions: PermissionSnapshot,
    screenOnEnabled: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onRequestFullScreenIntentPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenMiuiPermissions: () -> Unit,
    onOpenAppInfo: () -> Unit
): List<PermissionItemUi> {
    return buildList {
        add(
            PermissionItemUi(
                title = "Notifications",
                granted = permissions.notificationsGranted,
                impactIfMissing = "No live countdown bar, 3m prompts, or wake-up alerts.",
                actionLabel = "Allow",
                onFix = onRequestNotificationPermission
            )
        )
        add(
            PermissionItemUi(
                title = "Exact Alarms",
                granted = permissions.exactAlarmsGranted,
                impactIfMissing = "Morning alarm may be delayed by Android Doze mode.",
                actionLabel = "Allow",
                onFix = onRequestExactAlarmPermission
            )
        )
        add(
            PermissionItemUi(
                title = "Full-Screen Alarms",
                granted = permissions.fullScreenIntentGranted,
                impactIfMissing = "Alarm appears only as a small notification instead of taking over the screen.",
                actionLabel = "Allow",
                onFix = onRequestFullScreenIntentPermission
            )
        )
        if (screenOnEnabled) {
            add(
                PermissionItemUi(
                    title = if (permissions.accessibilityStopped) {
                        "Accessibility stopped by the system"
                    } else {
                        "Touch & Auto-Lock (Accessibility)"
                    },
                    granted = permissions.accessibilityGranted,
                    impactIfMissing = if (permissions.accessibilityStopped) {
                        "Your phone stopped the service (usually its battery manager), so touches are not detected. Restart the phone, then switch it on again."
                    } else {
                        "Cannot detect touches while watching videos or auto-lock the screen."
                    },
                    actionLabel = if (permissions.accessibilityStopped) "Fix" else "Enable",
                    onFix = onOpenAccessibilitySettings
                )
            )
        }
        add(
            PermissionItemUi(
                title = "Unrestricted Battery",
                granted = permissions.batteryUnrestricted,
                impactIfMissing = "Phone's battery saver may kill sleep monitoring overnight.",
                actionLabel = "Open",
                onFix = onOpenAppInfo
            )
        )
        if (permissions.isXiaomiDevice) {
            val missingParts = buildList {
                if (permissions.miuiShowOnLockScreenGranted == false) add("Show on Lock screen")
                if (permissions.miuiBackgroundPopupGranted == false) add("Background pop-up windows")
            }
            val impact = if (missingParts.isNotEmpty()) {
                "Missing ${missingParts.joinToString(" & ")} — HyperOS/MIUI will block full-screen alarm takeover."
            } else {
                "Allows full-screen alarm takeover on both lock screen and normal screen."
            }
            add(
                PermissionItemUi(
                    title = "MIUI Lock-Screen & Pop-up",
                    granted = permissions.miuiAlarmPopupsGranted,
                    impactIfMissing = impact,
                    actionLabel = "Open",
                    onFix = onOpenMiuiPermissions
                )
            )
        }
    }
}

@Composable
fun PermissionsStatusCard(
    permissions: PermissionSnapshot,
    screenOnEnabled: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestExactAlarmPermission: () -> Unit,
    onRequestFullScreenIntentPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenMiuiPermissions: () -> Unit,
    onOpenAppInfo: () -> Unit
) {
    val items = buildPermissionItems(
        permissions = permissions,
        screenOnEnabled = screenOnEnabled,
        onRequestNotificationPermission = onRequestNotificationPermission,
        onRequestExactAlarmPermission = onRequestExactAlarmPermission,
        onRequestFullScreenIntentPermission = onRequestFullScreenIntentPermission,
        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
        onOpenMiuiPermissions = onOpenMiuiPermissions,
        onOpenAppInfo = onOpenAppInfo
    )

    val grantedCount = items.count { it.granted }
    val allGranted = grantedCount == items.size
    var expanded by remember(allGranted) { mutableStateOf(!allGranted) }

    val statusGreen = Color(0xFF10B981)
    val statusAmber = Color(0xFFF59E0B)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (allGranted) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (allGranted) {
                statusGreen.copy(alpha = 0.45f)
            } else {
                statusAmber.copy(alpha = 0.6f)
            }
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row (always visible; tap to expand/collapse)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (allGranted) statusGreen else statusAmber)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (allGranted) {
                                "All permissions ready ($grantedCount/${items.size})"
                            } else {
                                "Permissions ($grantedCount/${items.size} granted)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!allGranted && !expanded) {
                            Text(
                                text = "Tap to see what won't work without missing permissions",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Hide details" else "Show details",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
              Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items.forEach { item ->
                        PermissionItemRow(item)
                    }
                }
              }
            }
        }
    }
}

@Composable
internal fun PermissionItemRow(item: PermissionItemUi) {
    val statusGreen = Color(0xFF10B981)
    val statusAmber = Color(0xFFF59E0B)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {
                    stateDescription = if (item.granted) "Granted" else "Missing"
                },
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (item.granted) Icons.Default.Check else Icons.Default.Warning,
                contentDescription = null,
                tint = if (item.granted) statusGreen else statusAmber,
                modifier = Modifier
                    .padding(end = 10.dp, top = 1.dp)
                    .size(18.dp)
            )
            Column {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (item.granted) "Granted" else item.impactIfMissing,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.granted) {
                        statusGreen.copy(alpha = 0.9f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
        if (!item.granted) {
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = item.onFix) {
                Text(item.actionLabel)
            }
        }
    }
}
