package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.security.E2eeCryptoManager

enum class RecoveryDialogTab {
    RESTORE,
    MANAGE
}

/**
 * Dialog for generating/viewing a user's zero-knowledge Chat Recovery Code
 * and restoring encrypted chat history on a new device.
 */
@Composable
fun ChatRecoveryCodeDialog(
    initialTab: RecoveryDialogTab,
    isBackupProtected: Boolean,
    isLockedOnThisDevice: Boolean,
    hasLocalRecoveryCode: Boolean,
    onGenerateRecoveryCode: ((Result<String>) -> Unit) -> Unit,
    onLoadLocalRecoveryCode: ((String?) -> Unit) -> Unit,
    onRestoreWithCode: (String, (Boolean, String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var activeTab by remember { mutableStateOf(initialTab) }
    var codeInput by remember { mutableStateOf("") }
    var generatedCode by remember { mutableStateOf<String?>(null) }
    var savedLocalCode by remember { mutableStateOf<String?>(null) }
    var copiedNotice by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
    var feedbackError by remember { mutableStateOf<String?>(null) }
    var feedbackSuccess by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(hasLocalRecoveryCode) {
        if (hasLocalRecoveryCode) {
            onLoadLocalRecoveryCode { saved -> savedLocalCode = saved }
        }
    }

    val displayedCode = generatedCode ?: savedLocalCode

    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (activeTab == RecoveryDialogTab.RESTORE) {
                            Icons.Rounded.LockOpen
                        } else {
                            Icons.Rounded.Key
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = if (activeTab == RecoveryDialogTab.RESTORE) {
                    "Recover Encrypted Chats"
                } else {
                    "Chat Recovery Code"
                },
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick tab switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val restoreSelected = activeTab == RecoveryDialogTab.RESTORE
                    if (restoreSelected) {
                        Button(
                            onClick = { activeTab = RecoveryDialogTab.RESTORE },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("recovery_tab_restore")
                        ) { Text("Restore") }
                    } else {
                        OutlinedButton(
                            onClick = {
                                feedbackError = null
                                feedbackSuccess = null
                                activeTab = RecoveryDialogTab.RESTORE
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("recovery_tab_restore")
                        ) { Text("Restore") }
                    }
                    if (!restoreSelected) {
                        Button(
                            onClick = { activeTab = RecoveryDialogTab.MANAGE },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("recovery_tab_manage")
                        ) { Text("My Code") }
                    } else {
                        OutlinedButton(
                            onClick = {
                                feedbackError = null
                                feedbackSuccess = null
                                activeTab = RecoveryDialogTab.MANAGE
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("recovery_tab_manage")
                        ) { Text("My Code") }
                    }
                }

                if (activeTab == RecoveryDialogTab.RESTORE) {
                    Text(
                        text = if (isLockedOnThisDevice) {
                            "A protected backup was found for your account. Enter your 20-character recovery code to unlock your past messages on this device."
                        } else {
                            "Enter your saved recovery code to restore your chat encryption keys from your cloud backup and unlock older messages."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { raw ->
                            feedbackError = null
                            codeInput = E2eeCryptoManager.formatRecoveryCode(raw)
                        },
                        label = { Text("Recovery Code") },
                        placeholder = { Text("XXXX-XXXX-XXXX-XXXX-XXXX") },
                        singleLine = true,
                        enabled = !isWorking,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            autoCorrectEnabled = false
                        ),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.sp
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recovery_code_input")
                    )
                } else {
                    Text(
                        text = if (displayedCode != null) {
                            "Keep this secret code somewhere safe. Entering it on any new device unlocks your encrypted chat backup. It is never stored in plain text on the server."
                        } else if (isLockedOnThisDevice) {
                            "Your cloud backup is currently locked by an existing recovery code. Switch to Restore to unlock it, or generate a new code to replace the backup with this device's keys."
                        } else {
                            "Generate a secret recovery code to lock and back up your chat encryption keys. Whenever you sign in on a new phone, enter this code to recover your messages."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (displayedCode != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = displayedCode,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("generated_recovery_code_text")
                            )
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(displayedCode))
                                    copiedNotice = true
                                },
                                modifier = Modifier.testTag("copy_recovery_code_button")
                            ) {
                                Icon(
                                    imageVector = if (copiedNotice) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (copiedNotice) "Copied!" else "Copy Code")
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (isWorking) return@OutlinedButton
                            isWorking = true
                            copiedNotice = false
                            feedbackError = null
                            feedbackSuccess = null
                            onGenerateRecoveryCode { result ->
                                isWorking = false
                                result.onSuccess { code ->
                                    generatedCode = code
                                    savedLocalCode = code
                                    feedbackSuccess = if (isBackupProtected) {
                                        "New recovery code created and backup re-encrypted."
                                    } else {
                                        "Recovery code created! Save it safely."
                                    }
                                }.onFailure { err ->
                                    feedbackError = err.localizedMessage ?: "Couldn't save recovery code."
                                }
                            }
                        },
                        enabled = !isWorking,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("generate_recovery_code_button")
                    ) {
                        if (isWorking) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Encrypting backup...")
                        } else {
                            Icon(
                                imageVector = if (displayedCode == null) Icons.Rounded.Key else Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (displayedCode == null) "Generate Recovery Code" else "Generate New Code")
                        }
                    }
                }

                if (feedbackError != null) {
                    Text(
                        text = feedbackError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (feedbackSuccess != null) {
                    Text(
                        text = feedbackSuccess.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            if (activeTab == RecoveryDialogTab.RESTORE) {
                Button(
                    onClick = {
                        if (isWorking) return@Button
                        isWorking = true
                        feedbackError = null
                        feedbackSuccess = null
                        onRestoreWithCode(codeInput) { ok, message ->
                            isWorking = false
                            if (ok) {
                                feedbackSuccess = message
                                onDismiss()
                            } else {
                                feedbackError = message
                            }
                        }
                    },
                    enabled = !isWorking && E2eeCryptoManager.normalizeRecoveryCode(codeInput).length >= 12,
                    modifier = Modifier.testTag("submit_recovery_code_button")
                ) {
                    if (isWorking) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Recover Chats")
                }
            } else {
                Button(
                    onClick = onDismiss,
                    enabled = !isWorking,
                    modifier = Modifier.testTag("close_recovery_code_dialog_button")
                ) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            if (activeTab == RecoveryDialogTab.RESTORE) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isWorking
                ) {
                    Text("Cancel")
                }
            }
        }
    )
}
