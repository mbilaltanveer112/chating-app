package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Bottom sheet for managing and inserting saved quick reply snippets into the chat composer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickRepliesBottomSheet(
    replies: List<String>,
    onSelectReply: (String) -> Unit,
    onAddReply: (String) -> Unit,
    onUpdateReply: (String, String) -> Unit = { _, _ -> },
    onDeleteReply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current
    var draftSnippet by remember { mutableStateOf("") }
    var editingOriginal by remember { mutableStateOf<String?>(null) }
    var editingDraft by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("quick_replies_sheet")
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FlashOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Quick Replies",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close quick replies")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draftSnippet,
                    onValueChange = { if (it.length <= 160) draftSnippet = it },
                    placeholder = { Text("Add a new saved reply...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_reply_add_input")
                )
                IconButton(
                    onClick = {
                        val clean = draftSnippet.trim()
                        if (clean.isNotEmpty()) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAddReply(clean)
                            draftSnippet = ""
                        }
                    },
                    enabled = draftSnippet.trim().isNotEmpty(),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("quick_reply_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Save quick reply",
                        tint = if (draftSnippet.trim().isNotEmpty()) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (replies.isEmpty()) {
                Text(
                    text = "No saved replies yet. Add short messages you send often.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                ) {
                    items(replies, key = { it }) { snippet ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectReply(snippet)
                                    onDismiss()
                                }
                                .testTag("quick_reply_item")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = snippet,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        editingOriginal = snippet
                                        editingDraft = snippet
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("quick_reply_edit_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Edit quick reply",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteReply(snippet) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("quick_reply_delete_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete quick reply",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val pendingEdit = editingOriginal
    if (pendingEdit != null) {
        AlertDialog(
            onDismissRequest = { editingOriginal = null },
            title = { Text("Edit Quick Reply") },
            text = {
                OutlinedTextField(
                    value = editingDraft,
                    onValueChange = { if (it.length <= 160) editingDraft = it },
                    label = { Text("Reply text") },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_reply_edit_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = editingDraft.trim()
                        if (clean.isNotEmpty()) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateReply(pendingEdit, clean)
                            editingOriginal = null
                        }
                    },
                    enabled = editingDraft.trim().isNotEmpty(),
                    modifier = Modifier.testTag("quick_reply_edit_save_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingOriginal = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Zero-permission location pin composer. Users type a place name, address, or coordinates
 * and send a safe HTTPS Google Maps link without requesting Android location permissions.
 */
@Composable
fun LocationPinDialog(
    onSendLocationMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var placeQuery by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    val cleanQuery = placeQuery.trim()
    val looksLikeUrl = cleanQuery.startsWith("http://", ignoreCase = true) ||
        cleanQuery.startsWith("https://", ignoreCase = true)
    val mapsUrl = remember(cleanQuery, looksLikeUrl) {
        when {
            cleanQuery.isEmpty() -> ""
            looksLikeUrl -> {
                val safe = LinkExtractor.isSafeWebUrl(cleanQuery)
                val lower = cleanQuery.lowercase()
                val isMapHost = lower.contains("maps.google.") ||
                    lower.contains("google.com/maps") ||
                    lower.contains("maps.app.goo.gl") ||
                    lower.contains("openstreetmap.org") ||
                    lower.contains("maps.apple.com")
                if (safe && isMapHost) cleanQuery else ""
            }
            else -> "https://maps.google.com/?q=${Uri.encode(cleanQuery)}"
        }
    }
    val hasInvalidLink = looksLikeUrl && mapsUrl.isEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.LocationOn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Share Location Pin") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter a place name, address, coordinates, or paste a map link (no GPS permission required).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = placeQuery,
                    onValueChange = { if (it.length <= 260) placeQuery = it },
                    label = { Text("Place, address, coords, or map URL") },
                    isError = hasInvalidLink,
                    supportingText = if (hasInvalidLink) {
                        { Text("Paste a valid HTTPS Google Maps or OpenStreetMap link.") }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("location_pin_place_input")
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { if (it.length <= 120) noteText = it },
                    label = { Text("Label or note (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("location_pin_note_input")
                )
                if (mapsUrl.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = mapsUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val label = noteText.trim().ifBlank {
                        if (looksLikeUrl) "Shared Location" else cleanQuery
                    }
                    onSendLocationMessage("Location: $label\n$mapsUrl")
                    onDismiss()
                },
                enabled = mapsUrl.isNotBlank(),
                modifier = Modifier.testTag("send_location_pin_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Send Pin")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Local message reminder picker sheet allowing quick follow-up reminders stored on-device.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageReminderSheet(
    previewText: String,
    existingReminderEpochMs: Long?,
    onSelectReminderTime: (Long) -> Unit,
    onClearReminder: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeFormat = remember { SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault()) }

    val options = remember {
        val now = System.currentTimeMillis()
        val tomorrow9 = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        listOf(
            "In 30 minutes" to (now + 30L * 60L * 1000L),
            "In 2 hours" to (now + 2L * 60L * 60L * 1000L),
            "In 6 hours" to (now + 6L * 60L * 60L * 1000L),
            "Tomorrow at 9:00 AM" to tomorrow9
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("message_reminder_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Remind Me About This",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            if (previewText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (existingReminderEpochMs != null && existingReminderEpochMs > 0L) {
                Text(
                    text = "Current reminder: ${timeFormat.format(existingReminderEpochMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            HorizontalDivider()

            options.forEach { (label, epochMs) ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onSelectReminderTime(epochMs)
                            onDismiss()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = timeFormat.format(epochMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (existingReminderEpochMs != null) {
                Spacer(modifier = Modifier.height(2.dp))
                OutlinedButton(
                    onClick = {
                        onClearReminder()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Clear Reminder", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
