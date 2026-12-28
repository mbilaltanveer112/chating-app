package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdminAccountRecord
import com.example.data.model.AdminActivityLog
import com.example.data.model.AdminAnalyticsCalculator
import com.example.data.model.AdminAnalyticsSnapshot
import com.example.data.model.AdminAnnouncement
import com.example.data.model.AdminAppSettings
import com.example.data.model.AdminBlockedUsersSnapshot
import com.example.data.model.AdminBlockedUsersUiState
import com.example.data.model.AdminChatListItem
import com.example.data.model.AdminChatMessagesPage
import com.example.data.model.AdminChatSummary
import com.example.data.model.AdminChatsPage
import com.example.data.model.AdminInspectedMedia
import com.example.data.model.AdminMigrationReport
import com.example.data.model.AdminRole
import com.example.data.model.AdminSection
import com.example.data.model.AdminUserBlockStat
import com.example.data.model.AdminWhitelistEntry
import com.example.data.model.CallSession
import com.example.data.model.ChatRoom
import com.example.data.model.PublicProfile
import com.example.data.model.ReportStatus
import com.example.data.model.SecurityEventRecord
import com.example.data.model.ServerAdminOverview
import com.example.data.model.UserModerationRecord
import com.example.data.model.UserReport
import com.example.data.repository.AdminRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminViewModel(
    private val currentUserId: String,
    private val adminRepository: AdminRepository
) : ViewModel() {

    private val _currentSection = MutableStateFlow(AdminSection.DASHBOARD)
    val currentSection: StateFlow<AdminSection> = _currentSection.asStateFlow()

    private val _isActionLoading = MutableStateFlow(false)
    val isActionLoading: StateFlow<Boolean> = _isActionLoading.asStateFlow()

    private val _serverOverview = MutableStateFlow(ServerAdminOverview())
    val serverOverview: StateFlow<ServerAdminOverview> = _serverOverview.asStateFlow()

    private val _blockedUsersState = MutableStateFlow<AdminBlockedUsersUiState>(AdminBlockedUsersUiState.Idle)
    val blockedUsersState: StateFlow<AdminBlockedUsersUiState> = _blockedUsersState.asStateFlow()

    private val _blockStatsMap = MutableStateFlow<Map<String, AdminUserBlockStat>>(emptyMap())
    val blockStatsMap: StateFlow<Map<String, AdminUserBlockStat>> = _blockStatsMap.asStateFlow()

    private val _backendAdmins = MutableStateFlow<List<AdminAccountRecord>>(emptyList())

    private val _whitelistEntries = MutableStateFlow<List<AdminWhitelistEntry>>(emptyList())
    val whitelistEntries: StateFlow<List<AdminWhitelistEntry>> = _whitelistEntries.asStateFlow()

    private val _whitelistLoading = MutableStateFlow(false)
    val whitelistLoading: StateFlow<Boolean> = _whitelistLoading.asStateFlow()

    private val _paginatedChats = MutableStateFlow<AdminChatsPage>(AdminChatsPage())
    val paginatedChats: StateFlow<AdminChatsPage> = _paginatedChats.asStateFlow()

    private val _paginatedChatsLoading = MutableStateFlow(false)
    val paginatedChatsLoading: StateFlow<Boolean> = _paginatedChatsLoading.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val isBackendConfigured: Boolean
        get() = adminRepository.isBackendConfigured()

    private val _myAdminRecordResolved = MutableStateFlow(false)
    val myAdminRecordResolved: StateFlow<Boolean> = _myAdminRecordResolved.asStateFlow()

    val myAdminRecord: StateFlow<AdminAccountRecord?> = adminRepository.observeMyAdminRecord(currentUserId)
        .onEach { _myAdminRecordResolved.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val profiles: StateFlow<List<PublicProfile>> = adminRepository.observeAllProfiles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val moderationMap: StateFlow<Map<String, UserModerationRecord>> = adminRepository.observeAllUserModeration()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val chats: StateFlow<List<ChatRoom>> = adminRepository.observeAllChatMetadata()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val calls: StateFlow<List<CallSession>> = adminRepository.observeAllCallMetadata()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reports: StateFlow<List<UserReport>> = adminRepository.observeAllReports()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val appSettings: StateFlow<AdminAppSettings> = adminRepository.observeAdminSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AdminAppSettings())

    val announcements: StateFlow<List<AdminAnnouncement>> = adminRepository.observeAnnouncements()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activityLogs: StateFlow<List<AdminActivityLog>> = adminRepository.observeActivityLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val securityEvents: StateFlow<List<SecurityEventRecord>> = adminRepository.observeSecurityEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val firestoreAdmins: StateFlow<List<AdminAccountRecord>> = adminRepository.observeFirestoreAdmins()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adminRoles: StateFlow<List<AdminAccountRecord>> = combine(
        firestoreAdmins,
        _backendAdmins
    ) { fsList, backendList ->
        val merged = linkedMapOf<String, AdminAccountRecord>()
        fsList.forEach { merged[it.resolvedUid] = it }
        backendList.forEach { b ->
            val existing = merged[b.resolvedUid]
            merged[b.resolvedUid] = if (existing != null) {
                b.copy(
                    createdAt = existing.createdAt,
                    updatedAt = existing.updatedAt,
                    active = b.isAccountActive && existing.active
                )
            } else {
                b
            }
        }
        merged.values.sortedBy { it.roleEnum.ordinal }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val analytics: StateFlow<AdminAnalyticsSnapshot> = combine(
        combine(profiles, moderationMap, chats) { p, m, c -> Triple(p, m, c) },
        combine(calls, reports, _serverOverview) { ca, r, ov -> Triple(ca, r, ov) }
    ) { (p, m, c), (ca, r, ov) ->
        AdminAnalyticsCalculator.compute(
            profiles = p,
            moderationMap = m,
            chats = c,
            calls = ca,
            reports = r,
            serverOverview = ov
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AdminAnalyticsSnapshot())

    init {
        refreshServerOverview()
        refreshAdminRoles()
        refreshBlockedUsers()
    }

    private fun requireVerifiedActor(): AdminAccountRecord? {
        val actor = myAdminRecord.value
        if (actor == null || !actor.isAccountActive) {
            _snackbarEvents.tryEmit("Verified administrator access is required for this action.")
            return null
        }
        return actor
    }

    fun selectSection(section: AdminSection) {
        _currentSection.value = section
        when (section) {
            AdminSection.DASHBOARD, AdminSection.ANALYTICS -> refreshServerOverview()
            AdminSection.ADMIN_ROLES -> {
                refreshAdminRoles()
                refreshAdminWhitelist()
            }
            AdminSection.BLOCKED_USERS, AdminSection.USERS_MANAGEMENT -> refreshBlockedUsers()
            AdminSection.MESSAGES_AND_CHATS -> searchAdminChats(search = "", reset = true)
            else -> Unit
        }
    }

    fun refreshServerOverview() {
        viewModelScope.launch {
            _serverOverview.value = adminRepository.fetchServerOverview()
        }
    }

    fun refreshAdminRoles() {
        if (!isBackendConfigured) return
        viewModelScope.launch {
            adminRepository.fetchAdminRolesFromBackend().onSuccess { list ->
                _backendAdmins.value = list
            }
        }
    }

    fun refreshAdminWhitelist() {
        if (!isBackendConfigured) return
        val actor = myAdminRecord.value ?: return
        if (!actor.roleEnum.canManageRoles) return
        viewModelScope.launch {
            _whitelistLoading.value = true
            adminRepository.fetchAdminWhitelist().onSuccess { list ->
                _whitelistEntries.value = list
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: "Unable to load admin whitelist.")
            }
            _whitelistLoading.value = false
        }
    }

    fun addWhitelistEntry(
        email: String,
        uid: String,
        displayName: String,
        role: AdminRole,
        active: Boolean,
        notes: String,
        onComplete: (Result<AdminWhitelistEntry>) -> Unit
    ) {
        val actor = requireVerifiedActor() ?: run {
            onComplete(Result.failure(IllegalAccessException("Verified administrator access is required.")))
            return
        }
        if (!actor.roleEnum.canManageRoles) {
            val err = IllegalAccessException("Only Super Admin can manage the admin whitelist.")
            _snackbarEvents.tryEmit(err.message ?: "Permission denied.")
            onComplete(Result.failure(err))
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            val res = adminRepository.createWhitelistEntry(email, uid, displayName, role, active, notes)
            _isActionLoading.value = false
            res.fold(
                onSuccess = {
                    _snackbarEvents.emit("Added ${it.identifier} to admin whitelist.")
                    refreshAdminWhitelist()
                },
                onFailure = { err ->
                    _snackbarEvents.emit(err.message ?: "Failed to add whitelist entry.")
                }
            )
            onComplete(res)
        }
    }

    fun updateWhitelistEntry(
        entryId: String,
        role: AdminRole? = null,
        active: Boolean? = null,
        notes: String? = null
    ) {
        val actor = requireVerifiedActor() ?: return
        if (!actor.roleEnum.canManageRoles) {
            _snackbarEvents.tryEmit("Only Super Admin can modify the admin whitelist.")
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            adminRepository.updateWhitelistEntry(entryId = entryId, role = role, active = active, notes = notes).fold(
                onSuccess = {
                    _snackbarEvents.emit("Whitelist entry updated.")
                    refreshAdminWhitelist()
                },
                onFailure = { err ->
                    _snackbarEvents.emit(err.message ?: "Failed to update whitelist entry.")
                }
            )
            _isActionLoading.value = false
        }
    }

    fun deleteWhitelistEntry(entryId: String) {
        val actor = requireVerifiedActor() ?: return
        if (!actor.roleEnum.canManageRoles) {
            _snackbarEvents.tryEmit("Only Super Admin can remove whitelist entries.")
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            adminRepository.deleteWhitelistEntry(entryId).fold(
                onSuccess = {
                    _snackbarEvents.emit("Whitelist entry removed.")
                    refreshAdminWhitelist()
                },
                onFailure = { err ->
                    _snackbarEvents.emit(err.message ?: "Failed to remove whitelist entry.")
                }
            )
            _isActionLoading.value = false
        }
    }

    fun refreshBlockedUsers(
        search: String = "",
        status: String = "all",
        page: Int = 1,
        pageSize: Int = 50
    ) {
        viewModelScope.launch {
            _blockedUsersState.value = AdminBlockedUsersUiState.Loading
            adminRepository.fetchBlockedUsersSnapshot(
                search = search,
                status = status,
                page = page,
                pageSize = pageSize
            ).fold(
                onSuccess = { snapshot: AdminBlockedUsersSnapshot ->
                    _blockedUsersState.value = AdminBlockedUsersUiState.Success(snapshot)
                    if (search.isBlank() && status == "all" && page == 1) {
                        _blockStatsMap.value = snapshot.userBlockStats.associateBy { it.uid }
                    }
                },
                onFailure = { err ->
                    _blockedUsersState.value = AdminBlockedUsersUiState.Error(
                        err.message ?: "Unable to load blocked user records."
                    )
                }
            )
        }
    }

    fun searchAdminChats(
        search: String = "",
        typeFilter: String = "all",
        reset: Boolean = true
    ) {
        if (!isBackendConfigured) return
        val cursor = if (reset) null else _paginatedChats.value.nextCursor
        if (!reset && (cursor.isNullOrBlank() || _paginatedChatsLoading.value)) return
        viewModelScope.launch {
            _paginatedChatsLoading.value = true
            adminRepository.fetchAdminChatsPage(
                search = search,
                typeFilter = typeFilter,
                limit = 40,
                cursor = cursor
            ).onSuccess { page ->
                if (reset) {
                    _paginatedChats.value = page
                } else {
                    val existingIds = _paginatedChats.value.chats.mapTo(hashSetOf()) { it.chatId }
                    val merged = _paginatedChats.value.chats + page.chats.filterNot { existingIds.contains(it.chatId) }
                    _paginatedChats.value = page.copy(
                        chats = merged,
                        totalMatched = merged.size,
                        scannedCount = _paginatedChats.value.scannedCount + page.scannedCount
                    )
                }
            }.onFailure { err ->
                _snackbarEvents.emit(err.message ?: "Unable to search conversations.")
            }
            _paginatedChatsLoading.value = false
        }
    }

    fun reviewBlockActivity(
        blockerUid: String,
        targetUid: String,
        reviewNotes: String,
        flagForSecurity: Boolean,
        onComplete: (Boolean) -> Unit = {}
    ) {
        val actor = requireVerifiedActor() ?: run {
            onComplete(false)
            return
        }
        if (!actor.roleEnum.canModerateReports) {
            _snackbarEvents.tryEmit("Role '${actor.roleEnum.label}' cannot submit moderation reviews.")
            onComplete(false)
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            adminRepository.reviewBlockActivity(
                blockerUid = blockerUid,
                targetUid = targetUid,
                reviewNotes = reviewNotes,
                flagForSecurity = flagForSecurity
            ).fold(
                onSuccess = {
                    _snackbarEvents.emit("Blocking activity review recorded in Activity Logs. User block preferences were not modified.")
                    onComplete(true)
                },
                onFailure = { err ->
                    _snackbarEvents.emit(err.message ?: "Unable to record blocking review.")
                    onComplete(false)
                }
            )
            _isActionLoading.value = false
        }
    }

    suspend fun loadChatSummary(chatRoom: ChatRoom): AdminChatSummary {
        return adminRepository.fetchChatSummary(chatRoom).getOrElse {
            AdminChatSummary(
                chatId = chatRoom.id,
                type = if (chatRoom.isGroup) "group" else "direct",
                title = if (chatRoom.isGroup) chatRoom.title.ifBlank { "Untitled Group" } else "Direct Conversation",
                participantCount = chatRoom.memberUids.size
            )
        }
    }

    fun setUserStatus(targetUid: String, nextStatus: String, reason: String) {
        val actor = requireVerifiedActor() ?: return
        if (!actor.roleEnum.canManageUsers) {
            _snackbarEvents.tryEmit("Role '${actor.roleEnum.label}' cannot modify user account status.")
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            adminRepository.setUserModerationStatus(targetUid, nextStatus, reason, actor).fold(
                onSuccess = {
                    val verb = when (nextStatus) {
                        "suspended" -> "suspended"
                        "flagged" -> "flagged for review"
                        else -> "reactivated"
                    }
                    _snackbarEvents.emit("User account $verb.")
                    refreshServerOverview()
                },
                onFailure = { err ->
                    _snackbarEvents.emit(err.message ?: "Failed to update user status.")
                }
            )
            _isActionLoading.value = false
        }
    }

    fun deleteGroup(chatId: String, groupTitle: String, reason: String) {
        val actor = requireVerifiedActor() ?: return
        if (!actor.roleEnum.canDeleteGroups) {
            _snackbarEvents.tryEmit("Role '${actor.roleEnum.label}' cannot delete groups.")
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            adminRepository.removeGroup(chatId, groupTitle, reason, actor).fold(
                onSuccess = {
                    _snackbarEvents.emit("Group '$groupTitle' removed.")
                },
                onFailure = { err ->
                    _snackbarEvents.emit(err.message ?: "Unable to remove group.")
                }
            )
            _isActionLoading.value = false
        }
    }

    fun updateReportModeration(
        report: UserReport,
        nextStatus: ReportStatus,
        reviewNotes: String,
        internalNotes: String,
        assignedToUid: String,
        assignedToName: String,
        actionTaken: String
    ) {
        val actor = requireVerifiedActor() ?: return
        if (!actor.roleEnum.canModerateReports &&
            (nextStatus == ReportStatus.RESOLVED || nextStatus == ReportStatus.DISMISSED || nextStatus == ReportStatus.REJECTED)
        ) {
            _snackbarEvents.tryEmit("Support Agents can triage reports and add notes, but cannot finalize resolutions.")
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            adminRepository.updateReportModeration(
                report = report,
                nextStatus = nextStatus,
                reviewNotes = reviewNotes,
                internalNotes = internalNotes,
                assignedToUid = assignedToUid,
                assignedToName = assignedToName,
                actionTaken = actionTaken,
                actor = actor
            ).fold(
                onSuccess = {
                    _snackbarEvents.emit("Report #${report.id.takeLast(6).uppercase()} updated to ${nextStatus.label}.")
                },
                onFailure = { err ->
                    _snackbarEvents.emit(err.message ?: "Unable to update report.")
                }
            )
            _isActionLoading.value = false
        }
    }

    fun sendAnnouncement(
        title: String,
        body: String,
        targetAudience: String,
        targetGroupId: String,
        targetUserIds: List<String>,
        scheduledAtEpochMs: Long
    ) {
        val actor = requireVerifiedActor() ?: return
        if (!actor.roleEnum.canBroadcastNotifications) {
            _snackbarEvents.tryEmit("Only Admin or Super Admin can send announcements.")
            return
        }
        if (title.isBlank() || body.isBlank()) {
            _snackbarEvents.tryEmit("Title and announcement message are required.")
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            adminRepository.createOrBroadcastAnnouncement(
                title = title,
                body = body,
                targetAudience = targetAudience,
                targetGroupId = targetGroupId,
                targetUserIds = targetUserIds,
                scheduledAtEpochMs = scheduledAtEpochMs,
                actor = actor
            ).fold(
                onSuccess = { msg -> _snackbarEvents.emit(msg) },
                onFailure = { err -> _snackbarEvents.emit(err.message ?: "Unable to dispatch announcement.") }
            )
            _isActionLoading.value = false
        }
    }

    fun saveAppSettings(settings: AdminAppSettings) {
        val actor = requireVerifiedActor() ?: return
        if (!actor.roleEnum.canEditAppSettings) {
            _snackbarEvents.tryEmit("Only Admin or Super Admin can modify app settings.")
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            adminRepository.saveAppSettings(settings, actor).fold(
                onSuccess = { _snackbarEvents.emit("PulseChat app settings saved.") },
                onFailure = { err -> _snackbarEvents.emit(err.message ?: "Unable to save settings.") }
            )
            _isActionLoading.value = false
        }
    }

    fun createAdminAccount(
        username: String,
        displayName: String,
        role: AdminRole,
        password: String,
        onComplete: (Result<AdminAccountRecord>) -> Unit
    ) {
        val actor = requireVerifiedActor() ?: run {
            onComplete(Result.failure(IllegalAccessException("Verified administrator access is required.")))
            return
        }
        if (!actor.roleEnum.canManageRoles) {
            val err = IllegalAccessException("Only Super Admin can create admin accounts.")
            _snackbarEvents.tryEmit(err.message ?: "Permission denied.")
            onComplete(Result.failure(err))
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            val res = adminRepository.createAdminAccount(username, displayName, role, password)
            _isActionLoading.value = false
            res.fold(
                onSuccess = {
                    _snackbarEvents.emit("Created ${role.label} account @${it.username}.")
                    refreshAdminRoles()
                },
                onFailure = { err ->
                    _snackbarEvents.emit(err.message ?: "Failed to create admin account.")
                }
            )
            onComplete(res)
        }
    }

    fun updateAdminRoleOrStatus(
        targetUid: String,
        role: AdminRole? = null,
        status: String? = null
    ) {
        val actor = requireVerifiedActor() ?: return
        if (!actor.roleEnum.canManageRoles) {
            _snackbarEvents.tryEmit("Only Super Admin can modify admin roles.")
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            adminRepository.updateAdminRoleOrStatus(targetUid, role, status, actor).fold(
                onSuccess = {
                    _snackbarEvents.emit("Admin role permissions updated.")
                    refreshAdminRoles()
                },
                onFailure = { err ->
                    _snackbarEvents.emit(err.message ?: "Failed to update admin role.")
                }
            )
            _isActionLoading.value = false
        }
    }

    fun revokeAdminRole(targetUid: String) {
        val actor = requireVerifiedActor() ?: return
        if (!actor.roleEnum.canManageRoles) {
            _snackbarEvents.tryEmit("Only Super Admin can revoke admin roles.")
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            adminRepository.revokeAdminRole(targetUid, actor).fold(
                onSuccess = {
                    _snackbarEvents.emit("Admin access revoked.")
                    refreshAdminRoles()
                },
                onFailure = { err ->
                    _snackbarEvents.emit(err.message ?: "Unable to revoke admin access.")
                }
            )
            _isActionLoading.value = false
        }
    }

    suspend fun logSignOut() {
        val actor = myAdminRecord.value ?: return
        adminRepository.logAdminSignOut(actor)
    }

    fun loadAdminChats(
        search: String = "",
        typeFilter: String = "all",
        cursor: String? = null,
        onResult: (Result<AdminChatsPage>) -> Unit
    ) {
        requireVerifiedActor() ?: run {
            onResult(Result.failure(IllegalAccessException("Verified administrator access required.")))
            return
        }
        viewModelScope.launch {
            onResult(
                adminRepository.fetchAdminChatsPage(
                    search = search,
                    typeFilter = typeFilter,
                    cursor = cursor
                )
            )
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun inspectSuperAdminChatMessages(
        chatId: String,
        reason: String,
        cursor: String? = null,
        onResult: (Result<AdminChatMessagesPage>) -> Unit
    ) {
        onResult(Result.failure(UnsupportedOperationException("Private messages are end-to-end encrypted and cannot be decrypted by administrators.")))
    }

    @Suppress("UNUSED_PARAMETER")
    fun inspectSuperAdminMessageMedia(
        chatId: String,
        messageId: String,
        reason: String,
        onResult: (Result<AdminInspectedMedia>) -> Unit
    ) {
        onResult(Result.failure(UnsupportedOperationException("Private media is end-to-end encrypted and cannot be decrypted by administrators.")))
    }

    @Suppress("UNUSED_PARAMETER")
    fun runLegacyChatMigration(
        chatId: String,
        dryRun: Boolean,
        reason: String,
        onResult: (Result<AdminMigrationReport>) -> Unit
    ) {
        onResult(Result.failure(UnsupportedOperationException("Administrators cannot migrate private user conversations.")))
    }

    companion object {
        fun provideFactory(
            context: Context,
            currentUserId: String
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AdminViewModel(
                    currentUserId = currentUserId,
                    adminRepository = AdminRepository(context.applicationContext)
                ) as T
            }
        }
    }
}
