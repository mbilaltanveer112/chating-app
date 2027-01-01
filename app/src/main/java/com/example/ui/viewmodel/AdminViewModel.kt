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
import com.example.data.repository.AdminBackendOverviewResult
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AdminBackendAuthState {
    data object Verifying : AdminBackendAuthState
    data object Authorized : AdminBackendAuthState
    data class Denied(val message: String) : AdminBackendAuthState
    data class Offline(val message: String) : AdminBackendAuthState
}

class AdminViewModel(
    private val currentUserId: String,
    private val adminRepository: AdminRepository
) : ViewModel() {

    private val _currentSection = MutableStateFlow(AdminSection.DASHBOARD)
    val currentSection: StateFlow<AdminSection> = _currentSection.asStateFlow()

    private val _isActionLoading = MutableStateFlow(false)
    val isActionLoading: StateFlow<Boolean> = _isActionLoading.asStateFlow()

    private val _backendAuthState = MutableStateFlow<AdminBackendAuthState>(AdminBackendAuthState.Verifying)
    val backendAuthState: StateFlow<AdminBackendAuthState> = _backendAuthState.asStateFlow()

    private val _dataSyncErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val dataSyncErrors: StateFlow<Map<String, String>> = _dataSyncErrors.asStateFlow()

    private val _serverOverview = MutableStateFlow(ServerAdminOverview())
    val serverOverview: StateFlow<ServerAdminOverview> = _serverOverview.asStateFlow()

    private val _blockedUsersState = MutableStateFlow<AdminBlockedUsersUiState>(AdminBlockedUsersUiState.Idle)
    val blockedUsersState: StateFlow<AdminBlockedUsersUiState> = _blockedUsersState.asStateFlow()

    private val _blockStatsMap = MutableStateFlow<Map<String, AdminUserBlockStat>>(emptyMap())
    val blockStatsMap: StateFlow<Map<String, AdminUserBlockStat>> = _blockStatsMap.asStateFlow()

    private val _backendAdmins = MutableStateFlow<List<AdminAccountRecord>>(emptyList())

    private val _adminRolesLoading = MutableStateFlow(false)
    val adminRolesLoading: StateFlow<Boolean> = _adminRolesLoading.asStateFlow()

    private val _adminRolesError = MutableStateFlow<String?>(null)
    val adminRolesError: StateFlow<String?> = _adminRolesError.asStateFlow()

    private val _whitelistEntries = MutableStateFlow<List<AdminWhitelistEntry>>(emptyList())
    val whitelistEntries: StateFlow<List<AdminWhitelistEntry>> = _whitelistEntries.asStateFlow()

    private val _whitelistLoading = MutableStateFlow(false)
    val whitelistLoading: StateFlow<Boolean> = _whitelistLoading.asStateFlow()

    private val _whitelistError = MutableStateFlow<String?>(null)
    val whitelistError: StateFlow<String?> = _whitelistError.asStateFlow()

    private val _paginatedChats = MutableStateFlow(AdminChatsPage())
    val paginatedChats: StateFlow<AdminChatsPage> = _paginatedChats.asStateFlow()

    private val _paginatedChatsLoading = MutableStateFlow(false)
    val paginatedChatsLoading: StateFlow<Boolean> = _paginatedChatsLoading.asStateFlow()

    private val _chatsError = MutableStateFlow<String?>(null)
    val chatsError: StateFlow<String?> = _chatsError.asStateFlow()

    private var activeChatSearch: String = ""
    private var activeChatTypeFilter: String = "all"
    private var verifiedSessionKey: String? = null

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val isBackendConfigured: Boolean
        get() = adminRepository.isBackendConfigured()

    private val _myAdminRecordResolved = MutableStateFlow(false)
    val myAdminRecordResolved: StateFlow<Boolean> = _myAdminRecordResolved.asStateFlow()

    val myAdminRecord: StateFlow<AdminAccountRecord?> = adminRepository.observeMyAdminRecord(currentUserId)
        .onEach { _myAdminRecordResolved.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private fun reportLoaded(key: String) {
        _dataSyncErrors.update { current ->
            if (current.containsKey(key)) current - key else current
        }
    }

    private fun reportError(key: String, message: String) {
        _dataSyncErrors.update { current -> current + (key to message) }
    }

    fun dismissSyncErrors() {
        _dataSyncErrors.value = emptyMap()
    }

    val profiles: StateFlow<List<PublicProfile>> = adminRepository.observeAllProfiles(
        onLoaded = { reportLoaded("profiles") },
        onError = { reportError("profiles", it) }
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val moderationMap: StateFlow<Map<String, UserModerationRecord>> = adminRepository.observeAllUserModeration(
        onLoaded = { reportLoaded("moderation") },
        onError = { reportError("moderation", it) }
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val chats: StateFlow<List<ChatRoom>> = adminRepository.observeAllChatMetadata(
        onLoaded = { reportLoaded("chats") },
        onError = { reportError("chats", it) }
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val calls: StateFlow<List<CallSession>> = adminRepository.observeAllCallMetadata(
        onLoaded = { reportLoaded("calls") },
        onError = { reportError("calls", it) }
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reports: StateFlow<List<UserReport>> = adminRepository.observeAllReports(
        onLoaded = { reportLoaded("reports") },
        onError = { reportError("reports", it) }
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val appSettings: StateFlow<AdminAppSettings> = adminRepository.observeAdminSettings(
        onLoaded = { reportLoaded("settings") },
        onError = { reportError("settings", it) }
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AdminAppSettings())

    val announcements: StateFlow<List<AdminAnnouncement>> = adminRepository.observeAnnouncements(
        onLoaded = { reportLoaded("announcements") },
        onError = { reportError("announcements", it) }
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activityLogs: StateFlow<List<AdminActivityLog>> = adminRepository.observeActivityLogs(
        onLoaded = { reportLoaded("logs") },
        onError = { reportError("logs", it) }
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val securityEvents: StateFlow<List<SecurityEventRecord>> = adminRepository.observeSecurityEvents(
        onLoaded = { reportLoaded("security") },
        onError = { reportError("security", it) }
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val firestoreAdmins: StateFlow<List<AdminAccountRecord>> = adminRepository.observeFirestoreAdmins(
        onLoaded = { reportLoaded("admins") },
        onError = { reportError("admins", it) }
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adminRoles: StateFlow<List<AdminAccountRecord>> = combine(
        firestoreAdmins,
        _backendAdmins
    ) { fsList, backendList ->
        val merged = linkedMapOf<String, AdminAccountRecord>()
        fsList.forEach { merged[it.resolvedUid] = it }
        backendList.forEach { b ->
            val existing = merged[b.resolvedUid]
            merged[b.resolvedUid] = if (existing != null) {
                val combinedActive = b.isAccountActive && existing.isAccountActive
                b.copy(
                    createdAt = existing.createdAt,
                    updatedAt = existing.updatedAt,
                    active = combinedActive,
                    status = if (combinedActive) "active" else "suspended"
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
        viewModelScope.launch {
            myAdminRecord.collect { record ->
                if (record != null && record.isAccountActive) {
                    val key = "${record.resolvedUid}:${record.roleEnum.wireValue}"
                    if (verifiedSessionKey != key) {
                        verifiedSessionKey = key
                        verifyBackendAndLoadInitialData(record)
                    }
                } else {
                    verifiedSessionKey = null
                    _backendAdmins.value = emptyList()
                    _whitelistEntries.value = emptyList()
                }
            }
        }
    }

    private fun verifyBackendAndLoadInitialData(record: AdminAccountRecord) {
        viewModelScope.launch {
            _backendAuthState.value = AdminBackendAuthState.Verifying
            when (val res = adminRepository.verifyAndFetchOverview(forceRefreshToken = true)) {
                is AdminBackendOverviewResult.Authorized -> {
                    _backendAuthState.value = AdminBackendAuthState.Authorized
                    _serverOverview.value = res.overview
                    refreshBlockedUsers()
                    if (record.roleEnum.canViewSecurityEvents) {
                        refreshAdminRoles()
                    }
                    if (record.roleEnum.canManageRoles) {
                        refreshAdminWhitelist()
                    }
                    searchAdminChats(search = activeChatSearch, typeFilter = activeChatTypeFilter, reset = true)
                }
                is AdminBackendOverviewResult.Unauthorized -> {
                    _backendAuthState.value = AdminBackendAuthState.Denied(res.message)
                    _serverOverview.value = ServerAdminOverview(
                        backendReachable = false,
                        backendMessage = res.message
                    )
                }
                is AdminBackendOverviewResult.Unreachable -> {
                    _backendAuthState.value = AdminBackendAuthState.Offline(res.message)
                    _serverOverview.value = ServerAdminOverview(
                        backendReachable = false,
                        backendMessage = res.message
                    )
                }
            }
        }
    }

    fun retryBackendVerification() {
        val record = myAdminRecord.value ?: return
        if (!record.isAccountActive) return
        verifiedSessionKey = "${record.resolvedUid}:${record.roleEnum.wireValue}"
        verifyBackendAndLoadInitialData(record)
    }

    private fun requireVerifiedActor(): AdminAccountRecord? {
        val actor = myAdminRecord.value
        if (actor == null || !actor.isAccountActive) {
            _snackbarEvents.tryEmit("Verified administrator access is required for this action.")
            return null
        }
        if (_backendAuthState.value is AdminBackendAuthState.Denied) {
            _snackbarEvents.tryEmit("Backend denied admin authorization. Refresh your session to continue.")
            return null
        }
        return actor
    }

    fun selectSection(section: AdminSection) {
        _currentSection.value = section
        val actor = myAdminRecord.value ?: return
        if (!actor.isAccountActive || _backendAuthState.value is AdminBackendAuthState.Denied) return
        when (section) {
            AdminSection.DASHBOARD, AdminSection.ANALYTICS, AdminSection.SECURITY_AND_PRIVACY -> refreshServerOverview()
            AdminSection.ADMIN_ROLES -> {
                if (actor.roleEnum.canViewSecurityEvents) refreshAdminRoles()
                if (actor.roleEnum.canManageRoles) refreshAdminWhitelist()
            }
            AdminSection.BLOCKED_USERS, AdminSection.USERS_MANAGEMENT -> refreshBlockedUsers()
            AdminSection.MESSAGES_AND_CHATS -> searchAdminChats(
                search = activeChatSearch,
                typeFilter = activeChatTypeFilter,
                reset = true
            )
            else -> Unit
        }
    }

    fun refreshServerOverview() {
        val actor = myAdminRecord.value ?: return
        if (!actor.isAccountActive) return
        viewModelScope.launch {
            when (val res = adminRepository.verifyAndFetchOverview(forceRefreshToken = false)) {
                is AdminBackendOverviewResult.Authorized -> {
                    _backendAuthState.value = AdminBackendAuthState.Authorized
                    _serverOverview.value = res.overview
                }
                is AdminBackendOverviewResult.Unauthorized -> {
                    _backendAuthState.value = AdminBackendAuthState.Denied(res.message)
                    _serverOverview.value = ServerAdminOverview(
                        backendReachable = false,
                        backendMessage = res.message
                    )
                }
                is AdminBackendOverviewResult.Unreachable -> {
                    _backendAuthState.value = AdminBackendAuthState.Offline(res.message)
                    _serverOverview.value = ServerAdminOverview(
                        backendReachable = false,
                        backendMessage = res.message
                    )
                }
            }
        }
    }

    fun refreshAdminRoles() {
        if (!isBackendConfigured) return
        val actor = myAdminRecord.value ?: return
        if (!actor.isAccountActive || !actor.roleEnum.canViewSecurityEvents) return
        viewModelScope.launch {
            _adminRolesLoading.value = true
            _adminRolesError.value = null
            adminRepository.fetchAdminRolesFromBackend().onSuccess { list ->
                _backendAdmins.value = list
            }.onFailure { err ->
                val msg = err.message ?: "Unable to load admin roles from backend."
                _adminRolesError.value = msg
                _snackbarEvents.emit(msg)
            }
            _adminRolesLoading.value = false
        }
    }

    fun refreshAdminWhitelist() {
        if (!isBackendConfigured) return
        val actor = myAdminRecord.value ?: return
        if (!actor.isAccountActive || !actor.roleEnum.canManageRoles) return
        viewModelScope.launch {
            _whitelistLoading.value = true
            _whitelistError.value = null
            adminRepository.fetchAdminWhitelist().onSuccess { list ->
                _whitelistEntries.value = list
            }.onFailure { err ->
                val msg = err.message ?: "Unable to load admin whitelist."
                _whitelistError.value = msg
                _snackbarEvents.emit(msg)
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
        val actor = myAdminRecord.value ?: return
        if (!actor.isAccountActive || _backendAuthState.value is AdminBackendAuthState.Denied) return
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
        search: String = activeChatSearch,
        typeFilter: String = activeChatTypeFilter,
        reset: Boolean = true
    ) {
        if (!isBackendConfigured) return
        val actor = myAdminRecord.value ?: return
        if (!actor.isAccountActive || _backendAuthState.value is AdminBackendAuthState.Denied) return
        val cursor = if (reset) null else _paginatedChats.value.nextCursor
        if (!reset && (cursor.isNullOrBlank() || _paginatedChatsLoading.value)) return
        if (reset) {
            activeChatSearch = search
            activeChatTypeFilter = typeFilter
        }
        viewModelScope.launch {
            _paginatedChatsLoading.value = true
            _chatsError.value = null
            adminRepository.fetchAdminChatsPage(
                search = activeChatSearch,
                typeFilter = activeChatTypeFilter,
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
                val msg = err.message ?: "Unable to search conversations."
                _chatsError.value = msg
                _snackbarEvents.emit(msg)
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
        return adminRepository.fetchChatSummary(chatRoom).getOrElse { err ->
            _snackbarEvents.tryEmit(err.message ?: "Unable to load conversation summary.")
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
        scheduledAtEpochMs: Long,
        onComplete: (Boolean) -> Unit = {}
    ) {
        val actor = requireVerifiedActor() ?: run {
            onComplete(false)
            return
        }
        if (!actor.roleEnum.canBroadcastNotifications) {
            _snackbarEvents.tryEmit("Only Admin or Super Admin can send announcements.")
            onComplete(false)
            return
        }
        if (title.isBlank() || body.isBlank()) {
            _snackbarEvents.tryEmit("Title and announcement message are required.")
            onComplete(false)
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            val result = adminRepository.createOrBroadcastAnnouncement(
                title = title,
                body = body,
                targetAudience = targetAudience,
                targetGroupId = targetGroupId,
                targetUserIds = targetUserIds,
                scheduledAtEpochMs = scheduledAtEpochMs,
                actor = actor
            )
            _isActionLoading.value = false
            result.fold(
                onSuccess = { msg ->
                    _snackbarEvents.emit(msg)
                    onComplete(true)
                },
                onFailure = { err ->
                    _snackbarEvents.emit(err.message ?: "Unable to dispatch announcement.")
                    onComplete(false)
                }
            )
        }
    }

    fun dispatchPendingAnnouncement(announcement: AdminAnnouncement) {
        val actor = requireVerifiedActor() ?: return
        if (!actor.roleEnum.canBroadcastNotifications) {
            _snackbarEvents.tryEmit("Only Admin or Super Admin can dispatch announcements.")
            return
        }
        viewModelScope.launch {
            _isActionLoading.value = true
            adminRepository.createOrBroadcastAnnouncement(
                title = announcement.title,
                body = announcement.body,
                targetAudience = announcement.targetAudience,
                targetGroupId = announcement.targetGroupId,
                targetUserIds = announcement.targetUserIds,
                scheduledAtEpochMs = 0L,
                existingId = announcement.id,
                actor = actor
            ).fold(
                onSuccess = { msg -> _snackbarEvents.emit(msg) },
                onFailure = { err -> _snackbarEvents.emit(err.message ?: "Unable to dispatch pending announcement.") }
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
