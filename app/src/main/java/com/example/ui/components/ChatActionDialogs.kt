package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

/**
 * Shared confirmation dialog shown before deleting a chat from the current user's list.
 * Reinforces that per-user deletion keeps the shared conversation and messages intact for others.
 */
@Composable
fun DeleteChatConfirmDialog(
    roomTitle: String,
    isGroup: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isGroup) "Delete group chat?" else "Delete chat?") },
        text = {
            Text(
                if (isGroup) {
                    "This will remove \"$roomTitle\" from your chat list. You will remain a member, and other participants keep the chat and messages."
                } else {
                    "This will remove \"$roomTitle\" from your chat list. Other participants keep the chat and messages. You can undo briefly after deleting."
                }
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_delete_chat_button")
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_delete_chat_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Confirmation dialog for clearing a chat's history locally for this user only.
 * The conversation stays in the chat list and other participants are unaffected.
 */
@Composable
fun ClearChatConfirmDialog(
    roomTitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clear chat?") },
        text = {
            Text(
                "Messages currently in \"$roomTitle\" will be hidden on your device only. The chat stays in your list, and other participants keep all messages."
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_clear_chat_button")
            ) {
                Text("Clear")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_clear_chat_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

/**
 * WhatsApp-style dialog offering separate "Delete for Everyone" (first, when sender-eligible)
 * and "Delete for Me" (second, always available) options for one or more selected messages.
 */
@Composable
fun DeleteMessageOptionsDialog(
    messageCount: Int,
    canDeleteForEveryone: Boolean,
    onDeleteForEveryone: () -> Unit,
    onDeleteForMe: () -> Unit,
    onDismiss: () -> Unit
) {
    val isSingle = messageCount <= 1
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("delete_message_options_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isSingle) "Delete message?" else "Delete $messageCount messages?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (canDeleteForEveryone) {
                        if (isSingle) {
                            "Choose whether to remove this message for everyone or only for you."
                        } else {
                            "Choose whether to remove these messages for everyone or only for you."
                        }
                    } else {
                        if (isSingle) {
                            "This message will be removed only for you. Other participants will keep seeing it."
                        } else {
                            "These messages will be removed only for you. Other participants will keep seeing them."
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canDeleteForEveryone) {
                        Button(
                            onClick = onDeleteForEveryone,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("delete_for_everyone_button")
                        ) {
                            Text("Delete for Everyone", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    OutlinedButton(
                        onClick = onDeleteForMe,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("delete_for_me_button")
                    ) {
                        Text("Delete for Me", fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("cancel_delete_message_button")
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }
    }
}

