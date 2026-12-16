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
import com.example.data.repository.ServerMessageRepository
import com.example.notifications.FcmTokenRepository
import com.example.notifications.NoOpPushNotificationDispatcher
import com.example.notifications.PushNotificationDispatcher
import com.example.security.E2eeCryptoManager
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
    private val privacySettingsFlow: StateFlow<PrivacySettings> = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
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

                combine(
                    recentFlow,
                    olderFlow,
                    pendingFlow,
                    keysFlow,
                    _serverDecryptRevision
                ) { recentMessages, olderMessages, pendingForChat, (localMaterial, materialsByFp, bundles), _ ->
                    val mergedRaw = if (olderMessages.isEmpty()) {
                        recentMessages
                    } else {
                        val byId = LinkedHashMap<String, ChatMessage>(olderMessages.size + recentMessages.size)
                        olderMessages.forEach { byId[it.id] = it }
                        recentMessages.forEach { byId[it.id] = it }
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

                    val liveRemote = mergedRaw.filterNot { it.isExpired(now) }
                    val pendingServerMsgs = if (serverMessageRepository?.isConfigured() == true) {
                        liveRemote.filter {
                            !it.deleted &&
                                it.isServerManagedEncrypted &&
                                !messageSecurityBridge.hasCachedServerMessage(it) &&
                                inFlightServerDecryptIds.add(it.id)
                        }
                    } else {
                        emptyList()
                    }
                    if (pendingServerMsgs.isNotEmpty()) {
                        val repo = serverMessageRepository!!
                        viewModelScope.launch {
                            try {
                                val res = repo.decryptBatch(
                                    chatId = id,
                                    messageIds = pendingServerMsgs.map { it.id },
                                    includeMedia = true
                                )
                                res.onSuccess { items ->
                                    var updated = false
                                    pendingServerMsgs.forEach { msg ->
                                        val dec = items[msg.id]
                                        if (dec != null && dec.ok) {
                                            messageSecurityBridge.cacheServerDecryptedMessage(
                                                message = msg,
                                                text = dec.text,
                                                mediaData = dec.mediaData.orEmpty(),
                                                replyToPreview = dec.replyToPreview
                                            )
                                            updated = true
                                        }
                                    }
                                    if (updated) {
                                        _serverDecryptRevision.update { it + 1 }
                                    }
                                }
                            } finally {
                                pendingServerMsgs.forEach { inFlightServerDecryptIds.remove(it.id) }
                            }
                        }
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
                        if (!cachedForChat.isNullOrEmpty()) {
                            emit(UiState.Success(cachedForChat))
                        }
                    }
                    .catch { error ->
                        _isSyncing.value = false
                        val fsErr = unwrapFirestoreException(error)
                        if (fsErr == null && error is CancellationException) throw error
                        val root = fsErr ?: error
                        Log.w(TAG, "Error observing messages for $id", root)
                        val fallback = latestCachedByChat[id] ?: cachedForChat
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
                sharedCachedMessages("$currentUserId|$id")?.let { UiState.Success(it) }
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
                if (olderBatch.size < ChatMessageDataSource.DEFAULT_PAGE_SIZE) {
                    exhaustedChats.add(id)
                    _hasMoreMessages.value = false
                }
                if (olderBatch.isNotEmpty()) {
                    _olderMessages.update { map ->
                        val existing = map[id].orEmpty()
                        val merged = LinkedHashMap<String, ChatMessage>(olderBatch.size + existing.size)
                        olderBatch.forEach { merged[it.id] = it }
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
        _forwardingMessage.value = null
        if (!current.isNullOrBlank()) {
            stopTyping(current)
        }
    }

    /**
     * Closes the active conversation, detaching Firestore listeners and clearing typing state.
     */
    fun clearChat() {
        val current = _chatId.value
        _chatId.value = null
        _replyingTo.value = null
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
        _replyingTo.value = message
    }

    fun setForwardingMessage(message: ChatMessage?) {
        _forwardingMessage.value = message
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
        waveform: List<Int>? = null
    ) {
        if (isDirectPeerBlocked(chat)) {
            emitSnackbar("You blocked this user. Unblock to share media.")
            return
        }
        val cleanCaption = caption.trim()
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
     * Uploads a gallery/camera/AI bitmap to Firebase Cloud Storage with real-time progress
     * and persists the resulting download URL in the Firestore chat message document.
     */
    fun sendBitmap(chat: ChatRoom, bitmap: Bitmap, caption: String, isAiImage: Boolean) {
        if (isDirectPeerBlocked(chat)) {
            emitSnackbar("You blocked this user. Unblock to share photos.")
            return
        }
        val cleanCaption = caption.trim()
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
                    mediaData = previewThumbBase64,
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
                    expiresAtEpochMs = expiresAtEpochMs
                )
                addPendingMessage(chat.id, optimistic)

                val uploadResult = mediaStorage.uploadChatImage(
                    chatId = chat.id,
                    messageId = messageId,
                    imageBytes = jpegBytes,
                    mimeType = "image/jpeg",
                    onProgress = { fraction ->
                        _uploadProgress.update { it + (messageId to fraction) }
                    }
                )

                val uploaded = uploadResult.getOrElse { error ->
                    removePendingMessage(chat.id, messageId)
                    clearUploadProgress(messageId)
                    emitError(error.localizedMessage ?: "Failed to upload image to Firebase Storage")
                    if (hadActiveTyping) {
                        typingWriteMutex.withLock { dataSource.setTyping(chat.id, false) }
                    }
                    return@launch
                }

                clearUploadProgress(messageId)
                val sent = dispatchMessage(
                    chat = chat,
                    type = type,
                    plainText = cleanCaption,
                    mediaData = null,
                    mediaUrl = uploaded.downloadUrl,
                    mediaStoragePath = uploaded.storagePath,
                    mediaFileName = "${messageId}.jpg",
                    mediaMimeType = uploaded.mimeType,
                    mediaSizeBytes = uploaded.sizeBytes,
                    durationMs = null,
                    waveform = null,
                    replyTo = reply,
                    forwardedFrom = null,
                    messageIdOverride = messageId,
                    alreadyAddedOptimistic = true
                )
                if (!sent) {
                    mediaStorage.deleteMediaByPath(uploaded.storagePath)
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

                val uploadResult = mediaStorage.uploadChatImage(
                    chatId = chat.id,
                    messageId = messageId,
                    imageBytes = bytes,
                    mimeType = sticker.mimeType,
                    onProgress = { fraction ->
                        _uploadProgress.update { it + (messageId to fraction) }
                    }
                )
                val uploaded = uploadResult.getOrElse { error ->
                    removePendingMessage(chat.id, messageId)
                    clearUploadProgress(messageId)
                    emitError(error.localizedMessage ?: "Failed to upload sticker")
                    if (hadActiveTyping) {
                        typingWriteMutex.withLock { dataSource.setTyping(chat.id, false) }
                    }
                    return@launch
                }

                clearUploadProgress(messageId)
                val sent = dispatchMessage(
                    chat = chat,
                    type = MessageType.IMAGE,
                    plainText = sticker.label,
                    mediaData = null,
                    mediaUrl = uploaded.downloadUrl,
                    mediaStoragePath = uploaded.storagePath,
                    mediaFileName = fileName,
                    mediaMimeType = uploaded.mimeType,
                    mediaSizeBytes = uploaded.sizeBytes,
                    durationMs = null,
                    waveform = null,
                    replyTo = reply,
                    forwardedFrom = null,
                    messageIdOverride = messageId,
                    alreadyAddedOptimistic = true
                )
                if (!sent) {
                    mediaStorage.deleteMediaByPath(uploaded.storagePath)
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

    fun forwardMessageTo(targetChat: ChatRoom) {
        val msg = _forwardingMessage.value ?: return
        _forwardingMessage.value = null
        if (msg.decryptionError.isNotBlank()) {
            emitSnackbar("Cannot forward a message that could not be decrypted")
            return
        }
        if (isDirectPeerBlocked(targetChat)) {
            emitSnackbar("Cannot forward to a blocked user")
            return
        }
        viewModelScope.launch {
            val sent = dispatchMessage(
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
            if (sent) {
                emitSnackbar("Forwarded to ${targetChat.displayTitleFor(currentUserId)}")
            }
        }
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
        activeChatRoom: ChatRoom? = null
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

    fun deleteMessage(chatId: String, messageId: String) {
        val storagePath = (messagesState.value as? UiState.Success)?.data
            ?.firstOrNull { it.id == messageId }
            ?.mediaStoragePath
            .orEmpty()
        viewModelScope.launch {
            dataSource.deleteMessage(chatId, messageId)
                .onSuccess {
                    if (storagePath.isNotBlank()) {
                        mediaStorage.deleteMediaByPath(storagePath)
                    }
                }
                .onFailure { e ->
                    emitError(e.localizedMessage ?: "Failed to delete message")
                }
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
        expiresAtEpochMs: Long
    ): ChatMessage {
        val replyPreview = buildReplyPreview(replyTo)
        return ChatMessage(
            id = messageId,
            chatId = chat.id,
            senderId = currentUserId,
            senderName = senderName,
            memberUids = chat.memberUids.distinct().take(20),
            type = type.wireValue,
            text = plainText,
            mediaData = mediaData.orEmpty(),
            mediaUrl = mediaUrl.orEmpty(),
            mediaStoragePath = mediaStoragePath.orEmpty(),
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
            createdAt = null
        )
    }

    private fun buildReplyPreview(replyTo: ChatMessage?): String = replyTo?.let { r ->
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
        alreadyAddedOptimistic: Boolean = false
    ): Boolean {
        val messageId = messageIdOverride?.takeIf { it.isNotBlank() }
            ?: "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val expiresAtEpochMs = if (chat.disappearingDurationSeconds > 0L) {
            clockMillis() + (chat.disappearingDurationSeconds * 1000L)
        } else {
            0L
        }
        val senderName = senderDisplayNameProvider().trim().ifBlank { "User" }
        val useServerManaged = serverMessageRepository?.isConfigured() == true
        val useE2ee = !useServerManaged && privacySettingsFlow.value.e2eeEnabled
        val replyPreview = buildReplyPreview(replyTo)

        if (!alreadyAddedOptimistic) {
            val optimisticMessage = buildOptimisticMessage(
                messageId = messageId,
                chat = chat,
                senderName = senderName,
                type = type,
                plainText = plainText,
                mediaData = mediaData,
                mediaUrl = mediaUrl,
                mediaStoragePath = mediaStoragePath,
                mediaFileName = mediaFileName,
                mediaMimeType = mediaMimeType,
                mediaSizeBytes = mediaSizeBytes,
                durationMs = durationMs,
                waveform = waveform,
                replyTo = replyTo,
                forwardedFrom = forwardedFrom,
                useE2ee = useE2ee || useServerManaged,
                expiresAtEpochMs = expiresAtEpochMs
            )
            addPendingMessage(chat.id, optimisticMessage)
        }
        _isSending.value = true

        return try {
            val result = if (useServerManaged) {
                messageSecurityBridge.cacheSentMessage(
                    messageId = messageId,
                    text = plainText,
                    mediaData = if (!mediaUrl.isNullOrBlank()) "" else mediaData.orEmpty(),
                    replyToPreview = replyPreview
                )
                serverMessageRepository!!.sendEncryptedMessage(
                    SendServerEncryptedMessageRequestDto(
                        chatId = chat.id,
                        messageId = messageId,
                        senderName = senderName,
                        type = type.wireValue,
                        text = plainText,
                        mediaData = if (!mediaUrl.isNullOrBlank()) null else mediaData?.takeIf { it.isNotBlank() },
                        mediaUrl = mediaUrl,
                        mediaStoragePath = mediaStoragePath,
                        mediaFileName = mediaFileName,
                        mediaMimeType = mediaMimeType,
                        mediaSizeBytes = mediaSizeBytes,
                        durationMs = durationMs,
                        waveform = waveform,
                        replyToMessageId = replyTo?.id?.takeIf { it.isNotBlank() },
                        replyToSenderName = replyTo?.senderName?.takeIf { it.isNotBlank() },
                        replyToPreview = replyPreview.takeIf { it.isNotBlank() },
                        forwardedFrom = forwardedFrom,
                        expiresAtEpochMs = expiresAtEpochMs
                    )
                )
            } else if (useE2ee) {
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
                    plaintextText = plainText,
                    mediaData = if (!mediaUrl.isNullOrBlank()) "" else mediaData.orEmpty(),
                    recipientBundles = resolvedBundles,
                    replyToPreview = replyPreview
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

                messageSecurityBridge.cacheSentMessage(
                    messageId = messageId,
                    text = plainText,
                    mediaData = if (!mediaUrl.isNullOrBlank()) "" else mediaData.orEmpty(),
                    replyToPreview = replyPreview
                )

                dataSource.sendMessage(
                    chatId = chat.id,
                    memberUids = chat.memberUids,
                    senderName = senderName,
                    type = type,
                    text = "",
                    mediaData = null,
                    mediaUrl = mediaUrl,
                    mediaStoragePath = mediaStoragePath,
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
                    chatPreviewOverride = when (type) {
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
                    }
                )
            } else {
                dataSource.sendMessage(
                    chatId = chat.id,
                    memberUids = chat.memberUids,
                    senderName = senderName,
                    type = type,
                    text = plainText,
                    mediaData = mediaData,
                    mediaUrl = mediaUrl,
                    mediaStoragePath = mediaStoragePath,
                    mediaFileName = mediaFileName,
                    mediaMimeType = mediaMimeType,
                    mediaSizeBytes = mediaSizeBytes,
                    durationMs = durationMs,
                    waveform = waveform,
                    replyTo = replyTo,
                    forwardedFrom = forwardedFrom,
                    messageIdOverride = messageId,
                    expiresAtEpochMs = expiresAtEpochMs
                )
            }

            result.onSuccess { persistedId ->
                _events.tryEmit(ChatEvent.MessageSent(chat.id, persistedId))
                val sentAtMs = clockMillis()
                viewModelScope.launch {
                    pushDispatcher.notifyMessageSent(
                        chatId = chat.id,
                        messageId = persistedId,
                        preview = plainText,
                        messageType = type,
                        isEncrypted = useE2ee || useServerManaged,
                        sentAtEpochMs = sentAtMs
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
            privacySettingsFlow: StateFlow<PrivacySettings> = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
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
