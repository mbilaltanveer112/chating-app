package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.security.AppLockController
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricCapability

/**
 * Neutral, full-screen App Lock gate displayed before any chats or private content can appear.
 * Pressing Back moves the task to the background and never dismisses the lock.
 */
@Composable
fun AppLockScreen(
    hasFallbackPin: Boolean,
    onVerifyFallbackPin: (String) -> Boolean,
    onUnlocked: () -> Unit,
    onMoveToBackground: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }

    // Never allow Back button to bypass App Lock.
    BackHandler {
        onMoveToBackground()
    }

    var capability by remember { mutableStateOf(BiometricAuthHelper.checkCapability(context)) }
    var promptTrigger by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pinInput by remember { mutableStateOf("") }
    var showPinFallback by remember { mutableStateOf(false) }

    fun launchSystemAuth() {
        capability = BiometricAuthHelper.checkCapability(context)
        if (activity == null) {
            if (hasFallbackPin) {
                showPinFallback = true
            }
            errorMessage = "Unable to open system authentication prompt right now."
            return
        }
        if (capability != BiometricCapability.AVAILABLE) {
            if (hasFallbackPin) {
                showPinFallback = true
            }
            errorMessage = if (capability == BiometricCapability.NONE_ENROLLED) {
                "Set up a fingerprint or screen lock in Android Settings to unlock with biometrics."
            } else {
                "Biometric or device credential authentication is unavailable on this device."
            }
            return
        }
        errorMessage = null
        BiometricAuthHelper.authenticate(
            activity = activity,
            title = "Unlock PulseChat",
            subtitle = "Use your fingerprint, face, or device PIN",
            onSuccess = {
                errorMessage = null
                pinInput = ""
                onUnlocked()
            },
            onError = { message ->
                errorMessage = message
            }
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var hasAutoPromptedThisResume by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    hasAutoPromptedThisResume = false
                }
                Lifecycle.Event.ON_RESUME -> {
                    capability = BiometricAuthHelper.checkCapability(context)
                    val interactive = AppLockController.isScreenInteractive(context)
                    val keyguardLocked = BiometricAuthHelper.isKeyguardLocked(context)
                    if (
                        !hasAutoPromptedThisResume &&
                        interactive &&
                        !keyguardLocked &&
                        capability == BiometricCapability.AVAILABLE &&
                        !BiometricAuthHelper.isPromptActive
                    ) {
                        hasAutoPromptedThisResume = true
                        launchSystemAuth()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(promptTrigger) {
        capability = BiometricAuthHelper.checkCapability(context)
        val interactive = AppLockController.isScreenInteractive(context)
        val keyguardLocked = BiometricAuthHelper.isKeyguardLocked(context)
        if (capability == BiometricCapability.AVAILABLE) {
            if (promptTrigger > 0 || (interactive && !keyguardLocked && !hasAutoPromptedThisResume)) {
                hasAutoPromptedThisResume = true
                launchSystemAuth()
            }
        } else if (hasFallbackPin) {
            showPinFallback = true
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("app_lock_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 28.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 400.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(84.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "App locked",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                Text(
                    text = "PulseChat is locked",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Verify your identity to access your conversations.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                if (showPinFallback && hasFallbackPin) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(6)
                            pinInput = digits
                            if (digits.length == 6) {
                                if (onVerifyFallbackPin(digits)) {
                                    errorMessage = null
                                    pinInput = ""
                                    onUnlocked()
                                } else {
                                    errorMessage = "Incorrect security PIN. Please try again."
                                    pinInput = ""
                                }
                            }
                        },
                        label = { Text("Enter 6-digit PulseChat PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_lock_fallback_pin_input")
                    )

                    Button(
                        onClick = {
                            if (onVerifyFallbackPin(pinInput)) {
                                errorMessage = null
                                pinInput = ""
                                onUnlocked()
                            } else {
                                errorMessage = "Incorrect security PIN. Please try again."
                                pinInput = ""
                            }
                        },
                        enabled = pinInput.length == 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("app_lock_verify_pin_button")
                    ) {
                        Text("Unlock with PIN")
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                if (capability == BiometricCapability.AVAILABLE) {
                    Button(
                        onClick = { promptTrigger += 1 },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("app_lock_unlock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Unlock")
                    }
                } else {
                    OutlinedButton(
                        onClick = { BiometricAuthHelper.openDeviceSecuritySettings(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("app_lock_open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Open Device Security Settings")
                    }
                }

                if (hasFallbackPin && !showPinFallback && capability == BiometricCapability.AVAILABLE) {
                    OutlinedButton(
                        onClick = { showPinFallback = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("app_lock_use_pin_fallback_button")
                    ) {
                        Text("Use PulseChat PIN instead")
                    }
                }
            }
        }
    }
}
