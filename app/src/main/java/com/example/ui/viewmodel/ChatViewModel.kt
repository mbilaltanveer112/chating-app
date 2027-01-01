package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MessageType
import com.example.data.model.PrivacySettings
import com.example.data.model.STICKER_FILE_PREFIX
import com.example.data.model.SpamGuardState
import com.example.data.model.StickerItem
import com.example.data.model.UserKeyBundle
import com.example.data.auth.SendServerEncryptedMessageRequestDto
import com.example.data.repository.ChatMediaStorage
import com.example.data.repository.ChatMessageDataSource
import com.example.data.repository.ChatRepository
import com.example.data.repository.FirebaseChatStorageRepository
import com.example.data.repository.ServerEncryptionUnavailableException
import com.example.data.repository.ServerMessageRepository
import com.example.data.repository.StorageBucketUnavailableException
import com.example.notifications.FcmTokenRepository
import com.example.notifications.NoOpPushNotificationDispatcher
import com.example.notifications.PushNotificationDispatcher
import com.example.security.E2eeCryptoManager
import com.example.security.EncryptedMediaCrypto
import com.example.security.EncryptedMediaDescriptor
import com.example.security.EncryptedMediaLoader
import com.example.security.EncryptedMediaRequest
import com.example.security.LocalE2eeKeyMaterial
import com.example.security.MessageSecurityBridge
import com.example.security.OutgoingSpamVerdict
import com.example.security.SpamProtectionEngine
import com.example.util.MediaUtils
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Real-time typing indicator state synced from the active Firestore conversation document.
 */
data class TypingIndicatorState(
    val activeTyperUids: List<String> = emptyList(),
    val activeTyperNames: List<String> = emptyList(),
    val summaryLabel: String = "",
    val isOtherTyping: Boolean = false
)

/**
 * Unified UI state snapshot for a single real-time Firestore chat conversation.
 */
data class ChatUiState(
    val chatId: String? = null,
    val chat: ChatRoom? = null,
    val messagesState: UiState<List<ChatMessage>> = UiState.Loading,
    val typingState: TypingIndicatorState = TypingIndicatorState(),
    val uploadProgress: Map<String, Float> = emptyMap(),
    val replyingTo: ChatMessage? = null,
    val forwardingMessage: ChatMessage? = null,
    val isSending: Boolean = false,
    val errorMessage: String? = null
)

/**
 * One-shot UI events emitted by [ChatViewModel].
 */
sealed interface ChatEvent {
    data class Snackbar(val message: String) : ChatEvent
    data class MessageSent(val chatId: String, val messageId: String) : ChatEvent
    data class Error(val message: String) : ChatEvent
}

/**
 * Dedicated ViewModel managing real-time Firestore message state for an active conversation:
 * - Subscribes to live Firestore room & message snapshots (`chats/{chatId}` and `chats/{chatId}/messages`)
 * - Merges optimistic outgoing (`SENDING`) messages seamlessly with persisted Firestore snapshots
 * - Handles two-tier `CancellationException` / `FirebaseFirestoreException` unwrapping without crashing
 * - Manages delivery/read receipt batching, throttled typing indicators, reactions, replies,
 *   forwarding, soft-deletion, disappearing message expiry, and optional E2EE encryption/decryption
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val dataSource: ChatMessageDataSource,
    private val currentUserId: String,
    initialChatId: String? = null,
    private val mediaStorage: ChatMediaStorage = FirebaseChatStorageRepository(),
    private val privacySettingsFlow: StateFlow<PrivacySettings> = MutableStateFlow(PrivacySettings(e2eeEnabled = true)),
    private val spamGuardStateFlow: StateFlow<SpamGuardState> = MutableStateFlow(SpamGuardState()),
    private val blockedUserIdsFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    private val blockedEitherWayUserIdsFlow: StateFlow<Set<String>> = blockedUserIdsFlow,
    private val localE2eeMaterialFlow: StateFlow<LocalE2eeKeyMaterial?> = MutableStateFlow(null),
    private val e2eeMaterialsByFpFlow: StateFlow<Map<String, LocalE2eeKeyMaterial>> = MutableStateFlow(emptyMap()),
    private val keyBundlesFlow: StateFlow<Map<String, UserKeyBundle>> = MutableStateFlow(emptyMap()),
    private val senderDisplayNameProvider: () -> String = { "User" },
    private val ensureE2eeKeysReady: suspend () -> LocalE2eeKeyMaterial? = { localE2eeMaterialFlow.value },
    private val resolvePeerKeyBundle: suspend (String) -> UserKeyBundle? = { uid -> keyBundlesFlow.value[uid] },
    private val onSaveSpamGuardState: (SpamGuardState) -> Unit = {},
    private val messageSecurityBridge: MessageSecurityBridge = MessageSecurityBridge(),
    private val spamProtectionEngine: SpamProtectionEngine = SpamProtectionEngine(),
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val typingIdleTimeoutMs: Long = TYPING_IDLE_TIMEOUT_MS,
    private val typingHeartbeatIntervalMs: Long = TYPING_HEARTBEAT_INTERVAL_MS,
    private val typingExpiryCheckIntervalMs: Long = TYPING_EXPIRY_CHECK_INTERVAL_MS,
    private val mediaWorkDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val pushDispatcher: PushNotificationDispatcher = NoOpPushNotificationDispatcher,
    private val serverMessageRepository: ServerMessageRepository? = null
) : ViewModel() {

    private val _chatId = MutableStateFlow(initialChatId?.takeIf { it.isNotBlank() })
    val chatId: StateFlow<String?> = _chatId.asStateFlow()

    private val _replyingTo = MutableStateFlow<ChatMessage?>(null)
    val replyingTo: StateFlow<ChatMessage?> = _replyingTo.asStateFlow()

    private val _editingMessage = MutableStateFlow<ChatMessage?>(null)
    val editingMessage: StateFlow<ChatMessage?> = _editingMessage.asStateFlow()

    private val _forwardingMessage = MutableStateFlow<ChatMessage?>(null)
    val forwardingMessage: StateFlow<ChatMessage?> = _forwardingMessage.asStateFlow()

    private val _pendingMessages = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    private val _olderMessages = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _isLoadingOlder = MutableStateFlow(false)
    val isLoadingOlder: StateFlow<Boolean> = _isLoadingOlder.asStateFlow()

    private val _hasMoreMessages = MutableStateFlow(true)
    val hasMoreMessages: StateFlow<Boolean> = _hasMoreMessages.asStateFlow()

    private val _uploadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val uploadProgress: StateFlow<Map<String, Float>> = _uploadProgress.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _events = MutableSharedFlow<ChatEvent>(extraBufferCapacity = 24)
    val events: SharedFlow<ChatEvent> = _events.asSharedFlow()

    private val inFlightDeliveredMessageIds = ConcurrentHashMap.newKeySet<String>()
    private val inFlightReadMessageIds = ConcurrentHashMap.newKeySet<String>()
    private val purgedExpiredIds = ConcurrentHashMap.newKeySet<String>()
    private val latestCachedByChat = ConcurrentHashMap<String, List<ChatMessage>>()
    private val exhaustedChats = ConcurrentHashMap.newKeySet<String>()
    private val lastOlderLoadFailureMs = ConcurrentHashMap<String, Long>()
    private val _serverDecryptRevision = MutableStateFlow(0)
    private val inFlightServerDecryptIds = ConcurrentHashMap.newKeySet<String>()
    private val olderLoadBackoffMs = ConcurrentHashMap<String, Long>()
    private var inFlightReceiptChatId: String? = initialChatId?.takeIf { it.isNotBlank() }

    private var typingIdleJob: Job? = null
    private var typingStartWriteJob: Job? = null
    private var activeTypingChatId: String? = null
    private var lastTypingPingAtMs: Long = 0L
    private val typingWriteMutex = Mutex()

    /**
     * Real-time Firestore room metadata for the currently selected chat.
     */
    val activeChat: StateFlow<ChatRoom?> = _chatId
        .flatMapLatest { id ->
            if (id.isNullOrBlank() || currentUserId.isBlank()) {
                flowOf(null)
            } else {
                dataSource.observeChat(id)
                    .catch { error ->
                        val fsErr = unwrapFirestoreException(error)
                        if (fsErr == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing chat $id", fsErr ?: error)
                        emit(null)
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    /**
     * Real-time paginated Firestore messages stream (latest 30 first) combined with
     * older paginated chunks, optimistic pending messages, disappearing message expiry filtering,
     * and off-main-thread E2EE decryption with instant per-chat cache restoration.
     */
    val messagesState: StateFlow<UiState<List<ChatMessage>>> = _chatId
        .flatMapLatest { id ->
            if (id.isNullOrBlank() || currentUserId.isBlank()) {
                _isSyncing.value = false
                flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
            } else {
                val cachedForChat = latestCachedByChat[id]
                    ?: sharedCachedMessages("$currentUserId|$id")
                val recentFlow = dataSource.observeRecentMessages(
                    chatId = id,
                    userId = currentUserId,
                    limitCount = ChatMessageDataSource.DEFAULT_PAGE_SIZE
                )
                    .onEach { batch ->
                        if (batch.size < ChatMessageDataSource.DEFAULT_PAGE_SIZE) {
                            exhaustedChats.add(id)
                            _hasMoreMessages.value = false
                        } else if (!exhaustedChats.contains(id)) {
                            _hasMoreMessages.value = true
                        }
                    }
                    .distinctUntilChanged()

                val olderFlow = _olderMessages.map { it[id].orEmpty() }.distinctUntilChanged()
                val pendingFlow = _pendingMessages.map { it[id].orEmpty() }.distinctUntilChanged()
                val keysFlow = combine(
                    localE2eeMaterialFlow,
                    e2eeMaterialsByFpFlow,
                    keyBundlesFlow
                ) { local, byFp, bundles -> Triple(local, byFp, bundles) }
                    .distinctUntilChanged()

                val deletedAtFlow = activeChat
                    .map { it?.deletedAtFor(currentUserId) }
                    .distinctUntilChanged()
                val keysAndRevFlow = combine(
                    keysFlow,
                    _serverDecryptRevision,
                    deletedAtFlow
                ) { keys, rev, deletedAt -> Triple(keys, rev, deletedAt) }

                combine(
                    recentFlow,
                    olderFlow,
                    pendingFlow,
                    keysAndRevFlow
                ) { recentMessages, olderMessages, pendingForChat, (keysTriple, _, deletedAt) ->
                    val (localMaterial, materialsByFp, bundles) = keysTriple
                    if (deletedAt != null && recentMessages.any { it.createdAt != null && it.createdAt.compareTo(deletedAt) <= 0 }) {
                        exhaustedChats.add(id)
                        _hasMoreMessages.value = false
                    }
                    val visibleRecent = if (deletedAt == null) {
                        recentMessages
                    } else {
                        recentMessages.filter { it.createdAt == null || it.createdAt.compareTo(deletedAt) > 0 }
                    }
                    val visibleOlder = if (deletedAt == null) {
                        olderMessages
                    } else {
                        olderMessages.filter { it.createdAt == null || it.createdAt.compareTo(deletedAt) > 0 }
                    }
                    val mergedRaw = if (visibleOlder.isEmpty()) {
                        visibleRecent
                    } else {
                        val byId = LinkedHashMap<String, ChatMessage>(visibleOlder.size + visibleRecent.size)
                        visibleOlder.forEach { byId[it.id] = it }
                        visibleRecent.forEach { byId[it.id] = it }
                        byId.values.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                    }

                    val now = clockMillis()
                    val expiredIds = mergedRaw
                        .filter { it.id.isNotBlank() && it.isExpired(now) }
                        .map { it.id }
                        .filter { purgedExpiredIds.add(it) }
                    if (expiredIds.isNotEmpty()) {
                        viewModelScope.launch {
                            dataSource.purgeExpiredMessages(id, expiredIds)
                        }
                    }

                    val liveRemote = mergedRaw.filterNot {
                        it.isExpired(now) || it.isDeletedFor(currentUserId)
                    }

                    val decryptedRemote = messageSecurityBridge.decryptMessagesForDisplay(
                        messages = liveRemote,
                        currentUid = currentUserId,
                        localMaterial = localMaterial,
                        keyBundles = bundles,
                        materialsByFingerprint = materialsByFp
                    )

                    latestCachedByChat[id] = decryptedRemote
                    putSharedCachedMessages("$currentUserId|$id", decryptedRemote)

                    if (pendingForChat.isEmpty()) {
                        decryptedRemote
                    } else {
                        val persistedIds = decryptedRemote.mapTo(HashSet(decryptedRemote.size)) { it.id }
                        val stillPending = pendingForChat.filterNot { persistedIds.contains(it.id) }
                        if (stillPending.size != pendingForChat.size) {
                            prunePersistedPendingMessages(id, persistedIds)
                        }
                        if (stillPending.isEmpty()) decryptedRemote else decryptedRemote + stillPending
                    }
                }
                    .flowOn(mediaWorkDispatcher)
                    .onEach { _isSyncing.value = false }
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .onStart {
                        _isSyncing.value = true
                        val currentDeletedAt = activeChat.value?.deletedAtFor(currentUserId)
                        val visibleCached = cachedForChat?.filter {
                            !it.isDeletedFor(currentUserId) &&
                                (currentDeletedAt == null || it.createdAt == null || it.createdAt.compareTo(currentDeletedAt) > 0)
                        }
                        if (!visibleCached.isNullOrEmpty()) {
                            emit(UiState.Success(visibleCached))
                        }
                    }
                    .catch { error ->
                        _isSyncing.value = false
                        val fsErr = unwrapFirestoreException(error)
                        if (fsErr == null && error is CancellationException) throw error
                        val root = fsErr ?: error
                        Log.w(TAG, "Error observing messages for $id", root)
                        val currentDeletedAt = activeChat.value?.deletedAtFor(currentUserId)
                        val fallback = (latestCachedByChat[id] ?: cachedForChat)?.filter {
                            !it.isDeletedFor(currentUserId) &&
                                (currentDeletedAt == null || it.createdAt == null || it.createdAt.compareTo(currentDeletedAt) > 0)
                        }
                        if (!fallback.isNullOrEmpty()) {
                            emit(UiState.Success(fallback))
                        } else {
                            emit(UiState.Error(root.message ?: "Failed to load messages"))
                        }
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = initialChatId?.takeIf { it.isNotBlank() }?.let { id ->
                sharedCachedMessages("$currentUserId|$id")?.let { cached ->
                    UiState.Success(cached.filterNot { it.isDeletedFor(currentUserId) })
                }
            } ?: UiState.Loading
        )

    /**
     * Real-time typing indicator state for the active chat, synced from Firestore
     * `chats/{chatId}.typingUids` / `typingTimestamps` with automatic TTL staleness
     * expiration and blocked-user exclusion.
     */
    val typingState: StateFlow<TypingIndicatorState> = combine(
        activeChat,
        blockedUserIdsFlow,
        blockedEitherWayUserIdsFlow
    ) { room, blocked, blockedEitherWay ->
        Triple(room, blocked, blockedEitherWay)
    }.flatMapLatest { (room, blocked, blockedEitherWay) ->
        val excluded = blocked + blockedEitherWay
        val hasCandidateRemoteTyper = room != null && room.typingUids.any { uid ->
            uid != currentUserId && !excluded.contains(uid)
        }
        if (!hasCandidateRemoteTyper) {
            flowOf(TypingIndicatorState())
        } else {
            flow {
                while (true) {
                    val now = clockMillis()
                    val uids = room.activeTypingUids(
                        currentUid = currentUserId,
                        nowMillis = now,
                        excludedUids = excluded
                    )
                    val names = room.activeTypingNames(
                        currentUid = currentUserId,
                        nowMillis = now,
                        excludedUids = excluded
                    )
                    val summary = room.typingSummaryLabel(
                        currentUid = currentUserId,
                        nowMillis = now,
                        excludedUids = excluded
                    )
                    emit(
                        TypingIndicatorState(
                            activeTyperUids = uids,
                            activeTyperNames = names,
                            summaryLabel = summary,
                            isOtherTyping = uids.isNotEmpty()
                        )
                    )
                    if (uids.isEmpty()) break
                    delay(typingExpiryCheckIntervalMs)
                }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = TypingIndicatorState()
    )

    /**
     * Combined conversation UI state for single-collector screens.
     */
    val uiState: StateFlow<ChatUiState> = combine(
        _chatId,
        activeChat,
        messagesState,
        typingState,
        _replyingTo
    ) { id, room, msgs, typing, reply ->
        ChatUiState(
            chatId = id,
            chat = room,
            messagesState = msgs,
            typingState = typing,
            replyingTo = reply
        )
    }.combine(
        combine(_forwardingMessage, _uploadProgress, _isSending, _errorMessage) { forward, progress, sending, err ->
            ChatUiExtras(forward, progress, sending, err)
        }
    ) { state, extras ->
        state.copy(
            forwardingMessage = extras.forwardingMessage,
            uploadProgress = extras.uploadProgress,
            isSending = extras.isSending,
            errorMessage = extras.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = ChatUiState(chatId = initialChatId?.takeIf { it.isNotBlank() })
    )

    init {
        val startId = _chatId.value
        if (!startId.isNullOrBlank() && currentUserId.isNotBlank()) {
            viewModelScope.launch {
                dataSource.markChatAsRead(startId)
            }
        }
        serverMessageRepository?.let { repo ->
            if (repo.isConfigured()) {
                viewModelScope.launch {
                    repo.refreshEncryptionStatus()
                }
            }
        }
    }

    /**
     * Switches the active Firestore conversation listener and resets per-chat transient state.
     */
    fun selectChat(newChatId: String) {
        val cleanId = newChatId.trim()
        if (cleanId.isBlank()) return
        val previous = _chatId.value
        if (previous != null && previous != cleanId) {
            stopTyping(previous)
        }
        if (inFlightReceiptChatId != cleanId) {
            inFlightDeliveredMessageIds.clear()
            inFlightReadMessageIds.clear()
            inFlightReceiptChatId = cleanId
        }
        _chatId.value = cleanId
        _replyingTo.value = null
        _errorMessage.value = null
        _hasMoreMessages.value = !exhaustedChats.contains(cleanId)
        viewModelScope.launch {
            dataSource.markChatAsRead(cleanId)
        }
    }

    /**
     * Loads the next older page of messages when the user scrolls near the top.
     * Applies exponential backoff on failure so slow/offline connections aren't hammered.
     */
    fun loadOlderMessages() {
        val id = _chatId.value?.takeIf { it.isNotBlank() } ?: return
        if (currentUserId.isBlank()) return
        if (_isLoadingOlder.value || exhaustedChats.contains(id)) return

        val now = clockMillis()
        val lastFail = lastOlderLoadFailureMs[id] ?: 0L
        val backoff = olderLoadBackoffMs[id] ?: 0L
        if (backoff > 0L && now - lastFail < backoff) return

        val currentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()
        val oldestTs = currentMessages.firstOrNull { it.createdAt != null }?.createdAt?.toDate()?.time
            ?: return

        viewModelScope.launch {
            _isLoadingOlder.value = true
            val result = withContext(mediaWorkDispatcher) {
                dataSource.loadOlderMessages(
                    chatId = id,
                    userId = currentUserId,
                    beforeTimestampMillis = oldestTs,
                    limitCount = ChatMessageDataSource.DEFAULT_PAGE_SIZE
                )
            }
            result.onSuccess { olderBatch ->
                lastOlderLoadFailureMs.remove(id)
                olderLoadBackoffMs.remove(id)
                val deletedAt = activeChat.value?.deletedAtFor(currentUserId)
                val hitDeletedBoundary = deletedAt != null &&
                    olderBatch.any { it.createdAt != null && it.createdAt.compareTo(deletedAt) <= 0 }
                if (olderBatch.size < ChatMessageDataSource.DEFAULT_PAGE_SIZE || hitDeletedBoundary) {
                    exhaustedChats.add(id)
                    _hasMoreMessages.value = false
                }
                val visibleOlder = olderBatch.filter { msg ->
                    !msg.isDeletedFor(currentUserId) &&
                        (deletedAt == null || msg.createdAt == null || msg.createdAt.compareTo(deletedAt) > 0)
                }
                if (visibleOlder.isNotEmpty()) {
                    _olderMessages.update { map ->
                        val existing = map[id].orEmpty()
                        val merged = LinkedHashMap<String, ChatMessage>(visibleOlder.size + existing.size)
                        visibleOlder.forEach { merged[it.id] = it }
                        existing.forEach { merged[it.id] = it }
                        map + (id to merged.values.sortedBy { it.createdAt?.toDate()?.time ?: 0L })
                    }
                }
            }.onFailure {
                lastOlderLoadFailureMs[id] = clockMillis()
                val nextBackoff = ((olderLoadBackoffMs[id] ?: 1_500L) * 2L).coerceAtMost(30_000L)
                olderLoadBackoffMs[id] = nextBackoff
            }
            _isLoadingOlder.value = false
        }
    }

    /**
     * Stops typing and clears transient composer overlays when navigating back,
     * while preserving cached message state for instant reopen.
     */
    fun onLeaveChat() {
        val current = _chatId.value
        _replyingTo.value = null
        _editingMessage.value = null
        _forwardingMessage.value = null
        if (!current.isNullOrBlank()) {
            stopTyping(current)
        }
    }

    /**
     * Evicts locally cached messages and pagination state for [chatId] after the user deletes
     * the chat from their list, preventing stale pre-deletion messages from flashing on reopen.
     */
    fun evictChatCache(chatId: String) {
        if (chatId.isBlank()) return
        latestCachedByChat.remove(chatId)
        exhaustedChats.remove(chatId)
        lastOlderLoadFailureMs.remove(chatId)
        olderLoadBackoffMs.remove(chatId)
        _olderMessages.update { it - chatId }
        _pendingMessages.update { it - chatId }
        evictSharedChatCache(currentUserId, chatId)
    }

    /**
     * Closes the active conversation, detaching Firestore listeners and clearing typing state.
     */
    fun clearChat() {
        val current = _chatId.value
        _chatId.value = null
        _replyingTo.value = null
        _editingMessage.value = null
        _forwardingMessage.value = null
        _errorMessage.value = null
        inFlightReceiptChatId = null
        inFlightDeliveredMessageIds.clear()
        inFlightReadMessageIds.clear()
        if (!current.isNullOrBlank()) {
            stopTyping(current)
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun setReplyingTo(message: ChatMessage?) {
        if (message != null) {
            _editingMessage.value = null
        }
        _replyingTo.value = message
    }

    fun setEditingMessage(message: ChatMessage?) {
        if (message != null) {
            _replyingTo.value = null
        }
        _editingMessage.value = message
    }

    private val _forwardingBatch = MutableStateFlow<List<ChatMessage>>(emptyList())

    fun setForwardingMessage(message: ChatMessage?) {
        _forwardingMessage.value = message
        _forwardingBatch.value = if (message != null) listOf(message) else emptyList()
    }

    fun setForwardingMessages(messages: List<ChatMessage>) {
        val valid = messages.filter { !it.deleted && !it.viewOnce && it.decryptionError.isBlank() }
        if (valid.isEmpty()) return
        _forwardingBatch.value = valid
        _forwardingMessage.value = valid.first()
    }

    /**
     * Edits one of the user's own text messages using only Firestore-rules-allowed fields.
     * Re-encrypts E2EE payloads cleanly when editing an encrypted message.
     */
    fun submitEditMessage(
        chat: ChatRoom,
        message: ChatMessage,
        newRawText: String,
        onDone: (Boolean) -> Unit = {}
    ) {
        val clean = newRawText.trim()
        if (clean.isEmpty()) {
            _editingMessage.value = null
            onDone(false)
            return
        }
        if (clean == message.displayText.trim()) {
            _editingMessage.value = null
            onDone(false)
            return
        }
        if (message.senderId != currentUserId || message.deleted || message.messageType != MessageType.TEXT) {
            _editingMessage.value = null
            onDone(false)
            return
        }
        if (message.isServerManagedEncrypted) {
            _editingMessage.value = null
            emitSnackbar("Editing isn't available for this encrypted message.")
            onDone(false)
            return
        }

        val markedText = "$clean${ChatMessage.EDITED_TEXT_MARKER}"
        _editingMessage.value = null
        viewModelScope.launch {
            val isLegacyE2ee = message.isEncrypted && message.encryptedPayload.isNotBlank()
            val result = if (isLegacyE2ee) {
                val myMaterial = localE2eeMaterialFlow.value
                    ?: runCatching { ensureE2eeKeysReady() }.getOrNull()
                if (myMaterial == null) {
                    emitError("Encryption keys aren't ready yet. Please try again.")
                    onDone(false)
                    return@launch
                }
                val bundlesMap = keyBundlesFlow.value
                val resolvedBundles = chat.memberUids.mapNotNull { uid ->
                    if (uid == currentUserId) myMaterial.toPublicKeyBundle()
                    else bundlesMap[uid] ?: resolvePeerKeyBundle(uid)
                }
                val allVerified = chat.memberUids.all { uid ->
                    resolvedBundles.any { it.userId == uid && E2eeCryptoManager.verifySignedPreKey(it) }
                }
                if (!allVerified) {
                    emitError("Could not re-encrypt edit because recipient keys are unavailable.")
                    onDone(false)
                    return@launch
                }
                val envelope = E2eeCryptoManager.encryptForRecipients(
                    chatId = chat.id,
                    messageId = message.id,
                    senderMaterial = myMaterial,
                    plaintextText = markedText,
                    mediaData = "",
                    recipientBundles = resolvedBundles,
                    replyToPreview = message.replyToPreview
                )
                messageSecurityBridge.cacheSentMessage(
                    messageId = message.id,
                    text = markedText,
                    mediaData = message.mediaData,
                    replyToPreview = message.replyToPreview
                )
                dataSource.editMessage(
                    chatId = chat.id,
                    messageId = message.id,
                    newText = ChatMessage.EDITED_TEXT_MARKER,
                    encryptedPayload = envelope.encryptedPayload,
                    wrappedKeys = envelope.wrappedKeys
                )
            } else {
                dataSource.editMessage(
                    chatId = chat.id,
                    messageId = message.id,
                    newText = markedText
                )
            }

            result
                .onSuccess {
                    emitSnackbar("Message edited")
                    onDone(true)
                }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    emitError("Couldn't edit message. Please try again.")
                    onDone(false)
                }
        }
    }

    /**
     * Sends a text message to Firestore with immediate optimistic UI feedback (`SENDING`),
     * spam/block guard evaluation, optional E2EE encryption, and server timestamp persistence.
     */
    fun sendTextMessage(chat: ChatRoom, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (isDirectPeerBlocked(chat)) {
            emitSnackbar("You blocked this user. Unblock to send messages.")
            return
        }

        val settings = privacySettingsFlow.value
        val guard = spamGuardStateFlow.value
        when (val verdict = spamProtectionEngine.evaluateOutgoingMessage(
            text = clean,
            chatId = chat.id,
            level = settings.spamProtectionLevelEnum,
            persistedRestrictedUntilMs = guard.restrictedUntilEpochMs,
            currentViolationCount = guard.violationCount
        )) {
            is OutgoingSpamVerdict.Restricted -> {
                emitSnackbar(verdict.reason)
                onSaveSpamGuardState(
                    SpamGuardState(
                        restrictedUntilEpochMs = verdict.untilEpochMs,
                        violationCount = verdict.violationCount,
                        lastViolationReason = verdict.reason
                    )
                )
                return
            }
            is OutgoingSpamVerdict.Warning -> {
                emitSnackbar("Security notice: ${verdict.reason}")
            }
            OutgoingSpamVerdict.Allowed -> Unit
        }

        val reply = _replyingTo.value
        _replyingTo.value = null
        val hadActiveTyping = clearLocalTypingTracking() == chat.id

        viewModelScope.launch {
            val sent = dispatchMessage(
                chat = chat,
                type = MessageType.TEXT,
                plainText = clean,
                mediaData = null,
                mediaFileName = null,
                mediaMimeType = null,
                mediaSizeBytes = null,
                durationMs = null,
                waveform = null,
                replyTo = reply
            )
            if (!sent && hadActiveTyping) {
                typingWriteMutex.withLock {
                    dataSource.setTyping(chat.id, false)
                }
            }
        }
    }

    /**
     * Sends a media/voice/document message to Firestore.
     */
    fun sendMediaMessage(
        chat: ChatRoom,
        type: MessageType,
        caption: String,
        mediaData: String? = null,
        mediaFileName: String? = null,
        mediaMimeType: String? = null,
        mediaSizeBytes: Long? = null,
        durationMs: Long? = null,
        waveform: List<Int>? = null,
        viewOnce: Boolean = false
    ) {
        if (isDirectPeerBlocked(chat)) {
            emitSnackbar("You blocked this user. Unblock to share media.")
            return
        }
        val isViewOnceMedia = viewOnce && (type == MessageType.IMAGE || type == MessageType.AI_IMAGE || type == MessageType.VOICE)
        val cleanCaption = if (isViewOnceMedia) "" else caption.trim()
        val settings = privacySettingsFlow.value
        val guard = spamGuardStateFlow.value
        val verdict = spamProtectionEngine.evaluateOutgoingMessage(
            text = cleanCaption.ifBlank { type.wireValue },
            chatId = chat.id,
            level = settings.spamProtectionLevelEnum,
            persistedRestrictedUntilMs = guard.restrictedUntilEpochMs,
            currentViolationCount = guard.violationCount
        )
        if (verdict is OutgoingSpamVerdict.Restricted) {
            emitSnackbar(verdict.reason)
            onSaveSpamGuardState(
                SpamGuardState(
                    restrictedUntilEpochMs = verdict.untilEpochMs,
                    violationCount = verdict.violationCount,
                    lastViolationReason = verdict.reason
                )
            )
            return
        }

        val reply = _replyingTo.value
        _replyingTo.value = null
        val hadActiveTyping = clearLocalTypingTracking() == chat.id

        viewModelScope.launch {
            val sent = dispatchMessage(
                chat = chat,
                type = type,
                plainText = cleanCaption,
                mediaData = mediaData,
                mediaFileName = mediaFileName,
                mediaMimeType = mediaMimeType,
                mediaSizeBytes = mediaSizeBytes,
                durationMs = durationMs,
                waveform = waveform,
                replyTo = reply,
                viewOnce = isViewOnceMedia
            )
            if (!sent && hadActiveTyping) {
                typingWriteMutex.withLock {
                    dataSource.setTyping(chat.id, false)
                }
            }
        }
    }

    /**
     * Uploads a gallery/camera/AI bitmap to Firebase Cloud Storage with real-time progress
     * and persists the resulting download URL in the Firestore chat message document.
     */
    fun sendBitmap(
        chat: ChatRoom,
        bitmap: Bitmap,
        caption: String,
        isAiImage: Boolean,
        viewOnce: Boolean = false
    ) {
        if (isDirectPeerBlocked(chat)) {
            emitSnackbar("You blocked this user. Unblock to share photos.")
            return
        }
        val cleanCaption = if (viewOnce) "" else caption.trim()
        val type = if (isAiImage) MessageType.AI_IMAGE else MessageType.IMAGE
        val settings = privacySettingsFlow.value
        val guard = spamGuardStateFlow.value
        val verdict = spamProtectionEngine.evaluateOutgoingMessage(
            text = cleanCaption.ifBlank { type.wireValue },
            chatId = chat.id,
            level = settings.spamProtectionLevelEnum,
            persistedRestrictedUntilMs = guard.restrictedUntilEpochMs,
            currentViolationCount = guard.violationCount
        )
        if (verdict is OutgoingSpamVerdict.Restricted) {
            emitSnackbar(verdict.reason)
            onSaveSpamGuardState(
                SpamGuardState(
                    restrictedUntilEpochMs = verdict.untilEpochMs,
                    violationCount = verdict.violationCount,
                    lastViolationReason = verdict.reason
                )
            )
            return
        }

        val reply = _replyingTo.value
        _replyingTo.value = null
        val hadActiveTyping = clearLocalTypingTracking() == chat.id
        val messageId = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val senderName = senderDisplayNameProvider().trim().ifBlank { "User" }
        val expiresAtEpochMs = if (chat.disappearingDurationSeconds > 0L) {
            clockMillis() + (chat.disappearingDurationSeconds * 1000L)
        } else {
            0L
        }

        viewModelScope.launch {
            _isSending.value = true
            _uploadProgress.update { it + (messageId to 0.05f) }
            try {
                val (jpegBytes, previewThumbBase64) = withContext(mediaWorkDispatcher) {
                    val compressed = MediaUtils.compressBitmapToJpegBytes(bitmap)
                    val thumb = MediaUtils.encodeBitmapToBase64(bitmap, maxDimension = 480, quality = 60)
                    compressed to thumb
                }
                val optimistic = buildOptimisticMessage(
                    messageId = messageId,
                    chat = chat,
                    senderName = senderName,
                    type = type,
                    plainText = cleanCaption,
                    mediaData = if (viewOnce) null else previewThumbBase64,
                    mediaUrl = null,
                    mediaStoragePath = null,
                    mediaFileName = "${messageId}.jpg",
                    mediaMimeType = "image/jpeg",
                    mediaSizeBytes = jpegBytes.size.toLong(),
                    durationMs = null,
                    waveform = null,
                    replyTo = reply,
                    forwardedFrom = null,
                    useE2ee = settings.e2eeEnabled,
                    expiresAtEpochMs = expiresAtEpochMs,
                    viewOnce = viewOnce
                )
                addPendingMessage(chat.id, optimistic)

                // View Once photos must NEVER be uploaded to Firebase Storage.
                // Regular photos are encrypted client-side with a fresh 256-bit AES-256-GCM key before upload;
                // plaintext image bytes are NEVER uploaded to Cloud Storage.
                val uploadOutcome = if (!viewOnce && mediaStorage.isStorageAvailable()) {
                    val keysReady = verifyAllMembersHaveE2eeKeys(chat)
                    if (!keysReady) {
                        removePendingMessage(chat.id, messageId)
                        clearUploadProgress(messageId)
                        if (hadActiveTyping) {
                            typingWriteMutex.withLock { dataSource.setTyping(chat.id, false) }
                        }
                        jpegBytes.fill(0)
                        return@launch
                    }
                    val encryptedBlob = withContext(mediaWorkDispatcher) {
                        EncryptedMediaCrypto.encryptBytes(
                            plainBytes = jpegBytes,
                            chatId = chat.id,
                            messageId = messageId,
                            senderId = currentUserId,
                            mimeType = "image/jpeg"
                        )
                    }
                    jpegBytes.fill(0)
                    val res = mediaStorage.uploadChatImage(
                        chatId = chat.id,
                        messageId = messageId,
                        imageBytes = encryptedBlob.ciphertextPayload,
                        mimeType = "image/jpeg",
                        memberUids = chat.memberUids,
                        isEncryptedCiphertext = true,
                        onProgress = { fraction ->
                            _uploadProgress.update { it + (messageId to fraction) }
                        }
                    )
                    res to encryptedBlob.descriptor
                } else {
                    jpegBytes.fill(0)
                    Result.failure<com.example.data.repository.UploadedChatMedia>(
                        StorageBucketUnavailableException("Inline encrypted storage required.")
                    ) to null
                }

                val uploadResult = uploadOutcome.first
                val storageDescriptor = uploadOutcome.second
                val uploadError = uploadResult.exceptionOrNull()
                if (!viewOnce && uploadError != null && uploadError !is StorageBucketUnavailableException) {
                    removePendingMessage(chat.id, messageId)
                    clearUploadProgress(messageId)
                    emitError(uploadError.localizedMessage ?: "Failed to upload encrypted image")
                    if (hadActiveTyping) {
                        typingWriteMutex.withLock { dataSource.setTyping(chat.id, false) }
                    }
                    return@launch
                }

                clearUploadProgress(messageId)
                val uploaded = if (viewOnce) null else uploadResult.getOrNull()
                val sent = if (uploaded != null && storageDescriptor != null) {
                    dispatchMessage(
                        chat = chat,
                        type = type,
                        plainText = cleanCaption,
                        mediaData = null,
                        mediaUrl = uploaded.downloadUrl,
                        mediaStoragePath = uploaded.storagePath,
                        mediaFileName = "${messageId}.jpg",
                        mediaMimeType = storageDescriptor.mimeType,
                        mediaSizeBytes = uploaded.sizeBytes,
                        durationMs = null,
                        waveform = null,
                        replyTo = reply,
                        forwardedFrom = null,
                        messageIdOverride = messageId,
                        alreadyAddedOptimistic = true,
                        viewOnce = false,
                        storageMediaDescriptor = storageDescriptor,
                        forceE2ee = true,
                        sessionPreviewMediaData = previewThumbBase64
                    )
                } else {
                    val inlineBase64 = withContext(mediaWorkDispatcher) {
                        val candidate = MediaUtils.encodeBitmapToBase64(bitmap, maxDimension = 720, quality = 70)
                        if (candidate.length <= 440_000) candidate else previewThumbBase64
                    }
                    dispatchMessage(
                        chat = chat,
                        type = type,
                        plainText = cleanCaption,
                        mediaData = inlineBase64,
                        mediaUrl = null,
                        mediaStoragePath = null,
                        mediaFileName = "${messageId}.jpg",
                        mediaMimeType = "image/jpeg",
                        mediaSizeBytes = ((inlineBase64.length * 3L) / 4L),
                        durationMs = null,
                        waveform = null,
                        replyTo = reply,
                        forwardedFrom = null,
                        messageIdOverride = messageId,
                        alreadyAddedOptimistic = true,
                        viewOnce = viewOnce
                    )
                }
                if (!sent) {
                    if (uploaded != null) {
                        mediaStorage.deleteMediaByPath(uploaded.storagePath)
                    }
                    if (hadActiveTyping) {
                        typingWriteMutex.withLock { dataSource.setTyping(chat.id, false) }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                removePendingMessage(chat.id, messageId)
                clearUploadProgress(messageId)
                emitError(e.localizedMessage ?: "Failed to prepare image for upload")
                if (hadActiveTyping) {
                    typingWriteMutex.withLock { dataSource.setTyping(chat.id, false) }
                }
            } finally {
                _isSending.value = false
            }
        }
    }

    /**
     * Sends a built-in or custom image sticker using the existing MessageType.IMAGE wire format
     * (`mediaFileName = "sticker_<id>.<ext>"`), preserving E2EE encryption, upload progress,
     * delivery/read receipts, and existing Firestore security rules.
     */
    fun sendSticker(chat: ChatRoom, sticker: StickerItem) {
        if (isDirectPeerBlocked(chat)) {
            emitSnackbar("You blocked this user. Unblock to send stickers.")
            return
        }
        val reply = _replyingTo.value
        _replyingTo.value = null
        val hadActiveTyping = clearLocalTypingTracking() == chat.id
        val fileName = sticker.wireFileName

        if (!sticker.isCustom || sticker.localFilePath.isNullOrBlank()) {
            viewModelScope.launch {
                val sent = dispatchMessage(
                    chat = chat,
                    type = MessageType.IMAGE,
                    plainText = sticker.label,
                    mediaData = null,
                    mediaUrl = sticker.remoteUrl?.takeIf { it.isNotBlank() },
                    mediaFileName = fileName,
                    mediaMimeType = sticker.mimeType,
                    mediaSizeBytes = null,
                    durationMs = null,
                    waveform = null,
                    replyTo = reply
                )
                if (!sent && hadActiveTyping) {
                    typingWriteMutex.withLock { dataSource.setTyping(chat.id, false) }
                }
            }
            return
        }

        val messageId = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val senderName = senderDisplayNameProvider().trim().ifBlank { "User" }
        val settings = privacySettingsFlow.value
        val expiresAtEpochMs = if (chat.disappearingDurationSeconds > 0L) {
            clockMillis() + (chat.disappearingDurationSeconds * 1000L)
        } else {
            0L
        }

        viewModelScope.launch {
            _isSending.value = true
            _uploadProgress.update { it + (messageId to 0.05f) }
            try {
                val bytes = withContext(mediaWorkDispatcher) {
                    java.io.File(sticker.localFilePath).readBytes()
                }
                val optimistic = buildOptimisticMessage(
                    messageId = messageId,
                    chat = chat,
                    senderName = senderName,
                    type = MessageType.IMAGE,
                    plainText = sticker.label,
                    mediaData = null,
                    mediaUrl = null,
                    mediaStoragePath = null,
                    mediaFileName = fileName,
                    mediaMimeType = sticker.mimeType,
                    mediaSizeBytes = bytes.size.toLong(),
                    durationMs = null,
                    waveform = null,
                    replyTo = reply,
                    forwardedFrom = null,
                    useE2ee = settings.e2eeEnabled,
                    expiresAtEpochMs = expiresAtEpochMs
                )
                addPendingMessage(chat.id, optimistic)

                // Custom stickers uploaded to Firebase Storage are strictly encrypted client-side with AES-256-GCM.
                val uploadOutcome = if (mediaStorage.isStorageAvailable()) {
                    val keysReady = verifyAllMembersHaveE2eeKeys(chat)
                    if (!keysReady) {
                        removePendingMessage(chat.id, messageId)
                        clearUploadProgress(messageId)
                        if (hadActiveTyping) {
                            typingWriteMutex.withLock { dataSource.setTyping(chat.id, false) }
                        }
                        bytes.fill(0)
                        return@launch
                    }
                    val encryptedBlob = withContext(mediaWorkDispatcher) {
                        EncryptedMediaCrypto.encryptBytes(
                            plainBytes = bytes,
                            chatId = chat.id,
                            messageId = messageId,
                            senderId = currentUserId,
                            mimeType = sticker.mimeType
                        )
                    }
                    val res = mediaStorage.uploadChatImage(
                        chatId = chat.id,
                        messageId = messageId,
                        imageBytes = encryptedBlob.ciphertextPayload,
                        mimeType = sticker.mimeType,
                        memberUids = chat.memberUids,
                        isEncryptedCiphertext = true,
                        onProgress = { fraction ->
                            _uploadProgress.update { it + (messageId to fraction) }
                        }
                    )
                    res to encryptedBlob.descriptor
                } else {
                    Result.failure<com.example.data.repository.UploadedChatMedia>(
                        StorageBucketUnavailableException("Cloud Storage unavailable.")
                    ) to null
                }

                val uploadResult = uploadOutcome.first
                val storageDescriptor = uploadOutcome.second
                val uploadError = uploadResult.exceptionOrNull()
                if (uploadError != null && uploadError !is StorageBucketUnavailableException) {
                    bytes.fill(0)
                    removePendingMessage(chat.id, messageId)
                    clearUploadProgress(messageId)
                    emitError(uploadError.localizedMessage ?: "Failed to upload encrypted sticker")
                    if (hadActiveTyping) {
                        typingWriteMutex.withLock { dataSource.setTyping(chat.id, false) }
                    }
                    return@launch
                }

                clearUploadProgress(messageId)
                val uploaded = uploadResult.getOrNull()
                val sent = if (uploaded != null && storageDescriptor != null) {
                    bytes.fill(0)
                    dispatchMessage(
                        chat = chat,
                        type = MessageType.IMAGE,
                        plainText = sticker.label,
                        mediaData = null,
                        mediaUrl = uploaded.downloadUrl,
                        mediaStoragePath = uploaded.storagePath,
                        mediaFileName = fileName,
                        mediaMimeType = storageDescriptor.mimeType,
                        mediaSizeBytes = uploaded.sizeBytes,
                        durationMs = null,
                        waveform = null,
                        replyTo = reply,
                        forwardedFrom = null,
                        messageIdOverride = messageId,
                        alreadyAddedOptimistic = true,
                        storageMediaDescriptor = storageDescriptor,
                        forceE2ee = true
                    )
                } else {
                    val inlineStickerBase64 = withContext(mediaWorkDispatcher) {
                        val rawB64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                        if (rawB64.length <= 440_000) {
                            rawB64
                        } else {
                            val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (bmp != null) {
                                MediaUtils.encodeBitmapToBase64(bmp, maxDimension = 512, quality = 70)
                            } else {
                                rawB64
                            }
                        }
                    }
                    bytes.fill(0)
                    dispatchMessage(
                        chat = chat,
                        type = MessageType.IMAGE,
                        plainText = sticker.label,
                        mediaData = inlineStickerBase64,
                        mediaUrl = null,
                        mediaStoragePath = null,
                        mediaFileName = fileName,
                        mediaMimeType = sticker.mimeType,
                        mediaSizeBytes = ((inlineStickerBase64.length * 3L) / 4L),
                        durationMs = null,
                        waveform = null,
                        replyTo = reply,
                        forwardedFrom = null,
                        messageIdOverride = messageId,
                        alreadyAddedOptimistic = true
                    )
                }
                if (!sent) {
                    if (uploaded != null) {
                        mediaStorage.deleteMediaByPath(uploaded.storagePath)
                    }
                    if (hadActiveTyping) {
                        typingWriteMutex.withLock { dataSource.setTyping(chat.id, false) }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                removePendingMessage(chat.id, messageId)
                clearUploadProgress(messageId)
                emitError(e.localizedMessage ?: "Failed to send sticker")
                if (hadActiveTyping) {
                    typingWriteMutex.withLock { dataSource.setTyping(chat.id, false) }
                }
            } finally {
                _isSending.value = false
            }
        }
    }

    fun consumeViewOnceMessage(
        chatId: String,
        messageId: String,
        onResult: (Result<Boolean>) -> Unit
    ) {
        if (chatId.isBlank() || messageId.isBlank()) {
            onResult(Result.success(false))
            return
        }
        viewModelScope.launch {
            val result = dataSource.consumeViewOnceMessage(chatId, messageId)
            onResult(result)
        }
    }

    fun evictDecryptedMessage(messageId: String) {
        messageSecurityBridge.evictMessage(messageId)
    }

    fun forwardMessageTo(targetChat: ChatRoom) {
        val batch = _forwardingBatch.value.ifEmpty {
            listOfNotNull(_forwardingMessage.value)
        }
        _forwardingMessage.value = null
        _forwardingBatch.value = emptyList()
        if (batch.isEmpty()) return
        if (batch.all { it.viewOnce }) {
            emitSnackbar("View once messages cannot be forwarded")
            return
        }
        val forwardable = batch.filter { !it.deleted && !it.viewOnce && it.decryptionError.isBlank() }
        if (forwardable.isEmpty()) {
            emitSnackbar("Cannot forward messages that could not be decrypted")
            return
        }
        if (isDirectPeerBlocked(targetChat)) {
            emitSnackbar("Cannot forward to a blocked user")
            return
        }
        viewModelScope.launch {
            var sentCount = 0
            forwardable.forEach { msg ->
                val sent = if (msg.isStorageEncryptedMedia) {
                    forwardEncryptedStorageMediaMessage(msg, targetChat)
                } else {
                    dispatchMessage(
                        chat = targetChat,
                        type = msg.messageType,
                        plainText = msg.text,
                        mediaData = msg.mediaData.takeIf { it.isNotBlank() },
                        mediaUrl = msg.mediaUrl.takeIf { it.isNotBlank() },
                        mediaStoragePath = msg.mediaStoragePath.takeIf { it.isNotBlank() },
                        mediaFileName = msg.mediaFileName.takeIf { it.isNotBlank() },
                        mediaMimeType = msg.mediaMimeType.takeIf { it.isNotBlank() },
                        mediaSizeBytes = msg.mediaSizeBytes.takeIf { it > 0L },
                        durationMs = msg.durationMs.takeIf { it > 0L },
                        waveform = msg.waveform.takeIf { it.isNotEmpty() },
                        replyTo = null,
                        forwardedFrom = msg.senderName.takeIf { it.isNotBlank() }
                    )
                }
                if (sent) sentCount += 1
            }
            if (sentCount > 0) {
                emitSnackbar(
                    if (sentCount == 1) "Forwarded to ${targetChat.displayTitleFor(currentUserId)}"
                    else "Forwarded $sentCount messages to ${targetChat.displayTitleFor(currentUserId)}"
                )
            }
        }
    }

    /**
     * Re-encrypts an encrypted Storage photo/sticker with a brand-new 256-bit AES-256-GCM key,
     * unique nonce, and target chat AAD before forwarding so keys are never reused across chats.
     */
    private suspend fun forwardEncryptedStorageMediaMessage(
        source: ChatMessage,
        targetChat: ChatRoom
    ): Boolean {
        val req = EncryptedMediaRequest.fromMessage(source) ?: run {
            emitError("Encrypted media key unavailable for forwarding.")
            return false
        }
        val plainBytes = EncryptedMediaLoader.downloadAndDecryptBytes(req) ?: run {
            emitError("Unable to decrypt media for forwarding.")
            return false
        }
        val newMsgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        return try {
            val mime = source.encryptedMediaDescriptor?.mimeType ?: source.mediaMimeType.ifBlank { "image/jpeg" }
            val forwardedFromName = source.senderName.takeIf { it.isNotBlank() }
            if (mediaStorage.isStorageAvailable() && verifyAllMembersHaveE2eeKeys(targetChat)) {
                val reEncrypted = withContext(mediaWorkDispatcher) {
                    EncryptedMediaCrypto.encryptBytes(
                        plainBytes = plainBytes,
                        chatId = targetChat.id,
                        messageId = newMsgId,
                        senderId = currentUserId,
                        mimeType = mime
                    )
                }
                val uploadRes = mediaStorage.uploadChatImage(
                    chatId = targetChat.id,
                    messageId = newMsgId,
                    imageBytes = reEncrypted.ciphertextPayload,
                    mimeType = mime,
                    memberUids = targetChat.memberUids,
                    isEncryptedCiphertext = true
                )
                val uploaded = uploadRes.getOrNull()
                if (uploaded != null) {
                    val sent = dispatchMessage(
                        chat = targetChat,
                        type = source.messageType,
                        plainText = source.text,
                        mediaData = null,
                        mediaUrl = uploaded.downloadUrl,
                        mediaStoragePath = uploaded.storagePath,
                        mediaFileName = source.mediaFileName.takeIf { it.isNotBlank() },
                        mediaMimeType = reEncrypted.descriptor.mimeType,
                        mediaSizeBytes = uploaded.sizeBytes,
                        durationMs = null,
                        waveform = null,
                        replyTo = null,
                        forwardedFrom = forwardedFromName,
                        messageIdOverride = newMsgId,
                        storageMediaDescriptor = reEncrypted.descriptor,
                        forceE2ee = true
                    )
                    if (!sent) {
                        mediaStorage.deleteMediaByPath(uploaded.storagePath)
                    }
                    return sent
                }
                if (uploadRes.exceptionOrNull() !is StorageBucketUnavailableException) {
                    emitError(uploadRes.exceptionOrNull()?.localizedMessage ?: "Failed to forward encrypted media")
                    return false
                }
            }
            // Fallback: inline E2EE Base64 if Cloud Storage is unavailable for target chat.
            val inlineB64 = withContext(mediaWorkDispatcher) {
                val raw = android.util.Base64.encodeToString(plainBytes, android.util.Base64.NO_WRAP)
                if (raw.length <= 440_000) raw
                else {
                    val bmp = android.graphics.BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size)
                    if (bmp != null) MediaUtils.encodeBitmapToBase64(bmp, maxDimension = 720, quality = 70) else raw
                }
            }
            dispatchMessage(
                chat = targetChat,
                type = source.messageType,
                plainText = source.text,
                mediaData = inlineB64,
                mediaUrl = null,
                mediaStoragePath = null,
                mediaFileName = source.mediaFileName.takeIf { it.isNotBlank() },
                mediaMimeType = mime,
                mediaSizeBytes = ((inlineB64.length * 3L) / 4L),
                durationMs = null,
                waveform = null,
                replyTo = null,
                forwardedFrom = forwardedFromName,
                messageIdOverride = newMsgId,
                forceE2ee = true
            )
        } finally {
            plainBytes.fill(0)
        }
    }

    private suspend fun verifyAllMembersHaveE2eeKeys(chat: ChatRoom): Boolean {
        val myMaterial = localE2eeMaterialFlow.value
            ?: runCatching { ensureE2eeKeysReady() }.getOrNull()
        if (myMaterial == null) {
            emitError("Initializing encryption keys. Please try again.")
            return false
        }
        val bundlesMap = keyBundlesFlow.value
        val resolvedBundles = chat.memberUids.mapNotNull { uid ->
            if (uid == currentUserId) myMaterial.toPublicKeyBundle()
            else bundlesMap[uid] ?: resolvePeerKeyBundle(uid)
        }
        val allVerified = chat.memberUids.all { uid ->
            resolvedBundles.any { it.userId == uid && E2eeCryptoManager.verifySignedPreKey(it) }
        }
        if (!allVerified) {
            emitError("Recipient encryption keys unavailable yet. Ask them to open PulseChat once to sync keys.")
        }
        return allVerified
    }

    fun markVisibleMessagesDelivered(
        chatId: String,
        messages: List<ChatMessage>,
        activeChatRoom: ChatRoom? = null
    ) {
        if (inFlightReceiptChatId != chatId) {
            inFlightReadMessageIds.clear()
            inFlightDeliveredMessageIds.clear()
            inFlightReceiptChatId = chatId
        }
        val undeliveredIds = messages
            .asSequence()
            .filter {
                it.id.isNotBlank() &&
                    it.senderId != currentUserId &&
                    !it.deliveredByUids.contains(currentUserId) &&
                    !it.readByUids.contains(currentUserId)
            }
            .map { it.id }
            .filter { inFlightDeliveredMessageIds.add(it) }
            .toList()
        val roomNeedsDelivered = activeChatRoom?.id == chatId &&
            activeChatRoom.hasUndeliveredLatestMessageFor(currentUserId)

        if (undeliveredIds.isEmpty() && !roomNeedsDelivered) return

        viewModelScope.launch {
            if (roomNeedsDelivered || undeliveredIds.isNotEmpty()) {
                dataSource.markChatAsDelivered(chatId)
            }
            if (undeliveredIds.isNotEmpty()) {
                dataSource.markMessagesDelivered(chatId, undeliveredIds)
                    .onFailure {
                        inFlightDeliveredMessageIds.removeAll(undeliveredIds.toSet())
                    }
            }
        }
    }

    fun markVisibleMessagesRead(
        chatId: String,
        messages: List<ChatMessage>,
        activeChatRoom: ChatRoom? = null,
        sendReadReceipts: Boolean = true
    ) {
        if (inFlightReceiptChatId != chatId) {
            inFlightReadMessageIds.clear()
            inFlightDeliveredMessageIds.clear()
            inFlightReceiptChatId = chatId
        }
        val unreadMessages = messages.filter {
            it.id.isNotBlank() &&
                it.senderId != currentUserId &&
                !it.readByUids.contains(currentUserId) &&
                !inFlightReadMessageIds.contains(it.id)
        }
        val unreadIds = unreadMessages.map { it.id }
        val alsoDeliveredIds = unreadMessages
            .filter { !it.deliveredTimestamps.containsKey(currentUserId) }
            .map { it.id }
            .toSet()
        val roomNeedsRead = activeChatRoom?.id == chatId && activeChatRoom.isUnreadFor(currentUserId)

        if (!sendReadReceipts) {
            if (roomNeedsRead) {
                viewModelScope.launch {
                    dataSource.markChatAsRead(chatId)
                }
            }
            return
        }

        if (unreadIds.isEmpty() && !roomNeedsRead) return

        inFlightReadMessageIds.addAll(unreadIds)
        inFlightDeliveredMessageIds.addAll(unreadIds)
        viewModelScope.launch {
            if (roomNeedsRead || unreadIds.isNotEmpty()) {
                dataSource.markChatAsRead(chatId)
            }
            if (unreadIds.isNotEmpty()) {
                dataSource.markMessagesRead(
                    chatId = chatId,
                    messageIds = unreadIds,
                    alsoRecordDeliveredTimestampIds = alsoDeliveredIds
                ).onFailure {
                    inFlightReadMessageIds.removeAll(unreadIds.toSet())
                }
            }
        }
    }

    fun onComposerTextChanged(chatId: String, text: String) {
        if (text.isBlank()) {
            stopTyping(chatId)
            return
        }
        val room = activeChat.value
        if (room != null && room.id == chatId) {
            if (room.memberUids.size <= 1 || isDirectPeerBlocked(room)) {
                stopTyping(chatId)
                return
            }
        }

        typingIdleJob?.cancel()
        typingIdleJob = viewModelScope.launch {
            delay(typingIdleTimeoutMs)
            if (activeTypingChatId == chatId) {
                activeTypingChatId = null
                lastTypingPingAtMs = 0L
                typingWriteMutex.withLock {
                    dataSource.setTyping(chatId, false)
                }
            }
        }

        val now = clockMillis()
        val previousChatId = activeTypingChatId
        if (previousChatId != null && previousChatId != chatId) {
            typingStartWriteJob?.cancel()
            viewModelScope.launch {
                typingWriteMutex.withLock {
                    dataSource.setTyping(previousChatId, false)
                }
            }
        }

        if (previousChatId != chatId || (now - lastTypingPingAtMs) >= typingHeartbeatIntervalMs) {
            activeTypingChatId = chatId
            lastTypingPingAtMs = now
            typingStartWriteJob?.cancel()
            typingStartWriteJob = viewModelScope.launch {
                typingWriteMutex.withLock {
                    dataSource.setTyping(chatId, true)
                }
            }
        }
    }

    fun stopTyping(chatId: String? = activeTypingChatId) {
        val targetChatId = chatId ?: return
        typingIdleJob?.cancel()
        typingIdleJob = null
        typingStartWriteJob?.cancel()
        typingStartWriteJob = null
        if (activeTypingChatId == targetChatId) {
            activeTypingChatId = null
            lastTypingPingAtMs = 0L
            viewModelScope.launch {
                typingWriteMutex.withLock {
                    dataSource.setTyping(targetChatId, false)
                }
            }
        }
    }

    fun toggleReaction(chatId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            dataSource.toggleReaction(chatId, message, emoji)
                .onFailure { e ->
                    emitError(e.localizedMessage ?: "Failed to update reaction")
                }
        }
    }

    fun sendPoll(
        chat: ChatRoom,
        question: String,
        options: List<String>,
        allowMultiple: Boolean
    ) {
        val cleanQuestion = question.trim()
        val cleanOptions = options.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8)
        if (cleanQuestion.isEmpty()) {
            emitError("Enter a poll question")
            return
        }
        if (cleanOptions.size < 2) {
            emitError("Add at least 2 poll options")
            return
        }
        viewModelScope.launch {
            dataSource.sendPoll(
                chatId = chat.id,
                memberUids = chat.memberUids,
                senderName = senderDisplayNameProvider().trim().ifBlank { "Member" },
                question = cleanQuestion,
                options = cleanOptions,
                allowMultiple = allowMultiple
            ).onFailure { e ->
                emitError(e.localizedMessage ?: "Could not create poll")
            }
        }
    }

    fun votePoll(chatId: String, message: ChatMessage, optionIndex: Int) {
        if (optionIndex !in message.pollOptions.indices) return
        val currentSelection = message.pollVotesForUser(currentUserId)
        val nextSelection = if (message.pollAllowMultiple) {
            if (optionIndex in currentSelection) currentSelection - optionIndex
            else currentSelection + optionIndex
        } else {
            if (currentSelection == setOf(optionIndex)) emptySet() else setOf(optionIndex)
        }
        viewModelScope.launch {
            dataSource.votePoll(chatId, message.id, nextSelection)
                .onFailure { e ->
                    emitError(e.localizedMessage ?: "Could not submit vote")
                }
        }
    }

    fun deleteMessage(chatId: String, messageId: String) {
        if (chatId.isBlank() || messageId.isBlank()) return
        val targetMsg = (messagesState.value as? UiState.Success)?.data
            ?.firstOrNull { it.id == messageId }
        if (targetMsg != null && targetMsg.senderId != currentUserId) {
            emitError("Only the sender can delete this message for everyone.")
            return
        }
        if (targetMsg != null && targetMsg.deleted) {
            emitError("This message was already deleted.")
            return
        }
        val storagePath = targetMsg?.mediaStoragePath.orEmpty()
        viewModelScope.launch {
            dataSource.deleteMessage(chatId, messageId)
                .onSuccess {
                    messageSecurityBridge.evictMessage(messageId)
                    updateCachedMessageAsDeletedForEveryone(chatId, messageId)
                    if (storagePath.isNotBlank()) {
                        mediaStorage.deleteMediaByPath(storagePath)
                    }
                    emitSnackbar("Message deleted for everyone")
                }
                .onFailure { e ->
                    emitError(e.localizedMessage ?: "Failed to delete message for everyone")
                }
        }
    }

    /**
     * Hides a message only for the current user via a persistent per-user Firestore record.
     * Shared content, media, E2EE fields, and other participants' views remain untouched.
     */
    fun deleteMessageForMe(chatId: String, messageId: String) {
        if (chatId.isBlank() || messageId.isBlank()) return
        viewModelScope.launch {
            dataSource.deleteMessageForMe(chatId, messageId)
                .onSuccess {
                    messageSecurityBridge.evictMessage(messageId)
                    pruneMessageFromLocalCaches(chatId, messageId)
                    emitSnackbar("Message deleted for you")
                }
                .onFailure { e ->
                    emitError(e.localizedMessage ?: "Failed to delete message for you")
                }
        }
    }

    private fun pruneMessageFromLocalCaches(chatId: String, messageId: String) {
        _olderMessages.update { map ->
            val existing = map[chatId] ?: return@update map
            val remaining = existing.filterNot { it.id == messageId }
            if (remaining.size == existing.size) map
            else if (remaining.isEmpty()) map - chatId
            else map + (chatId to remaining)
        }
        removePendingMessage(chatId, messageId)
        val filtered = latestCachedByChat[chatId]?.filterNot { it.id == messageId }
        if (filtered != null) {
            latestCachedByChat[chatId] = filtered
            putSharedCachedMessages("$currentUserId|$chatId", filtered)
        }
    }

    private fun updateCachedMessageAsDeletedForEveryone(chatId: String, messageId: String) {
        val markDeleted: (ChatMessage) -> ChatMessage = { msg ->
            if (msg.id == messageId) {
                msg.copy(
                    text = "This message was deleted",
                    deleted = true,
                    mediaData = "",
                    mediaUrl = "",
                    mediaStoragePath = "",
                    mediaFileName = "",
                    mediaMimeType = "",
                    mediaSizeBytes = 0L,
                    encryptedPayload = "",
                    encryptedMediaData = "",
                    wrappedKeys = emptyMap(),
                    serverEncryptedPayload = "",
                    serverEncryptedMedia = "",
                    serverWrappedDek = "",
                    decryptionError = ""
                )
            } else msg
        }
        _olderMessages.update { map ->
            val existing = map[chatId] ?: return@update map
            if (existing.none { it.id == messageId }) map
            else map + (chatId to existing.map(markDeleted))
        }
        val cached = latestCachedByChat[chatId]
        if (cached != null && cached.any { it.id == messageId }) {
            val updated = cached.map(markDeleted)
            latestCachedByChat[chatId] = updated
            putSharedCachedMessages("$currentUserId|$chatId", updated)
        }
    }

    fun setDisappearingTimer(chat: ChatRoom, durationSeconds: Long) {
        viewModelScope.launch {
            dataSource.updateDisappearingTimer(
                chatId = chat.id,
                memberUids = chat.memberUids,
                actorName = senderDisplayNameProvider(),
                durationSeconds = durationSeconds
            ).onSuccess {
                val label = when (durationSeconds) {
                    86_400L -> "24 Hours"
                    604_800L -> "7 Days"
                    2_592_000L -> "30 Days"
                    else -> "Off"
                }
                emitSnackbar("Disappearing messages: $label")
            }.onFailure { e ->
                emitError(e.localizedMessage ?: "Failed to update disappearing timer")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        val lingeringTypingChatId = clearLocalTypingTracking()
        if (!lingeringTypingChatId.isNullOrBlank()) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                dataSource.setTyping(lingeringTypingChatId, false)
            }
        }
    }

    private fun buildOptimisticMessage(
        messageId: String,
        chat: ChatRoom,
        senderName: String,
        type: MessageType,
        plainText: String,
        mediaData: String?,
        mediaUrl: String?,
        mediaStoragePath: String?,
        mediaFileName: String?,
        mediaMimeType: String?,
        mediaSizeBytes: Long?,
        durationMs: Long?,
        waveform: List<Int>?,
        replyTo: ChatMessage?,
        forwardedFrom: String?,
        useE2ee: Boolean,
        expiresAtEpochMs: Long,
        viewOnce: Boolean = false
    ): ChatMessage {
        val replyPreview = buildReplyPreview(replyTo)
        return ChatMessage(
            id = messageId,
            chatId = chat.id,
            senderId = currentUserId,
            senderName = senderName,
            memberUids = chat.memberUids.distinct().take(20),
            type = type.wireValue,
            text = if (viewOnce) "" else plainText,
            mediaData = if (viewOnce) "" else mediaData.orEmpty(),
            mediaUrl = if (viewOnce) "" else mediaUrl.orEmpty(),
            mediaStoragePath = if (viewOnce) "" else mediaStoragePath.orEmpty(),
            mediaFileName = mediaFileName.orEmpty(),
            mediaMimeType = mediaMimeType.orEmpty(),
            mediaSizeBytes = mediaSizeBytes ?: 0L,
            durationMs = durationMs ?: 0L,
            waveform = waveform.orEmpty(),
            replyToMessageId = replyTo?.id.orEmpty(),
            replyToSenderName = replyTo?.senderName.orEmpty(),
            replyToPreview = replyPreview,
            forwardedFrom = forwardedFrom.orEmpty(),
            deliveredByUids = listOf(currentUserId),
            readByUids = listOf(currentUserId),
            isEncrypted = useE2ee,
            expiresAtEpochMs = expiresAtEpochMs,
            viewOnce = viewOnce,
            createdAt = null
        )
    }

    private fun buildReplyPreview(replyTo: ChatMessage?): String = replyTo?.let { r ->
        if (r.viewOnce) return@let r.viewOncePreviewLabel()
        when (r.messageType) {
            MessageType.TEXT -> r.text.ifBlank { "Message" }
            MessageType.IMAGE -> when {
                r.isStickerMessage -> if (r.text.isNotBlank()) "Sticker: ${r.text}" else "Sticker"
                r.text.isNotBlank() -> "Photo: ${r.text}"
                else -> "Photo"
            }
            MessageType.AI_IMAGE -> if (r.text.isNotBlank()) "AI Image: ${r.text}" else "AI Image"
            MessageType.VIDEO -> if (r.text.isNotBlank()) "Video: ${r.text}" else "Video"
            MessageType.VOICE -> "Voice note"
            MessageType.DOCUMENT -> if (r.mediaFileName.isNotBlank()) "Document: ${r.mediaFileName}" else "Document"
            MessageType.CALL -> r.text.ifBlank { "Call" }
            MessageType.POLL -> "Poll: ${r.pollQuestion.ifBlank { r.text }}"
            MessageType.SYSTEM -> r.text.ifBlank { "Security notice" }
        }
    }.orEmpty()

    private suspend fun dispatchMessage(
        chat: ChatRoom,
        type: MessageType,
        plainText: String,
        mediaData: String?,
        mediaUrl: String? = null,
        mediaStoragePath: String? = null,
        mediaFileName: String?,
        mediaMimeType: String?,
        mediaSizeBytes: Long?,
        durationMs: Long?,
        waveform: List<Int>?,
        replyTo: ChatMessage?,
        forwardedFrom: String? = null,
        messageIdOverride: String? = null,
        alreadyAddedOptimistic: Boolean = false,
        viewOnce: Boolean = false,
        storageMediaDescriptor: EncryptedMediaDescriptor? = null,
        forceE2ee: Boolean = false,
        sessionPreviewMediaData: String = ""
    ): Boolean {
        val isViewOnceMedia = viewOnce && (type == MessageType.IMAGE || type == MessageType.AI_IMAGE || type == MessageType.VOICE)
        val safeMediaUrl = if (isViewOnceMedia) null else mediaUrl
        val safeMediaStoragePath = if (isViewOnceMedia) null else mediaStoragePath
        val safePlainText = if (isViewOnceMedia) "" else plainText
        val messageId = messageIdOverride?.takeIf { it.isNotBlank() }
            ?: "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val expiresAtEpochMs = if (chat.disappearingDurationSeconds > 0L) {
            clockMillis() + (chat.disappearingDurationSeconds * 1000L)
        } else {
            0L
        }
        val senderName = senderDisplayNameProvider().trim().ifBlank { "User" }
        val useE2ee = forceE2ee || storageMediaDescriptor != null || privacySettingsFlow.value.e2eeEnabled
        val replyPreview = buildReplyPreview(replyTo)
        val viewOncePreview = when (type) {
            MessageType.VOICE -> "Voice Message • View Once"
            MessageType.IMAGE, MessageType.AI_IMAGE -> "Photo • View Once"
            else -> "View Once"
        }

        if (!alreadyAddedOptimistic) {
            val optimisticMessage = buildOptimisticMessage(
                messageId = messageId,
                chat = chat,
                senderName = senderName,
                type = type,
                plainText = safePlainText,
                mediaData = mediaData,
                mediaUrl = safeMediaUrl,
                mediaStoragePath = safeMediaStoragePath,
                mediaFileName = mediaFileName,
                mediaMimeType = mediaMimeType,
                mediaSizeBytes = mediaSizeBytes,
                durationMs = durationMs,
                waveform = waveform,
                replyTo = replyTo,
                forwardedFrom = forwardedFrom,
                useE2ee = useE2ee,
                expiresAtEpochMs = expiresAtEpochMs,
                viewOnce = isViewOnceMedia
            )
            addPendingMessage(chat.id, optimisticMessage)
        }
        _isSending.value = true

        return try {
            var sentViaE2ee = false

            val result: Result<String> = if (useE2ee) {
                val myMaterial = localE2eeMaterialFlow.value
                    ?: runCatching { ensureE2eeKeysReady() }.getOrNull()
                if (myMaterial == null) {
                    removePendingMessage(chat.id, messageId)
                    emitError("Initializing encryption keys. Please try again.")
                    return false
                }
                val bundlesMap = keyBundlesFlow.value
                val resolvedBundles = chat.memberUids.mapNotNull { uid ->
                    if (uid == currentUserId) myMaterial.toPublicKeyBundle()
                    else bundlesMap[uid] ?: resolvePeerKeyBundle(uid)
                }
                val allMembersVerified = chat.memberUids.all { uid ->
                    resolvedBundles.any { it.userId == uid && E2eeCryptoManager.verifySignedPreKey(it) }
                }
                if (!allMembersVerified) {
                    removePendingMessage(chat.id, messageId)
                    emitError("Recipient encryption keys unavailable yet. Ask them to open PulseChat once to sync keys.")
                    return false
                }

                val envelope = E2eeCryptoManager.encryptForRecipients(
                    chatId = chat.id,
                    messageId = messageId,
                    senderMaterial = myMaterial,
                    plaintextText = safePlainText,
                    mediaData = if (!safeMediaUrl.isNullOrBlank()) "" else mediaData.orEmpty(),
                    recipientBundles = resolvedBundles,
                    replyToPreview = replyPreview,
                    storageMediaDescriptor = storageMediaDescriptor
                )
                if (envelope.encryptedMediaData.length > 650_000) {
                    removePendingMessage(chat.id, messageId)
                    emitError("Encrypted media exceeds maximum allowed size.")
                    return false
                }
                if (!envelope.wrappedKeys.keys.containsAll(chat.memberUids)) {
                    removePendingMessage(chat.id, messageId)
                    emitError("Could not establish encryption keys for all chat members.")
                    return false
                }

                if (!isViewOnceMedia) {
                    messageSecurityBridge.cacheSentMessage(
                        messageId = messageId,
                        text = safePlainText,
                        mediaData = if (!safeMediaUrl.isNullOrBlank()) sessionPreviewMediaData else mediaData.orEmpty(),
                        replyToPreview = replyPreview,
                        storageMediaDescriptor = storageMediaDescriptor
                    )
                }
                sentViaE2ee = true

                dataSource.sendMessage(
                    chatId = chat.id,
                    memberUids = chat.memberUids,
                    senderName = senderName,
                    type = type,
                    text = "",
                    mediaData = null,
                    mediaUrl = safeMediaUrl,
                    mediaStoragePath = safeMediaStoragePath,
                    mediaFileName = mediaFileName,
                    mediaMimeType = mediaMimeType,
                    mediaSizeBytes = mediaSizeBytes,
                    durationMs = durationMs,
                    waveform = waveform,
                    replyTo = replyTo,
                    forwardedFrom = forwardedFrom,
                    messageIdOverride = messageId,
                    isEncrypted = true,
                    encryptionVersion = envelope.encryptionVersion,
                    encryptedPayload = envelope.encryptedPayload,
                    encryptedMediaData = envelope.encryptedMediaData.takeIf { it.isNotBlank() },
                    wrappedKeys = envelope.wrappedKeys,
                    expiresAtEpochMs = expiresAtEpochMs,
                    chatPreviewOverride = if (isViewOnceMedia) {
                        viewOncePreview
                    } else when (type) {
                        MessageType.IMAGE -> if (mediaFileName?.startsWith(STICKER_FILE_PREFIX) == true) {
                            "Encrypted sticker"
                        } else {
                            "Encrypted photo"
                        }
                        MessageType.AI_IMAGE -> "Encrypted AI image"
                        MessageType.VIDEO -> "Encrypted video"
                        MessageType.VOICE -> "Encrypted voice note"
                        MessageType.DOCUMENT -> "Encrypted file"
                        else -> "Encrypted message"
                    },
                    viewOnce = isViewOnceMedia
                )
            } else {
                if (safeMediaUrl.isNullOrBlank() && (mediaData?.length ?: 0) > 450_000) {
                    removePendingMessage(chat.id, messageId)
                    emitError("Media file is too large to send inline. Please pick a smaller file.")
                    return false
                }
                dataSource.sendMessage(
                    chatId = chat.id,
                    memberUids = chat.memberUids,
                    senderName = senderName,
                    type = type,
                    text = safePlainText,
                    mediaData = mediaData,
                    mediaUrl = safeMediaUrl,
                    mediaStoragePath = safeMediaStoragePath,
                    mediaFileName = mediaFileName,
                    mediaMimeType = mediaMimeType,
                    mediaSizeBytes = mediaSizeBytes,
                    durationMs = durationMs,
                    waveform = waveform,
                    replyTo = replyTo,
                    forwardedFrom = forwardedFrom,
                    messageIdOverride = messageId,
                    expiresAtEpochMs = expiresAtEpochMs,
                    chatPreviewOverride = if (isViewOnceMedia) viewOncePreview else null,
                    viewOnce = isViewOnceMedia
                )
            }

            result.onSuccess { persistedId ->
                _events.tryEmit(ChatEvent.MessageSent(chat.id, persistedId))
                val sentAtMs = clockMillis()
                viewModelScope.launch {
                    pushDispatcher.notifyMessageSent(
                        chatId = chat.id,
                        messageId = persistedId,
                        preview = if (isViewOnceMedia) viewOncePreview else safePlainText,
                        messageType = type,
                        isEncrypted = sentViaE2ee || isViewOnceMedia,
                        sentAtEpochMs = sentAtMs,
                        isViewOnce = isViewOnceMedia
                    )
                }
            }.onFailure { e ->
                removePendingMessage(chat.id, messageId)
                val fsErr = unwrapFirestoreException(e)
                val msg = if (fsErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    "Message could not be sent. Recipient may be unavailable or blocked."
                } else {
                    e.localizedMessage ?: "Failed to send message"
                }
                emitError(msg)
            }
            result.isSuccess
        } finally {
            _isSending.value = false
        }
    }

    private fun clearUploadProgress(messageId: String) {
        _uploadProgress.update { current ->
            if (current.containsKey(messageId)) current - messageId else current
        }
    }

    private data class ChatUiExtras(
        val forwardingMessage: ChatMessage?,
        val uploadProgress: Map<String, Float>,
        val isSending: Boolean,
        val errorMessage: String?
    )

    private fun addPendingMessage(chatId: String, message: ChatMessage) {
        _pendingMessages.update { current ->
            val updatedList = current[chatId].orEmpty() + message
            current + (chatId to updatedList)
        }
    }

    private fun removePendingMessage(chatId: String, messageId: String) {
        _pendingMessages.update { current ->
            val remaining = current[chatId].orEmpty().filterNot { it.id == messageId }
            if (remaining.isEmpty()) current - chatId else current + (chatId to remaining)
        }
    }

    private fun prunePersistedPendingMessages(chatId: String, persistedIds: Set<String>) {
        _pendingMessages.update { current ->
            val existing = current[chatId].orEmpty()
            val remaining = existing.filterNot { persistedIds.contains(it.id) }
            if (remaining.size == existing.size) {
                current
            } else if (remaining.isEmpty()) {
                current - chatId
            } else {
                current + (chatId to remaining)
            }
        }
    }

    private fun isDirectPeerBlocked(chat: ChatRoom): Boolean {
        val other = chat.otherMemberUid(currentUserId) ?: return false
        return blockedUserIdsFlow.value.contains(other)
    }

    private fun clearLocalTypingTracking(): String? {
        val previous = activeTypingChatId
        typingIdleJob?.cancel()
        typingIdleJob = null
        typingStartWriteJob?.cancel()
        typingStartWriteJob = null
        activeTypingChatId = null
        lastTypingPingAtMs = 0L
        return previous
    }

    private fun emitSnackbar(message: String) {
        _events.tryEmit(ChatEvent.Snackbar(message))
    }

    private fun emitError(message: String) {
        _errorMessage.value = message
        _events.tryEmit(ChatEvent.Error(message))
        _events.tryEmit(ChatEvent.Snackbar(message))
    }

    private fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    companion object {
        private const val TAG = "ChatViewModel"
        private const val STOP_TIMEOUT_MILLIS = 5000L
        private const val TYPING_IDLE_TIMEOUT_MS = 3000L
        private const val TYPING_HEARTBEAT_INTERVAL_MS = 3500L
        private const val TYPING_EXPIRY_CHECK_INTERVAL_MS = 1000L
        private const val MAX_CACHED_CHATS = 30

        private val sharedMessageCache = object : LinkedHashMap<String, List<ChatMessage>>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<ChatMessage>>?): Boolean =
                size > MAX_CACHED_CHATS
        }

        private fun sharedCachedMessages(key: String): List<ChatMessage>? =
            synchronized(sharedMessageCache) { sharedMessageCache[key] }

        private fun putSharedCachedMessages(key: String, messages: List<ChatMessage>) {
            synchronized(sharedMessageCache) {
                sharedMessageCache[key] = messages
            }
        }

        fun evictSharedChatCache(userId: String, chatId: String) {
            if (userId.isBlank() || chatId.isBlank()) return
            synchronized(sharedMessageCache) {
                sharedMessageCache.remove("$userId|$chatId")
            }
        }

        fun clearAllCaches() {
            synchronized(sharedMessageCache) {
                sharedMessageCache.clear()
            }
        }

        /**
         * Factory resolving `R.string.firestore_database_id` at the DI boundary so
         * [ChatViewModel] always connects to the provisioned enterprise Firestore database.
         */
        fun provideFactory(
            currentUserId: String,
            initialChatId: String? = null,
            privacySettingsFlow: StateFlow<PrivacySettings> = MutableStateFlow(PrivacySettings(e2eeEnabled = true)),
            spamGuardStateFlow: StateFlow<SpamGuardState> = MutableStateFlow(SpamGuardState()),
            blockedUserIdsFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
            blockedEitherWayUserIdsFlow: StateFlow<Set<String>> = blockedUserIdsFlow,
            localE2eeMaterialFlow: StateFlow<LocalE2eeKeyMaterial?> = MutableStateFlow(null),
            e2eeMaterialsByFpFlow: StateFlow<Map<String, LocalE2eeKeyMaterial>> = MutableStateFlow(emptyMap()),
            keyBundlesFlow: StateFlow<Map<String, UserKeyBundle>> = MutableStateFlow(emptyMap()),
            senderDisplayNameProvider: () -> String = { "User" },
            ensureE2eeKeysReady: suspend () -> LocalE2eeKeyMaterial? = { localE2eeMaterialFlow.value },
            resolvePeerKeyBundle: suspend (String) -> UserKeyBundle? = { uid -> keyBundlesFlow.value[uid] },
            onSaveSpamGuardState: (SpamGuardState) -> Unit = {}
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ChatViewModel(
                    dataSource = ChatRepository(db),
                    currentUserId = currentUserId,
                    initialChatId = initialChatId,
                    privacySettingsFlow = privacySettingsFlow,
                    spamGuardStateFlow = spamGuardStateFlow,
                    blockedUserIdsFlow = blockedUserIdsFlow,
                    blockedEitherWayUserIdsFlow = blockedEitherWayUserIdsFlow,
                    localE2eeMaterialFlow = localE2eeMaterialFlow,
                    e2eeMaterialsByFpFlow = e2eeMaterialsByFpFlow,
                    keyBundlesFlow = keyBundlesFlow,
                    senderDisplayNameProvider = senderDisplayNameProvider,
                    ensureE2eeKeysReady = ensureE2eeKeysReady,
                    resolvePeerKeyBundle = resolvePeerKeyBundle,
                    onSaveSpamGuardState = onSaveSpamGuardState,
                    pushDispatcher = FcmTokenRepository(app),
                    serverMessageRepository = ServerMessageRepository()
                )
            }
        }
    }
}
