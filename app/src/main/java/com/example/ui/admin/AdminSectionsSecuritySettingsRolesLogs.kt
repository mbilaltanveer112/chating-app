package com.example.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddModerator
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminAccountRecord
import com.example.data.model.AdminActivityLog
import com.example.data.model.AdminAppSettings
import com.example.data.model.AdminRole
import com.example.data.model.AdminWhitelistEntry
import com.example.data.model.DisappearingTimerOption
import com.example.data.model.SecurityEventRecord
import com.example.data.model.ServerAdminOverview
import com.example.data.model.UserModerationRecord
import com.example.ui.auth.AuthValidators
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminSecurityPrivacySection(
    currentAdminRole: AdminRole,
    securityEvents: List<SecurityEventRecord>,
    moderationMap: Map<String, UserModerationRecord>,
    serverOverview: ServerAdminOverview = ServerAdminOverview(),
    onRefreshStatus: () -> Unit = {}
) {
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()) }
    val flaggedCount = remember(moderationMap) { moderationMap.values.count { it.isFlagged } }
    val suspendedCount = remember(moderationMap) { moderationMap.values.count { it.isSuspended } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionHeader(
                title = "Security & Privacy",
                subtitle = "Zero-knowledge E2EE guarantees, RBAC status, and authentication anomaly telemetry"
            )
        }

        item {
            AdminPanelCard(accentBorder = AdminTokens.Emerald.copy(alpha = 0.45f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = AdminTokens.Emerald)
                    Column {
                        Text(
                            text = "E2EE Key Isolation & Zero-Knowledge Policy",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AdminTokens.TextPrimary
                        )
                        Text(
                            text = "Private messages use client-side X3DH + AES-GCM encryption with isolated on-device keys. Firestore rules block admin access to /chats/{chatId}/messages, /calls/{callId}/candidates, and /users/{uid}/security/e2ee_key_backup, and backend admin decryption and migration routes are disabled.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextSecondary
                        )
                    }
                }
            }
        }

        item {
            val backendColor = if (serverOverview.backendReachable) AdminTokens.Emerald else AdminTokens.Amber
            AdminPanelCard(accentBorder = backendColor.copy(alpha = 0.4f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Backend & Authorization Status",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AdminTokens.TextPrimary
                        )
                        Text(
                            text = serverOverview.backendMessage.ifBlank {
                                if (serverOverview.backendReachable) "Connected to Admin backend" else "Checking backend connectivity..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextSecondary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        AdminStatusPill(
                            label = if (serverOverview.backendReachable) "Online" else "Offline",
                            color = backendColor
                        )
                        OutlinedButton(onClick = onRefreshStatus) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh status", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        item {
            AdminPanelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = AdminTokens.AccentCyan)
                        Column {
                            Text(
                                text = "Suspicious & Moderated Accounts",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AdminTokens.TextPrimary
                            )
                            Text(
                                text = "$flaggedCount flagged for review • $suspendedCount suspended • Argon2id password protection active",
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.TextSecondary
                            )
                        }
                    }
                    AdminStatusPill(
                        label = currentAdminRole.label,
                        color = AdminTokens.AccentCyan
                    )
                }
            }
        }

        if (!currentAdminRole.canViewSecurityEvents) {
            item {
                AdminPanelCard(accentBorder = AdminTokens.Amber.copy(alpha = 0.45f)) {
                    Text(
                        text = "Detailed security event logs are restricted to Admin and Super Admin roles.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminTokens.Amber
                    )
                }
            }
        } else {
            item {
                Text(
                    text = "Security Events & Auth Anomalies (${securityEvents.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AdminTokens.TextPrimary
                )
            }

            if (securityEvents.isEmpty()) {
                item {
                    AdminPanelCard {
                        Text(
                            text = "No security warnings or anomalies logged yet.",
                            color = AdminTokens.TextMuted
                        )
                    }
                }
            } else {
                items(securityEvents, key = { it.id }) { ev ->
                    val sevColor = when (ev.severity.lowercase(Locale.US)) {
                        "critical" -> AdminTokens.Rose
                        "warning" -> AdminTokens.Amber
                        else -> AdminTokens.AccentCyan
                    }
                    val ts = ev.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Pending"
                    AdminPanelCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Security, contentDescription = null, tint = sevColor, modifier = Modifier.size(18.dp))
                                Text(
                                    text = ev.eventType.ifBlank { "SECURITY_EVENT" },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = AdminTokens.TextPrimary
                                )
                            }
                            AdminStatusPill(label = ev.severity.uppercase(Locale.US), color = sevColor)
                        }
                        Text(
                            text = ev.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextSecondary
                        )
                        Text(
                            text = "Actor: ${ev.actorUid.ifBlank { "system" }} • Target: ${ev.targetUid.ifBlank { "—" }} • $ts",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = AdminTokens.TextMuted
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminAppSettingsSection(
    currentAdminRole: AdminRole,
    settings: AdminAppSettings,
    onSaveSettings: (AdminAppSettings) -> Unit
) {
    var appName by remember { mutableStateOf(settings.appName) }
    var tagline by remember { mutableStateOf(settings.tagline) }
    var maintenanceMode by remember { mutableStateOf(settings.maintenanceMode) }
    var maintenanceMessage by remember { mutableStateOf(settings.maintenanceMessage) }
    var registrationEnabled by remember { mutableStateOf(settings.registrationEnabled) }
    var maxGroupSize by remember { mutableIntStateOf(settings.maxGroupSize) }
    var defaultDisappearing by remember { mutableLongStateOf(settings.defaultDisappearingSeconds) }
    var communityGuidelines by remember { mutableStateOf(settings.communityGuidelines) }
    var privacyPolicy by remember { mutableStateOf(settings.privacyPolicy) }
    var termsOfService by remember { mutableStateOf(settings.termsOfService) }
    var isDirty by remember { mutableStateOf(false) }

    LaunchedEffect(settings) {
        if (!isDirty) {
            appName = settings.appName
            tagline = settings.tagline
            maintenanceMode = settings.maintenanceMode
            maintenanceMessage = settings.maintenanceMessage
            registrationEnabled = settings.registrationEnabled
            maxGroupSize = settings.maxGroupSize
            defaultDisappearing = settings.defaultDisappearingSeconds
            communityGuidelines = settings.communityGuidelines
            privacyPolicy = settings.privacyPolicy
            termsOfService = settings.termsOfService
        }
    }

    val canEdit = currentAdminRole.canEditAppSettings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AdminSectionHeader(
            title = "App Settings",
            subtitle = "Global PulseChat configuration, maintenance mode, registration toggle, and policy text"
        )

        if (!canEdit) {
            AdminPanelCard(accentBorder = AdminTokens.Amber.copy(alpha = 0.5f)) {
                Text(
                    text = "Read-only view: Only Admin or Super Admin can modify global app settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdminTokens.Amber
                )
            }
        }

        AdminPanelCard {
            OutlinedTextField(
                value = appName,
                onValueChange = { appName = it; isDirty = true },
                enabled = canEdit,
                label = { Text("App Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = tagline,
                onValueChange = { tagline = it; isDirty = true },
                enabled = canEdit,
                label = { Text("App Tagline") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Maintenance Mode", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Displays maintenance screen to standard users while keeping admins active",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminTokens.TextMuted
                    )
                }
                Switch(
                    checked = maintenanceMode,
                    enabled = canEdit,
                    onCheckedChange = { maintenanceMode = it; isDirty = true },
                    modifier = Modifier.testTag("admin_maintenance_switch")
                )
            }
            if (maintenanceMode) {
                OutlinedTextField(
                    value = maintenanceMessage,
                    onValueChange = { maintenanceMessage = it; isDirty = true },
                    enabled = canEdit,
                    label = { Text("Maintenance Banner Message") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("User Registrations Enabled", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Allow new PulseChat account sign-ups",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminTokens.TextMuted
                    )
                }
                Switch(
                    checked = registrationEnabled,
                    enabled = canEdit,
                    onCheckedChange = { registrationEnabled = it; isDirty = true }
                )
            }
        }

        AdminPanelCard {
            Text("Chat & Group Limits", style = MaterialTheme.typography.titleSmall, color = AdminTokens.TextPrimary)
            Text("Maximum Group Members: $maxGroupSize", style = MaterialTheme.typography.bodySmall, color = AdminTokens.TextSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 20, 50, 100, 200).forEach { limit ->
                    FilterChip(
                        selected = maxGroupSize == limit,
                        enabled = canEdit,
                        onClick = { maxGroupSize = limit; isDirty = true },
                        label = { Text("$limit members") }
                    )
                }
            }
            Text("Default Disappearing Message Timer", style = MaterialTheme.typography.bodySmall, color = AdminTokens.TextSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DisappearingTimerOption.entries.forEach { opt ->
                    FilterChip(
                        selected = defaultDisappearing == opt.seconds,
                        enabled = canEdit,
                        onClick = { defaultDisappearing = opt.seconds; isDirty = true },
                        label = { Text(opt.label) }
                    )
                }
            }
        }

        AdminPanelCard {
            Text("Legal & Community Policies", style = MaterialTheme.typography.titleSmall, color = AdminTokens.TextPrimary)
            OutlinedTextField(
                value = communityGuidelines,
                onValueChange = { communityGuidelines = it; isDirty = true },
                enabled = canEdit,
                label = { Text("Community Guidelines") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = privacyPolicy,
                onValueChange = { privacyPolicy = it; isDirty = true },
                enabled = canEdit,
                label = { Text("Privacy Policy Summary") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = termsOfService,
                onValueChange = { termsOfService = it; isDirty = true },
                enabled = canEdit,
                label = { Text("Terms of Service") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (canEdit) {
            if (isDirty) {
                Text(
                    text = "You have unsaved setting changes.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AdminTokens.Amber
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isDirty) {
                    OutlinedButton(
                        onClick = {
                            appName = settings.appName
                            tagline = settings.tagline
                            maintenanceMode = settings.maintenanceMode
                            maintenanceMessage = settings.maintenanceMessage
                            registrationEnabled = settings.registrationEnabled
                            maxGroupSize = settings.maxGroupSize
                            defaultDisappearing = settings.defaultDisappearingSeconds
                            communityGuidelines = settings.communityGuidelines
                            privacyPolicy = settings.privacyPolicy
                            termsOfService = settings.termsOfService
                            isDirty = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Text("Reset")
                    }
                }
                Button(
                    onClick = {
                        onSaveSettings(
                            settings.copy(
                                appName = appName,
                                tagline = tagline,
                                maintenanceMode = maintenanceMode,
                                maintenanceMessage = maintenanceMessage,
                                registrationEnabled = registrationEnabled,
                                maxGroupSize = maxGroupSize,
                                defaultDisappearingSeconds = defaultDisappearing,
                                communityGuidelines = communityGuidelines,
                                privacyPolicy = privacyPolicy,
                                termsOfService = termsOfService
                            )
                        )
                        isDirty = false
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(50.dp).testTag("admin_save_settings_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save App Settings")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminRolesSection(
    currentAdminUid: String,
    currentAdminRole: AdminRole,
    isBackendConfigured: Boolean,
    adminAccounts: List<AdminAccountRecord>,
    adminRolesLoading: Boolean = false,
    adminRolesError: String? = null,
    onRefreshRoles: () -> Unit = {},
    whitelistEntries: List<AdminWhitelistEntry> = emptyList(),
    whitelistLoading: Boolean = false,
    whitelistError: String? = null,
    onRefreshWhitelist: () -> Unit = {},
    onAddWhitelistEntry: (
        email: String,
        uid: String,
        displayName: String,
        role: AdminRole,
        active: Boolean,
        notes: String,
        onComplete: (Result<AdminWhitelistEntry>) -> Unit
    ) -> Unit = { _, _, _, _, _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    onUpdateWhitelistEntry: (entryId: String, role: AdminRole?, active: Boolean?, notes: String?) -> Unit = { _, _, _, _ -> },
    onDeleteWhitelistEntry: (entryId: String) -> Unit = {},
    onCreateAdminAccount: (String, String, AdminRole, String, (Result<AdminAccountRecord>) -> Unit) -> Unit,
    onUpdateRoleOrStatus: (String, AdminRole?, String?) -> Unit,
    onRevokeAdmin: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showAddWhitelistDialog by remember { mutableStateOf(false) }
    var deleteWhitelistTarget by remember { mutableStateOf<AdminWhitelistEntry?>(null) }
    var editRoleTarget by remember { mutableStateOf<AdminAccountRecord?>(null) }
    var revokeTarget by remember { mutableStateOf<AdminAccountRecord?>(null) }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionHeader(
                title = "Admin Roles",
                subtitle = "Role-based access control • Only Super Admin can create, modify, or revoke roles",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (currentAdminRole.canViewSecurityEvents && isBackendConfigured) {
                            OutlinedButton(
                                onClick = onRefreshRoles,
                                enabled = !adminRolesLoading,
                                modifier = Modifier.testTag("admin_roles_refresh_button")
                            ) {
                                Text(if (adminRolesLoading) "..." else "Refresh")
                            }
                        }
                        if (currentAdminRole.canManageRoles) {
                            Button(
                                onClick = { showCreateDialog = true },
                                enabled = isBackendConfigured,
                                modifier = Modifier.testTag("admin_create_role_button")
                            ) {
                                Icon(Icons.Rounded.AddModerator, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Admin")
                            }
                        }
                    }
                }
            )
        }

        if (!adminRolesError.isNullOrBlank()) {
            item {
                AdminPanelCard(accentBorder = AdminTokens.Rose.copy(alpha = 0.5f)) {
                    Text(
                        text = "Role sync error: $adminRolesError",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminTokens.Rose
                    )
                }
            }
        }

        if (currentAdminRole.canManageRoles && !isBackendConfigured) {
            item {
                AdminPanelCard(accentBorder = AdminTokens.Amber.copy(alpha = 0.5f)) {
                    Text(
                        text = "Creating password-backed admin accounts requires AUTH_BACKEND_BASE_URL to be configured.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminTokens.Amber
                    )
                }
            }
        } else if (!currentAdminRole.canManageRoles) {
            item {
                AdminPanelCard(accentBorder = AdminTokens.Amber.copy(alpha = 0.45f)) {
                    Text(
                        text = "Read-only view: Only a verified Super Admin can create, modify, revoke roles, or manage the admin whitelist.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminTokens.Amber
                    )
                }
            }
        }

        // Permissions Matrix Card
        item {
            AdminPanelCard {
                Text(
                    text = "RBAC Permissions Matrix",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AdminTokens.TextPrimary
                )
                AdminRole.entries.forEach { role ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = role.label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AdminTokens.AccentCyan
                            )
                            Text(
                                text = buildList {
                                    if (role.canManageRoles) add("Roles")
                                    if (role.canEditAppSettings) add("Settings")
                                    if (role.canBroadcastNotifications) add("Broadcasts")
                                    if (role.canModerateReports) add("Moderation")
                                    if (role.canTriageReports && !role.canModerateReports) add("Read-Only & Triage")
                                }.joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = AdminTokens.TextSecondary
                            )
                        }
                        Text(
                            text = role.badgeDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextMuted
                        )
                    }
                    HorizontalDivider(color = AdminTokens.BorderSubtle)
                }
            }
        }

        if (adminAccounts.isEmpty()) {
            item {
                AdminPanelCard {
                    Text("No administrator accounts loaded.", color = AdminTokens.TextMuted)
                }
            }
        } else {
            items(adminAccounts, key = { it.resolvedUid }) { account ->
                val isSelf = account.resolvedUid == currentAdminUid
                val lastLogin = if (account.lastLoginAtEpochMs > 0L) {
                    dateFmt.format(Date(account.lastLoginAtEpochMs))
                } else {
                    "Never"
                }
                AdminPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = AdminTokens.AccentCyan)
                            Column {
                                Text(
                                    text = account.displayName.ifBlank { account.username.ifBlank { account.resolvedUid } } +
                                        if (isSelf) " (You)" else "",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = AdminTokens.TextPrimary
                                )
                                Text(
                                    text = "@${account.username.ifBlank { "admin" }} • UID: ${account.resolvedUid.take(14)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = AdminTokens.TextMuted
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AdminStatusPill(label = account.roleEnum.label, color = AdminTokens.AccentIndigo)
                            AdminStatusPill(
                                label = if (account.isAccountActive) "Active" else "Suspended",
                                color = if (account.isAccountActive) AdminTokens.Emerald else AdminTokens.Rose
                            )
                        }
                    }

                    Text(
                        text = "Last login: $lastLogin",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminTokens.TextMuted
                    )

                    if (currentAdminRole.canManageRoles && !isSelf) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { editRoleTarget = account }) {
                                Text("Change Role")
                            }
                            OutlinedButton(
                                onClick = {
                                    val nextStatus = if (account.isAccountActive) "suspended" else "active"
                                    onUpdateRoleOrStatus(account.resolvedUid, null, nextStatus)
                                }
                            ) {
                                Text(if (account.isAccountActive) "Suspend" else "Activate")
                            }
                            Button(
                                onClick = { revokeTarget = account },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminTokens.Rose)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Revoke")
                            }
                        }
                    }
                }
            }
        }

        if (currentAdminRole.canManageRoles) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                AdminPanelCard(accentBorder = AdminTokens.AccentIndigo.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Admin Whitelist (${whitelistEntries.size})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = AdminTokens.TextPrimary
                            )
                            Text(
                                text = "Super Admin-only allowlist stored in Firestore. Managed via authenticated backend authorization (no Cloud Functions required).",
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.TextSecondary
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = onRefreshWhitelist,
                                enabled = isBackendConfigured && !whitelistLoading,
                                modifier = Modifier.testTag("admin_whitelist_refresh_button")
                            ) {
                                Text(if (whitelistLoading) "..." else "Refresh")
                            }
                            Button(
                                onClick = { showAddWhitelistDialog = true },
                                enabled = isBackendConfigured,
                                modifier = Modifier.testTag("admin_whitelist_add_button")
                            ) {
                                Text("Add Entry")
                            }
                        }
                    }

                    if (!whitelistError.isNullOrBlank()) {
                        Text(
                            text = "Whitelist error: $whitelistError",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.Rose
                        )
                    }
                    if (!isBackendConfigured) {
                        Text(
                            text = "Connect AUTH_BACKEND_BASE_URL to manage whitelist entries securely.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.Amber
                        )
                    } else if (whitelistEntries.isEmpty() && !whitelistLoading) {
                        Text(
                            text = "No whitelist entries configured yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextMuted
                        )
                    } else {
                        whitelistEntries.forEach { entry ->
                            HorizontalDivider(color = AdminTokens.BorderSubtle)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.displayName.ifBlank { entry.identifier },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = AdminTokens.TextPrimary
                                        )
                                        Text(
                                            text = buildList {
                                                if (entry.email.isNotBlank()) add(entry.email)
                                                if (entry.uid.isNotBlank()) add("UID: ${entry.uid.take(16)}")
                                            }.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = AdminTokens.TextMuted
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        AdminStatusPill(label = entry.roleEnum.label, color = AdminTokens.AccentIndigo)
                                        AdminStatusPill(
                                            label = if (entry.active) "Active" else "Paused",
                                            color = if (entry.active) AdminTokens.Emerald else AdminTokens.Amber
                                        )
                                    }
                                }
                                if (entry.notes.isNotBlank()) {
                                    Text(
                                        text = entry.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AdminTokens.TextSecondary
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            onUpdateWhitelistEntry(entry.entryId, null, !entry.active, null)
                                        }
                                    ) {
                                        Text(if (entry.active) "Pause" else "Activate")
                                    }
                                    OutlinedButton(
                                        onClick = { deleteWhitelistTarget = entry },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AdminTokens.Rose)
                                    ) {
                                        Text("Remove")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddWhitelistDialog) {
        AddWhitelistEntryDialog(
            onDismiss = { showAddWhitelistDialog = false },
            onAdd = onAddWhitelistEntry
        )
    }

    deleteWhitelistTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteWhitelistTarget = null },
            title = { Text("Remove Whitelist Entry?") },
            text = {
                Text("Removes ${target.identifier} (${target.roleEnum.label}) from the admin whitelist.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteWhitelistEntry(target.entryId)
                        deleteWhitelistTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminTokens.Rose)
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { deleteWhitelistTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showCreateDialog) {
        CreateAdminDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = onCreateAdminAccount
        )
    }

    editRoleTarget?.let { target ->
        var pickedRole by remember(target.resolvedUid) { mutableStateOf(target.roleEnum) }
        AlertDialog(
            onDismissRequest = { editRoleTarget = null },
            title = { Text("Change Role for ${target.displayName.ifBlank { target.username }}") },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminRole.entries.forEach { r ->
                        FilterChip(
                            selected = pickedRole == r,
                            onClick = { pickedRole = r },
                            label = { Text(r.label) }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateRoleOrStatus(target.resolvedUid, pickedRole, null)
                        editRoleTarget = null
                    }
                ) { Text("Update Role") }
            },
            dismissButton = {
                TextButton(onClick = { editRoleTarget = null }) { Text("Cancel") }
            }
        )
    }

    revokeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { revokeTarget = null },
            title = { Text("Revoke Admin Access?") },
            text = {
                Text("Removes all administrator permissions from ${target.displayName.ifBlank { target.username }}.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRevokeAdmin(target.resolvedUid)
                        revokeTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminTokens.Rose)
                ) { Text("Revoke Access") }
            },
            dismissButton = {
                TextButton(onClick = { revokeTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateAdminDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, AdminRole, String, (Result<AdminAccountRecord>) -> Unit) -> Unit
) {
    var displayName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(AdminRole.MODERATOR) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        title = { Text("Create Admin Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Admin Username") },
                    placeholder = { Text("e.g. moderator.alex") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Strong Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Assign Role", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AdminRole.entries.forEach { role ->
                        FilterChip(
                            selected = selectedRole == role,
                            onClick = { selectedRole = role },
                            label = { Text(role.label) }
                        )
                    }
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = AdminTokens.Rose)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !loading,
                onClick = {
                    val userCheck = AuthValidators.validateAdminIdentifier(username)
                    if (!userCheck.valid) {
                        errorMsg = userCheck.error
                        return@Button
                    }
                    val pwEval = AuthValidators.evaluatePasswordStrength(password)
                    if (!pwEval.isValid) {
                        errorMsg = pwEval.error
                        return@Button
                    }
                    loading = true
                    onCreate(userCheck.normalizedValue, displayName.ifBlank { userCheck.normalizedValue }, selectedRole, password) { res ->
                        loading = false
                        res.fold(
                            onSuccess = { onDismiss() },
                            onFailure = { errorMsg = it.message ?: "Unable to create admin account." }
                        )
                    }
                }
            ) {
                Text(if (loading) "Creating..." else "Create Account")
            }
        },
        dismissButton = {
            TextButton(enabled = !loading, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddWhitelistEntryDialog(
    onDismiss: () -> Unit,
    onAdd: (
        email: String,
        uid: String,
        displayName: String,
        role: AdminRole,
        active: Boolean,
        notes: String,
        onComplete: (Result<AdminWhitelistEntry>) -> Unit
    ) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var uid by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(AdminRole.MODERATOR) }
    var active by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Add Whitelist Entry") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; errorMsg = null },
                    label = { Text("Email (optional if UID set)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("whitelist_email_input")
                )
                OutlinedTextField(
                    value = uid,
                    onValueChange = { uid = it; errorMsg = null },
                    label = { Text("Firebase UID (optional if email set)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("whitelist_uid_input")
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Role", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AdminRole.entries.forEach { role ->
                        FilterChip(
                            selected = selectedRole == role,
                            onClick = { selectedRole = role },
                            label = { Text(role.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Active", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = AdminTokens.Rose)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !saving,
                onClick = {
                    val cleanEmail = email.trim().lowercase(Locale.US)
                    val cleanUid = uid.trim()
                    if (cleanEmail.isBlank() && cleanUid.isBlank()) {
                        errorMsg = "Provide either an email address or Firebase UID."
                        return@Button
                    }
                    saving = true
                    onAdd(cleanEmail, cleanUid, displayName.trim(), selectedRole, active, notes.trim()) { res ->
                        saving = false
                        res.fold(
                            onSuccess = { onDismiss() },
                            onFailure = { errorMsg = it.message ?: "Unable to add whitelist entry." }
                        )
                    }
                },
                modifier = Modifier.testTag("whitelist_save_button")
            ) {
                Text(if (saving) "Saving..." else "Add Entry")
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminActivityLogsSection(
    activityLogs: List<AdminActivityLog>
) {
    var search by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("all") }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm:ss", Locale.getDefault()) }

    val categories = remember {
        listOf(
            "all" to "All",
            "auth" to "Auth",
            "user" to "Users",
            "report" to "Reports",
            "role" to "Roles",
            "whitelist" to "Whitelist",
            "notification" to "Alerts",
            "settings" to "Settings",
            "block" to "Blocks"
        )
    }

    val filtered = remember(activityLogs, search, category) {
        val q = search.trim().lowercase(Locale.US)
        activityLogs.filter { log ->
            val actionLower = log.action.lowercase(Locale.US)
            val targetLower = log.targetType.lowercase(Locale.US)
            val matchesCategory = when (category) {
                "all" -> true
                "auth" -> actionLower.contains("login") || actionLower.contains("logout") || actionLower.contains("auth")
                "user" -> targetLower.contains("user") || actionLower.startsWith("user_")
                "report" -> targetLower.contains("report") || actionLower.startsWith("report_")
                "role" -> targetLower.contains("admin") || actionLower.contains("role")
                "whitelist" -> actionLower.contains("whitelist") || targetLower.contains("whitelist")
                "notification" -> actionLower.contains("notification") || targetLower.contains("notification")
                "settings" -> actionLower.contains("setting") || targetLower.contains("setting")
                "block" -> actionLower.contains("block") || targetLower.contains("block")
                else -> true
            }
            val matchesSearch = q.isEmpty() ||
                actionLower.contains(q) ||
                log.adminName.lowercase(Locale.US).contains(q) ||
                log.adminUid.lowercase(Locale.US).contains(q) ||
                log.targetId.lowercase(Locale.US).contains(q) ||
                log.details.lowercase(Locale.US).contains(q)
            matchesCategory && matchesSearch
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionHeader(
                title = "Activity Logs",
                subtitle = "Immutable audit trail of all admin authentication and moderation actions"
            )
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter by action, admin name, or target ID...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("admin_activity_search")
            )
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                categories.forEach { (key, label) ->
                    FilterChip(
                        selected = category == key,
                        onClick = { category = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("admin_activity_filter_$key")
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                AdminPanelCard {
                    Text("No activity logs found.", color = AdminTokens.TextMuted)
                }
            }
        } else {
            items(filtered, key = { it.id }) { log ->
                val ts = log.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Pending"
                AdminPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = log.action.ifBlank { "ADMIN_ACTION" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = AdminTokens.AccentCyan
                        )
                        AdminStatusPill(label = log.adminRole.uppercase(Locale.US), color = AdminTokens.AccentIndigo)
                    }
                    if (log.details.isNotBlank()) {
                        Text(
                            text = log.details,
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextPrimary
                        )
                    }
                    Text(
                        text = "Admin: ${log.adminName.ifBlank { log.adminUid }} • Target: ${log.targetType}:${log.targetId} • $ts",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = AdminTokens.TextMuted
                    )
                }
            }
        }
    }
}
