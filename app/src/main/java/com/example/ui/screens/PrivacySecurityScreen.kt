package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BlockHistoryEvent
import com.example.data.model.BlockedUserRecord
import com.example.data.model.ChatLockConfig
import com.example.data.model.ChatRoom
import com.example.data.model.PrivacySettings
import com.example.data.model.ReportCategory
import com.example.data.model.ReportStatus
import com.example.data.model.SpamGuardState
import com.example.data.model.TwoStepSecurityConfig
import com.example.data.model.UserReport
import com.example.security.AppLockConfig
import com.example.security.LocalE2eeKeyMaterial
import com.example.ui.components.AppLockSettingsSheet
import com.example.ui.components.ChatRecoveryCodeDialog
import com.example.ui.components.DisappearingTimerDialog
import com.example.ui.components.KeyBackupHealthCard
import com.example.ui.components.LinkedDevicesSheet
import com.example.ui.components.RecoveryDialogTab
import com.example.ui.components.ReportDialog
import com.example.ui.components.SafetyNumberDialog
import com.example.ui.components.TwoStepSetupDialog
import com.example.ui.components.UnlockSecurityDialog
import com.example.ui.viewmodel.PulseChatViewModel
import com.google.firebase.Timestamp

private enum class VisibilityTarget {
    LAST_SEEN,
    ONLINE_STATUS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySecurityScreen(
    currentUserId: String,
    privacySettings: PrivacySettings,
    twoStepConfig: TwoStepSecurityConfig?,
    chatLockConfig: ChatLockConfig,
    spamGuardState: SpamGuardState,
    blockedUsers: List<BlockedUserRecord>,
    blockHistory: List<BlockHistoryEvent>,
    localE2eeMaterial: LocalE2eeKeyMaterial?,
    allChats: List<ChatRoom>,
    myReports: List<UserReport>,
    isAdmin: Boolean,
    adminReports: List<UserReport>,
    lockedVaultUnlocked: Boolean,
    hasAnySecurityPin: Boolean,
    appLockConfig: AppLockConfig = AppLockConfig(),
    initialSection: String? = null,
    onSensitiveScreenChanged: (Boolean) -> Unit,
    onUpdatePrivacySettings: ((PrivacySettings) -> PrivacySettings) -> Unit,
    onUpdateAppLockConfig: (AppLockConfig) -> Unit = {},
    onLockAppNow: () -> Unit = {},
    onEnableTwoStep: (String, String, (String) -> Unit) -> Unit,
    onDisableTwoStep: (String, (Boolean) -> Unit) -> Unit,
    onSetChatLockPin: (String) -> Unit,
    onSetChatLockBiometric: (Boolean) -> Unit,
    onVerifyChatLockPin: (String) -> Boolean,
    onSetLockedVaultUnlocked: (Boolean) -> Unit,
    onToggleChatLocked: (String) -> Unit,
    onOpenLockedChat: (ChatRoom) -> Unit,
    onUnblockUser: (String, String) -> Unit,
    onRotateE2eeKeys: () -> Unit,
    recoveryBackupState: PulseChatViewModel.RecoveryBackupUiState = PulseChatViewModel.RecoveryBackupUiState(),
    onGenerateRecoveryCode: ((Result<String>) -> Unit) -> Unit = { it(Result.failure(IllegalStateException("Unavailable"))) },
    onLoadLocalRecoveryCode: ((String?) -> Unit) -> Unit = { it(null) },
    onRestoreWithRecoveryCode: (String, (Boolean, String) -> Unit) -> Unit = { _, cb -> cb(false, "Unavailable") },
    activeSessions: Map<String, Timestamp> = emptyMap(),
    currentDeviceId: String = "",
    onRemoveSession: (String) -> Unit = {},
    onSignOutOtherSessions: () -> Unit = {},
    readReceiptsEnabled: Boolean = true,
    onToggleReadReceipts: (Boolean) -> Unit = {},
    onNotify: (String) -> Unit = {},
    onSubmitProblemReport: (ReportCategory, String, (String) -> Unit) -> Unit,
    onAdminReviewReport: (String, ReportStatus, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    DisposableEffect(Unit) {
        onSensitiveScreenChanged(true)
        onDispose {
            onSensitiveScreenChanged(false)
        }
    }

    var showE2eeDialog by remember { mutableStateOf(false) }
    var showRecoveryCodeDialog by remember { mutableStateOf(false) }
    var recoveryInitialTab by remember { mutableStateOf(RecoveryDialogTab.MANAGE) }
    var showBlockedSheet by remember { mutableStateOf(false) }
    var showReportsSheet by remember { mutableStateOf(false) }
    var showProblemReportDialog by remember { mutableStateOf(false) }
    var showTwoStepSetup by remember { mutableStateOf(false) }
    var showTwoStepDisableDialog by remember { mutableStateOf(false) }
    var showDefaultDisappearDialog by remember { mutableStateOf(false) }
    var showLockedVaultGate by remember { mutableStateOf(initialSection == "locked_chats" && !lockedVaultUnlocked) }
    var showLockedVaultSheet by remember { mutableStateOf(initialSection == "locked_chats" && lockedVaultUnlocked) }
    var showChatLockPinDialog by remember { mutableStateOf(false) }
    var visibilityTarget by remember { mutableStateOf<VisibilityTarget?>(null) }
    var showScreenshotSheet by remember { mutableStateOf(false) }
    var showSpamSheet by remember { mutableStateOf(false) }
    var showAppLockSheet by remember { mutableStateOf(false) }
    var showLinkedDevicesSheet by remember { mutableStateOf(false) }
    var reviewingReport by remember { mutableStateOf<UserReport?>(null) }

    val lockedChats = remember(allChats, chatLockConfig.lockedChatIds) {
        val ids = chatLockConfig.lockedChatIds.toSet()
        allChats.filter { ids.contains(it.id) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("privacy_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text("Privacy & Security", fontWeight = FontWeight.Bold)
                        Text(
                            text = "Server-managed encryption, locks & protection",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Security Overview Banner
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Server-Managed Encryption Active",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${lockedChats.size} locked • ${blockedUsers.size} blocked • 2FA ${if (twoStepConfig?.enabled == true) "On" else "Off"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 1. Encryption & Admin Access (Honest Disclosure)
            SecuritySectionCard(title = "Encryption & Admin Access") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EnhancedEncryption,
                            contentDescription = "Server-managed encryption",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Account-Protected Encryption",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Your messages are protected while sending and while stored. " +
                            "When standard server protection is active, authorized safety admins can review content for moderation and security, and every review is logged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val consentLabel = when (privacySettings.migrationConsentStatus) {
                        "accepted" -> "Accepted — older messages can be upgraded"
                        "declined" -> "Declined — older messages stay as they are"
                        else -> "Pending your decision"
                    }
                    Text(
                        text = "Older message upgrade preference: $consentLabel",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                onUpdatePrivacySettings {
                                    it.copy(
                                        e2eeEnabled = false,
                                        encryptionPolicyVersion = "server_managed_v1",
                                        migrationConsentStatus = "declined"
                                    )
                                }
                            },
                            modifier = Modifier.testTag("btn_decline_migration_consent")
                        ) {
                            Text("Keep As-Is")
                        }
                        Button(
                            onClick = {
                                onUpdatePrivacySettings {
                                    it.copy(
                                        e2eeEnabled = false,
                                        encryptionPolicyVersion = "server_managed_v1",
                                        adminAccessDisclosureAcceptedAtEpochMs = System.currentTimeMillis(),
                                        migrationConsentStatus = "accepted"
                                    )
                                }
                            },
                            modifier = Modifier.testTag("btn_accept_migration_consent")
                        ) {
                            Text("Accept & Upgrade")
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityNavRow(
                    icon = Icons.Rounded.Key,
                    title = "Encryption Key Backup",
                    subtitle = localE2eeMaterial?.let {
                        "Key v${it.keyVersion} • ${it.keyFingerprint}"
                    } ?: "Setting up keys...",
                    onClick = { showE2eeDialog = true },
                    testTag = "row_e2ee_details"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityNavRow(
                    icon = Icons.Rounded.LockOpen,
                    title = "Chat Recovery Code",
                    subtitle = when {
                        recoveryBackupState.isLockedOnThisDevice ->
                            "Protected backup found — tap to enter code & unlock old chats"
                        recoveryBackupState.isBackupProtected && recoveryBackupState.hasLocalRecoveryCode ->
                            "Protected (${recoveryBackupState.protectedKeyCount} keys) • Tap to view or restore"
                        recoveryBackupState.isBackupProtected ->
                            "Protected backup active • Tap to restore or manage"
                        else ->
                            "Create a secret code to recover chats on any new device"
                    },
                    onClick = {
                        recoveryInitialTab = if (recoveryBackupState.isLockedOnThisDevice) {
                            RecoveryDialogTab.RESTORE
                        } else {
                            RecoveryDialogTab.MANAGE
                        }
                        showRecoveryCodeDialog = true
                    },
                    testTag = "row_chat_recovery_code"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                KeyBackupHealthCard(
                    localE2eeMaterial = localE2eeMaterial,
                    recoveryBackupState = recoveryBackupState,
                    onManageRecovery = {
                        recoveryInitialTab = if (recoveryBackupState.isLockedOnThisDevice) {
                            RecoveryDialogTab.RESTORE
                        } else {
                            RecoveryDialogTab.MANAGE
                        }
                        showRecoveryCodeDialog = true
                    },
                    onCopiedFingerprint = { onNotify("Public key fingerprint copied") }
                )
            }

            // 2. Chat Privacy & Presence
            SecuritySectionCard(title = "Messaging & Presence Privacy") {
                SecurityNavRow(
                    icon = Icons.Rounded.Visibility,
                    title = "Last Seen",
                    subtitle = privacySettings.lastSeenVisibilityEnum.label,
                    onClick = { visibilityTarget = VisibilityTarget.LAST_SEEN },
                    testTag = "row_last_seen_visibility"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityNavRow(
                    icon = Icons.Rounded.NotificationsOff,
                    title = "Online Status",
                    subtitle = privacySettings.onlineVisibilitySetting.label,
                    onClick = { visibilityTarget = VisibilityTarget.ONLINE_STATUS },
                    testTag = "row_online_visibility"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityNavRow(
                    icon = Icons.Rounded.Timer,
                    title = "Disappearing Messages",
                    subtitle = "Default for new chats: ${privacySettings.defaultDisappearingOption.label}",
                    onClick = { showDefaultDisappearDialog = true },
                    testTag = "row_default_disappearing"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityNavRow(
                    icon = Icons.Rounded.Screenshot,
                    title = "Screenshot Protection",
                    subtitle = privacySettings.screenshotModeEnum.label,
                    onClick = { showScreenshotSheet = true },
                    testTag = "row_screenshot_protection"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityToggleRow(
                    icon = Icons.Rounded.VisibilityOff,
                    title = "Hide Message Previews",
                    subtitle = if (!appLockConfig.showNotificationPreviews) {
                        "On • Notifications hide decrypted message text"
                    } else {
                        "Off • Notifications show message snippets"
                    },
                    checked = !appLockConfig.showNotificationPreviews,
                    onCheckedChange = { hide ->
                        onUpdateAppLockConfig(appLockConfig.copy(showNotificationPreviews = !hide))
                    },
                    testTag = "toggle_hide_notification_previews"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityToggleRow(
                    icon = Icons.Rounded.DoneAll,
                    title = "Read Receipts",
                    subtitle = if (readReceiptsEnabled) {
                        "On • Others see blue ticks when you read messages"
                    } else {
                        "Off • Saved on this device; read ticks won't be sent"
                    },
                    checked = readReceiptsEnabled,
                    onCheckedChange = onToggleReadReceipts,
                    testTag = "toggle_read_receipts"
                )
            }

            // 3. App Lock, Chat Lock & Two-Step Verification
            SecuritySectionCard(title = "Locks & Account Security") {
                SecurityNavRow(
                    icon = Icons.Rounded.Fingerprint,
                    title = "App Lock",
                    subtitle = if (appLockConfig.enabled) {
                        "Enabled • ${appLockConfig.timeout.label} • Locks on screen off"
                    } else {
                        "Off • Lock PulseChat with fingerprint or device PIN"
                    },
                    onClick = { showAppLockSheet = true },
                    testTag = "row_app_lock"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityNavRow(
                    icon = Icons.Rounded.Lock,
                    title = "Locked Chats",
                    subtitle = "${lockedChats.size} hidden conversation(s) protected by biometrics or PIN",
                    onClick = {
                        if (lockedVaultUnlocked) {
                            showLockedVaultSheet = true
                        } else {
                            showLockedVaultGate = true
                        }
                    },
                    testTag = "row_locked_chats"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityNavRow(
                    icon = Icons.Rounded.PhonelinkLock,
                    title = "Two-Step Verification",
                    subtitle = if (twoStepConfig?.enabled == true) {
                        "Enabled • New-device PIN & recovery code active"
                    } else {
                        "Off • Add a 6-digit PIN for new device sign-ins"
                    },
                    onClick = {
                        if (twoStepConfig?.enabled == true) {
                            showTwoStepDisableDialog = true
                        } else {
                            showTwoStepSetup = true
                        }
                    },
                    testTag = "row_two_step_verification"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityNavRow(
                    icon = Icons.Rounded.Devices,
                    title = "Linked Devices",
                    subtitle = "${activeSessions.size.coerceAtLeast(1)} active session(s) • Review or sign out devices",
                    onClick = { showLinkedDevicesSheet = true },
                    testTag = "row_linked_devices"
                )
            }

            // 4. Blocking, Spam & Reporting
            SecuritySectionCard(title = "Safety, Spam & Reporting") {
                SecurityNavRow(
                    icon = Icons.Rounded.Block,
                    title = "Blocked Contacts",
                    subtitle = "${blockedUsers.size} blocked user(s) • History logged",
                    onClick = { showBlockedSheet = true },
                    testTag = "row_blocked_contacts"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityNavRow(
                    icon = Icons.Rounded.Security,
                    title = "Spam Protection",
                    subtitle = buildString {
                        append(privacySettings.spamProtectionLevelEnum.label)
                        val now = System.currentTimeMillis()
                        if (spamGuardState.restrictedUntilEpochMs > now) {
                            val sec = ((spamGuardState.restrictedUntilEpochMs - now) / 1000L).coerceAtLeast(1L)
                            append(" • Cooldown active (${sec}s)")
                        }
                    },
                    onClick = { showSpamSheet = true },
                    testTag = "row_spam_protection"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityNavRow(
                    icon = Icons.Rounded.ReportProblem,
                    title = "Report a Problem",
                    subtitle = "Submit security, abuse, or bug reports (${myReports.size} submitted)",
                    onClick = { showProblemReportDialog = true },
                    testTag = "row_report_problem"
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                SecurityNavRow(
                    icon = Icons.Rounded.AdminPanelSettings,
                    title = if (isAdmin) "Report Center & Admin Review" else "My Submitted Reports",
                    subtitle = if (isAdmin) {
                        "${adminReports.count { it.statusEnum == ReportStatus.PENDING }} pending review"
                    } else {
                        "Track status updates from our moderation team"
                    },
                    onClick = { showReportsSheet = true },
                    testTag = "row_reports_center"
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showE2eeDialog) {
        SafetyNumberDialog(
            peerName = "Your Account",
            safetyNumber = "",
            myKeyFingerprint = localE2eeMaterial?.keyFingerprint.orEmpty(),
            myKeyVersion = localE2eeMaterial?.keyVersion ?: 1,
            peerHasKeyBundle = false,
            onRotateKeys = onRotateE2eeKeys,
            onDismiss = { showE2eeDialog = false }
        )
    }

    if (showRecoveryCodeDialog) {
        ChatRecoveryCodeDialog(
            initialTab = recoveryInitialTab,
            isBackupProtected = recoveryBackupState.isBackupProtected,
            isLockedOnThisDevice = recoveryBackupState.isLockedOnThisDevice,
            hasLocalRecoveryCode = recoveryBackupState.hasLocalRecoveryCode,
            onGenerateRecoveryCode = onGenerateRecoveryCode,
            onLoadLocalRecoveryCode = onLoadLocalRecoveryCode,
            onRestoreWithCode = onRestoreWithRecoveryCode,
            onDismiss = { showRecoveryCodeDialog = false }
        )
    }

    val activeVisibilityTarget = visibilityTarget
    if (activeVisibilityTarget == VisibilityTarget.LAST_SEEN) {
        VisibilityPickerDialog(
            title = "Who can see my Last Seen",
            selected = privacySettings.lastSeenVisibilityEnum,
            onSelect = { choice ->
                onUpdatePrivacySettings { prev ->
                    prev.copy(lastSeenVisibility = choice.wireValue)
                }
                visibilityTarget = null
            },
            onDismiss = { visibilityTarget = null }
        )
    } else if (activeVisibilityTarget == VisibilityTarget.ONLINE_STATUS) {
        OnlineVisibilityPickerDialog(
            title = "Who can see when I'm Online",
            selected = privacySettings.onlineVisibilitySetting,
            onSelect = { choice ->
                onUpdatePrivacySettings { prev ->
                    prev.copy(onlineVisibility = choice.wireValue)
                }
                visibilityTarget = null
            },
            onDismiss = { visibilityTarget = null }
        )
    }

    if (showDefaultDisappearDialog) {
        DisappearingTimerDialog(
            title = "Default Disappearing Timer",
            subtitle = "Automatically apply this message expiration timer when starting new direct chats.",
            currentDurationSeconds = privacySettings.defaultDisappearingSeconds,
            onSelectDuration = { seconds ->
                onUpdatePrivacySettings { it.copy(defaultDisappearingSeconds = seconds) }
            },
            onDismiss = { showDefaultDisappearDialog = false }
        )
    }

    if (showScreenshotSheet) {
        ScreenshotProtectionSheet(
            currentMode = privacySettings.screenshotModeEnum,
            onSelectMode = { mode ->
                onUpdatePrivacySettings { it.copy(screenshotMode = mode.wireValue) }
            },
            onDismiss = { showScreenshotSheet = false }
        )
    }

    if (showSpamSheet) {
        SpamProtectionSheet(
            currentLevel = privacySettings.spamProtectionLevelEnum,
            spamGuardState = spamGuardState,
            onSelectLevel = { level ->
                onUpdatePrivacySettings { it.copy(spamProtectionLevel = level.wireValue) }
            },
            onDismiss = { showSpamSheet = false }
        )
    }

    if (showAppLockSheet) {
        AppLockSettingsSheet(
            config = appLockConfig,
            hasFallbackPin = hasAnySecurityPin,
            onVerifyFallbackPin = onVerifyChatLockPin,
            onUpdateConfig = onUpdateAppLockConfig,
            onLockNow = onLockAppNow,
            onDismiss = { showAppLockSheet = false }
        )
    }

    if (showLinkedDevicesSheet) {
        LinkedDevicesSheet(
            sessions = activeSessions,
            currentDeviceId = currentDeviceId,
            onRemoveSession = onRemoveSession,
            onSignOutOtherSessions = onSignOutOtherSessions,
            onDismiss = { showLinkedDevicesSheet = false }
        )
    }

    if (showTwoStepSetup) {
        TwoStepSetupDialog(
            initialRecoveryEmail = twoStepConfig?.recoveryEmail.orEmpty(),
            onSubmit = onEnableTwoStep,
            onDismiss = { showTwoStepSetup = false }
        )
    }

    if (showTwoStepDisableDialog) {
        DisableTwoStepDialog(
            onConfirmDisable = { pin, done ->
                onDisableTwoStep(pin) { ok ->
                    done(ok)
                    if (ok) showTwoStepDisableDialog = false
                }
            },
            onDismiss = { showTwoStepDisableDialog = false }
        )
    }

    if (showLockedVaultGate) {
        UnlockSecurityDialog(
            title = "Unlock Locked Chats",
            subtitle = "Authenticate with biometrics or your security PIN to open hidden conversations.",
            biometricEnabled = chatLockConfig.biometricEnabled,
            hasPinConfigured = hasAnySecurityPin,
            onVerifyPin = onVerifyChatLockPin,
            onCreatePin = onSetChatLockPin,
            onUnlocked = {
                onSetLockedVaultUnlocked(true)
                showLockedVaultGate = false
                showLockedVaultSheet = true
            },
            onDismiss = { showLockedVaultGate = false }
        )
    }

    if (showLockedVaultSheet) {
        LockedChatsVaultSheet(
            currentUserId = currentUserId,
            lockedChats = lockedChats,
            biometricEnabled = chatLockConfig.biometricEnabled,
            hasCustomPin = chatLockConfig.lockPinHash.isNotBlank(),
            onToggleBiometric = onSetChatLockBiometric,
            onChangePinClick = { showChatLockPinDialog = true },
            onOpenChat = { room ->
                showLockedVaultSheet = false
                onOpenLockedChat(room)
            },
            onUnlockChat = onToggleChatLocked,
            onLockVault = {
                onSetLockedVaultUnlocked(false)
                showLockedVaultSheet = false
            },
            onDismiss = { showLockedVaultSheet = false }
        )
    }

    if (showChatLockPinDialog) {
        SetChatLockPinDialog(
            onSavePin = { pin ->
                onSetChatLockPin(pin)
                showChatLockPinDialog = false
            },
            onDismiss = { showChatLockPinDialog = false }
        )
    }

    if (showBlockedSheet) {
        BlockedContactsSheet(
            blockedUsers = blockedUsers,
            blockHistory = blockHistory,
            onUnblock = onUnblockUser,
            onDismiss = { showBlockedSheet = false }
        )
    }

    if (showProblemReportDialog) {
        ReportDialog(
            title = "Report a Problem",
            targetUserName = "",
            initialCategory = ReportCategory.PROBLEM,
            onSubmit = { cat, desc, done ->
                onSubmitProblemReport(cat, desc, done)
            },
            onDismiss = { showProblemReportDialog = false }
        )
    }

    if (showReportsSheet) {
        ReportsCenterSheet(
            isAdmin = isAdmin,
            myReports = myReports,
            adminReports = adminReports,
            onInspectForReview = { report -> reviewingReport = report },
            onDismiss = { showReportsSheet = false }
        )
    }

    val targetReview = reviewingReport
    if (targetReview != null && isAdmin) {
        AdminReviewDialog(
            report = targetReview,
            onSubmitReview = { status, notes ->
                onAdminReviewReport(targetReview.id, status, notes)
                reviewingReport = null
            },
            onDismiss = { reviewingReport = null }
        )
    }
}
