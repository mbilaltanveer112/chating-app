package com.example.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.firebase.Timestamp

data class ActiveSessionItem(
    val deviceKey: String,
    val displayLabel: String,
    val lastActiveMs: Long,
    val isCurrentDevice: Boolean,
    val isRecentlyActive: Boolean
)

/**
 * Pure helper to map Firestore `activeSessions` timestamps into sorted user-friendly device rows.
 */
object ActiveSessionFormatter {
    const val ACTIVE_WINDOW_MS = 5 * 60 * 1000L

    fun sanitizeKey(deviceId: String): String =
        deviceId.trim()
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .ifBlank { "primary" }
            .take(40)

    fun buildSessionList(
        rawSessions: Map<String, Timestamp>,
        currentDeviceId: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<ActiveSessionItem> {
        val currentKey = sanitizeKey(currentDeviceId)
        val items = mutableListOf<ActiveSessionItem>()
        val seenKeys = mutableSetOf<String>()

        rawSessions.forEach { (key, ts) ->
            val lastMs = ts.toDate().time
            val isCurrent = key == currentKey
            seenKeys.add(key)
            items.add(
                ActiveSessionItem(
                    deviceKey = key,
                    displayLabel = formatDeviceLabel(key, isCurrent),
                    lastActiveMs = lastMs,
                    isCurrentDevice = isCurrent,
                    isRecentlyActive = isCurrent || (nowMs - lastMs) <= ACTIVE_WINDOW_MS
                )
            )
        }

        if (currentKey !in seenKeys) {
            items.add(
                ActiveSessionItem(
                    deviceKey = currentKey,
                    displayLabel = formatDeviceLabel(currentKey, isCurrent = true),
                    lastActiveMs = nowMs,
                    isCurrentDevice = true,
                    isRecentlyActive = true
                )
            )
        }

        return items.sortedWith(
            compareByDescending<ActiveSessionItem> { it.isCurrentDevice }
                .thenByDescending { it.lastActiveMs }
        )
    }

    fun formatDeviceLabel(deviceKey: String, isCurrent: Boolean): String {
        if (isCurrent) return "This Android device"
        val clean = deviceKey.removePrefix("dev_").take(8).uppercase()
        return if (deviceKey == "primary") "Primary session" else "Linked device ($clean)"
    }

    fun formatLastActive(item: ActiveSessionItem, nowMs: Long = System.currentTimeMillis()): String {
        if (item.isCurrentDevice) return "Active now"
        if (item.lastActiveMs <= 0L) return "Recent activity"
        val diff = (nowMs - item.lastActiveMs).coerceAtLeast(0L)
        if (diff < 60_000L) return "Active just now"
        return "Last active " + DateUtils.getRelativeTimeSpanString(
            item.lastActiveMs,
            nowMs,
            DateUtils.MINUTE_IN_MILLIS
        ).toString()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkedDevicesSheet(
    sessions: Map<String, Timestamp>,
    currentDeviceId: String,
    onRemoveSession: (String) -> Unit,
    onSignOutOtherSessions: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sessionItems = remember(sessions, currentDeviceId) {
        ActiveSessionFormatter.buildSessionList(sessions, currentDeviceId)
    }
    val otherCount = sessionItems.count { !it.isCurrentDevice }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("linked_devices_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Devices,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Linked Devices",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${sessionItems.size} active session(s) on your account",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close linked devices")
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Your account presence and device list sync privately with your profile. Removing an unrecognized device revokes its active session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                ) {
                    items(sessionItems, key = { it.deviceKey }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (item.isCurrentDevice) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (item.isCurrentDevice) {
                                            Icons.Rounded.PhoneAndroid
                                        } else {
                                            Icons.Rounded.Devices
                                        },
                                        contentDescription = null,
                                        tint = if (item.isCurrentDevice) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.displayLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.isCurrentDevice) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                        ) {
                                            Text(
                                                text = "Current",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = ActiveSessionFormatter.formatLastActive(item),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (item.isRecentlyActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            if (!item.isCurrentDevice) {
                                IconButton(
                                    onClick = { onRemoveSession(item.deviceKey) },
                                    modifier = Modifier.testTag("remove_session_${item.deviceKey}")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = "Remove ${item.displayLabel}",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        if (item != sessionItems.last()) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
                        }
                    }
                }
            }

            if (otherCount > 0) {
                OutlinedButton(
                    onClick = onSignOutOtherSessions,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("sign_out_other_sessions_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out $otherCount Other Device(s)")
                }
            } else {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Only this device is currently active on your PulseChat account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
