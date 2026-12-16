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
import com.example.data.model.DisappearingTimerOption
import com.example.data.model.SecurityEventRecord
import com.example.data.model.UserModerationRecord
import com.example.ui.auth.AuthValidators
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminSecurityPrivacySection(
    currentAdminRole: AdminRole,
    securityEvents: List<SecurityEventRecord>,
    moderationMap: Map<String, UserModerationRecord>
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
                            text = "Private messages use X3DH + AES-GCM on-device keys. Firestore rules block admin access to /chats/{chatId}/messages and /calls/{callId}/candidates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextSecondary
                        )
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
    var appName by remember(settings) { mutableStateOf(settings.appName) }
    var tagline by remember(settings) { mutableStateOf(settings.tagline) }
    var maintenanceMode by remember(settings) { mutableStateOf(settings.maintenanceMode) }
    var maintenanceMessage by remember(settings) { mutableStateOf(settings.maintenanceMessage) }
    var registrationEnabled by remember(settings) { mutableStateOf(settings.registrationEnabled) }
    var maxGroupSize by remember(settings) { mutableIntStateOf(settings.maxGroupSize) }
    var defaultDisappearing by remember(settings) { mutableLongStateOf(settings.defaultDisappearingSeconds) }
    var communityGuidelines by remember(settings) { mutableStateOf(settings.communityGuidelines) }
    var privacyPolicy by remember(settings) { mutableStateOf(settings.privacyPolicy) }
    var termsOfService by remember(settings) { mutableStateOf(settings.termsOfService) }

    LaunchedEffect(settings) {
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
                onValueChange = { appName = it },
                enabled = canEdit,
                label = { Text("App Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = tagline,
                onValueChange = { tagline = it },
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
                    onCheckedChange = { maintenanceMode = it },
                    modifier = Modifier.testTag("admin_maintenance_switch")
                )
            }
            if (maintenanceMode) {
                OutlinedTextField(
                    value = maintenanceMessage,
                    onValueChange = { maintenanceMessage = it },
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
                    onCheckedChange = { registrationEnabled = it }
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
                        onClick = { maxGroupSize = limit },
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
                        onClick = { defaultDisappearing = opt.seconds },
                        label = { Text(opt.label) }
                    )
                }
            }
        }

        AdminPanelCard {
            Text("Legal & Community Policies", style = MaterialTheme.typography.titleSmall, color = AdminTokens.TextPrimary)
            OutlinedTextField(
                value = communityGuidelines,
                onValueChange = { communityGuidelines = it },
                enabled = canEdit,
                label = { Text("Community Guidelines") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = privacyPolicy,
                onValueChange = { privacyPolicy = it },
                enabled = canEdit,
                label = { Text("Privacy Policy Summary") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = termsOfService,
                onValueChange = { termsOfService = it },
                enabled = canEdit,
                label = { Text("Terms of Service") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (canEdit) {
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
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_save_settings_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Save App Settings")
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
    onCreateAdminAccount: (String, String, AdminRole, String, (Result<AdminAccountRecord>) -> Unit) -> Unit,
    onUpdateRoleOrStatus: (String, AdminRole?, String?) -> Unit,
    onRevokeAdmin: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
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
            )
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

@Composable
fun AdminActivityLogsSection(
    activityLogs: List<AdminActivityLog>
) {
    var search by remember { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm:ss", Locale.getDefault()) }

    val filtered = remember(activityLogs, search) {
        val q = search.trim().lowercase(Locale.US)
        if (q.isEmpty()) activityLogs
        else activityLogs.filter { log ->
            log.action.lowercase(Locale.US).contains(q) ||
                log.adminName.lowercase(Locale.US).contains(q) ||
                log.adminUid.lowercase(Locale.US).contains(q) ||
                log.targetId.lowercase(Locale.US).contains(q) ||
                log.details.lowercase(Locale.US).contains(q)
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
