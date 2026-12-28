package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class AdminRole(
    val wireValue: String,
    val label: String,
    val badgeDescription: String
) {
    SUPER_ADMIN(
        wireValue = "super_admin",
        label = "Super Admin",
        badgeDescription = "Full platform control including admin role creation & revocation"
    ),
    ADMIN(
        wireValue = "admin",
        label = "Admin",
        badgeDescription = "Operations, settings, announcements, security logs & moderation"
    ),
    MODERATOR(
        wireValue = "moderator",
        label = "Moderator",
        badgeDescription = "Report resolution, user suspension & abusive group removal"
    ),
    SUPPORT_AGENT(
        wireValue = "support_agent",
        label = "Support Agent",
        badgeDescription = "Read-only metadata inspection, triage & internal report notes"
    );

    val canManageUsers: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == MODERATOR

    val canModerateReports: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == MODERATOR

    val canTriageReports: Boolean
        get() = true

    val canDeleteGroups: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN || this == MODERATOR

    val canBroadcastNotifications: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN

    val canEditAppSettings: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN

    val canViewSecurityEvents: Boolean
        get() = this == SUPER_ADMIN || this == ADMIN

    val canManageRoles: Boolean
        get() = this == SUPER_ADMIN

    companion object {
        fun fromWireOrNull(value: String?): AdminRole? {
            val clean = value?.trim()?.lowercase(Locale.US) ?: return null
            return entries.firstOrNull { it.wireValue == clean }
        }

        fun fromWire(value: String?): AdminRole =
            fromWireOrNull(value) ?: ADMIN
    }
}

/**
 * Pure verifier for Firebase Authentication custom claims combined with optional
 * server-locked `/admins/{uid}` metadata. Never infers admin access from client-side
 * usernames, hardcoded credentials, or user-editable profile fields.
 */
object AdminClaimsParser {
    fun resolveRoleFromClaims(claims: Map<String, Any?>): AdminRole? {
        if ((claims["admin"] as? Boolean) != true) return null

        val rawRole = (claims["adminRole"] as? String)
            ?: (claims["role"] as? String)
        val parsedRole = AdminRole.fromWireOrNull(rawRole)
        if (parsedRole != null) return parsedRole

        return AdminRole.ADMIN
    }

    fun resolveEffectiveAdminRole(
        claims: Map<String, Any?>,
        adminDocExists: Boolean,
        adminDocActive: Boolean?,
        adminDocStatus: String?,
        adminDocRole: String?
    ): AdminRole? {
        if ((claims["admin"] as? Boolean) != true) return null
        val claimRole = resolveRoleFromClaims(claims) ?: return null
        if (!adminDocExists) return null
        if (adminDocActive != true) return null
        val normalizedStatus = adminDocStatus?.trim()?.lowercase(Locale.US).orEmpty()
        if (normalizedStatus.isNotEmpty() && normalizedStatus != "active") {
            return null
        }
        val docRole = AdminRole.fromWireOrNull(adminDocRole) ?: return null
        return if (docRole == claimRole) docRole else null
    }
}

enum class AdminSection(val title: String) {
    DASHBOARD("Dashboard"),
    USERS_MANAGEMENT("Users Management"),
    BLOCKED_USERS("Blocked Users"),
    MESSAGES_AND_CHATS("Messages & Chats"),
    CALLS_MANAGEMENT("Calls Management"),
    GROUPS_MANAGEMENT("Groups Management"),
    REPORTS_AND_MODERATION("Reports & Moderation"),
    ANALYTICS("Analytics"),
    NOTIFICATIONS("Notifications"),
    SECURITY_AND_PRIVACY("Security & Privacy"),
    ADMIN_ROLES("Admin Roles"),
    ACTIVITY_LOGS("Activity Logs"),
    APP_SETTINGS("App Settings")
}

const val SERVER_MANAGED_ADMIN_NOTICE =
    "Strict zero-knowledge end-to-end encryption is enforced. Administrators can view metadata only and cannot decrypt private messages, media, or encryption keys."

const val E2EE_ADMIN_CONTENT_NOTICE =
    "Private messages are end-to-end encrypted. Administrators can inspect metadata only and cannot decrypt private message content."

data class AdminBlockedUserEntry(
    val id: String = "",
    val blockerUid: String = "",
    val blockerUsername: String = "",
    val blockerDisplayName: String = "",
    val blockedUid: String = "",
    val blockedUsername: String = "",
    val blockedDisplayName: String = "",
    val reason: String = "",
    val blockedAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val status: String = "active"
)

data class AdminBlockHistoryEntry(
    val id: String = "",
    val blockerUid: String = "",
    val blockerUsername: String = "",
    val blockerDisplayName: String = "",
    val targetUid: String = "",
    val targetUsername: String = "",
    val targetDisplayName: String = "",
    val action: String = "blocked",
    val reason: String = "",
    val createdAtEpochMs: Long = 0L
) {
    val isUnblocked: Boolean get() = action.equals("unblocked", ignoreCase = true)
}

data class AdminUserBlockStat(
    val uid: String = "",
    val username: String = "",
    val displayName: String = "",
    val activeBlocksCount: Int = 0,
    val activeTimesBlocked: Int = 0,
    val totalBlockedByUser: Int = 0,
    val totalTimesBlocked: Int = 0,
    val totalUnblocksIssued: Int = 0
)

data class AdminBlockedUsersSummary(
    val totalActiveBlocks: Int = 0,
    val totalHistoryEvents: Int = 0,
    val totalUnblockedEvents: Int = 0,
    val uniqueBlockers: Int = 0,
    val uniqueBlockedUsers: Int = 0
)

data class AdminBlockedUsersPagination(
    val page: Int = 1,
    val pageSize: Int = 50,
    val totalActiveBlocks: Int = 0,
    val totalHistoryEvents: Int = 0,
    val totalStats: Int = 0,
    val hasMoreActive: Boolean = false,
    val hasMoreHistory: Boolean = false,
    val hasMoreStats: Boolean = false,
    val scannedUsers: Int = 0,
    val truncated: Boolean = false
)

data class AdminBlockedUsersSnapshot(
    val activeBlocks: List<AdminBlockedUserEntry> = emptyList(),
    val historyEvents: List<AdminBlockHistoryEntry> = emptyList(),
    val userBlockStats: List<AdminUserBlockStat> = emptyList(),
    val pagination: AdminBlockedUsersPagination = AdminBlockedUsersPagination(),
    val summary: AdminBlockedUsersSummary = AdminBlockedUsersSummary(),
    val generatedAtEpochMs: Long = 0L
)

sealed interface AdminBlockedUsersUiState {
    data object Idle : AdminBlockedUsersUiState
    data object Loading : AdminBlockedUsersUiState
    data class Success(val snapshot: AdminBlockedUsersSnapshot) : AdminBlockedUsersUiState
    data class Error(val message: String) : AdminBlockedUsersUiState
}

data class AdminChatParticipantMeta(
    val uid: String = "",
    val username: String = "",
    val displayName: String = ""
)

data class AdminChatSummary(
    val chatId: String = "",
    val type: String = "direct",
    val title: String = "",
    val participantCount: Int = 0,
    val participants: List<AdminChatParticipantMeta> = emptyList(),
    val messageCount: Long? = null,
    val createdAtEpochMs: Long = 0L,
    val lastActivityEpochMs: Long = 0L,
    val encryptionStatus: String = "end_to_end_encrypted",
    val contentNotice: String = E2EE_ADMIN_CONTENT_NOTICE
)

data class AdminChatListItem(
    val chatId: String = "",
    val type: String = "direct",
    val title: String = "",
    val participantCount: Int = 0,
    val participants: List<AdminChatParticipantMeta> = emptyList(),
    val messageCount: Long = 0L,
    val lastMessageType: String = "text",
    val lastActivityEpochMs: Long = 0L,
    val createdAtEpochMs: Long = 0L,
    val encryptionStatus: String = "end_to_end_encrypted"
)

data class AdminChatsPage(
    val chats: List<AdminChatListItem> = emptyList(),
    val totalMatched: Int = 0,
    val scannedCount: Int = 0,
    val hasMore: Boolean = false,
    val nextCursor: String? = null
)

data class AdminWhitelistEntry(
    val entryId: String = "",
    val email: String = "",
    val uid: String = "",
    val displayName: String = "",
    val role: String = AdminRole.MODERATOR.wireValue,
    val active: Boolean = true,
    val notes: String = "",
    val addedByUid: String = "",
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
) {
    val roleEnum: AdminRole get() = AdminRole.fromWire(role)
    val identifier: String get() = email.ifBlank { uid.ifBlank { entryId } }
}

data class AdminInspectedMessage(
    val messageId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderUsername: String = "",
    val type: String = "text",
    val text: String = "",
    val replyToSenderName: String = "",
    val replyToPreview: String = "",
    val createdAtEpochMs: Long = 0L,
    val deleted: Boolean = false,
    val encryptionMode: String = "server_managed_v1",
    val decryptionStatus: String = "decrypted",
    val migratedFromLegacy: Boolean = false,
    val hasMedia: Boolean = false,
    val mediaUrl: String = "",
    val mediaFileName: String = "",
    val mediaMimeType: String = "",
    val mediaSizeBytes: Long = 0L,
    val durationMs: Long = 0L
)

data class AdminChatMessagesPage(
    val chatId: String = "",
    val type: String = "direct",
    val title: String = "",
    val participants: List<AdminChatParticipantMeta> = emptyList(),
    val totalMessageCount: Long = 0L,
    val returnedCount: Int = 0,
    val hasMore: Boolean = false,
    val nextCursor: String? = null,
    val encryptionPolicy: String = "server_managed_encryption",
    val messages: List<AdminInspectedMessage> = emptyList()
)

data class AdminInspectedMedia(
    val chatId: String = "",
    val messageId: String = "",
    val type: String = "media",
    val mediaData: String = "",
    val mediaUrl: String = "",
    val mediaFileName: String = "",
    val mediaMimeType: String = "",
    val durationMs: Long = 0L
)

data class AdminMigrationReport(
    val chatId: String = "",
    val dryRun: Boolean = true,
    val allParticipantsConsented: Boolean = false,
    val consentSummary: Map<String, String> = emptyMap(),
    val keyBackupOwnersFound: Int = 0,
    val totalScanned: Int = 0,
    val alreadyServerManagedCount: Int = 0,
    val plaintextCount: Int = 0,
    val recoverableCount: Int = 0,
    val migratedCount: Int = 0,
    val unrecoverableCount: Int = 0
)

@IgnoreExtraProperties
data class AdminAccountRecord(
    @DocumentId val id: String = "",
    val uid: String = "",
    val username: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = AdminRole.MODERATOR.wireValue,
    val status: String = "active",
    val active: Boolean = true,
    val lastLoginAtEpochMs: Long = 0L,
    val createdAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedUid: String get() = uid.ifBlank { id }
    val roleEnum: AdminRole get() = AdminRole.fromWire(role)
    val isAccountActive: Boolean get() = active && status != "suspended"
}

@IgnoreExtraProperties
data class UserModerationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val status: String = "active",
    val reason: String = "",
    val updatedByUid: String = "",
    val updatedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedUid: String get() = userId.ifBlank { id }
    val isSuspended: Boolean get() = status == "suspended"
    val isFlagged: Boolean get() = status == "flagged"
}

@IgnoreExtraProperties
data class AdminAppSettings(
    @DocumentId val id: String = "app_config",
    val appName: String = "PulseChat",
    val tagline: String = "Fast, private real-time messaging",
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "PulseChat is undergoing scheduled maintenance. Please check back shortly.",
    val registrationEnabled: Boolean = true,
    val maxGroupSize: Int = 20,
    val defaultDisappearingSeconds: Long = 0L,
    val communityGuidelines: String = "Respect privacy, prohibit spam, harassment, impersonation, and malicious links.",
    val privacyPolicy: String = "Private messages use client-side end-to-end encryption (X3DH + AES-GCM). Administrators can view metadata and user-submitted reports only; they cannot decrypt private messages, media, or encryption keys.",
    val termsOfService: String = "Use PulseChat responsibly. Accounts violating safety policies may be suspended.",
    val updatedByUid: String = "",
    val updatedByName: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class AdminAnnouncement(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val targetAudience: String = "all",
    val targetGroupId: String = "",
    val targetUserIds: List<String> = emptyList(),
    val status: String = "draft",
    val deliveryPending: Boolean = false,
    val deliveryNote: String = "",
    val scheduledAtEpochMs: Long = 0L,
    val sentCount: Int = 0,
    val failedCount: Int = 0,
    val recipientCount: Int = 0,
    val createdByUid: String = "",
    val createdByName: String = "",
    val sentAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class AdminActivityLog(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val adminName: String = "",
    val adminRole: String = AdminRole.ADMIN.wireValue,
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class SecurityEventRecord(
    @DocumentId val id: String = "",
    val eventType: String = "",
    val severity: String = "info",
    val actorUid: String = "",
    val targetUid: String = "",
    val description: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class DailyMessagePoint(
    val dateLabel: String,
    val count: Long
)

data class ServerAdminOverview(
    val backendReachable: Boolean = false,
    val backendMessage: String = "",
    val totalAuthUsers: Int? = null,
    val disabledUsersCount: Int? = null,
    val totalMessages: Long? = null,
    val messagesIndexReady: Boolean = true,
    val indexError: String = "",
    val dailyMessages: List<DailyMessagePoint> = emptyList(),
    val generatedAtEpochMs: Long = 0L
)

data class AdminChartPoint(
    val label: String,
    val value: Float
)

data class AdminAnalyticsSnapshot(
    val totalUsers: Int = 0,
    val onlineUsers: Int = 0,
    val offlineUsers: Int = 0,
    val suspendedUsers: Int = 0,
    val totalChats: Int = 0,
    val totalDirectChats: Int = 0,
    val totalGroups: Int = 0,
    val totalCalls: Int = 0,
    val voiceCalls: Int = 0,
    val videoCalls: Int = 0,
    val completedCalls: Int = 0,
    val missedCalls: Int = 0,
    val rejectedCalls: Int = 0,
    val failedCalls: Int = 0,
    val totalReports: Int = 0,
    val pendingReports: Int = 0,
    val underReviewReports: Int = 0,
    val resolvedReports: Int = 0,
    val rejectedOrDismissedReports: Int = 0,
    val totalMessages: Long? = null,
    val dau: Int = 0,
    val mau: Int = 0,
    val newRegistrations7d: Int = 0,
    val newRegistrations30d: Int = 0,
    val retentionPercent: Int = 0,
    val dailyUserActivity: List<AdminChartPoint> = emptyList(),
    val monthlyUserActivity: List<AdminChartPoint> = emptyList(),
    val dailyMessagesSeries: List<AdminChartPoint> = emptyList(),
    val dailyActiveMessageThreads: List<AdminChartPoint> = emptyList(),
    val dailyRegistrations7d: List<AdminChartPoint> = emptyList(),
    val monthlyRegistrations6m: List<AdminChartPoint> = emptyList(),
    val groupCreationTrend: List<AdminChartPoint> = emptyList(),
    val reportTrend: List<AdminChartPoint> = emptyList()
)

object AdminAnalyticsCalculator {
    private const val HEARTBEAT_STALE_MS = 120_000L
    private const val DAY_MS = 86_400_000L

    fun isUserCurrentlyOnline(profile: PublicProfile, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!profile.isOnline) return false
        val hb = profile.lastHeartbeatAt?.toDate()?.time
        if (hb != null && hb > 0L) {
            return (nowMs - hb) <= HEARTBEAT_STALE_MS
        }
        val activeLatest = profile.activeSessions.values.maxOfOrNull { it.toDate().time }
        if (activeLatest != null && activeLatest > 0L) {
            return (nowMs - activeLatest) <= HEARTBEAT_STALE_MS
        }
        return true
    }

    fun compute(
        profiles: List<PublicProfile>,
        moderationMap: Map<String, UserModerationRecord>,
        chats: List<ChatRoom>,
        calls: List<CallSession>,
        reports: List<UserReport>,
        serverOverview: ServerAdminOverview,
        nowMs: Long = System.currentTimeMillis()
    ): AdminAnalyticsSnapshot {
        val totalUsers = maxOf(profiles.size, serverOverview.totalAuthUsers ?: 0)
        val onlineUsers = profiles.count { profile ->
            val mod = moderationMap[profile.userId]
            mod?.isSuspended != true && isUserCurrentlyOnline(profile, nowMs)
        }
        val offlineUsers = (totalUsers - onlineUsers).coerceAtLeast(0)
        val suspendedUsers = moderationMap.values.count { it.isSuspended }

        val groups = chats.filter { it.isGroup }
        val directChats = chats.count { !it.isGroup }

        val completedCalls = calls.count { it.callStatus == CallStatus.ENDED }
        val missedCalls = calls.count { it.callStatus == CallStatus.MISSED }
        val rejectedCalls = calls.count { it.callStatus == CallStatus.REJECTED }
        val failedCalls = calls.count { it.callStatus == CallStatus.FAILED }
        val voiceCalls = calls.count { it.type == CallType.VOICE }
        val videoCalls = calls.count { it.type == CallType.VIDEO }

        val pendingReports = reports.count { it.statusEnum == ReportStatus.PENDING }
        val underReviewReports = reports.count { it.statusEnum == ReportStatus.UNDER_REVIEW }
        val resolvedReports = reports.count { it.statusEnum == ReportStatus.RESOLVED }
        val rejectedOrDismissed = reports.count {
            it.statusEnum == ReportStatus.REJECTED || it.statusEnum == ReportStatus.DISMISSED
        }

        val dayAgo = nowMs - DAY_MS
        val sevenDaysAgo = nowMs - 7L * DAY_MS
        val thirtyDaysAgo = nowMs - 30L * DAY_MS

        fun lastActiveMs(p: PublicProfile): Long =
            maxOf(
                p.lastHeartbeatAt?.toDate()?.time ?: 0L,
                p.lastSeen?.toDate()?.time ?: 0L,
                p.updatedAt?.toDate()?.time ?: 0L,
                p.createdAt?.toDate()?.time ?: 0L
            )

        val dau = profiles.count { p -> isUserCurrentlyOnline(p, nowMs) || lastActiveMs(p) >= dayAgo }
        val mau = profiles.count { p -> isUserCurrentlyOnline(p, nowMs) || lastActiveMs(p) >= thirtyDaysAgo }
        val newReg7d = profiles.count { (it.createdAt?.toDate()?.time ?: 0L) >= sevenDaysAgo }
        val newReg30d = profiles.count { (it.createdAt?.toDate()?.time ?: 0L) >= thirtyDaysAgo }
        val retentionPercent = if (totalUsers > 0) {
            ((mau.toFloat() / totalUsers.toFloat()) * 100f).toInt().coerceIn(0, 100)
        } else {
            0
        }

        val dayFmt = SimpleDateFormat("MM/dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val monthFmt = SimpleDateFormat("MMM", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        // Last 7 days daily user activity (real active/created users per UTC day)
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStartMs = utcCal.timeInMillis

        val dailyUserActivity = (6 downTo 0).map { offset ->
            val start = todayStartMs - offset * DAY_MS
            val end = start + DAY_MS
            val count = profiles.count { p ->
                val created = p.createdAt?.toDate()?.time ?: 0L
                val active = lastActiveMs(p)
                (created in start until end) || (active in start until end) ||
                    (offset == 0 && isUserCurrentlyOnline(p, nowMs))
            }
            AdminChartPoint(
                label = dayFmt.format(Date(start)),
                value = count.toFloat()
            )
        }

        val dailyRegistrations7d = (6 downTo 0).map { offset ->
            val start = todayStartMs - offset * DAY_MS
            val end = start + DAY_MS
            val count = profiles.count { p ->
                val created = p.createdAt?.toDate()?.time ?: 0L
                created in start until end
            }
            AdminChartPoint(
                label = dayFmt.format(Date(start)),
                value = count.toFloat()
            )
        }

        val dailyActiveThreads = (6 downTo 0).map { offset ->
            val start = todayStartMs - offset * DAY_MS
            val end = start + DAY_MS
            val count = chats.count { chat ->
                val activity = chat.lastActivityEpochMs()
                activity in start until end
            }
            AdminChartPoint(
                label = dayFmt.format(Date(start)),
                value = count.toFloat()
            )
        }

        val groupTrend = (6 downTo 0).map { offset ->
            val start = todayStartMs - offset * DAY_MS
            val end = start + DAY_MS
            val count = groups.count { g ->
                val created = g.createdAt?.toDate()?.time ?: 0L
                created in start until end
            }
            AdminChartPoint(
                label = dayFmt.format(Date(start)),
                value = count.toFloat()
            )
        }

        val reportTrend = (6 downTo 0).map { offset ->
            val start = todayStartMs - offset * DAY_MS
            val end = start + DAY_MS
            val count = reports.count { r ->
                val created = r.createdAt?.toDate()?.time ?: 0L
                created in start until end
            }
            AdminChartPoint(
                label = dayFmt.format(Date(start)),
                value = count.toFloat()
            )
        }

        // Last 6 months monthly user activity and registration trends (UTC months)
        val monthlyActivity = (5 downTo 0).map { monthOffset ->
            val calStart = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = nowMs
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MONTH, -monthOffset)
            }
            val startMs = calStart.timeInMillis
            val calEnd = (calStart.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            val endMs = calEnd.timeInMillis
            val count = profiles.count { p ->
                val created = p.createdAt?.toDate()?.time ?: 0L
                val active = lastActiveMs(p)
                (created in startMs until endMs) || (active in startMs until endMs)
            }
            AdminChartPoint(
                label = monthFmt.format(Date(startMs)),
                value = count.toFloat()
            )
        }

        val monthlyRegistrations6m = (5 downTo 0).map { monthOffset ->
            val calStart = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = nowMs
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MONTH, -monthOffset)
            }
            val startMs = calStart.timeInMillis
            val calEnd = (calStart.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            val endMs = calEnd.timeInMillis
            val count = profiles.count { p ->
                val created = p.createdAt?.toDate()?.time ?: 0L
                created in startMs until endMs
            }
            AdminChartPoint(
                label = monthFmt.format(Date(startMs)),
                value = count.toFloat()
            )
        }

        val dailyMsgsSeries = if (serverOverview.dailyMessages.isNotEmpty()) {
            serverOverview.dailyMessages.map { pt ->
                AdminChartPoint(label = pt.dateLabel, value = pt.count.toFloat())
            }
        } else {
            emptyList()
        }

        return AdminAnalyticsSnapshot(
            totalUsers = totalUsers,
            onlineUsers = onlineUsers,
            offlineUsers = offlineUsers,
            suspendedUsers = suspendedUsers,
            totalChats = chats.size,
            totalDirectChats = directChats,
            totalGroups = groups.size,
            totalCalls = calls.size,
            voiceCalls = voiceCalls,
            videoCalls = videoCalls,
            completedCalls = completedCalls,
            missedCalls = missedCalls,
            rejectedCalls = rejectedCalls,
            failedCalls = failedCalls,
            totalReports = reports.size,
            pendingReports = pendingReports,
            underReviewReports = underReviewReports,
            resolvedReports = resolvedReports,
            rejectedOrDismissedReports = rejectedOrDismissed,
            totalMessages = serverOverview.totalMessages,
            dau = dau,
            mau = mau,
            newRegistrations7d = newReg7d,
            newRegistrations30d = newReg30d,
            retentionPercent = retentionPercent,
            dailyUserActivity = dailyUserActivity,
            monthlyUserActivity = monthlyActivity,
            dailyMessagesSeries = dailyMsgsSeries,
            dailyActiveMessageThreads = dailyActiveThreads,
            dailyRegistrations7d = dailyRegistrations7d,
            monthlyRegistrations6m = monthlyRegistrations6m,
            groupCreationTrend = groupTrend,
            reportTrend = reportTrend
        )
    }
}
