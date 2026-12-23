package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import com.example.data.model.UserPrivate
import com.example.ui.auth.AccountPasswordSecurityCard
import com.example.ui.auth.ChangePasswordDialog
import com.example.ui.auth.LinkUsernameDialog
import com.example.ui.auth.signOutUser
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ChatExtrasState
import com.example.data.local.ChatExtrasStore
import com.example.ui.components.ChatTextSizePreset
import com.example.ui.components.ChatTextSizeSheet
import com.example.ui.components.ChatWallpaperCanvas
import com.example.ui.components.ChatWallpaperPickerSheet
import com.example.ui.components.LocalStorageManagerSheet
import com.example.ui.components.ProfileShareQrSheet
import com.example.ui.components.UserAvatar
import com.example.ui.theme.ChatThemePreference
import com.example.util.MediaUtils
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    privateUser: UserPrivate?,
    twoStepEnabled: Boolean = false,
    lockedChatsCount: Int = 0,
    blockedUsersCount: Int = 0,
    isAdmin: Boolean = false,
    onOpenAdminPanel: () -> Unit = {},
    onOpenPrivacySecurity: () -> Unit = {},
    onSaveProfile: (String, String, Bitmap?) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    defaultChatTheme: ChatThemePreference = ChatThemePreference.Default,
    onUpdateDefaultChatTheme: (ChatThemePreference?) -> Unit = {},
    onChangePassword: (String, String, (Result<Unit>) -> Unit) -> Unit = { _, _, cb ->
        cb(Result.failure(IllegalStateException("Password change unavailable")))
    },
    onLinkUsername: (String, String, String, (Result<Unit>) -> Unit) -> Unit = { _, _, _, cb ->
        cb(Result.failure(IllegalStateException("Username linking unavailable")))
    },
    onBeforeSignOut: suspend () -> Unit = {},
    onSignedOut: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var displayName by remember { mutableStateOf(privateUser?.displayName.orEmpty()) }
    var bio by remember { mutableStateOf(privateUser?.bio.orEmpty()) }
    var pendingAvatarBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showLinkUsernameDialog by remember { mutableStateOf(false) }
    var isPasswordActionLoading by remember { mutableStateOf(false) }
    var passwordActionError by remember { mutableStateOf<String?>(null) }
    var showWallpaperPicker by remember { mutableStateOf(false) }
    var showProfileQrSheet by remember { mutableStateOf(false) }
    var showTextSizeSheet by remember { mutableStateOf(false) }
    var showStorageSheet by remember { mutableStateOf(false) }
    val profileUserId = privateUser?.userId.orEmpty()
    val chatExtrasStore = remember(context) { ChatExtrasStore(context.applicationContext) }
    val chatExtras by chatExtrasStore.observe(profileUserId).collectAsStateWithLifecycle(ChatExtrasState())
    val currentTextSize = remember(chatExtras.chatTextSizePreset) {
        ChatTextSizePreset.fromKey(chatExtras.chatTextSizePreset)
    }

    LaunchedEffect(privateUser?.displayName, privateUser?.bio) {
        if (privateUser != null) {
            if (displayName.isBlank()) displayName = privateUser.displayName
            if (bio.isBlank()) bio = privateUser.bio
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = MediaUtils.uriToBitmap(context, uri, maxDimension = 400)
                if (bmp != null) {
                    pendingAvatarBitmap = bmp
                    onSaveProfile(displayName, bio, bmp)
                }
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleNotifications(granted)
        if (!granted) {
            onNotify("Notification permission denied")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            text = "Profile & Settings",
            style = MaterialTheme.typography.headlineSmall
        )

        // Avatar & Account Summary
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier.clickable {
                        avatarPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) {
                    UserAvatar(
                        name = displayName.ifBlank { privateUser?.displayName ?: "Pulse User" },
                        avatarData = privateUser?.avatarData.orEmpty(),
                        photoUrl = privateUser?.photoUrl.orEmpty(),
                        isOnline = true,
                        size = 86.dp
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = "Change profile photo",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Text(
                    text = privateUser?.displayName?.ifBlank { "Pulse User" } ?: "Pulse User",
                    style = MaterialTheme.typography.titleLarge
                )
                if (!privateUser?.username.isNullOrBlank()) {
                    Text(
                        text = "@${privateUser?.username.orEmpty()}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (!privateUser?.phoneNumber.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = "Verified phone number",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = privateUser?.phoneNumber.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (!privateUser?.email.isNullOrBlank()) {
                    Text(
                        text = privateUser?.email.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Editable Profile Fields
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_name_input")
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Bio / Status") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_bio_input")
                )
                Button(
                    onClick = { onSaveProfile(displayName, bio, pendingAvatarBitmap) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_profile_button")
                ) {
                    Text("Save Profile")
                }
            }
        }

        // Admin Panel Entry (visible exclusively to active admins/moderators/support agents)
        if (isAdmin) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAdminPanel)
                    .testTag("open_admin_panel_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = "Open Chat Admin Panel",
                                tint = MaterialTheme.colorScheme.onSecondary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Chat Admin Panel",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "SaaS dashboard, users, moderation & broadcasts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open Admin Panel"
                    )
                }
            }
        }

        // Privacy & Security Hub Entry
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenPrivacySecurity)
                .testTag("open_privacy_security_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Privacy and Security",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Privacy & Security",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "E2EE • 2FA ${if (twoStepEnabled) "On" else "Off"} • $lockedChatsCount locked • $blockedUsersCount blocked",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Open Privacy & Security"
                )
            }
        }

        // Shareable Profile QR Card shortcut
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showProfileQrSheet = true }
                .testTag("open_profile_qr_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = "Share profile QR card",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Share Profile & QR Code",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Show your scannable card or share @${privateUser?.username?.ifBlank { "handle" } ?: "handle"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Open profile QR code",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Username & Password Credentials Management
        AccountPasswordSecurityCard(
            username = privateUser?.username.orEmpty(),
            isProcessing = isPasswordActionLoading,
            onOpenChangePassword = {
                passwordActionError = null
                showChangePasswordDialog = true
            },
            onOpenLinkUsername = {
                passwordActionError = null
                showLinkUsernameDialog = true
            }
        )

        // Preferences
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Dark Theme", style = MaterialTheme.typography.titleSmall)
                            Text("Midnight Electric & Teal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = privateUser?.darkModeEnabled ?: true,
                        onCheckedChange = onToggleDarkMode,
                        modifier = Modifier.testTag("dark_mode_switch")
                    )
                }

                val isDark = privateUser?.darkModeEnabled ?: true
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showWallpaperPicker = true }
                        .padding(vertical = 10.dp)
                        .testTag("profile_chat_wallpaper_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Rounded.Wallpaper,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("Chat Wallpaper", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${defaultChatTheme.background.label} • ${defaultChatTheme.intensity.label} (default for all chats)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(8.dp)
                                )
                        ) {
                            ChatWallpaperCanvas(
                                background = defaultChatTheme.background,
                                accent = defaultChatTheme.accent.accentColor(isDark),
                                isDarkTheme = isDark,
                                intensity = defaultChatTheme.intensity,
                                customImageKey = defaultChatTheme.customImageKey,
                                compact = true,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Choose default chat wallpaper",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showTextSizeSheet = true }
                        .padding(vertical = 10.dp)
                        .testTag("profile_chat_text_size_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Rounded.FormatSize,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("Chat Text Size", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${currentTextSize.label} • ${currentTextSize.description}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Change chat text size",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showStorageSheet = true }
                        .padding(vertical = 10.dp)
                        .testTag("profile_storage_manager_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text("Storage & Cache", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Manage temp cache and saved wallpaper photos",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open storage manager",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Push Notifications", style = MaterialTheme.typography.titleSmall)
                            Text("Real-time alerts in foreground & background", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = privateUser?.notificationsEnabled ?: true,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    onToggleNotifications(true)
                                } else {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else {
                                onToggleNotifications(enabled)
                            }
                        },
                        modifier = Modifier.testTag("notifications_switch")
                    )
                }

                val isBatteryUnrestricted = remember(context) {
                    com.example.util.NotificationHelper.isIgnoringBatteryOptimizations(context)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            com.example.util.NotificationHelper.openBatteryOptimizationSettings(context)
                        }
                        .padding(vertical = 8.dp)
                        .testTag("battery_optimization_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Background Delivery", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (isBatteryUnrestricted) {
                                    "Unrestricted • Reliable background push"
                                } else {
                                    "Battery optimized • Tap to allow unrestricted delivery"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open battery optimization settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Sign Out
        OutlinedButton(
            onClick = {
                signOutUser(
                    credentialManager = credentialManager,
                    scope = scope,
                    onBeforeSignOut = onBeforeSignOut,
                    onSignOutComplete = onSignedOut
                )
            },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("sign_out_button")
        ) {
            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Sign Out")
        }

        Spacer(modifier = Modifier.height(12.dp))
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            isLoading = isPasswordActionLoading,
            errorMessage = passwordActionError,
            onDismiss = {
                showChangePasswordDialog = false
                passwordActionError = null
            },
            onConfirm = { currentPw, newPw ->
                passwordActionError = null
                isPasswordActionLoading = true
                onChangePassword(currentPw, newPw) { result ->
                    isPasswordActionLoading = false
                    result.fold(
                        onSuccess = { showChangePasswordDialog = false },
                        onFailure = { err -> passwordActionError = err.message ?: "Unable to update password." }
                    )
                }
            }
        )
    }

    if (showLinkUsernameDialog) {
        LinkUsernameDialog(
            initialEmail = privateUser?.email.orEmpty(),
            isLoading = isPasswordActionLoading,
            errorMessage = passwordActionError,
            onDismiss = {
                showLinkUsernameDialog = false
                passwordActionError = null
            },
            onConfirm = { newUsername, newPw, recEmail ->
                passwordActionError = null
                isPasswordActionLoading = true
                onLinkUsername(newUsername, newPw, recEmail) { result ->
                    isPasswordActionLoading = false
                    result.fold(
                        onSuccess = { showLinkUsernameDialog = false },
                        onFailure = { err -> passwordActionError = err.message ?: "Unable to link username." }
                    )
                }
            }
        )
    }

    if (showWallpaperPicker) {
        ChatWallpaperPickerSheet(
            title = "Default Chat Wallpaper",
            subtitle = "Applies to chats without a custom wallpaper",
            initialTheme = defaultChatTheme,
            isDarkTheme = privateUser?.darkModeEnabled ?: true,
            onApplyTheme = onUpdateDefaultChatTheme,
            onDismiss = { showWallpaperPicker = false }
        )
    }

    if (showProfileQrSheet) {
        ProfileShareQrSheet(
            privateUser = privateUser,
            onNotify = onNotify,
            onDismiss = { showProfileQrSheet = false }
        )
    }

    if (showTextSizeSheet) {
        ChatTextSizeSheet(
            currentPreset = currentTextSize,
            onSelectPreset = { preset ->
                scope.launch {
                    chatExtrasStore.setChatTextSize(profileUserId, preset.key)
                    onNotify("Chat text size set to ${preset.label}")
                }
            },
            onDismiss = { showTextSizeSheet = false }
        )
    }

    if (showStorageSheet) {
        LocalStorageManagerSheet(
            onNotify = onNotify,
            onDismiss = { showStorageSheet = false }
        )
    }
}
