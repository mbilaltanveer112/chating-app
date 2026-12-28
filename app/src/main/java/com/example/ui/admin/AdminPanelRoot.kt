package com.example.ui.admin

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AdminRole
import com.example.data.model.AdminSection
import com.example.ui.auth.signOutUser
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
    val whitelistEntries by adminViewModel.whitelistEntries.collectAsStateWithLifecycle()
    val whitelistLoading by adminViewModel.whitelistLoading.collectAsStateWithLifecycle()
    val paginatedChats by adminViewModel.paginatedChats.collectAsStateWithLifecycle()
    val paginatedChatsLoading by adminViewModel.paginatedChatsLoading.collectAsStateWithLifecycle()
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

    if (!myAdminRecordResolved || verifiedRecord == null) {
        PulseAdminTheme {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(
                        if (!myAdminRecordResolved) "admin_verifying_state"
                        else "admin_access_denied_state"
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (!myAdminRecordResolved) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Verifying administrator access...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        Text(
                            text = "Administrator access required.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
        return
    }

    val currentRole = verifiedRecord.roleEnum
    val currentDisplayName = verifiedRecord.displayName.ifBlank { "PulseChat Admin" }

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
            Box(modifier = contentModifier.fillMaxSize()) {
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
                            isBackendConfigured = adminViewModel.isBackendConfigured,
                            onSearchServerChats = { search, reset ->
                                adminViewModel.searchAdminChats(search = search, reset = reset)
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
                            onSendAnnouncement = adminViewModel::sendAnnouncement
                        )
                        AdminSection.SECURITY_AND_PRIVACY -> AdminSecurityPrivacySection(
                            currentAdminRole = currentRole,
                            securityEvents = securityEvents,
                            moderationMap = moderationMap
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
                            whitelistEntries = whitelistEntries,
                            whitelistLoading = whitelistLoading,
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

private fun hasNetworkConnectivity(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
