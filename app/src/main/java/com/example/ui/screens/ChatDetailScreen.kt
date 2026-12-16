package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.EmojiStickerStore
import com.example.data.model.StickerItem
import com.example.ui.components.EmojiStickerPicker
import com.example.ui.components.PickerTab
import com.example.ui.components.StickerMessageBubble
import java.text.BreakIterator
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MessageType
import com.example.data.model.PublicProfile
import com.example.data.model.ReadReceiptStatus
import com.example.data.model.ReportCategory
import com.example.security.PresenceFormatter
import com.example.security.PrivacyVisibilityResolver
import com.example.security.SpamProtectionEngine
import com.example.ui.components.BlockUserConfirmDialog
import com.example.ui.components.ChatCategoryBadge
import com.example.ui.components.ChatDatePill
import com.example.ui.components.ChatPickerBottomSheet
import com.example.ui.components.ChatThemeBottomSheet
import com.example.ui.components.ChatThemedBackground
import com.example.ui.components.DisappearingTimerDialog
import com.example.ui.components.DocumentAttachmentContent
import com.example.ui.components.FullScreenImageDialog
import com.example.ui.components.MessageReadInfoBottomSheet
import com.example.ui.components.ReportDialog
import com.example.ui.components.SafetyNumberDialog
import com.example.ui.components.TypingDots
import com.example.ui.components.TypingIndicatorBubble
import com.example.ui.components.UnreadMessagesPill
import com.example.ui.components.UserAvatar
import com.example.ui.components.VideoAttachmentContent
import com.example.ui.components.VoiceNoteContent
import com.example.ui.components.WHATSAPP_BUBBLE_TAIL_WIDTH
import com.example.ui.components.WhatsAppComposerBar
import com.example.ui.components.WhatsAppQuotedReplyBox
import com.example.ui.components.buildFormattedChatText
import com.example.ui.components.chatDateKey
import com.example.ui.components.formatChatDateDivider
import com.example.ui.components.isPurePhoneNumberMessage
import com.example.ui.components.whatsAppBubbleShape
import com.example.ui.theme.ChatAccentGreen
import com.example.ui.theme.ChatAccentOption
import com.example.ui.theme.ChatBackgroundOption
import com.example.ui.theme.ChatCategoryTag
import com.example.ui.theme.ChatE2eeCream
import com.example.ui.theme.ChatHeaderHairline
import com.example.ui.theme.ChatIncomingWhite
import com.example.ui.theme.ChatInkDark
import com.example.ui.theme.ChatMutedMeta
import com.example.ui.theme.ChatMutedSecondary
import com.example.ui.theme.ChatOutgoingMint
import com.example.ui.theme.ChatReadTickBlue
import com.example.ui.theme.ChatReplyBarDark
import com.example.ui.theme.ChatThemePreference
import com.example.ui.theme.ChatWallpaperBeige
import com.example.ui.theme.OnlineGreen
import com.example.ui.viewmodel.UiState
import com.example.util.MediaUtils
import com.example.util.VoicePlayerManager
import com.example.util.VoiceRecorderManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

private fun deleteLastGraphemeCluster(text: String): String {
    if (text.isEmpty()) return text
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(text)
    val end = iterator.last()
    val start = iterator.previous()
    return if (start != BreakIterator.DONE && end != BreakIterator.DONE && start >= 0) {
        text.substring(0, start)
    } else {
        text.dropLast(1)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatDetailScreen(
    chatId: String,
    currentUserId: String,
    chat: ChatRoom?,
    allChats: List<ChatRoom>,
    messagesState: UiState<List<ChatMessage>>,
    usersMap: Map<String, PublicProfile>,
    replyingTo: ChatMessage?,
    forwardingMessage: ChatMessage?,
    isDarkTheme: Boolean = true,
    chatTheme: ChatThemePreference = ChatThemePreference.Default,
    blockedUserIds: Set<String> = emptySet(),
    blockedEitherWayUserIds: Set<String> = blockedUserIds,
    isChatLocked: Boolean = false,
    e2eeEnabled: Boolean = true,
    peerHasKeyBundle: Boolean = false,
    safetyNumber: String = "",
    myKeyFingerprint: String = "",
    myKeyVersion: Int = 1,
    uploadProgress: Map<String, Float> = emptyMap(),
    isSyncing: Boolean = false,
    hasMoreMessages: Boolean = false,
    isLoadingOlder: Boolean = false,
    onLoadOlderMessages: () -> Unit = {},
    onBack: () -> Unit,
    onSendText: (ChatRoom, String) -> Unit,
    onSendMedia: (
        chat: ChatRoom,
        type: MessageType,
        caption: String,
        mediaData: String?,
        fileName: String?,
        mimeType: String?,
        sizeBytes: Long?,
        durationMs: Long?,
        waveform: List<Int>?
    ) -> Unit,
    onSendBitmap: (ChatRoom, Bitmap, String, Boolean) -> Unit,
    onSendSticker: (ChatRoom, StickerItem) -> Unit = { _, _ -> },
    onComposerTextChanged: (String, String) -> Unit,
    onStopTyping: (String) -> Unit,
    onMarkMessagesDelivered: (String, List<ChatMessage>, ChatRoom?) -> Unit = { _, _, _ -> },
    onMarkMessagesRead: (String, List<ChatMessage>, ChatRoom?) -> Unit,
    onSetReply: (ChatMessage?) -> Unit,
    onSetForward: (ChatMessage?) -> Unit,
    onConfirmForward: (ChatRoom) -> Unit,
    onToggleReaction: (String, ChatMessage, String) -> Unit,
    onDeleteMessage: (String, String) -> Unit,
    onTogglePin: (ChatRoom) -> Unit,
    onToggleArchive: (ChatRoom) -> Unit,
    onToggleLockChat: (ChatRoom) -> Unit = {},
    onSetDisappearingTimer: (ChatRoom, Long) -> Unit = { _, _ -> },
    onBlockUser: (PublicProfile) -> Unit = {},
    onUnblockUser: (String, String) -> Unit = { _, _ -> },
    onSubmitReport: (
        reportedUserId: String,
        reportedUserName: String,
        category: ReportCategory,
        description: String,
        chatId: String,
        messageId: String,
        messagePreview: String,
        onSubmitted: (String) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onRotateE2eeKeys: () -> Unit = {},
    onDeleteChat: (ChatRoom) -> Unit,
    onUpdateChatTheme: (ChatThemePreference?) -> Unit = {},
    onStartVoiceCall: (ChatRoom, PublicProfile) -> Unit = { _, _ -> },
    onStartVideoCall: (ChatRoom, PublicProfile) -> Unit = { _, _ -> },
    onOpenAiStudioWithBitmap: (Bitmap?, String) -> Unit,
    onNotify: (String) -> Unit
) {
    var showEmojiBar by remember { mutableStateOf(false) }
    BackHandler {
        if (showEmojiBar) {
            showEmojiBar = false
        } else {
            onBack()
        }
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val composerFocusRequester = remember { FocusRequester() }
    val emojiStickerStore = remember(context) { EmojiStickerStore(context.applicationContext) }
    val emojiStickerPrefs by emojiStickerStore.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    val useClassicLightChat = chatTheme.accent == ChatAccentOption.DEFAULT
    val useClassicWallpaper = chatTheme.background == ChatBackgroundOption.DEFAULT

    val effectiveAccent = if (useClassicLightChat) {
        ChatAccentGreen
    } else {
        chatTheme.accent.accentColor(isDarkTheme)
    }
    val effectiveOnAccent = if (useClassicLightChat) {
        ChatInkDark
    } else {
        chatTheme.accent.onAccentColor(isDarkTheme)
    }

    val outgoingBubbleColor = if (useClassicLightChat) ChatOutgoingMint else effectiveAccent
    val outgoingTextColor = if (useClassicLightChat) ChatInkDark else effectiveOnAccent
    val incomingBubbleColor = if (useClassicLightChat) ChatIncomingWhite else MaterialTheme.colorScheme.surfaceVariant
    val incomingTextColor = if (useClassicLightChat) ChatInkDark else MaterialTheme.colorScheme.onSurface
    val composerActionBg = if (useClassicLightChat) ChatInkDark else effectiveAccent
    val composerActionIcon = if (useClassicLightChat) Color.White else effectiveOnAccent

    var inputText by remember { mutableStateOf("") }
    var pickerTab by remember { mutableStateOf(PickerTab.EMOJI) }
    var pendingCustomStickerPackId by remember { mutableStateOf<String?>(null) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showHeaderMenu by remember { mutableStateOf(false) }
    var showCallMenu by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var inspectReadInfoMessageId by remember { mutableStateOf<String?>(null) }
    var showSafetyNumberDialog by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showBlockConfirmDialog by remember { mutableStateOf(false) }
    var reportTarget by remember { mutableStateOf<Triple<String, String, ReportCategory>?>(null) }
    var reportMessageContext by remember { mutableStateOf<ChatMessage?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    val latestChatId by rememberUpdatedState(chat?.id ?: chatId)
    val latestOnStopTyping by rememberUpdatedState(onStopTyping)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE -> {
                    isResumed = false
                    latestChatId.takeIf { it.isNotBlank() }?.let(latestOnStopTyping)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Pre-send Image Preview state
    var pendingPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingCaption by remember { mutableStateOf("") }

    // Full-screen viewer state
    var viewerBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var viewerImageUrl by remember { mutableStateOf<String?>(null) }
    var viewerCaption by remember { mutableStateOf("") }
    var viewerIsAi by remember { mutableStateOf(false) }

    // Voice recording & playback
    val voiceRecorder = remember(context) { VoiceRecorderManager(context) }
    val voicePlayer = remember(context) { VoicePlayerManager(context) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingDurationMs by remember { mutableLongStateOf(0L) }
    val recordedWaveform = remember { mutableStateListOf<Int>() }

    var playingMessageId by remember { mutableStateOf<String?>(null) }
    var playingProgress by remember { mutableFloatStateOf(0f) }
    var isAudioPlaying by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.stopAndDiscard()
            voicePlayer.stop()
        }
    }

    DisposableEffect(chat?.id) {
        val currentChatId = chat?.id
        onDispose {
            if (!currentChatId.isNullOrBlank()) {
                onStopTyping(currentChatId)
            }
        }
    }

    // Recording amplitude & timer loop
    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingDurationMs = 0L
            recordedWaveform.clear()
            while (isRecording) {
                delay(200L)
                recordingDurationMs += 200L
                val amp = voiceRecorder.sampleNormalizedAmplitude()
                if (recordedWaveform.size < 32) {
                    recordedWaveform.add(amp)
                } else {
                    recordedWaveform.removeAt(0)
                    recordedWaveform.add(amp)
                }
            }
        }
    }

    // Playback progress updater
    LaunchedEffect(playingMessageId, isAudioPlaying) {
        while (playingMessageId != null && isAudioPlaying) {
            delay(150L)
            val id = playingMessageId ?: break
            val (prog, stillPlaying) = voicePlayer.currentProgress(id)
            playingProgress = prog
            isAudioPlaying = stillPlaying
            if (!stillPlaying && prog == 0f) {
                playingMessageId = null
            }
        }
    }

    var typingClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val hasRemoteTypingFlag = chat?.typingUids?.any { it != currentUserId } == true
    LaunchedEffect(hasRemoteTypingFlag, chat?.typingUids, chat?.typingTimestamps) {
        typingClockMs = System.currentTimeMillis()
        if (hasRemoteTypingFlag) {
            while (true) {
                delay(1000L)
                typingClockMs = System.currentTimeMillis()
            }
        }
    }

    var presenceClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Auto-scroll when new messages arrive and snapshot initial unread incoming messages for the divider pill
    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    val latestOutgoingMessageId = remember(messages, currentUserId) {
        messages.lastOrNull { it.senderId == currentUserId && !it.deleted }?.id
    }
    var initialUnreadFirstId by remember(chatId) { mutableStateOf<String?>(null) }
    var initialUnreadCount by remember(chatId) { mutableIntStateOf(0) }
    var unreadSnapshotCaptured by remember(chatId) { mutableStateOf(false) }
    LaunchedEffect(chatId, messages) {
        if (!unreadSnapshotCaptured && messages.isNotEmpty()) {
            val unreadIncoming = messages.filter {
                it.senderId != currentUserId &&
                    !it.deleted &&
                    it.messageType != MessageType.SYSTEM &&
                    !it.readByUids.contains(currentUserId)
            }
            if (unreadIncoming.isNotEmpty()) {
                initialUnreadFirstId = unreadIncoming.first().id
                initialUnreadCount = unreadIncoming.size
            }
            unreadSnapshotCaptured = true
        }
    }
    var hasInitialScrolled by remember(chatId) { mutableStateOf(false) }
    var lastNewestMessageId by remember(chatId) { mutableStateOf<String?>(null) }
    var prevFirstMessageId by remember(chatId) { mutableStateOf<String?>(null) }
    var prevMessageCount by remember(chatId) { mutableIntStateOf(0) }

    val newestMessage = messages.lastOrNull()
    val firstMessage = messages.firstOrNull()
    val hasSecurityHeader = chat != null && (e2eeEnabled || chat.disappearingDurationSeconds > 0L || chat.isArchivedBy(currentUserId))
    val headerItemOffset = (if (isLoadingOlder) 1 else 0) + (if (hasSecurityHeader) 1 else 0)

    LaunchedEffect(chatId, messages.size, firstMessage?.id, newestMessage?.id) {
        if (messages.isEmpty()) {
            prevFirstMessageId = null
            prevMessageCount = 0
            lastNewestMessageId = null
            return@LaunchedEffect
        }

        val currentNewestId = newestMessage?.id
        val currentFirstId = firstMessage?.id
        val layoutInfo = listState.layoutInfo
        val totalItems = layoutInfo.totalItemsCount

        when {
            !hasInitialScrolled -> {
                val targetIdx = if (totalItems > 0) totalItems - 1 else (messages.lastIndex + headerItemOffset)
                listState.scrollToItem(targetIdx.coerceAtLeast(0))
                hasInitialScrolled = true
            }
            prevFirstMessageId != null &&
                currentFirstId != prevFirstMessageId &&
                currentNewestId == lastNewestMessageId &&
                messages.size > prevMessageCount -> {
                val addedCount = messages.size - prevMessageCount
                val newFirstIdx = (listState.firstVisibleItemIndex + addedCount).coerceAtLeast(0)
                listState.scrollToItem(newFirstIdx, listState.firstVisibleItemScrollOffset)
            }
            currentNewestId != lastNewestMessageId -> {
                val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                val isNearBottom = totalItems == 0 || lastVisibleIndex >= totalItems - 3
                val isOwnMessage = newestMessage?.senderId == currentUserId
                if (isOwnMessage || isNearBottom) {
                    val targetIdx = if (totalItems > 0) totalItems - 1 else (messages.lastIndex + headerItemOffset)
                    listState.animateScrollToItem(targetIdx.coerceAtLeast(0))
                }
            }
        }

        prevFirstMessageId = currentFirstId
        prevMessageCount = messages.size
        lastNewestMessageId = currentNewestId
    }

    LaunchedEffect(chatId, hasMoreMessages, isLoadingOlder, messages.isNotEmpty()) {
        if (!hasMoreMessages || isLoadingOlder || messages.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .filter { it <= headerItemOffset + 2 }
            .collect { onLoadOlderMessages() }
    }

    LaunchedEffect(chatId, messages, chat?.deliveredByUids) {
        onMarkMessagesDelivered(chatId, messages, chat)
    }
    LaunchedEffect(chatId, messages, chat?.readByUids, isResumed) {
        if (isResumed) {
            onMarkMessagesRead(chatId, messages, chat)
        }
    }

    // Pickers & Permissions
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = MediaUtils.uriToBitmap(context, uri)
                if (bmp != null) {
                    pendingPreviewBitmap = bmp
                    pendingCaption = ""
                } else {
                    onNotify("Could not read selected image")
                }
            }
        }
    }

    var cameraTempUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = cameraTempUri
        if (success && uri != null) {
            scope.launch {
                val bmp = MediaUtils.uriToBitmap(context, uri)
                if (bmp != null) {
                    pendingPreviewBitmap = bmp
                    pendingCaption = ""
                }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = MediaUtils.createCameraPhotoUri(context)
            cameraTempUri = uri
            cameraLauncher.launch(uri)
        } else {
            onNotify("Camera permission is needed to take photos")
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val room = chat ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val payload = MediaUtils.readVideoPayload(context, uri)
                onSendMedia(
                    room,
                    MessageType.VIDEO,
                    payload.fileName,
                    payload.thumbnailBase64,
                    payload.fileName,
                    payload.mimeType,
                    payload.sizeBytes,
                    payload.durationMs,
                    null
                )
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val room = chat ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                val doc = MediaUtils.readDocumentPayload(context, uri)
                if (doc.base64Data == null) {
                    onNotify("Shared document info (files > 240 KB sync metadata only)")
                }
                onSendMedia(
                    room,
                    MessageType.DOCUMENT,
                    doc.fileName,
                    doc.base64Data,
                    doc.fileName,
                    doc.mimeType,
                    doc.sizeBytes,
                    null,
                    null
                )
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceRecorder.startRecording()
                .onSuccess { isRecording = true }
                .onFailure { onNotify(it.localizedMessage ?: "Microphone unavailable") }
        } else {
            onNotify("Microphone permission is required to record voice notes")
        }
    }

    val customStickerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val selectedUri = uri ?: return@rememberLauncherForActivityResult
        val targetPack = pendingCustomStickerPackId
        pendingCustomStickerPackId = null
        scope.launch {
            emojiStickerStore.importCustomSticker(
                uri = selectedUri,
                targetPackId = targetPack,
                label = "Custom Sticker"
            ).onSuccess {
                pickerTab = PickerTab.STICKERS
                showEmojiBar = true
                onNotify("Sticker added to your pack")
            }.onFailure { err ->
                onNotify(err.localizedMessage ?: "Could not import sticker image")
            }
        }
    }

    val roomTitle = chat?.displayTitleFor(currentUserId) ?: "Conversation"
    val otherUid = chat?.otherMemberUid(currentUserId)
    val otherProfile = otherUid?.let { usersMap[it] }
    val isPeerBlocked = otherUid != null && otherUid != currentUserId && blockedUserIds.contains(otherUid)
    val isBlockedEitherWay = otherUid != null && otherUid != currentUserId && (
        blockedUserIds.contains(otherUid) || blockedEitherWayUserIds.contains(otherUid)
        )
    val isContact = remember(otherUid, currentUserId, allChats) {
        if (otherUid == null) false
        else PrivacyVisibilityResolver.isContactOfViewer(currentUserId, otherUid, allChats)
    }
    LaunchedEffect(otherProfile, otherProfile?.lastHeartbeatAt, otherProfile?.activeSessions, otherProfile?.isOnline) {
        val now = System.currentTimeMillis()
        presenceClockMs = now
        if (PrivacyVisibilityResolver.isSessionActive(otherProfile, now)) {
            while (true) {
                delay(5000L)
                presenceClockMs = System.currentTimeMillis()
            }
        }
    }
    val peerVisibleOnline = remember(otherProfile, currentUserId, isBlockedEitherWay, isContact, presenceClockMs) {
        PrivacyVisibilityResolver.isEffectivelyOnline(
            target = otherProfile,
            viewerUid = currentUserId,
            isBlockedEitherWay = isBlockedEitherWay,
            isContact = isContact,
            nowMillis = presenceClockMs
        )
    }

    val excludedTypingUids = remember(blockedUserIds, blockedEitherWayUserIds) {
        blockedUserIds + blockedEitherWayUserIds
    }
    val activeTyperUids = remember(chat, currentUserId, typingClockMs, excludedTypingUids) {
        chat?.activeTypingUids(currentUserId, typingClockMs, excludedUids = excludedTypingUids).orEmpty()
    }
    val typingSummary = remember(chat, usersMap, currentUserId, typingClockMs, excludedTypingUids) {
        chat?.typingSummaryLabel(currentUserId, usersMap, typingClockMs, excludedUids = excludedTypingUids).orEmpty()
    }
    val activeTyperPairs = remember(activeTyperUids, chat, usersMap) {
        activeTyperUids.map { uid ->
            val profile = usersMap[uid]
            val name = profile?.displayName?.takeIf { it.isNotBlank() }
                ?: chat?.memberNames?.get(uid)?.takeIf { it.isNotBlank() }
                ?: "Someone"
            name to profile
        }
    }
    val othersTyping = activeTyperUids.isNotEmpty() && !isBlockedEitherWay

    LaunchedEffect(othersTyping, activeTyperUids.size) {
        if (othersTyping) {
            val totalItems = listState.layoutInfo.totalItemsCount
            if (totalItems > 0) {
                listState.animateScrollToItem(totalItems - 1)
            }
        }
    }

    val statusSubtitle = remember(chat, otherUid, otherProfile, isPeerBlocked, isBlockedEitherWay, isContact, currentUserId, presenceClockMs) {
        when {
            chat?.isGroup == true -> "${chat.memberUids.size} members"
            isPeerBlocked -> "Blocked user"
            otherUid == null -> "Personal notes"
            isBlockedEitherWay -> "Direct message"
            else -> {
                val lastSeenMs = PrivacyVisibilityResolver.effectiveLastSeenMillis(otherProfile)
                val formattedLastSeen = lastSeenMs?.let {
                    PresenceFormatter.formatRelativeLastSeen(it, nowMillis = presenceClockMs)
                }.orEmpty()
                PrivacyVisibilityResolver.resolvePresenceSubtitle(
                    target = otherProfile,
                    viewerUid = currentUserId,
                    isBlockedEitherWay = isBlockedEitherWay,
                    isContact = isContact,
                    formattedLastSeen = formattedLastSeen,
                    nowMillis = presenceClockMs
                ).ifBlank { "Direct message" }
            }
        }
    }

    val currentUserDisplayName = remember(chat, usersMap, currentUserId) {
        usersMap[currentUserId]?.displayName?.takeIf { it.isNotBlank() }
            ?: chat?.memberNames?.get(currentUserId)?.takeIf { it.isNotBlank() }
            ?: ""
    }

    val headerBg = if (useClassicLightChat || useClassicWallpaper) ChatIncomingWhite else MaterialTheme.colorScheme.surface
    val headerContent = if (useClassicLightChat || useClassicWallpaper) ChatInkDark else MaterialTheme.colorScheme.onSurface
    val headerSecondary = if (useClassicLightChat || useClassicWallpaper) ChatMutedSecondary else MaterialTheme.colorScheme.onSurfaceVariant

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = if (useClassicWallpaper) ChatWallpaperBeige else MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = headerBg,
                        navigationIconContentColor = headerContent,
                        titleContentColor = headerContent,
                        actionIconContentColor = headerContent
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to chats",
                                tint = headerContent
                            )
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            UserAvatar(
                                name = roomTitle,
                                avatarData = otherProfile?.avatarData.orEmpty(),
                                photoUrl = otherProfile?.photoUrl.orEmpty(),
                                isOnline = peerVisibleOnline,
                                isGroup = chat?.isGroup ?: false,
                                size = 38.dp
                            )
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = roomTitle,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = headerContent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (chatTheme.tag != ChatCategoryTag.NONE) {
                                        ChatCategoryBadge(
                                            tag = chatTheme.tag,
                                            accentColor = effectiveAccent
                                        )
                                    }
                                }
                                AnimatedContent(
                                    targetState = othersTyping,
                                    transitionSpec = {
                                        fadeIn(animationSpec = tween(180)) togetherWith
                                            fadeOut(animationSpec = tween(140))
                                    },
                                    label = "chat_header_typing_status"
                                ) { isTypingNow ->
                                    if (isTypingNow) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier.testTag("top_bar_typing_status")
                                        ) {
                                            TypingDots(
                                                color = effectiveAccent,
                                                dotSize = 4.dp
                                            )
                                            Text(
                                                text = if (chat?.isGroup == true) "$typingSummary..." else "is typing...",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.5.sp),
                                                color = effectiveAccent,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier.testTag("chat_header_presence_status")
                                        ) {
                                            if (peerVisibleOnline && !isBlockedEitherWay && chat?.isGroup != true) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(OnlineGreen)
                                                        .testTag("chat_header_online_dot")
                                                )
                                            }
                                            Text(
                                                text = statusSubtitle,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.5.sp),
                                                fontWeight = if (peerVisibleOnline && !isBlockedEitherWay && chat?.isGroup != true) {
                                                    FontWeight.Medium
                                                } else {
                                                    FontWeight.Normal
                                                },
                                                color = when {
                                                    isPeerBlocked -> MaterialTheme.colorScheme.error
                                                    peerVisibleOnline && chat?.isGroup != true -> ChatAccentGreen
                                                    else -> headerSecondary
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    actions = {
                        if (chat != null) {
                            val callTargetProfile = remember(chat, otherUid, otherProfile, roomTitle, currentUserId, isPeerBlocked) {
                                if (!chat.isGroup && otherUid != null && otherUid != currentUserId && !isPeerBlocked) {
                                    otherProfile ?: PublicProfile(userId = otherUid, displayName = roomTitle)
                                } else {
                                    null
                                }
                            }
                            if (callTargetProfile != null) {
                                Box {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(24.dp))
                                            .clickable { showCallMenu = true }
                                            .padding(horizontal = 8.dp)
                                            .testTag("chat_call_menu_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Call,
                                            contentDescription = "Start call",
                                            tint = headerContent,
                                            modifier = Modifier.size(23.dp)
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDropDown,
                                            contentDescription = null,
                                            tint = headerContent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showCallMenu,
                                        onDismissRequest = { showCallMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Voice call") },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Outlined.Call,
                                                    contentDescription = "Start voice call"
                                                )
                                            },
                                            onClick = {
                                                showCallMenu = false
                                                onStartVoiceCall(chat, callTargetProfile)
                                            },
                                            modifier = Modifier.testTag("voice_call_button")
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Video call") },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.Videocam,
                                                    contentDescription = "Start video call"
                                                )
                                            },
                                            onClick = {
                                                showCallMenu = false
                                                onStartVideoCall(chat, callTargetProfile)
                                            },
                                            modifier = Modifier.testTag("video_call_button")
                                        )
                                    }
                                }
                            }
                            Box {
                                IconButton(
                                    onClick = { showHeaderMenu = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("chat_more_options_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.MoreVert,
                                        contentDescription = "Chat options",
                                        tint = headerContent
                                    )
                                }
                                DropdownMenu(
                                    expanded = showHeaderMenu,
                                    onDismissRequest = { showHeaderMenu = false }
                                ) {
                                    val pinned = chat.isPinnedBy(currentUserId)
                                    val archived = chat.isArchivedBy(currentUserId)
                                    DropdownMenuItem(
                                        text = { Text("Disappearing messages (${chat.disappearingOption.shortLabel})") },
                                        leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                                        onClick = {
                                            showHeaderMenu = false
                                            showDisappearingDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isChatLocked) "Unlock chat" else "Lock chat") },
                                        leadingIcon = {
                                            Icon(
                                                if (isChatLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            showHeaderMenu = false
                                            onToggleLockChat(chat)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Encryption & Safety Number") },
                                        leadingIcon = { Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null) },
                                        onClick = {
                                            showHeaderMenu = false
                                            showSafetyNumberDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Customize theme") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Palette,
                                                contentDescription = null,
                                                tint = effectiveAccent
                                            )
                                        },
                                        onClick = {
                                            showHeaderMenu = false
                                            showThemeSheet = true
                                        },
                                        modifier = Modifier.testTag("chat_theme_button")
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (pinned) "Unpin" else "Pin chat") },
                                        leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                                        onClick = {
                                            showHeaderMenu = false
                                            onTogglePin(chat)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (archived) "Unarchive" else "Archive") },
                                        leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null) },
                                        onClick = {
                                            showHeaderMenu = false
                                            onToggleArchive(chat)
                                        }
                                    )
                                    if (!chat.isGroup && otherUid != null && otherUid != currentUserId) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (isPeerBlocked) "Unblock user" else "Block user",
                                                    color = if (isPeerBlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.Block,
                                                    contentDescription = null,
                                                    tint = if (isPeerBlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                showHeaderMenu = false
                                                if (isPeerBlocked) {
                                                    onUnblockUser(otherUid, roomTitle)
                                                } else {
                                                    showBlockConfirmDialog = true
                                                }
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Report user") },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.Report,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                showHeaderMenu = false
                                                reportMessageContext = null
                                                reportTarget = Triple(otherUid, roomTitle, ReportCategory.HARASSMENT)
                                            }
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Delete chat") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            showHeaderMenu = false
                                            onDeleteChat(chat)
                                            onBack()
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = if (useClassicLightChat || useClassicWallpaper) {
                        ChatHeaderHairline
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ChatThemedBackground(
                theme = chatTheme,
                isDarkTheme = isDarkTheme,
                modifier = Modifier.fillMaxSize()
            )
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (messagesState) {
                        is UiState.Loading -> {
                            // Keep chat screen interactive and unblocked while initial cache/sync resolves.
                            Box(modifier = Modifier.fillMaxSize())
                        }
                        is UiState.Error -> {
                            Text(
                                text = messagesState.message,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(20.dp)
                            )
                        }
                        is UiState.Success -> {
                            if (messagesState.data.isEmpty() && !othersTyping) {
                                if (!isSyncing) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (useClassicLightChat) ChatIncomingWhite else MaterialTheme.colorScheme.surface,
                                        shadowElevation = 1.dp,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .padding(24.dp)
                                            .testTag("chat_empty_state")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "No messages yet",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (useClassicLightChat) ChatInkDark else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Send a message, voice note, or photo to start chatting.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (useClassicLightChat) ChatMutedSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(0.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    if (isLoadingOlder) {
                                        item(key = "loading_older_indicator", contentType = "loading_older") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = if (useClassicLightChat) ChatIncomingWhite else MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                                    shadowElevation = 1.dp,
                                                    modifier = Modifier.testTag("loading_older_messages_pill")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        CircularProgressIndicator(
                                                            color = effectiveAccent,
                                                            strokeWidth = 2.dp,
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                        Text(
                                                            text = "Loading earlier messages…",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (useClassicLightChat) ChatMutedSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (chat != null && (e2eeEnabled || chat.disappearingDurationSeconds > 0L || chat.isArchivedBy(currentUserId))) {
                                        item(key = "security_header_pill", contentType = "security_header") {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(bottom = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (chat.isArchivedBy(currentUserId)) {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = if (useClassicLightChat) ChatIncomingWhite else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                                        shadowElevation = 0.8.dp,
                                                        modifier = Modifier
                                                            .clickable { onToggleArchive(chat) }
                                                            .testTag("archived_banner_chip")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Archive,
                                                                contentDescription = "Archived conversation",
                                                                tint = if (useClassicLightChat) ChatMutedSecondary else MaterialTheme.colorScheme.onSecondaryContainer,
                                                                modifier = Modifier.size(13.dp)
                                                            )
                                                            Text(
                                                                text = "Archived conversation • Tap to unarchive",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (useClassicLightChat) ChatMutedSecondary else MaterialTheme.colorScheme.onSecondaryContainer
                                                            )
                                                        }
                                                    }
                                                }
                                                if (e2eeEnabled) {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = if (useClassicLightChat) ChatE2eeCream else MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                                        shadowElevation = 0.6.dp,
                                                        modifier = Modifier
                                                            .clickable { showSafetyNumberDialog = true }
                                                            .testTag("e2ee_banner_chip")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Lock,
                                                                contentDescription = "Server-managed encrypted",
                                                                tint = if (useClassicLightChat) ChatMutedSecondary else effectiveAccent,
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                            Text(
                                                                text = "Server-managed encryption • Not end-to-end",
                                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                                                color = if (useClassicLightChat) ChatMutedSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }
                                                if (chat.disappearingDurationSeconds > 0L) {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = if (useClassicLightChat) ChatIncomingWhite else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                                        shadowElevation = 0.8.dp,
                                                        modifier = Modifier
                                                            .clickable { showDisappearingDialog = true }
                                                            .testTag("disappearing_banner_chip")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Timer,
                                                                contentDescription = "Disappearing messages timer",
                                                                tint = if (useClassicLightChat) ChatMutedSecondary else MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(13.dp)
                                                            )
                                                            Text(
                                                                text = "Disappearing messages: ${chat.disappearingOption.label}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (useClassicLightChat) ChatMutedSecondary else MaterialTheme.colorScheme.onPrimaryContainer
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    itemsIndexed(
                                        items = messagesState.data,
                                        key = { _, it -> it.id },
                                        contentType = { _, it -> it.messageType.wireValue }
                                    ) { index, msg ->
                                        val prevMsg = if (index > 0) messagesState.data[index - 1] else null
                                        val msgDate = msg.createdAt?.toDate()
                                        val prevDate = prevMsg?.createdAt?.toDate()
                                        val currentDateKey = msgDate?.let { chatDateKey(it) }
                                        val prevDateKey = prevDate?.let { chatDateKey(it) }
                                        val showDatePill = msgDate != null && currentDateKey != null && currentDateKey != prevDateKey
                                        val showUnreadPill = initialUnreadCount > 0 && msg.id == initialUnreadFirstId

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .animateItem()
                                        ) {
                                            if (showDatePill) {
                                                ChatDatePill(
                                                    label = formatChatDateDivider(msgDate),
                                                    dateKey = currentDateKey
                                                )
                                            }

                                            if (showUnreadPill) {
                                                UnreadMessagesPill(count = initialUnreadCount)
                                            }

                                            if (msg.messageType == MessageType.SYSTEM) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 5.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = if (useClassicLightChat) ChatIncomingWhite else MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                                        shadowElevation = 0.8.dp,
                                                        modifier = Modifier.testTag("system_notice_${msg.id}")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = if (msg.systemEventType == "screenshot") {
                                                                    Icons.Rounded.Screenshot
                                                                } else {
                                                                    Icons.Rounded.Timer
                                                                },
                                                                contentDescription = null,
                                                                tint = if (useClassicLightChat) ChatMutedSecondary else MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(13.dp)
                                                            )
                                                            Text(
                                                                text = msg.text,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = if (useClassicLightChat) ChatMutedSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }
                                                return@itemsIndexed
                                            }

                                            val isFromMe = msg.senderId == currentUserId
                                            val hasTail = prevMsg == null ||
                                                prevMsg.messageType == MessageType.SYSTEM ||
                                                prevMsg.senderId != msg.senderId ||
                                                showDatePill ||
                                                showUnreadPill
                                            val topGap = if (hasTail) 7.dp else 2.dp

                                            val linkSafety = remember(msg.id, msg.text) {
                                                SpamProtectionEngine.analyzeLinks(msg.text)
                                            }
                                            var msgMenuExpanded by remember { mutableStateOf(false) }

                                            val bubbleBg = if (isFromMe) outgoingBubbleColor else incomingBubbleColor
                                            val textColor = if (isFromMe) outgoingTextColor else incomingTextColor
                                            val metaColor = if (useClassicLightChat) ChatMutedMeta else textColor.copy(alpha = 0.72f)
                                            val bubbleShape = remember(isFromMe, hasTail, density) {
                                                whatsAppBubbleShape(
                                                    isFromMe = isFromMe,
                                                    hasTail = hasTail,
                                                    density = density
                                                )
                                            }

                                            val outerStartPad = if (isFromMe) {
                                                48.dp
                                            } else if (hasTail) {
                                                0.dp
                                            } else {
                                                WHATSAPP_BUBBLE_TAIL_WIDTH
                                            }
                                            val outerEndPad = if (!isFromMe) {
                                                48.dp
                                            } else if (hasTail) {
                                                0.dp
                                            } else {
                                                WHATSAPP_BUBBLE_TAIL_WIDTH
                                            }
                                            val innerStartPad = if (!isFromMe && hasTail) 10.dp + WHATSAPP_BUBBLE_TAIL_WIDTH else 10.dp
                                            val innerEndPad = if (isFromMe && hasTail) 10.dp + WHATSAPP_BUBBLE_TAIL_WIDTH else 10.dp

                                            val timeStr = msg.createdAt?.toDate()?.let { timeFormat.format(it) }.orEmpty()
                                            val receiptStatus = if (isFromMe && !msg.deleted) {
                                                msg.readStatusForSender(currentUserId)
                                            } else {
                                                null
                                            }

                                            val canInlineTextMeta = msg.messageType == MessageType.TEXT &&
                                                !msg.deleted &&
                                                msg.decryptionError.isBlank() &&
                                                msg.replyToPreview.isBlank() &&
                                                msg.forwardedFrom.isBlank() &&
                                                !linkSafety.hasSuspiciousLinks &&
                                                (isFromMe || chat?.isGroup != true) &&
                                                !msg.text.contains('\n') &&
                                                msg.text.length <= 24

                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = topGap, start = outerStartPad, end = outerEndPad),
                                                contentAlignment = if (isFromMe) Alignment.CenterEnd else Alignment.CenterStart
                                            ) {
                                                Column(
                                                    horizontalAlignment = if (isFromMe) Alignment.End else Alignment.Start
                                                ) {
                                                    if (!msg.deleted && msg.decryptionError.isBlank() && msg.isStickerMessage) {
                                                        val displayReplySender = if (
                                                            currentUserDisplayName.isNotBlank() &&
                                                            msg.replyToSenderName.equals(currentUserDisplayName, ignoreCase = true)
                                                        ) {
                                                            "You"
                                                        } else {
                                                            msg.replyToSenderName.ifBlank { "Message" }
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .combinedClickable(
                                                                    onClick = {},
                                                                    onLongClick = { msgMenuExpanded = true }
                                                                )
                                                                .testTag("message_bubble_${msg.id}")
                                                        ) {
                                                            StickerMessageBubble(
                                                                msg = msg,
                                                                isFromMe = isFromMe,
                                                                timeStr = timeStr,
                                                                receiptStatus = receiptStatus,
                                                                uploadProgress = uploadProgress[msg.id],
                                                                isDarkTheme = isDarkTheme,
                                                                useClassicLightChat = useClassicLightChat,
                                                                effectiveAccent = effectiveAccent,
                                                                isGroup = chat?.isGroup == true,
                                                                displayReplySender = displayReplySender
                                                            )
                                                        }
                                                    } else {
                                                    Surface(
                                                        shape = bubbleShape,
                                                        color = bubbleBg,
                                                        shadowElevation = 0.8.dp,
                                                        modifier = Modifier
                                                            .widthIn(max = 318.dp)
                                                            .combinedClickable(
                                                                onClick = {
                                                                    if (!msg.deleted && msg.decryptionError.isBlank() &&
                                                                        (msg.messageType == MessageType.IMAGE || msg.messageType == MessageType.AI_IMAGE)
                                                                    ) {
                                                                        if (msg.mediaUrl.isNotBlank()) {
                                                                            viewerImageUrl = msg.mediaUrl
                                                                            viewerBitmap = null
                                                                            viewerCaption = msg.text
                                                                            viewerIsAi = msg.messageType == MessageType.AI_IMAGE
                                                                        } else {
                                                                            val bmp = MediaUtils.decodeBase64ToBitmap(msg.mediaData)
                                                                            if (bmp != null) {
                                                                                viewerBitmap = bmp
                                                                                viewerImageUrl = null
                                                                                viewerCaption = msg.text
                                                                                viewerIsAi = msg.messageType == MessageType.AI_IMAGE
                                                                            }
                                                                        }
                                                                    }
                                                                },
                                                                onLongClick = { msgMenuExpanded = true }
                                                            )
                                                            .testTag("message_bubble_${msg.id}")
                                                    ) {
                                                        if (msg.deleted) {
                                                            val deletedText = if (isFromMe && msg.text.equals("This message was deleted", ignoreCase = true)) {
                                                                "You deleted this message"
                                                            } else {
                                                                msg.text
                                                            }
                                                            Row(
                                                                modifier = Modifier.padding(
                                                                    start = innerStartPad,
                                                                    end = innerEndPad,
                                                                    top = 7.dp,
                                                                    bottom = 7.dp
                                                                ),
                                                                verticalAlignment = Alignment.Bottom
                                                            ) {
                                                                Icon(
                                                                    imageVector = Icons.Rounded.Block,
                                                                    contentDescription = "Deleted message",
                                                                    tint = metaColor,
                                                                    modifier = Modifier
                                                                        .size(16.dp)
                                                                        .padding(bottom = 1.dp)
                                                                )
                                                                Spacer(modifier = Modifier.width(6.dp))
                                                                Text(
                                                                    text = deletedText,
                                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                                        fontSize = 14.5.sp,
                                                                        fontStyle = FontStyle.Italic
                                                                    ),
                                                                    color = if (useClassicLightChat) ChatMutedSecondary else textColor.copy(alpha = 0.78f),
                                                                    modifier = Modifier.weight(1f, fill = false)
                                                                )
                                                                Spacer(modifier = Modifier.width(10.dp))
                                                                ChatTimestampAndTicks(
                                                                    timeStr = timeStr,
                                                                    isEncrypted = false,
                                                                    hasExpiry = false,
                                                                    receiptStatus = null,
                                                                    messageId = msg.id,
                                                                    metaColor = metaColor,
                                                                    readTickColor = ChatReadTickBlue
                                                                )
                                                            }
                                                        } else if (canInlineTextMeta) {
                                                            val isPhoneOnly = remember(msg.text) {
                                                                isPurePhoneNumberMessage(msg.text)
                                                            }
                                                            val formattedText = remember(msg.text, isPhoneOnly) {
                                                                if (isPhoneOnly) null else buildFormattedChatText(msg.text)
                                                            }
                                                            Row(
                                                                modifier = Modifier.padding(
                                                                    start = innerStartPad,
                                                                    end = innerEndPad,
                                                                    top = 7.dp,
                                                                    bottom = 7.dp
                                                                ),
                                                                verticalAlignment = Alignment.Bottom
                                                            ) {
                                                                if (isPhoneOnly) {
                                                                    Text(
                                                                        text = msg.text,
                                                                        style = MaterialTheme.typography.bodyLarge.copy(
                                                                            fontSize = 15.5.sp,
                                                                            lineHeight = 21.sp
                                                                        ),
                                                                        color = textColor,
                                                                        modifier = Modifier
                                                                            .weight(1f, fill = false)
                                                                            .drawBehind {
                                                                                val strokePx = 1.1.dp.toPx()
                                                                                val y = size.height - 1.dp.toPx()
                                                                                drawLine(
                                                                                    color = textColor,
                                                                                    start = Offset(0f, y),
                                                                                    end = Offset(size.width, y),
                                                                                    strokeWidth = strokePx,
                                                                                    pathEffect = PathEffect.dashPathEffect(
                                                                                        floatArrayOf(2.5f, 4.5f),
                                                                                        0f
                                                                                    )
                                                                                )
                                                                            }
                                                                    )
                                                                } else {
                                                                    Text(
                                                                        text = formattedText!!,
                                                                        style = MaterialTheme.typography.bodyLarge.copy(
                                                                            fontSize = 15.5.sp,
                                                                            lineHeight = 21.sp
                                                                        ),
                                                                        color = textColor,
                                                                        modifier = Modifier.weight(1f, fill = false)
                                                                    )
                                                                }
                                                                Spacer(modifier = Modifier.width(10.dp))
                                                                ChatTimestampAndTicks(
                                                                    timeStr = timeStr,
                                                                    isEncrypted = false,
                                                                    hasExpiry = msg.expiresAtEpochMs > 0L,
                                                                    receiptStatus = receiptStatus,
                                                                    messageId = msg.id,
                                                                    metaColor = metaColor,
                                                                    readTickColor = if (useClassicLightChat) ChatReadTickBlue else textColor
                                                                )
                                                            }
                                                        } else {
                                                            Column(
                                                                modifier = Modifier.padding(
                                                                    start = innerStartPad,
                                                                    end = innerEndPad,
                                                                    top = 6.dp,
                                                                    bottom = 6.dp
                                                                ),
                                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                                            ) {
                                                                if (!isFromMe && chat?.isGroup == true) {
                                                                    Text(
                                                                        text = msg.senderName,
                                                                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                                                                        color = effectiveAccent,
                                                                        fontWeight = FontWeight.Bold
                                                                    )
                                                                }
                                                                if (msg.forwardedFrom.isNotBlank()) {
                                                                    Text(
                                                                        text = "Forwarded from ${msg.forwardedFrom}",
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        fontStyle = FontStyle.Italic,
                                                                        color = metaColor
                                                                    )
                                                                }
                                                                if (msg.replyToPreview.isNotBlank()) {
                                                                    val displayReplySender = if (
                                                                        currentUserDisplayName.isNotBlank() &&
                                                                        msg.replyToSenderName.equals(currentUserDisplayName, ignoreCase = true)
                                                                    ) {
                                                                        "You"
                                                                    } else {
                                                                        msg.replyToSenderName.ifBlank { "Message" }
                                                                    }
                                                                    WhatsAppQuotedReplyBox(
                                                                        senderName = displayReplySender,
                                                                        previewText = msg.replyToPreview,
                                                                        isInsideOutgoingBubble = isFromMe,
                                                                        useDefaultLightStyle = useClassicLightChat,
                                                                        accentBarColor = if (displayReplySender == "You") ChatReplyBarDark else ChatAccentGreen
                                                                    )
                                                                }

                                                                if (msg.decryptionError.isNotBlank()) {
                                                                    Row(
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                                        modifier = Modifier.testTag("decryption_error_${msg.id}")
                                                                    ) {
                                                                        Icon(
                                                                            imageVector = Icons.Rounded.Lock,
                                                                            contentDescription = "Encrypted message unavailable on this device",
                                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                            modifier = Modifier.size(16.dp)
                                                                        )
                                                                        Text(
                                                                            text = msg.decryptionError,
                                                                            style = MaterialTheme.typography.bodySmall,
                                                                            fontStyle = FontStyle.Italic,
                                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                                        )
                                                                    }
                                                                } else {
                                                                    when (msg.messageType) {
                                                                        MessageType.IMAGE, MessageType.AI_IMAGE -> {
                                                                            val bmp = remember(msg.mediaData) {
                                                                                MediaUtils.decodeBase64ToBitmap(msg.mediaData)
                                                                            }
                                                                            val progress = uploadProgress[msg.id]
                                                                            val hasRemoteUrl = msg.mediaUrl.isNotBlank()
                                                                            if (hasRemoteUrl || bmp != null) {
                                                                                Box(
                                                                                    modifier = Modifier
                                                                                        .fillMaxWidth()
                                                                                        .height(210.dp)
                                                                                        .clip(RoundedCornerShape(10.dp))
                                                                                        .testTag("image_message_content_${msg.id}")
                                                                                ) {
                                                                                    if (hasRemoteUrl) {
                                                                                        SubcomposeAsyncImage(
                                                                                            model = ImageRequest.Builder(context)
                                                                                                .data(msg.mediaUrl)
                                                                                                .crossfade(true)
                                                                                                .build(),
                                                                                            contentDescription = msg.text.ifBlank { "Shared image" },
                                                                                            contentScale = ContentScale.Crop,
                                                                                            loading = {
                                                                                                if (bmp != null) {
                                                                                                    Image(
                                                                                                        bitmap = bmp.asImageBitmap(),
                                                                                                        contentDescription = msg.text.ifBlank { "Loading image" },
                                                                                                        contentScale = ContentScale.Crop,
                                                                                                        modifier = Modifier.fillMaxSize()
                                                                                                    )
                                                                                                } else {
                                                                                                    Box(
                                                                                                        modifier = Modifier
                                                                                                            .fillMaxSize()
                                                                                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                                                                                        contentAlignment = Alignment.Center
                                                                                                    ) {
                                                                                                        CircularProgressIndicator(
                                                                                                            color = effectiveAccent,
                                                                                                            strokeWidth = 2.5.dp,
                                                                                                            modifier = Modifier.size(28.dp)
                                                                                                        )
                                                                                                    }
                                                                                                }
                                                                                            },
                                                                                            error = {
                                                                                                if (bmp != null) {
                                                                                                    Image(
                                                                                                        bitmap = bmp.asImageBitmap(),
                                                                                                        contentDescription = msg.text.ifBlank { "Shared image" },
                                                                                                        contentScale = ContentScale.Crop,
                                                                                                        modifier = Modifier.fillMaxSize()
                                                                                                    )
                                                                                                } else {
                                                                                                    Box(
                                                                                                        modifier = Modifier
                                                                                                            .fillMaxSize()
                                                                                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                                                                                        contentAlignment = Alignment.Center
                                                                                                    ) {
                                                                                                        Icon(
                                                                                                            imageVector = Icons.Rounded.PhotoLibrary,
                                                                                                            contentDescription = "Unable to load photo",
                                                                                                            tint = metaColor,
                                                                                                            modifier = Modifier.size(32.dp)
                                                                                                        )
                                                                                                    }
                                                                                                }
                                                                                            },
                                                                                            modifier = Modifier.fillMaxSize()
                                                                                        )
                                                                                    } else if (bmp != null) {
                                                                                        Image(
                                                                                            bitmap = bmp.asImageBitmap(),
                                                                                            contentDescription = msg.text.ifBlank { "Shared image" },
                                                                                            contentScale = ContentScale.Crop,
                                                                                            modifier = Modifier.fillMaxSize()
                                                                                        )
                                                                                    }

                                                                                    if (progress != null) {
                                                                                        val pct = (progress * 100f).toInt().coerceIn(0, 100)
                                                                                        Box(
                                                                                            modifier = Modifier
                                                                                                .fillMaxSize()
                                                                                                .background(Color.Black.copy(alpha = 0.42f))
                                                                                                .testTag("image_upload_progress_${msg.id}"),
                                                                                            contentAlignment = Alignment.Center
                                                                                        ) {
                                                                                            Surface(
                                                                                                shape = RoundedCornerShape(14.dp),
                                                                                                color = Color.Black.copy(alpha = 0.72f)
                                                                                            ) {
                                                                                                Row(
                                                                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                                                                ) {
                                                                                                    CircularProgressIndicator(
                                                                                                        progress = { progress.coerceIn(0.05f, 1f) },
                                                                                                        color = Color.White,
                                                                                                        strokeWidth = 2.5.dp,
                                                                                                        modifier = Modifier.size(20.dp)
                                                                                                    )
                                                                                                    Text(
                                                                                                        text = "Uploading $pct%",
                                                                                                        style = MaterialTheme.typography.labelSmall,
                                                                                                        color = Color.White
                                                                                                    )
                                                                                                }
                                                                                            }
                                                                                        }
                                                                                    }

                                                                                    if (msg.messageType == MessageType.AI_IMAGE) {
                                                                                        Surface(
                                                                                            shape = RoundedCornerShape(8.dp),
                                                                                            color = Color.Black.copy(alpha = 0.65f),
                                                                                            modifier = Modifier
                                                                                                .align(Alignment.TopStart)
                                                                                                .padding(8.dp)
                                                                                        ) {
                                                                                            Row(
                                                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                                                                verticalAlignment = Alignment.CenterVertically,
                                                                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                                                            ) {
                                                                                                Icon(
                                                                                                    imageVector = Icons.Rounded.AutoAwesome,
                                                                                                    contentDescription = null,
                                                                                                    tint = ChatAccentGreen,
                                                                                                    modifier = Modifier.size(13.dp)
                                                                                                )
                                                                                                Text(
                                                                                                    text = "AI",
                                                                                                    style = MaterialTheme.typography.labelSmall,
                                                                                                    color = Color.White
                                                                                                )
                                                                                            }
                                                                                        }
                                                                                    }
                                                                                }
                                                                            }
                                                                            if (msg.text.isNotBlank()) {
                                                                                Text(
                                                                                    text = buildFormattedChatText(msg.text),
                                                                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                                                                    color = textColor
                                                                                )
                                                                            }
                                                                        }
                                                                        MessageType.VOICE -> {
                                                                            VoiceNoteContent(
                                                                                message = msg,
                                                                                isFromMe = isFromMe,
                                                                                isPlaying = playingMessageId == msg.id && isAudioPlaying,
                                                                                progress = if (playingMessageId == msg.id) playingProgress else 0f,
                                                                                onTogglePlay = {
                                                                                    voicePlayer.playOrToggle(msg.id, msg.mediaData) { activeId, prog, playing ->
                                                                                        playingMessageId = activeId
                                                                                        playingProgress = prog
                                                                                        isAudioPlaying = playing
                                                                                    }
                                                                                },
                                                                                activeColorOverride = if (useClassicLightChat) ChatAccentGreen else textColor
                                                                            )
                                                                        }
                                                                        MessageType.DOCUMENT -> {
                                                                            DocumentAttachmentContent(
                                                                                message = msg,
                                                                                isFromMe = isFromMe,
                                                                                onOpenDocument = {
                                                                                    if (msg.mediaData.isNotBlank()) {
                                                                                        MediaUtils.openBase64Document(
                                                                                            context,
                                                                                            msg.mediaData,
                                                                                            msg.mediaFileName,
                                                                                            msg.mediaMimeType
                                                                                        ).onFailure {
                                                                                            onNotify("No app found to open ${msg.mediaFileName}")
                                                                                        }
                                                                                    } else {
                                                                                        onNotify("Large document metadata only")
                                                                                    }
                                                                                },
                                                                                contentColorOverride = if (useClassicLightChat) ChatInkDark else textColor
                                                                            )
                                                                        }
                                                                        MessageType.VIDEO -> {
                                                                            VideoAttachmentContent(
                                                                                message = msg,
                                                                                isFromMe = isFromMe
                                                                            )
                                                                        }
                                                                        MessageType.TEXT -> {
                                                                            val formatted = remember(msg.text) {
                                                                                buildFormattedChatText(msg.text)
                                                                            }
                                                                            Text(
                                                                                text = formatted,
                                                                                style = MaterialTheme.typography.bodyLarge.copy(
                                                                                    fontSize = 15.5.sp,
                                                                                    lineHeight = 21.sp
                                                                                ),
                                                                                color = textColor
                                                                            )
                                                                        }
                                                                        MessageType.CALL -> {
                                                                            Row(
                                                                                verticalAlignment = Alignment.CenterVertically,
                                                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                                            ) {
                                                                                Icon(
                                                                                    imageVector = if (msg.text.contains("Video", ignoreCase = true)) {
                                                                                        Icons.Rounded.Videocam
                                                                                    } else {
                                                                                        Icons.Rounded.Call
                                                                                    },
                                                                                    contentDescription = null,
                                                                                    tint = textColor,
                                                                                    modifier = Modifier.size(18.dp)
                                                                                )
                                                                                Text(
                                                                                    text = msg.text.ifBlank { "Call" },
                                                                                    style = MaterialTheme.typography.bodyMedium,
                                                                                    fontWeight = FontWeight.Medium,
                                                                                    color = textColor
                                                                                )
                                                                            }
                                                                        }
                                                                        MessageType.SYSTEM -> {
                                                                            Text(
                                                                                text = msg.text,
                                                                                style = MaterialTheme.typography.bodySmall,
                                                                                color = textColor
                                                                            )
                                                                        }
                                                                    }
                                                                }

                                                                if (!isFromMe && linkSafety.hasSuspiciousLinks) {
                                                                    Surface(
                                                                        shape = RoundedCornerShape(8.dp),
                                                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                                                        modifier = Modifier.fillMaxWidth()
                                                                    ) {
                                                                        Row(
                                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                                            verticalAlignment = Alignment.CenterVertically,
                                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                                        ) {
                                                                            Icon(
                                                                                imageVector = Icons.Rounded.Warning,
                                                                                contentDescription = "Suspicious link warning",
                                                                                tint = MaterialTheme.colorScheme.error,
                                                                                modifier = Modifier.size(15.dp)
                                                                            )
                                                                            Text(
                                                                                text = "Suspicious link: ${linkSafety.reasons.firstOrNull().orEmpty()}",
                                                                                style = MaterialTheme.typography.labelSmall,
                                                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                                                modifier = Modifier.weight(1f)
                                                                            )
                                                                            Text(
                                                                                text = "Report",
                                                                                style = MaterialTheme.typography.labelSmall,
                                                                                fontWeight = FontWeight.Bold,
                                                                                color = MaterialTheme.colorScheme.error,
                                                                                modifier = Modifier.clickable {
                                                                                    reportMessageContext = msg
                                                                                    reportTarget = Triple(
                                                                                        msg.senderId,
                                                                                        msg.senderName.ifBlank { roomTitle },
                                                                                        ReportCategory.SUSPICIOUS_LINK
                                                                                    )
                                                                                }
                                                                            )
                                                                        }
                                                                    }
                                                                }

                                                                // Bottom-right Timestamp & Read receipt row
                                                                ChatTimestampAndTicks(
                                                                    timeStr = timeStr,
                                                                    isEncrypted = false,
                                                                    hasExpiry = msg.expiresAtEpochMs > 0L,
                                                                    receiptStatus = receiptStatus,
                                                                    messageId = msg.id,
                                                                    metaColor = metaColor,
                                                                    readTickColor = if (useClassicLightChat) ChatReadTickBlue else textColor,
                                                                    modifier = Modifier.align(Alignment.End)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    }

                                                    if (isFromMe && !msg.deleted && msg.id == latestOutgoingMessageId) {
                                                        val latestStatus = msg.readStatusForSender(currentUserId)
                                                        val readTimeStr = msg.latestReadTimestamp(currentUserId)
                                                            ?.toDate()
                                                            ?.let { timeFormat.format(it) }
                                                            .orEmpty()
                                                        val deliveredTimeStr = msg.latestDeliveredTimestamp(currentUserId)
                                                            ?.toDate()
                                                            ?.let { timeFormat.format(it) }
                                                            .orEmpty()
                                                        val receiptLabel = msg.readStatusLabel(
                                                            currentUid = currentUserId,
                                                            chat = chat,
                                                            usersMap = usersMap,
                                                            formattedReadTime = readTimeStr,
                                                            formattedDeliveredTime = deliveredTimeStr
                                                        )
                                                        val isRead = latestStatus == ReadReceiptStatus.READ
                                                        val statusColor = if (isRead) {
                                                            if (useClassicLightChat) ChatReadTickBlue else effectiveAccent
                                                        } else {
                                                            if (useClassicLightChat) ChatMutedSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                                                        }
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                            modifier = Modifier
                                                                .padding(top = 2.dp, end = WHATSAPP_BUBBLE_TAIL_WIDTH + 2.dp)
                                                                .testTag("latest_read_receipt_status")
                                                        ) {
                                                            Icon(
                                                                imageVector = when (latestStatus) {
                                                                    ReadReceiptStatus.SENDING -> Icons.Rounded.Schedule
                                                                    ReadReceiptStatus.SENT -> Icons.Rounded.Done
                                                                    ReadReceiptStatus.DELIVERED -> Icons.Rounded.DoneAll
                                                                    ReadReceiptStatus.READ -> Icons.Rounded.DoneAll
                                                                },
                                                                contentDescription = receiptLabel,
                                                                tint = statusColor,
                                                                modifier = Modifier.size(13.dp)
                                                            )
                                                            Text(
                                                                text = receiptLabel,
                                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                                fontWeight = if (isRead) FontWeight.Medium else FontWeight.Normal,
                                                                color = if (useClassicLightChat) ChatMutedSecondary else statusColor
                                                            )
                                                        }
                                                    }

                                                    // Reactions Pill
                                                    if (msg.reactions.isNotEmpty()) {
                                                        Surface(
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = if (useClassicLightChat) ChatIncomingWhite else MaterialTheme.colorScheme.surface,
                                                            shadowElevation = 1.dp,
                                                            modifier = Modifier.padding(top = 2.dp)
                                                        ) {
                                                            Text(
                                                                text = msg.reactions.values.groupingBy { it }.eachCount()
                                                                    .entries.joinToString(" ") { (emoji, count) ->
                                                                        if (count > 1) "$emoji $count" else emoji
                                                                    },
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = if (useClassicLightChat) ChatInkDark else MaterialTheme.colorScheme.onSurface,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }

                                                    DropdownMenu(
                                                        expanded = msgMenuExpanded,
                                                        onDismissRequest = { msgMenuExpanded = false }
                                                    ) {
                                                        if (!msg.deleted && chat != null) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                            ) {
                                                                listOf("👍", "❤️", "😂", "🔥", "✨").forEach { emoji ->
                                                                    Text(
                                                                        text = emoji,
                                                                        style = MaterialTheme.typography.titleMedium,
                                                                        modifier = Modifier
                                                                            .clickable {
                                                                                msgMenuExpanded = false
                                                                                onToggleReaction(chat.id, msg, emoji)
                                                                            }
                                                                            .padding(4.dp)
                                                                    )
                                                                }
                                                            }
                                                            DropdownMenuItem(
                                                                text = { Text("Reply") },
                                                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null) },
                                                                onClick = {
                                                                    msgMenuExpanded = false
                                                                    onSetReply(msg)
                                                                }
                                                            )
                                                            if (msg.decryptionError.isBlank()) {
                                                                DropdownMenuItem(
                                                                    text = { Text("Forward") },
                                                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Forward, contentDescription = null) },
                                                                    onClick = {
                                                                        msgMenuExpanded = false
                                                                        onSetForward(msg)
                                                                    }
                                                                )
                                                                if (!msg.isStickerMessage && (msg.messageType == MessageType.IMAGE || msg.messageType == MessageType.AI_IMAGE)) {
                                                                    DropdownMenuItem(
                                                                        text = { Text("Edit with AI") },
                                                                        leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                                                                        onClick = {
                                                                            msgMenuExpanded = false
                                                                            val bmp = MediaUtils.decodeBase64ToBitmap(msg.mediaData)
                                                                            if (bmp != null) {
                                                                                onOpenAiStudioWithBitmap(bmp, msg.text)
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            }
                                                            if (!isFromMe) {
                                                                DropdownMenuItem(
                                                                    text = { Text("Report message") },
                                                                    leadingIcon = {
                                                                        Icon(
                                                                            Icons.Rounded.Report,
                                                                            contentDescription = null,
                                                                            tint = MaterialTheme.colorScheme.error
                                                                        )
                                                                    },
                                                                    onClick = {
                                                                        msgMenuExpanded = false
                                                                        reportMessageContext = msg
                                                                        reportTarget = Triple(
                                                                            msg.senderId,
                                                                            msg.senderName.ifBlank { roomTitle },
                                                                            ReportCategory.INAPPROPRIATE_CONTENT
                                                                        )
                                                                    }
                                                                )
                                                                DropdownMenuItem(
                                                                    text = { Text("Report as spam") },
                                                                    leadingIcon = {
                                                                        Icon(
                                                                            Icons.Rounded.Warning,
                                                                            contentDescription = null,
                                                                            tint = MaterialTheme.colorScheme.error
                                                                        )
                                                                    },
                                                                    onClick = {
                                                                        msgMenuExpanded = false
                                                                        reportMessageContext = msg
                                                                        reportTarget = Triple(
                                                                            msg.senderId,
                                                                            msg.senderName.ifBlank { roomTitle },
                                                                            ReportCategory.SPAM
                                                                        )
                                                                    }
                                                                )
                                                            }
                                                            if (isFromMe) {
                                                                DropdownMenuItem(
                                                                    text = { Text("Message Info") },
                                                                    leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                                                                    onClick = {
                                                                        msgMenuExpanded = false
                                                                        inspectReadInfoMessageId = msg.id
                                                                    }
                                                                )
                                                                DropdownMenuItem(
                                                                    text = { Text("Delete") },
                                                                    leadingIcon = {
                                                                        Icon(
                                                                            Icons.Rounded.Delete,
                                                                            contentDescription = null,
                                                                            tint = MaterialTheme.colorScheme.error
                                                                        )
                                                                    },
                                                                    onClick = {
                                                                        msgMenuExpanded = false
                                                                        onDeleteMessage(chat.id, msg.id)
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (othersTyping) {
                                        item(key = "typing_indicator", contentType = "typing_indicator") {
                                            TypingIndicatorBubble(
                                                typers = activeTyperPairs,
                                                label = typingSummary,
                                                bubbleColor = if (useClassicLightChat) ChatIncomingWhite else MaterialTheme.colorScheme.surfaceVariant,
                                                dotColor = effectiveAccent,
                                                labelColor = if (useClassicLightChat) ChatMutedSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                avatarBorderColor = if (useClassicWallpaper) ChatWallpaperBeige else MaterialTheme.colorScheme.background,
                                                modifier = Modifier
                                                    .padding(top = 6.dp, start = WHATSAPP_BUBBLE_TAIL_WIDTH)
                                                    .animateItem()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (isSyncing || messagesState is UiState.Loading) {
                        LinearProgressIndicator(
                            color = effectiveAccent,
                            trackColor = Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .align(Alignment.TopCenter)
                                .testTag("chat_sync_progress")
                        )
                    }
                }

                // Bottom area: WhatsApp-style Emoji & Sticker picker directly above the composer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                ) {
                    AnimatedVisibility(
                        visible = showEmojiBar && !isPeerBlocked && !isRecording,
                        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut()
                    ) {
                        EmojiStickerPicker(
                            activeTab = pickerTab,
                            onTabSelected = { pickerTab = it },
                            prefsState = emojiStickerPrefs,
                            isDarkTheme = isDarkTheme,
                            accentColor = effectiveAccent,
                            onEmojiSelected = { emoji ->
                                val nextText = inputText + emoji
                                inputText = nextText
                                emojiStickerStore.recordEmoji(emoji)
                                chat?.let { room ->
                                    onComposerTextChanged(room.id, nextText)
                                }
                            },
                            onBackspace = {
                                if (inputText.isNotEmpty()) {
                                    val nextText = deleteLastGraphemeCluster(inputText)
                                    inputText = nextText
                                    chat?.let { room ->
                                        onComposerTextChanged(room.id, nextText)
                                    }
                                }
                            },
                            onStickerSelected = { sticker ->
                                val room = chat ?: return@EmojiStickerPicker
                                initialUnreadFirstId = null
                                initialUnreadCount = 0
                                emojiStickerStore.recordSticker(sticker.id)
                                onSendSticker(room, sticker)
                            },
                            onOpenKeyboard = {
                                showEmojiBar = false
                                runCatching { composerFocusRequester.requestFocus() }
                                keyboardController?.show()
                            },
                            onPickCustomStickerImage = { packId ->
                                pendingCustomStickerPackId = packId
                                customStickerPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onToggleBuiltInPack = emojiStickerStore::toggleBuiltInPack,
                            onCreateCustomPack = { title, icon ->
                                emojiStickerStore.createCustomPack(title, icon)
                            },
                            onDeleteCustomPack = emojiStickerStore::deleteCustomPack,
                            onDeleteCustomSticker = emojiStickerStore::deleteCustomSticker,
                            onRemoveRecentSticker = emojiStickerStore::removeRecentSticker,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    // Floating WhatsApp-style Composer Bar directly over the chat wallpaper
                    WhatsAppComposerBar(
                        inputText = inputText,
                        onInputTextChanged = { newText ->
                            inputText = newText
                            chat?.let { room ->
                                onComposerTextChanged(room.id, newText)
                            }
                        },
                        showEmojiBar = showEmojiBar,
                        onToggleEmojiBar = {
                            if (showEmojiBar) {
                                showEmojiBar = false
                                runCatching { composerFocusRequester.requestFocus() }
                                keyboardController?.show()
                            } else {
                                keyboardController?.hide()
                                showEmojiBar = true
                            }
                        },
                        replyingTo = replyingTo,
                        replySenderLabel = replyingTo?.let { reply ->
                            if (reply.senderId == currentUserId) "You" else reply.senderName.ifBlank { roomTitle }
                        }.orEmpty(),
                        onCancelReply = { onSetReply(null) },
                        isPeerBlocked = isPeerBlocked,
                        roomTitle = roomTitle,
                        onUnblockPeer = {
                            if (otherUid != null) onUnblockUser(otherUid, roomTitle)
                        },
                        isRecording = isRecording,
                        recordingDurationMs = recordingDurationMs,
                        onCancelRecording = {
                            voiceRecorder.stopAndDiscard()
                            isRecording = false
                        },
                        onSendRecording = {
                            val room = chat ?: return@WhatsAppComposerBar
                            val snapshotBars = recordedWaveform.toList().ifEmpty { listOf(20, 45, 70, 40) }
                            voiceRecorder.stopAndEncode()
                                .onSuccess { (b64, durMs, sizeBytes) ->
                                    isRecording = false
                                    initialUnreadFirstId = null
                                    initialUnreadCount = 0
                                    onSendMedia(
                                        room,
                                        MessageType.VOICE,
                                        "Voice note",
                                        b64,
                                        "voice_note.m4a",
                                        "audio/mp4",
                                        sizeBytes,
                                        durMs,
                                        snapshotBars
                                    )
                                }
                                .onFailure { e ->
                                    isRecording = false
                                    onNotify(e.localizedMessage ?: "Voice note failed")
                                }
                        },
                        onOpenAttachSheet = {
                            showEmojiBar = false
                            showAttachSheet = true
                        },
                        onOpenCamera = {
                            showEmojiBar = false
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                val uri = MediaUtils.createCameraPhotoUri(context)
                                cameraTempUri = uri
                                cameraLauncher.launch(uri)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        onSendText = {
                            val room = chat ?: return@WhatsAppComposerBar
                            val body = inputText
                            inputText = ""
                            initialUnreadFirstId = null
                            initialUnreadCount = 0
                            onSendText(room, body)
                        },
                        onStartRecording = {
                            showEmojiBar = false
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                voiceRecorder.startRecording()
                                    .onSuccess { isRecording = true }
                                    .onFailure { onNotify(it.localizedMessage ?: "Mic error") }
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        actionButtonColor = composerActionBg,
                        actionIconColor = composerActionIcon,
                        inputFocusRequester = composerFocusRequester,
                        onInputFocused = {
                            if (showEmojiBar) showEmojiBar = false
                        },
                        showInlineQuickEmojiStrip = false,
                        applyImePadding = false
                    )
                }
            }
        }
    }

    // Attachment Action Bottom Sheet
    if (showAttachSheet && chat != null) {
        ModalBottomSheet(onDismissRequest = { showAttachSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Share or Create",
                    style = MaterialTheme.typography.titleLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AttachmentTile(
                        icon = Icons.Rounded.AutoAwesome,
                        label = "AI Image",
                        highlight = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("attach_ai_image_button"),
                        onClick = {
                            showAttachSheet = false
                            onOpenAiStudioWithBitmap(null, "")
                        }
                    )
                    AttachmentTile(
                        icon = Icons.Rounded.PhotoLibrary,
                        label = "Gallery",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("attach_gallery_photo_button"),
                        onClick = {
                            showAttachSheet = false
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    AttachmentTile(
                        icon = Icons.Rounded.CameraAlt,
                        label = "Camera",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            showAttachSheet = false
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                val uri = MediaUtils.createCameraPhotoUri(context)
                                cameraTempUri = uri
                                cameraLauncher.launch(uri)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AttachmentTile(
                        icon = Icons.Rounded.Videocam,
                        label = "Video",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            showAttachSheet = false
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        }
                    )
                    AttachmentTile(
                        icon = Icons.Rounded.Description,
                        label = "Document",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            showAttachSheet = false
                            documentPicker.launch(arrayOf("*/*"))
                        }
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }

    // Pre-send Image Preview Dialog
    val previewBmp = pendingPreviewBitmap
    if (previewBmp != null && chat != null) {
        AlertDialog(
            onDismissRequest = { pendingPreviewBitmap = null },
            title = { Text("Preview Photo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(
                        bitmap = previewBmp.asImageBitmap(),
                        contentDescription = "Photo preview before sending",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    OutlinedTextField(
                        value = pendingCaption,
                        onValueChange = { pendingCaption = it },
                        label = { Text("Add a caption...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            val bmpToEdit = previewBmp
                            pendingPreviewBitmap = null
                            onOpenAiStudioWithBitmap(bmpToEdit, pendingCaption)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit with Gemini AI First")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val bmpToSend = previewBmp
                        val cap = pendingCaption
                        pendingPreviewBitmap = null
                        onSendBitmap(chat, bmpToSend, cap, false)
                    },
                    modifier = Modifier.testTag("send_photo_confirm_button")
                ) {
                    Text("Send Photo")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPreviewBitmap = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Full-screen Image Viewer (supports both Firebase Storage URLs and local/legacy Bitmaps)
    val fsBmp = viewerBitmap
    val fsUrl = viewerImageUrl
    if (fsBmp != null || !fsUrl.isNullOrBlank()) {
        FullScreenImageDialog(
            bitmap = fsBmp,
            imageUrl = fsUrl,
            caption = viewerCaption,
            isAiImage = viewerIsAi,
            onDismiss = {
                viewerBitmap = null
                viewerImageUrl = null
            },
            onSaveToGallery = {
                scope.launch {
                    val resolvedBmp = fsBmp ?: fsUrl?.let { MediaUtils.downloadUrlToBitmap(it) }
                    if (resolvedBmp == null) {
                        onNotify("Unable to download photo for saving")
                    } else {
                        MediaUtils.saveBitmapToGallery(context, resolvedBmp)
                            .onSuccess { onNotify("Saved to Photos/PulseChat") }
                            .onFailure { onNotify(it.localizedMessage ?: "Failed to save image") }
                    }
                }
            },
            onEditWithAi = {
                scope.launch {
                    val resolvedBmp = fsBmp ?: fsUrl?.let { MediaUtils.downloadUrlToBitmap(it) }
                    if (resolvedBmp != null) {
                        viewerBitmap = null
                        viewerImageUrl = null
                        onOpenAiStudioWithBitmap(resolvedBmp, viewerCaption)
                    } else {
                        onNotify("Unable to load photo for AI editing")
                    }
                }
            }
        )
    }

    // Forward Message Sheet
    if (forwardingMessage != null) {
        ChatPickerBottomSheet(
            title = "Forward message to...",
            chats = allChats,
            currentUserId = currentUserId,
            onSelectChat = onConfirmForward,
            onDismiss = { onSetForward(null) }
        )
    }

    // Message Read Receipt Info Sheet
    val inspectMessage = inspectReadInfoMessageId?.let { id -> messages.firstOrNull { it.id == id } }
    if (inspectMessage != null) {
        MessageReadInfoBottomSheet(
            message = inspectMessage,
            chat = chat,
            currentUserId = currentUserId,
            usersMap = usersMap,
            blockedUserIds = blockedUserIds + blockedEitherWayUserIds,
            allChats = allChats,
            nowMillis = presenceClockMs,
            onDismiss = { inspectReadInfoMessageId = null }
        )
    }

    // Per-Chat Background & Accent Theme Sheet
    if (showThemeSheet && chat != null) {
        ChatThemeBottomSheet(
            chatTitle = roomTitle,
            initialTheme = chatTheme,
            isDarkTheme = isDarkTheme,
            onApplyTheme = onUpdateChatTheme,
            onDismiss = { showThemeSheet = false }
        )
    }

    if (showSafetyNumberDialog && chat != null) {
        SafetyNumberDialog(
            peerName = roomTitle,
            safetyNumber = safetyNumber,
            myKeyFingerprint = myKeyFingerprint,
            myKeyVersion = myKeyVersion,
            peerHasKeyBundle = peerHasKeyBundle,
            onRotateKeys = onRotateE2eeKeys,
            onDismiss = { showSafetyNumberDialog = false }
        )
    }

    if (showDisappearingDialog && chat != null) {
        DisappearingTimerDialog(
            title = "Disappearing Messages",
            subtitle = "New messages in this conversation will automatically disappear and be removed after the selected timer.",
            currentDurationSeconds = chat.disappearingDurationSeconds,
            onSelectDuration = { seconds -> onSetDisappearingTimer(chat, seconds) },
            onDismiss = { showDisappearingDialog = false }
        )
    }

    if (showBlockConfirmDialog && otherUid != null) {
        val target = otherProfile ?: PublicProfile(userId = otherUid, displayName = roomTitle)
        BlockUserConfirmDialog(
            displayName = target.displayName,
            onConfirmBlock = { onBlockUser(target) },
            onDismiss = { showBlockConfirmDialog = false }
        )
    }

    val activeReportTarget = reportTarget
    if (activeReportTarget != null && chat != null) {
        val (targetUid, targetName, initialCat) = activeReportTarget
        val msgCtx = reportMessageContext
        ReportDialog(
            title = if (msgCtx != null) "Report Message" else "Report Account",
            targetUserName = targetName,
            messagePreview = msgCtx?.text.orEmpty(),
            initialCategory = initialCat,
            onSubmit = { category, description, done ->
                onSubmitReport(
                    targetUid,
                    targetName,
                    category,
                    description,
                    chat.id,
                    msgCtx?.id.orEmpty(),
                    msgCtx?.text.orEmpty(),
                    done
                )
            },
            onDismiss = {
                reportTarget = null
                reportMessageContext = null
            }
        )
    }
}

@Composable
private fun AttachmentTile(
    icon: ImageVector,
    label: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .height(86.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ChatTimestampAndTicks(
    timeStr: String,
    isEncrypted: Boolean,
    hasExpiry: Boolean,
    receiptStatus: ReadReceiptStatus?,
    messageId: String,
    metaColor: Color,
    readTickColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (isEncrypted) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "Encrypted",
                tint = metaColor,
                modifier = Modifier.size(11.dp)
            )
        }
        if (hasExpiry) {
            Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = "Disappearing message",
                tint = metaColor,
                modifier = Modifier.size(11.dp)
            )
        }
        if (timeStr.isNotBlank()) {
            Text(
                text = timeStr,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 13.sp
                ),
                color = metaColor,
                maxLines = 1
            )
        }
        if (receiptStatus != null) {
            val (icon, desc, tint, iconSize) = when (receiptStatus) {
                ReadReceiptStatus.SENDING -> Quadruple(Icons.Rounded.Schedule, "Sending", metaColor, 13.dp)
                ReadReceiptStatus.SENT -> Quadruple(Icons.Rounded.Done, "Sent", metaColor, 15.dp)
                ReadReceiptStatus.DELIVERED -> Quadruple(Icons.Rounded.DoneAll, "Delivered", metaColor, 16.dp)
                ReadReceiptStatus.READ -> Quadruple(Icons.Rounded.DoneAll, "Read", readTickColor, 16.dp)
            }
            Icon(
                imageVector = icon,
                contentDescription = desc,
                tint = tint,
                modifier = Modifier
                    .size(iconSize)
                    .testTag("message_receipt_icon_$messageId")
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

