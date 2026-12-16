package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.security.AppLockConfig
import com.example.security.AppLockTimeout
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricCapability

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppLockSettingsSheet(
    config: AppLockConfig,
    hasFallbackPin: Boolean,
    onVerifyFallbackPin: (String) -> Boolean,
    onUpdateConfig: (AppLockConfig) -> Unit,
    onLockNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val capability = remember(context) { BiometricAuthHelper.checkCapability(context) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showDisablePinDialog by remember { mutableStateOf(false) }

    fun authenticateBeforeDisable(onAuthenticated: () -> Unit) {
        if (activity != null && capability == BiometricCapability.AVAILABLE) {
            BiometricAuthHelper.authenticate(
                activity = activity,
                title = "Disable App Lock",
                subtitle = "Confirm your identity to turn off App Lock",
                onSuccess = onAuthenticated,
                onError = { msg -> statusMessage = msg }
            )
        } else if (hasFallbackPin) {
            showDisablePinDialog = true
        } else {
            onAuthenticated()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "App Lock",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Locks immediately when your screen turns off and hides chats in Recents.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Enable/Disable App Lock
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Require unlock for PulseChat",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Uses fingerprint, Android BiometricPrompt, or device PIN/password.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.enabled,
                        onCheckedChange = { nextEnabled ->
                            statusMessage = null
                            if (nextEnabled) {
                                if (capability != BiometricCapability.AVAILABLE && !hasFallbackPin) {
                                    statusMessage = "Set up a screen lock in Android Settings or a Chat Lock PIN first."
                                } else {
                                    onUpdateConfig(config.copy(enabled = true))
                                }
                            } else {
                                authenticateBeforeDisable {
                                    onUpdateConfig(config.copy(enabled = false))
                                }
                            }
                        },
                        modifier = Modifier.testTag("toggle_app_lock")
                    )
                }
            }

            if (capability != BiometricCapability.AVAILABLE) {
                OutlinedButton(
                    onClick = { BiometricAuthHelper.openDeviceSecuritySettings(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_lock_settings_enroll_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Configure Device Fingerprint / PIN")
                }
            }

            // Auto-lock timeout choices
            Text(
                text = "Auto-lock after leaving app",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    AppLockTimeout.entries.forEachIndexed { index, option ->
                        val selected = config.timeout == option
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = config.enabled) {
                                    onUpdateConfig(config.copy(timeout = option))
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("app_lock_timeout_${option.wireValue}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                enabled = config.enabled,
                                onClick = {
                                    onUpdateConfig(config.copy(timeout = option))
                                }
                            )
                            Column(modifier = Modifier.padding(start = 6.dp)) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (config.enabled) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Text(
                                    text = option.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (index < AppLockTimeout.entries.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }

            // Lock-screen & notification preview privacy
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Show message previews",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Keep OFF to hide decrypted E2EE text on notifications and lock screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.showNotificationPreviews,
                        onCheckedChange = { enabled ->
                            onUpdateConfig(config.copy(showNotificationPreviews = enabled))
                        },
                        modifier = Modifier.testTag("toggle_notification_previews")
                    )
                }
            }

            // Security assurance note
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fingerprint,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "PulseChat never stores your fingerprint, face data, or device PIN. Turning off the screen always locks immediately when App Lock is enabled.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (config.enabled) {
                Button(
                    onClick = {
                        onDismiss()
                        onLockNow()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("lock_now_button")
                ) {
                    Text("Lock Now")
                }
            }
        }
    }

    if (showDisablePinDialog) {
        UnlockSecurityDialog(
            title = "Disable App Lock",
            subtitle = "Enter your 6-digit security PIN to turn off App Lock.",
            biometricEnabled = false,
            hasPinConfigured = hasFallbackPin,
            onVerifyPin = onVerifyFallbackPin,
            onCreatePin = {},
            onUnlocked = {
                showDisablePinDialog = false
                onUpdateConfig(config.copy(enabled = false))
            },
            onDismiss = { showDisablePinDialog = false }
        )
    }
}
