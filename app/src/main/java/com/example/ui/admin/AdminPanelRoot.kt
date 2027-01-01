package com.example.ui.admin

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AdminSection
import com.example.ui.auth.signOutUser
import com.example.ui.viewmodel.AdminBackendAuthState
import com.example.ui.viewmodel.AdminViewModel

@Composable
fun AdminPanelRoot(
    currentUserId: String,
    onExitToChatApp: () -> Unit,
    onSignOutComplete: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val adminViewModel: AdminViewModel = viewModel(
        key = "${currentUserId}_admin_panel",
        factory = AdminViewModel.provideFactory(context, currentUserId)
    )

    val currentSection by adminViewModel.currentSection.collectAsStateWithLifecycle()
    val myAdminRecordResolved by adminViewModel.myAdminRecordResolved.collectAsStateWithLifecycle()
    val myAdminRecord by adminViewModel.myAdminRecord.collectAsStateWithLifecycle()
    val backendAuthState by adminViewModel.backendAuthState.collectAsStateWithLifecycle()
    val isActionLoading by adminViewModel.isActionLoading.collectAsStateWithLifecycle()
    val dataSyncErrors by adminViewModel.dataSyncErrors.collectAsStateWithLifecycle()
    val profiles by adminViewModel.profiles.collectAsStateWithLifecycle()
    val moderationMap by adminViewModel.moderationMap.collectAsStateWithLifecycle()
    val chats by adminViewModel.chats.collectAsStateWithLifecycle()
    val calls by adminViewModel.calls.collectAsStateWithLifecycle()
    val reports by adminViewModel.reports.collectAsStateWithLifecycle()
    val appSettings by adminViewModel.appSettings.collectAsStateWithLifecycle()
    val announcements by adminViewModel.announcements.collectAsStateWithLifecycle()
    val activityLogs by adminViewModel.activityLogs.collectAsStateWithLifecycle()
    val securityEvents by adminViewModel.securityEvents.collectAsStateWithLifecycle()
    val serverOverview by adminViewModel.serverOverview.collectAsStateWithLifecycle()
    val blockedUsersState by adminViewModel.blockedUsersState.collectAsStateWithLifecycle()
    val blockStatsMap by adminViewModel.blockStatsMap.collectAsStateWithLifecycle()
    val adminRoles by adminViewModel.adminRoles.collectAsStateWithLifecycle()
    val adminRolesLoading by adminViewModel.adminRolesLoading.collectAsStateWithLifecycle()
    val adminRolesError by adminViewModel.adminRolesError.collectAsStateWithLifecycle()
    val whitelistEntries by adminViewModel.whitelistEntries.collectAsStateWithLifecycle()
    val whitelistLoading by adminViewModel.whitelistLoading.collectAsStateWithLifecycle()
    val whitelistError by adminViewModel.whitelistError.collectAsStateWithLifecycle()
    val paginatedChats by adminViewModel.paginatedChats.collectAsStateWithLifecycle()
    val paginatedChatsLoading by adminViewModel.paginatedChatsLoading.collectAsStateWithLifecycle()
    val chatsError by adminViewModel.chatsError.collectAsStateWithLifecycle()
    val analytics by adminViewModel.analytics.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val isOnline = remember(context, serverOverview.backendReachable) {
        hasNetworkConnectivity(context) || serverOverview.backendReachable
    }

    LaunchedEffect(adminViewModel) {
        adminViewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val verifiedRecord = myAdminRecord?.takeIf { it.isAccountActive }

    LaunchedEffect(myAdminRecordResolved, verifiedRecord) {
        if (myAdminRecordResolved && verifiedRecord == null) {
            onExitToChatApp()
        }
    }

    if (!myAdminRecordResolved || verifiedRecord == null || backendAuthState is AdminBackendAuthState.Verifying || backendAuthState is AdminBackendAuthState.Denied) {
        PulseAdminTheme {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
                    .testTag(
                        when {
                            !myAdminRecordResolved || backendAuthState is AdminBackendAuthState.Verifying -> "admin_verifying_state"
                            else -> "admin_access_denied_state"
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when {
                        !myAdminRecordResolved || backendAuthState is AdminBackendAuthState.Verifying -> {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Verifying administrator access...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AdminTokens.TextPrimary
                            )
                        }
                        backendAuthState is AdminBackendAuthState.Denied -> {
                            val denied = backendAuthState as AdminBackendAuthState.Denied
                            Text(
                                text = "Administrator Access Denied",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = AdminTokens.Rose
                            )
                            Text(
                                text = denied.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AdminTokens.TextSecondary,
                                textAlign = TextAlign.Center
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = adminViewModel::retryBackendVerification,
                                    modifier = Modifier.testTag("admin_retry_verification_button")
                                ) {
                                    Text("Retry")
                                }
                                OutlinedButton(
                                    onClick = onExitToChatApp,
                                    modifier = Modifier.testTag("admin_denied_exit_button")
                                ) {
                                    Text("Open App")
                                }
                            }
                            TextButton(
                                onClick = {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onBeforeSignOut = { adminViewModel.logSignOut() },
                                        onSignOutComplete = onSignOutComplete
                                    )
                                },
                                modifier = Modifier.testTag("admin_denied_sign_out_button")
                            ) {
                                Text("Sign Out")
                            }
                        }
                        else -> {
                            Text(
                                text = "Administrator access required.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AdminTokens.TextPrimary
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val currentRole = verifiedRecord.roleEnum
    val currentDisplayName = verifiedRecord.displayName.ifBlank { "PulseChat Admin" }
    val offlineMessage = (backendAuthState as? AdminBackendAuthState.Offline)?.message

    PulseAdminTheme {
        AdminSidebarScaffold(
            currentSection = currentSection,
            adminRecord = verifiedRecord,
            isOnline = isOnline,
            pendingReportsCount = analytics.pendingReports,
            snackbarHostState = snackbarHostState,
            onSelectSection = adminViewModel::selectSection,
            onReturnToChatApp = onExitToChatApp,
            onSignOut = {
                signOutUser(
                    credentialManager = credentialManager,
                    scope = scope,
                    onBeforeSignOut = { adminViewModel.logSignOut() },
                    onSignOutComplete = onSignOutComplete
                )
            }
        ) { contentModifier ->
            Column(modifier = contentModifier.fillMaxSize()) {
                if (isActionLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_action_loading_indicator")
                    )
                }

                if (!offlineMessage.isNullOrBlank()) {
                    Surface(
                        color = AdminTokens.Amber.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_backend_offline_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Backend offline: $offlineMessage",
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.Amber,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = adminViewModel::retryBackendVerification) {
                                Text("Retry", color = AdminTokens.Amber)
                            }
                        }
                    }
                }

                if (dataSyncErrors.isNotEmpty()) {
                    val summary = dataSyncErrors.values.first()
                    val extra = if (dataSyncErrors.size > 1) " (+${dataSyncErrors.size - 1} more)" else ""
                    Surface(
                        color = AdminTokens.Rose.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_sync_error_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$summary$extra",
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.Rose,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = adminViewModel::dismissSyncErrors) {
                                Text("Dismiss", color = AdminTokens.Rose)
                            }
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        targetState = currentSection,
                        label = "admin_section_transition"
                    ) { section ->
                        when (section) {
                            AdminSection.DASHBOARD -> AdminDashboardSection(
                                analytics = analytics,
                                serverOverview = serverOverview,
                                recentProfiles = profiles,
                                recentReports = reports,
                                recentActivity = activityLogs,
                                onRefreshMetrics = adminViewModel::refreshServerOverview,
                                onNavigateSection = adminViewModel::selectSection
                            )
                            AdminSection.USERS_MANAGEMENT -> AdminUsersSection(
                                currentAdminUid = currentUserId,
                                currentAdminRole = currentRole,
                                profiles = profiles,
                                moderationMap = moderationMap,
                                reports = reports,
                                blockStatsMap = blockStatsMap,
                                onUpdateUserStatus = adminViewModel::setUserStatus
                            )
                            AdminSection.BLOCKED_USERS -> AdminBlockedUsersSection(
                                currentAdminRole = currentRole,
                                blockedUsersState = blockedUsersState,
                                onRefresh = { search, status, page ->
                                    adminViewModel.refreshBlockedUsers(search = search, status = status, page = page)
                                },
                                onSubmitReview = adminViewModel::reviewBlockActivity
                            )
                            AdminSection.MESSAGES_AND_CHATS -> AdminMessagesChatsSection(
                                chats = chats,
                                reports = reports,
                                paginatedChats = paginatedChats,
                                paginatedChatsLoading = paginatedChatsLoading,
                                chatsError = chatsError,
                                isBackendConfigured = adminViewModel.isBackendConfigured,
                                onSearchServerChats = { search, typeFilter, reset ->
                                    adminViewModel.searchAdminChats(
                                        search = search,
                                        typeFilter = typeFilter,
                                        reset = reset
                                    )
                                },
                                onInspectChatSummary = adminViewModel::loadChatSummary,
                                onOpenReportInModeration = {
                                    adminViewModel.selectSection(AdminSection.REPORTS_AND_MODERATION)
                                }
                            )
                            AdminSection.CALLS_MANAGEMENT -> AdminCallsSection(
                                calls = calls
                            )
                            AdminSection.GROUPS_MANAGEMENT -> AdminGroupsSection(
                                currentAdminRole = currentRole,
                                chats = chats,
                                reports = reports,
                                onDeleteGroup = adminViewModel::deleteGroup
                            )
                            AdminSection.REPORTS_AND_MODERATION -> AdminReportsModerationSection(
                                currentAdminUid = currentUserId,
                                currentAdminName = currentDisplayName,
                                currentAdminRole = currentRole,
                                reports = reports,
                                adminAccounts = adminRoles,
                                onUpdateReportModeration = adminViewModel::updateReportModeration
                            )
                            AdminSection.ANALYTICS -> AdminAnalyticsSection(
                                analytics = analytics,
                                serverOverview = serverOverview,
                                onRefresh = adminViewModel::refreshServerOverview
                            )
                            AdminSection.NOTIFICATIONS -> AdminNotificationsSection(
                                currentAdminRole = currentRole,
                                isBackendConfigured = adminViewModel.isBackendConfigured,
                                announcements = announcements,
                                chats = chats,
                                profiles = profiles,
                                onSendAnnouncement = adminViewModel::sendAnnouncement,
                                onDispatchPendingAnnouncement = adminViewModel::dispatchPendingAnnouncement
                            )
                            AdminSection.SECURITY_AND_PRIVACY -> AdminSecurityPrivacySection(
                                currentAdminRole = currentRole,
                                securityEvents = securityEvents,
                                moderationMap = moderationMap,
                                serverOverview = serverOverview,
                                onRefreshStatus = adminViewModel::refreshServerOverview
                            )
                            AdminSection.APP_SETTINGS -> AdminAppSettingsSection(
                                currentAdminRole = currentRole,
                                settings = appSettings,
                                onSaveSettings = adminViewModel::saveAppSettings
                            )
                            AdminSection.ADMIN_ROLES -> AdminRolesSection(
                                currentAdminUid = currentUserId,
                                currentAdminRole = currentRole,
                                isBackendConfigured = adminViewModel.isBackendConfigured,
                                adminAccounts = adminRoles,
                                adminRolesLoading = adminRolesLoading,
                                adminRolesError = adminRolesError,
                                onRefreshRoles = adminViewModel::refreshAdminRoles,
                                whitelistEntries = whitelistEntries,
                                whitelistLoading = whitelistLoading,
                                whitelistError = whitelistError,
                                onRefreshWhitelist = adminViewModel::refreshAdminWhitelist,
                                onAddWhitelistEntry = adminViewModel::addWhitelistEntry,
                                onUpdateWhitelistEntry = adminViewModel::updateWhitelistEntry,
                                onDeleteWhitelistEntry = adminViewModel::deleteWhitelistEntry,
                                onCreateAdminAccount = adminViewModel::createAdminAccount,
                                onUpdateRoleOrStatus = adminViewModel::updateAdminRoleOrStatus,
                                onRevokeAdmin = adminViewModel::revokeAdminRole
                            )
                            AdminSection.ACTIVITY_LOGS -> AdminActivityLogsSection(
                                activityLogs = activityLogs
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun hasNetworkConnectivity(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
