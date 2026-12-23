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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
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
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import com.example.ui.components.ChatRecoveryCodeDialog
import com.example.ui.components.ChatTextSizePreset
import com.example.ui.components.ChatThemeBottomSheet
import com.example.ui.components.ChatThemedBackground
import com.example.ui.components.ChatWallpaperPickerSheet
import com.example.ui.components.MessageSelectionTopBar
import com.example.ui.components.RecoveryDialogTab
import com.example.ui.viewmodel.PulseChatViewModel
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.example.data.local.ChatExtrasState
import com.example.data.local.ChatExtrasStore
import com.example.data.local.MessageReminderEntry
import com.example.data.local.ScheduledMessageEntry
import com.example.notifications.ReminderNotificationScheduler
import com.example.notifications.ScheduledMessageScheduler
import androidx.compose.material.icons.rounded.Poll
import android.os.Build
import com.example.ui.components.AttachmentTile
import com.example.ui.components.ChatDetailAttachmentSheet
import com.example.ui.components.ChatExportHelper
import com.example.ui.components.ChatTimestampAndTicks
import com.example.ui.components.ClickableMessageText
import com.example.ui.components.CreatePollBottomSheet
import com.example.ui.components.GroupMentionSuggestionsBar
import com.example.ui.components.PollMessageBubble
import com.example.ui.components.RichComposerFormattingBar
import com.example.ui.components.ScheduleMessageBottomSheet
import com.example.ui.components.ScheduledMessagesQueueSheet
import com.example.ui.components.applyFormatMarker
import com.example.ui.components.applyMentionSelection
import com.example.ui.components.buildMentionCandidates
import com.example.ui.components.extractActiveMentionQuery
import com.example.ui.components.LocationPinDialog
import com.example.ui.components.MessageReminderSheet
import com.example.ui.components.QuickRepliesBottomSheet
import com.example.ui.components.DisappearingTimerDialog
import com.example.ui.components.DocumentAttachmentContent
import com.example.ui.components.FullScreenImageDialog
import com.example.ui.components.FullReactionEmojiSheet
import com.example.ui.components.InChatSearchBar
import com.example.ui.components.LinkExtractor
import com.example.ui.components.LinkPreviewCard
import com.example.ui.components.MessageReactionActionPopup
import com.example.ui.components.MessageReactionPillsRow
import com.example.ui.components.MessageReadInfoBottomSheet
import com.example.ui.components.MultiPhotoSendSheet
import com.example.ui.components.PinnedMessageBanner
import com.example.ui.components.ReactionDetailsSheet
import com.example.ui.components.ReportDialog
import com.example.ui.components.SafetyNumberDialog
import com.example.ui.components.SharedMediaGallerySheet
import com.example.ui.components.SwipeToReplyContainer
import com.example.ui.components.TypingDots
import com.example.ui.components.TypingIndicatorBubble
import com.example.ui.components.UnreadMessagesPill
import com.example.ui.components.shouldStartNewMessageGroup
import com.example.ui.components.UserAvatar
import com.example.ui.components.VideoAttachmentContent
import com.example.ui.components.ViewOnceMessageBubble
import com.example.ui.components.ViewOncePhotoViewerDialog
import com.example.ui.components.ViewOnceToggleButton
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
import java.io.File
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
    allDiscoverableUsers: List<PublicProfile> = emptyList(),
    replyingTo: ChatMessage?,
    editingMessage: ChatMessage? = null,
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
    onSetEditingMessage: (ChatMessage?) -> Unit = {},
    onSubmitEditMessage: (ChatRoom, ChatMessage, String) -> Unit = { _, _, _ -> },
    onSetForward: (ChatMessage?) -> Unit,
    onSetForwardBatch: (List<ChatMessage>) -> Unit = { list -> list.firstOrNull()?.let(onSetForward) },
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
    recoveryBackupState: PulseChatViewModel.RecoveryBackupUiState = PulseChatViewModel.RecoveryBackupUiState(),
    onGenerateRecoveryCode: ((Result<String>) -> Unit) -> Unit = { it(Result.failure(IllegalStateException("Unavailable"))) },
    onLoadLocalRecoveryCode: ((String?) -> Unit) -> Unit = { it(null) },
    onRestoreWithRecoveryCode: (String, (Boolean, String) -> Unit) -> Unit = { _, cb -> cb(false, "Unavailable") },
    onDeleteChat: (ChatRoom) -> Unit,
    onUpdateChatTheme: (ChatThemePreference?) -> Unit = {},
    onStartVoiceCall: (ChatRoom, PublicProfile) -> Unit = { _, _ -> },
    onStartVideoCall: (ChatRoom, PublicProfile) -> Unit = { _, _ -> },
    onStartDirectChatWithMember: (PublicProfile) -> Unit = {},
    onRenameGroup: (ChatRoom, String) -> Unit = { _, _ -> },
    onUpdateGroupDescription: (ChatRoom, String) -> Unit = { _, _ -> },
    onUpdateGroupAvatar: (ChatRoom, String) -> Unit = { _, _ -> },
    onSetGroupMemberAdmin: (ChatRoom, String, Boolean) -> Unit = { _, _, _ -> },
    onAddGroupMembers: (ChatRoom, List<PublicProfile>) -> Unit = { _, _ -> },
    onRemoveGroupMember: (ChatRoom, String) -> Unit = { _, _ -> },
    onEnsureGroupInviteCode: (ChatRoom, Boolean, (String) -> Unit) -> Unit = { _, _, _ -> },
    onTransferGroupOwnership: (ChatRoom, String) -> Unit = { _, _ -> },
    onLeaveGroup: (ChatRoom) -> Unit = {},
    onSendPoll: (ChatRoom, String, List<String>, Boolean) -> Unit = { _, _, _, _ -> },
    onVotePoll: (String, ChatMessage, Int) -> Unit = { _, _, _ -> },
    onSendViewOnceBitmap: (ChatRoom, Bitmap) -> Unit = { room, bmp -> onSendBitmap(room, bmp, "", false) },
    onSendViewOnceVoice: (
        chat: ChatRoom,
        base64Audio: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        durationMs: Long,
        waveform: List<Int>
    ) -> Unit = { room, b64, name, mime, size, dur, bars ->
        onSendMedia(room, MessageType.VOICE, "", b64, name, mime, size, dur, bars)
    },
    onConsumeViewOnce: (
        chatId: String,
        messageId: String,
        onResult: (Result<Boolean>) -> Unit
    ) -> Unit = { _, _, cb -> cb(Result.failure(UnsupportedOperationException("View once unavailable"))) },
    onEvictDecryptedMessage: (String) -> Unit = {},
    onNotify: (String) -> Unit
) {
    var showEmojiBar by remember { mutableStateOf(false) }
    var showInChatSearch by remember { mutableStateOf(false) }
    var inChatSearchQuery by remember { mutableStateOf("") }
    var activeSearchMatchIdx by remember { mutableIntStateOf(0) }
    var showSharedMediaSheet by remember { mutableStateOf(false) }
    var showChatInfo by remember { mutableStateOf(false) }
    var selectedMessageIds by remember(chatId) { mutableStateOf(emptySet<String>()) }
    var showQuickRepliesSheet by remember { mutableStateOf(false) }
    var showLocationPinDialog by remember { mutableStateOf(false) }
    var reminderTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }

    BackHandler {
        when {
            selectedMessageIds.isNotEmpty() -> selectedMessageIds = emptySet()
            showChatInfo -> showChatInfo = false
            showInChatSearch -> {
                showInChatSearch = false
                inChatSearchQuery = ""
                activeSearchMatchIdx = 0
            }
            editingMessage != null -> onSetEditingMessage(null)
            showEmojiBar -> showEmojiBar = false
            else -> onBack()
        }
    }

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val composerFocusRequester = remember { FocusRequester() }
    val emojiStickerStore = remember(context) { EmojiStickerStore(context.applicationContext) }
    val emojiStickerPrefs by emojiStickerStore.state.collectAsStateWithLifecycle()
    val chatExtrasStore = remember(context) { ChatExtrasStore(context.applicationContext) }
    val chatExtras by chatExtrasStore.observe(currentUserId).collectAsStateWithLifecycle(ChatExtrasState())
    val chatTextSize = remember(chatExtras.chatTextSizePreset) {
        ChatTextSizePreset.fromKey(chatExtras.chatTextSizePreset)
    }
    val listState = rememberLazyListState()
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    val useClassicLightChat = chatTheme.accent == ChatAccentOption.CLASSIC
    val useClassicWallpaper = chatTheme.background == ChatBackgroundOption.CLASSIC_DOODLE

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
    var showCreatePollSheet by remember { mutableStateOf(false) }
    var showFormattingBar by remember { mutableStateOf(false) }
    var showScheduleSheet by remember { mutableStateOf(false) }
    var showScheduledQueueSheet by remember { mutableStateOf(false) }
    var editingScheduledEntry by remember { mutableStateOf<ScheduledMessageEntry?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            onNotify("Reminder saved. Enable notifications in Settings for alerts.")
        }
    }
    var showHeaderMenu by remember { mutableStateOf(false) }
    var showCallMenu by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showWallpaperSheet by remember { mutableStateOf(false) }
    var showRecoveryCodeDialog by remember { mutableStateOf(false) }
    var recoveryInitialTab by remember { mutableStateOf(RecoveryDialogTab.RESTORE) }
    var inspectReadInfoMessageId by remember { mutableStateOf<String?>(null) }
    var reactionPickerMessageId by remember { mutableStateOf<String?>(null) }
    var reactionDetailsMessageId by remember { mutableStateOf<String?>(null) }
    var showSafetyNumberDialog by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showBlockConfirmDialog by remember { mutableStateOf(false) }
    var reportTarget by remember { mutableStateOf<Triple<String, String, ReportCategory>?>(null) }
    var reportMessageContext by remember { mutableStateOf<ChatMessage?>(null) }

    LaunchedEffect(editingMessage?.id) {
        if (editingMessage != null) {
            inputText = editingMessage.displayText
            showEmojiBar = false
            runCatching { composerFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    var draftInitializedForChat by remember(chatId) { mutableStateOf(false) }
    LaunchedEffect(chatId, chatExtras.draftByChat) {
        val saved = chatExtras.draftByChat[chatId].orEmpty()
        if (!draftInitializedForChat) {
            if (saved.isNotBlank() && inputText.isEmpty() && editingMessage == null) {
                inputText = saved
            }
            draftInitializedForChat = true
        }
    }
    LaunchedEffect(chatId, inputText, editingMessage) {
        if (!draftInitializedForChat || editingMessage != null || chatId.isBlank()) return@LaunchedEffect
        delay(350L)
        chatExtrasStore.saveDraft(currentUserId, chatId, inputText)
    }

    val currentMessages = (messagesState as? UiState.Success)?.data.orEmpty()
    val leadingHeaderItemCount = (if (isLoadingOlder) 1 else 0) +
        (if (chat != null && (e2eeEnabled || chat.disappearingDurationSeconds > 0L || chat.isArchivedBy(currentUserId))) 1 else 0)
    val searchMatchIndices = remember(currentMessages, inChatSearchQuery) {
        val q = inChatSearchQuery.trim()
        if (q.isEmpty()) emptyList()
        else currentMessages.mapIndexedNotNull { idx, m ->
            if (!m.deleted && m.decryptionError.isBlank() &&
                m.displayText.contains(q, ignoreCase = true)
            ) idx else null
        }
    }
    LaunchedEffect(searchMatchIndices, inChatSearchQuery) {
        if (searchMatchIndices.isEmpty()) {
            activeSearchMatchIdx = 0
        } else if (activeSearchMatchIdx >= searchMatchIndices.size) {
            activeSearchMatchIdx = searchMatchIndices.lastIndex
        }
    }
    val activeSearchMatchMessageId = searchMatchIndices.getOrNull(activeSearchMatchIdx)?.let { idx ->
        currentMessages.getOrNull(idx)?.id
    }
    val scrollToMessage: (String) -> Unit = { targetId ->
        val idx = currentMessages.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            scope.launch {
                listState.animateScrollToItem((leadingHeaderItemCount + idx).coerceAtLeast(0))
            }
        }
    }
    val pinnedMessageInChat = remember(currentMessages, chatExtras.pinnedMessageByChat, chatId) {
        val pinnedId = chatExtras.pinnedMessageByChat[chat?.id ?: chatId] ?: return@remember null
        currentMessages.firstOrNull { it.id == pinnedId && !it.deleted }
    }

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
    var pendingSingleViewOnce by remember { mutableStateOf(false) }
    val pendingMultiBitmaps = remember { mutableStateListOf<Bitmap>() }
    var pendingMultiCaption by remember { mutableStateOf("") }
    var pendingMultiViewOnce by remember { mutableStateOf(false) }

    // View Once runtime viewer & playback state
    var activeViewOnceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var activeViewOnceSender by remember { mutableStateOf("") }
    var activeViewOnceVoiceId by remember { mutableStateOf<String?>(null) }
    var pendingVoiceViewOnce by remember { mutableStateOf(false) }
    val loadingViewOnceIds = remember { mutableStateMapOf<String, Boolean>() }

    // Full-screen viewer state
    var viewerBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var viewerImageUrl by remember { mutableStateOf<String?>(null) }
    var viewerCaption by remember { mutableStateOf("") }
    var viewerIsAi by remember { mutableStateOf(false) }

    // Voice recording & playback
    val voiceRecorder = remember(context) { VoiceRecorderManager(context) }
    val voicePlayer = remember(context) { VoicePlayerManager(context) }
    var isRecording by remember { mutableStateOf(false) }
    var isRecordingPaused by remember { mutableStateOf(false) }
    var previewVoiceFile by remember { mutableStateOf<File?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var previewProgress by remember { mutableFloatStateOf(0f) }
    var recordingDurationMs by remember { mutableLongStateOf(0L) }
    val recordedWaveform = remember { mutableStateListOf<Int>() }

    var playingMessageId by remember { mutableStateOf<String?>(null) }
    var playingProgress by remember { mutableFloatStateOf(0f) }
    var isAudioPlaying by remember { mutableStateOf(false) }
    var voicePlaybackSpeed by remember { mutableFloatStateOf(1f) }
    val pendingSeekByMessageId = remember { mutableStateMapOf<String, Float>() }

    // Protect active View Once voice playback with FLAG_SECURE and restore App Lock policy afterward.
    val hostActivity = context as? android.app.Activity
    DisposableEffect(activeViewOnceVoiceId, hostActivity) {
        if (activeViewOnceVoiceId != null) {
            com.example.WindowSecurityController.setFlagSecure(hostActivity, true)
        }
        onDispose {
            if (activeViewOnceVoiceId != null &&
                !com.example.security.AppLockController.isEnabled() &&
                !com.example.security.AppLockController.isLocked.value
            ) {
                com.example.WindowSecurityController.setFlagSecure(hostActivity, false)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.stopAndDiscard()
            voicePlayer.stop()
            activeViewOnceBitmap = null
            activeViewOnceVoiceId = null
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

    // Recording amplitude & timer loop (smoother 120ms live waveform)
    LaunchedEffect(isRecording, isRecordingPaused, previewVoiceFile) {
        if (isRecording && !isRecordingPaused && previewVoiceFile == null) {
            while (isRecording && !isRecordingPaused && previewVoiceFile == null) {
                delay(120L)
                recordingDurationMs += 120L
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

    // Smooth playback progress updater for both active message bubbles and composer preview
    LaunchedEffect(playingMessageId, isAudioPlaying, isPreviewPlaying) {
        while ((playingMessageId != null && isAudioPlaying) || isPreviewPlaying) {
            delay(50L)
            if (isPreviewPlaying) {
                val (prog, stillPlaying) = voicePlayer.currentProgress("__voice_preview__")
                previewProgress = prog
                isPreviewPlaying = stillPlaying
            } else {
                val id = playingMessageId ?: break
                val (prog, stillPlaying) = voicePlayer.currentProgress(id)
                playingProgress = prog
                isAudioPlaying = stillPlaying
                if (!stillPlaying && prog == 0f) {
                    pendingSeekByMessageId.remove(id)
                    playingMessageId = null
                    if (activeViewOnceVoiceId == id) {
                        activeViewOnceVoiceId = null
                    }
                }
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

    // Pickers & Permissions (zero-permission Android Photo Picker)
    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val decoded = uris.mapNotNull { MediaUtils.uriToBitmap(context, it) }
                if (decoded.isEmpty()) {
                    onNotify("Could not read selected photos")
                } else if (pendingMultiBitmaps.isNotEmpty()) {
                    val remaining = (10 - pendingMultiBitmaps.size).coerceAtLeast(0)
                    pendingMultiBitmaps.addAll(decoded.take(remaining))
                } else if (decoded.size == 1) {
                    pendingPreviewBitmap = decoded.first()
                    pendingCaption = ""
                } else {
                    pendingMultiBitmaps.clear()
                    pendingMultiBitmaps.addAll(decoded.take(10))
                    pendingMultiCaption = ""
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

    val activeChatRoom = chat
    if (showChatInfo && activeChatRoom != null) {
        ChatInfoScreen(
            chat = activeChatRoom,
            currentUserId = currentUserId,
            roomTitle = roomTitle,
            statusSubtitle = statusSubtitle,
            otherProfile = otherProfile,
            peerVisibleOnline = peerVisibleOnline,
            messages = currentMessages,
            usersMap = usersMap,
            allDiscoverableUsers = allDiscoverableUsers,
            starredMessageIds = chatExtras.starredMessageIds,
            chatTheme = chatTheme,
            isMuted = chatExtras.mutedChatIds.contains(activeChatRoom.id),
            isChatLocked = isChatLocked,
            isPeerBlocked = isPeerBlocked,
            accentColor = effectiveAccent,
            onBack = { showChatInfo = false },
            onStartVoiceCall = {
                val target = otherProfile ?: otherUid?.let {
                    PublicProfile(userId = it, displayName = roomTitle)
                }
                if (target != null) onStartVoiceCall(activeChatRoom, target)
            },
            onStartVideoCall = {
                val target = otherProfile ?: otherUid?.let {
                    PublicProfile(userId = it, displayName = roomTitle)
                }
                if (target != null) onStartVideoCall(activeChatRoom, target)
            },
            onOpenSearch = {
                showChatInfo = false
                showInChatSearch = true
            },
            onOpenSharedGallery = { showSharedMediaSheet = true },
            onOpenImage = { imgMsg ->
                if (imgMsg.mediaUrl.isNotBlank()) {
                    viewerImageUrl = imgMsg.mediaUrl
                    viewerBitmap = null
                    viewerCaption = imgMsg.displayText
                    viewerIsAi = imgMsg.messageType == MessageType.AI_IMAGE
                } else {
                    val bmp = MediaUtils.decodeBase64ToBitmap(imgMsg.mediaData)
                    if (bmp != null) {
                        viewerBitmap = bmp
                        viewerImageUrl = null
                        viewerCaption = imgMsg.displayText
                        viewerIsAi = imgMsg.messageType == MessageType.AI_IMAGE
                    }
                }
            },
            onToggleMute = {
                scope.launch {
                    val muted = chatExtrasStore.toggleChatMuted(currentUserId, activeChatRoom.id)
                    onNotify(if (muted) "Notifications muted" else "Notifications unmuted")
                }
            },
            onToggleLock = { onToggleLockChat(activeChatRoom) },
            onTogglePin = { onTogglePin(activeChatRoom) },
            onToggleArchive = { onToggleArchive(activeChatRoom) },
            onOpenWallpaper = { showWallpaperSheet = true },
            onOpenTheme = { showThemeSheet = true },
            onOpenDisappearing = { showDisappearingDialog = true },
            onOpenSafetyNumber = { showSafetyNumberDialog = true },
            onOpenRecoveryCode = {
                recoveryInitialTab = if (recoveryBackupState.isLockedOnThisDevice || recoveryBackupState.isBackupProtected) {
                    RecoveryDialogTab.RESTORE
                } else {
                    RecoveryDialogTab.MANAGE
                }
                showRecoveryCodeDialog = true
            },
            onStartDirectChatWithMember = { profile ->
                showChatInfo = false
                onStartDirectChatWithMember(profile)
            },
            onRenameGroup = { newTitle -> onRenameGroup(activeChatRoom, newTitle) },
            onUpdateGroupDescription = { desc -> onUpdateGroupDescription(activeChatRoom, desc) },
            onUpdateGroupAvatar = { avatarB64 -> onUpdateGroupAvatar(activeChatRoom, avatarB64) },
            onSetGroupMemberAdmin = { uid, promote -> onSetGroupMemberAdmin(activeChatRoom, uid, promote) },
            onAddGroupMembers = { members -> onAddGroupMembers(activeChatRoom, members) },
            onRemoveGroupMember = { uid -> onRemoveGroupMember(activeChatRoom, uid) },
            onEnsureGroupInviteCode = { forceReset, cb ->
                onEnsureGroupInviteCode(activeChatRoom, forceReset, cb)
            },
            onTransferGroupOwnership = { newOwnerUid ->
                onTransferGroupOwnership(activeChatRoom, newOwnerUid)
            },
            onLeaveGroup = {
                showChatInfo = false
                onLeaveGroup(activeChatRoom)
            },
            onNotify = onNotify,
            onToggleBlock = {
                if (isPeerBlocked && otherUid != null) {
                    onUnblockUser(otherUid, roomTitle)
                } else if (otherUid != null) {
                    showBlockConfirmDialog = true
                }
            },
            onOpenReport = {
                if (otherUid != null) {
                    reportMessageContext = null
                    reportTarget = Triple(otherUid, roomTitle, ReportCategory.HARASSMENT)
                }
            },
            onExportChat = {
                ChatExportHelper.shareTranscript(
                    context = context,
                    roomTitle = roomTitle,
                    messages = currentMessages,
                    currentUserId = currentUserId,
                    onResult = onNotify
                )
            },
            onDeleteChat = {
                showChatInfo = false
                onDeleteChat(activeChatRoom)
            }
        )
    } else {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = if (useClassicWallpaper) ChatWallpaperBeige else MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                val selectedMessages = remember(currentMessages, selectedMessageIds) {
                    if (selectedMessageIds.isEmpty()) emptyList()
                    else currentMessages.filter { selectedMessageIds.contains(it.id) }
                }
                if (selectedMessages.isNotEmpty()) {
                    val hasOnlyViewOnce = selectedMessages.all { it.viewOnce }
                    val allStarred = selectedMessages.filterNot { it.viewOnce }.let { nonVo ->
                        nonVo.isNotEmpty() && nonVo.all { chatExtras.starredMessageIds.contains(it.id) }
                    }
                    val canCopyBatch = selectedMessages.any { !it.deleted && !it.viewOnce && it.decryptionError.isBlank() && it.displayText.isNotBlank() }
                    val canForwardBatch = selectedMessages.any { !it.deleted && !it.viewOnce && it.decryptionError.isBlank() }
                    val canDeleteBatch = chat != null && selectedMessages.all { it.senderId == currentUserId && !it.deleted }
                    MessageSelectionTopBar(
                        selectedCount = selectedMessages.size,
                        allStarred = allStarred,
                        canCopy = canCopyBatch,
                        canForward = canForwardBatch,
                        canDelete = canDeleteBatch,
                        containerColor = headerBg,
                        contentColor = headerContent,
                        onClearSelection = { selectedMessageIds = emptySet() },
                        onToggleStarSelected = {
                            if (hasOnlyViewOnce) {
                                onNotify("View once messages cannot be starred")
                                selectedMessageIds = emptySet()
                                return@MessageSelectionTopBar
                            }
                            val targets = selectedMessages.filterNot { it.viewOnce }
                            scope.launch {
                                targets.forEach { target ->
                                    val isCurrentlyStarred = chatExtras.starredMessageIds.contains(target.id)
                                    if (allStarred || !isCurrentlyStarred) {
                                        chatExtrasStore.toggleStar(
                                            userId = currentUserId,
                                            messageId = target.id,
                                            chatId = chat?.id ?: chatId,
                                            chatTitle = roomTitle,
                                            senderName = if (target.senderId == currentUserId) "You" else target.senderName.ifBlank { roomTitle },
                                            previewText = target.displayText
                                        )
                                    }
                                }
                                onNotify(
                                    if (allStarred) "Removed ${targets.size} from starred"
                                    else "Starred ${targets.size} message${if (targets.size == 1) "" else "s"}"
                                )
                                selectedMessageIds = emptySet()
                            }
                        },
                        onCopySelected = {
                            val combined = selectedMessages
                                .filter { !it.deleted && !it.viewOnce && it.decryptionError.isBlank() && it.displayText.isNotBlank() }
                                .joinToString(separator = "\n") { it.displayText }
                            if (combined.isNotBlank()) {
                                clipboardManager.setText(AnnotatedString(combined))
                                onNotify("Copied ${selectedMessages.count { !it.viewOnce }} message${if (selectedMessages.count { !it.viewOnce } == 1) "" else "s"}")
                            }
                            selectedMessageIds = emptySet()
                        },
                        onForwardSelected = {
                            val forwardable = selectedMessages.filter {
                                !it.deleted && !it.viewOnce && it.decryptionError.isBlank()
                            }
                            if (forwardable.isNotEmpty()) {
                                if (forwardable.size == 1) {
                                    onSetForward(forwardable.first())
                                } else {
                                    onSetForwardBatch(forwardable)
                                }
                            }
                            selectedMessageIds = emptySet()
                        },
                        onDeleteSelected = {
                            val activeRoom = chat
                            if (activeRoom != null) {
                                val count = selectedMessages.size
                                selectedMessages.forEach { target ->
                                    onDeleteMessage(activeRoom.id, target.id)
                                }
                                onNotify("Deleted $count message${if (count == 1) "" else "s"}")
                            }
                            selectedMessageIds = emptySet()
                        }
                    )
                } else {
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
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = chat != null) { showChatInfo = true }
                                .padding(end = 6.dp)
                                .testTag("chat_header_info_button")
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
                                        text = { Text("Search in chat") },
                                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                        onClick = {
                                            showHeaderMenu = false
                                            showInChatSearch = true
                                        },
                                        modifier = Modifier.testTag("chat_search_menu_item")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Media, docs & links") },
                                        leadingIcon = { Icon(Icons.Rounded.PermMedia, contentDescription = null) },
                                        onClick = {
                                            showHeaderMenu = false
                                            showSharedMediaSheet = true
                                        },
                                        modifier = Modifier.testTag("chat_media_gallery_menu_item")
                                    )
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
                                        text = { Text("Chat wallpaper") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.Wallpaper,
                                                contentDescription = null,
                                                tint = effectiveAccent
                                            )
                                        },
                                        onClick = {
                                            showHeaderMenu = false
                                            showWallpaperSheet = true
                                        },
                                        modifier = Modifier.testTag("chat_wallpaper_button")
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
                                        text = { Text("Export chat transcript") },
                                        leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                        onClick = {
                                            showHeaderMenu = false
                                            ChatExportHelper.shareTranscript(
                                                context = context,
                                                roomTitle = roomTitle,
                                                messages = currentMessages,
                                                currentUserId = currentUserId,
                                                onResult = onNotify
                                            )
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
                }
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
                androidx.compose.animation.AnimatedVisibility(visible = showInChatSearch) {
                    InChatSearchBar(
                        query = inChatSearchQuery,
                        matchCount = searchMatchIndices.size,
                        activeMatchIndex = activeSearchMatchIdx,
                        accentColor = effectiveAccent,
                        onQueryChange = { q ->
                            inChatSearchQuery = q
                            activeSearchMatchIdx = 0
                            val firstIdx = currentMessages.indexOfFirst { m ->
                                q.trim().isNotEmpty() && !m.deleted && m.decryptionError.isBlank() &&
                                    m.displayText.contains(q.trim(), ignoreCase = true)
                            }
                            if (firstIdx >= 0) {
                                scope.launch {
                                    listState.animateScrollToItem((leadingHeaderItemCount + firstIdx).coerceAtLeast(0))
                                }
                            }
                        },
                        onPreviousMatch = {
                            if (searchMatchIndices.isNotEmpty()) {
                                val next = if (activeSearchMatchIdx <= 0) searchMatchIndices.lastIndex else activeSearchMatchIdx - 1
                                activeSearchMatchIdx = next
                                val msgIdx = searchMatchIndices[next]
                                scope.launch {
                                    listState.animateScrollToItem((leadingHeaderItemCount + msgIdx).coerceAtLeast(0))
                                }
                            }
                        },
                        onNextMatch = {
                            if (searchMatchIndices.isNotEmpty()) {
                                val next = if (activeSearchMatchIdx >= searchMatchIndices.lastIndex) 0 else activeSearchMatchIdx + 1
                                activeSearchMatchIdx = next
                                val msgIdx = searchMatchIndices[next]
                                scope.launch {
                                    listState.animateScrollToItem((leadingHeaderItemCount + msgIdx).coerceAtLeast(0))
                                }
                            }
                        },
                        onClose = {
                            showInChatSearch = false
                            inChatSearchQuery = ""
                            activeSearchMatchIdx = 0
                        }
                    )
                }
                androidx.compose.animation.AnimatedVisibility(visible = !showInChatSearch && pinnedMessageInChat != null) {
                    pinnedMessageInChat?.let { pinnedMsg ->
                        val pinnedPreview = pinnedMsg.displayText.ifBlank {
                            when (pinnedMsg.messageType) {
                                MessageType.IMAGE, MessageType.AI_IMAGE -> "Photo"
                                MessageType.VIDEO -> "Video"
                                MessageType.VOICE -> "Voice note"
                                MessageType.DOCUMENT -> pinnedMsg.mediaFileName.ifBlank { "Document" }
                                else -> "Pinned message"
                            }
                        }
                        PinnedMessageBanner(
                            message = pinnedMsg,
                            previewText = pinnedPreview,
                            accentColor = effectiveAccent,
                            onJumpToMessage = { scrollToMessage(pinnedMsg.id) },
                            onUnpin = {
                                scope.launch {
                                    chatExtrasStore.unpinMessage(currentUserId, chat?.id ?: chatId)
                                }
                            }
                        )
                    }
                }
                val chatScheduledMessages = remember(chatExtras.scheduledMessagesById, chat?.id, chatId) {
                    val activeId = chat?.id ?: chatId
                    chatExtras.scheduledMessagesById.values
                        .filter { it.chatId == activeId }
                        .sortedBy { it.scheduledAtEpochMs }
                }
                LaunchedEffect(chatScheduledMessages, chat?.id) {
                    val activeRoom = chat ?: return@LaunchedEffect
                    while (chatScheduledMessages.isNotEmpty()) {
                        val now = System.currentTimeMillis()
                        val due = chatScheduledMessages.filter { it.scheduledAtEpochMs <= now }
                        if (due.isNotEmpty()) {
                            due.forEach { entry ->
                                onSendText(activeRoom, entry.text)
                                chatExtrasStore.deleteScheduledMessage(currentUserId, entry.id)
                                ScheduledMessageScheduler.cancel(context, entry.id)
                            }
                            onNotify(
                                if (due.size == 1) "Scheduled message sent"
                                else "${due.size} scheduled messages sent"
                            )
                            break
                        }
                        delay(10_000L)
                    }
                }
                if (chatScheduledMessages.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showScheduledQueueSheet = true }
                            .testTag("scheduled_messages_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = effectiveAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${chatScheduledMessages.size} scheduled message${if (chatScheduledMessages.size == 1) "" else "s"} queued",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "View",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = effectiveAccent
                            )
                        }
                    }
                }
                val hasLockedMessages = remember(messagesState) {
                    (messagesState as? UiState.Success)?.data?.any {
                        !it.deleted && it.decryptionError.contains("another device", ignoreCase = true)
                    } == true
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = hasLockedMessages || recoveryBackupState.isLockedOnThisDevice
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                recoveryInitialTab = if (recoveryBackupState.isLockedOnThisDevice || recoveryBackupState.isBackupProtected) {
                                    RecoveryDialogTab.RESTORE
                                } else {
                                    RecoveryDialogTab.MANAGE
                                }
                                showRecoveryCodeDialog = true
                            }
                            .testTag("chat_recovery_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (recoveryBackupState.isLockedOnThisDevice) {
                                    "Protected chat backup found. Tap to enter your recovery code."
                                } else {
                                    "Some older messages are locked on another device."
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (recoveryBackupState.isLockedOnThisDevice || recoveryBackupState.isBackupProtected) "Recover" else "Protect",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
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
                                            val hasTail = shouldStartNewMessageGroup(
                                                prev = prevMsg,
                                                current = msg,
                                                showDatePill = showDatePill,
                                                showUnreadPill = showUnreadPill
                                            )
                                            val topGap = if (hasTail) 8.dp else 2.dp

                                            val msgDisplayText = msg.displayText
                                            val isMsgEdited = msg.isEditedMessage || chatExtras.editedMessageIds.contains(msg.id)
                                            val isMsgStarred = chatExtras.starredMessageIds.contains(msg.id)
                                            val isMsgPinned = pinnedMessageInChat?.id == msg.id
                                            val isSearchActiveMatch = showInChatSearch && activeSearchMatchMessageId == msg.id
                                            val firstMsgLink = remember(msg.id, msgDisplayText) {
                                                if (!msg.deleted && msg.decryptionError.isBlank()) {
                                                    LinkExtractor.extractFirstUrl(msgDisplayText)
                                                } else null
                                            }
                                            val linkSafety = remember(msg.id, msgDisplayText) {
                                                SpamProtectionEngine.analyzeLinks(msgDisplayText)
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
                                                firstMsgLink == null &&
                                                !linkSafety.hasSuspiciousLinks &&
                                                (isFromMe || chat?.isGroup != true) &&
                                                !msgDisplayText.contains('\n') &&
                                                msgDisplayText.length <= (if (isMsgEdited || isMsgStarred) 16 else 24)

                                            val isMsgSelected = selectedMessageIds.contains(msg.id)
                                            val isSelectionMode = selectedMessageIds.isNotEmpty()
                                            SwipeToReplyContainer(
                                                enabled = !msg.deleted && chat != null && !isSelectionMode,
                                                swipeLeftToReply = isFromMe,
                                                onReply = { onSetReply(msg) }
                                            ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .then(
                                                        if (isMsgSelected) {
                                                            Modifier.background(effectiveAccent.copy(alpha = 0.16f))
                                                        } else Modifier
                                                    )
                                                    .then(
                                                        if (isSelectionMode) {
                                                            Modifier.clickable {
                                                                selectedMessageIds = if (isMsgSelected) {
                                                                    selectedMessageIds - msg.id
                                                                } else {
                                                                    selectedMessageIds + msg.id
                                                                }
                                                            }
                                                        } else Modifier
                                                    )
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
                                                                    if (isSelectionMode) {
                                                                        selectedMessageIds = if (isMsgSelected) {
                                                                            selectedMessageIds - msg.id
                                                                        } else {
                                                                            selectedMessageIds + msg.id
                                                                        }
                                                                    } else if (!msg.deleted && !msg.viewOnce && msg.decryptionError.isBlank() &&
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
                                                                onLongClick = {
                                                                    if (isSelectionMode) {
                                                                        selectedMessageIds = if (isMsgSelected) {
                                                                            selectedMessageIds - msg.id
                                                                        } else {
                                                                            selectedMessageIds + msg.id
                                                                        }
                                                                    } else {
                                                                        msgMenuExpanded = true
                                                                    }
                                                                }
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
                                                            val isPhoneOnly = remember(msgDisplayText) {
                                                                isPurePhoneNumberMessage(msgDisplayText)
                                                            }
                                                            val linkHighlightColor = if (isFromMe && !useClassicLightChat) Color.White else effectiveAccent
                                                            val matchBg = if (isSearchActiveMatch) Color(0xFFFFD54F) else Color(0xFFFFF59D).copy(alpha = 0.72f)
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
                                                                        text = msgDisplayText,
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
                                                                    ClickableMessageText(
                                                                        text = msgDisplayText,
                                                                        searchQuery = if (showInChatSearch) inChatSearchQuery else "",
                                                                        isOutgoing = isFromMe,
                                                                        textColor = textColor,
                                                                        linkColor = linkHighlightColor,
                                                                        highlightBg = matchBg,
                                                                        highlightFg = Color(0xFF1A1A1A),
                                                                        style = MaterialTheme.typography.bodyLarge.copy(
                                                                            fontSize = chatTextSize.bodySp.sp,
                                                                            lineHeight = chatTextSize.lineHeightSp.sp
                                                                        ),
                                                                        modifier = Modifier.weight(1f, fill = false)
                                                                    )
                                                                }
                                                                Spacer(modifier = Modifier.width(10.dp))
                                                                ChatTimestampAndTicks(
                                                                    timeStr = timeStr,
                                                                    isEncrypted = false,
                                                                    hasExpiry = msg.expiresAtEpochMs > 0L,
                                                                    isEdited = isMsgEdited,
                                                                    isStarred = isMsgStarred,
                                                                    hasReminder = chatExtras.remindersByMessageId.containsKey(msg.id),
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
                                                                    Column(
                                                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                                                        modifier = Modifier.testTag("decryption_error_${msg.id}")
                                                                    ) {
                                                                        Row(
                                                                            verticalAlignment = Alignment.CenterVertically,
                                                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                                                        if (msg.decryptionError.contains("another device", ignoreCase = true)) {
                                                                            Surface(
                                                                                shape = RoundedCornerShape(999.dp),
                                                                                color = effectiveAccent.copy(alpha = 0.14f),
                                                                                modifier = Modifier
                                                                                    .clickable {
                                                                                        recoveryInitialTab = RecoveryDialogTab.RESTORE
                                                                                        showRecoveryCodeDialog = true
                                                                                    }
                                                                                    .testTag("recover_msg_button_${msg.id}")
                                                                            ) {
                                                                                Text(
                                                                                    text = "Recover with code",
                                                                                    style = MaterialTheme.typography.labelSmall,
                                                                                    fontWeight = FontWeight.SemiBold,
                                                                                    color = effectiveAccent,
                                                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                                                )
                                                                            }
                                                                        }
                                                                    }
                                                                } else {
                                                                    when (msg.messageType) {
                                                                        MessageType.IMAGE, MessageType.AI_IMAGE -> {
                                                                            if (msg.viewOnce) {
                                                                                val isConsumedForMe = msg.isViewOnceConsumedFor(
                                                                                    currentUid = currentUserId,
                                                                                    locallyConsumedIds = chatExtras.consumedViewOnceMessageIds
                                                                                )
                                                                                val isOpening = loadingViewOnceIds[msg.id] == true
                                                                                ViewOnceMessageBubble(
                                                                                    message = msg,
                                                                                    isFromMe = isFromMe,
                                                                                    isConsumedForViewer = isConsumedForMe,
                                                                                    isLoading = isOpening,
                                                                                    isPlayingVoice = false,
                                                                                    playingProgress = 0f,
                                                                                    accentColor = effectiveAccent,
                                                                                    textColor = textColor,
                                                                                    metaColor = metaColor,
                                                                                    onOpen = {
                                                                                        val activeRoom = chat ?: return@ViewOnceMessageBubble
                                                                                        if (isFromMe) {
                                                                                            onNotify("You sent this View Once photo")
                                                                                            return@ViewOnceMessageBubble
                                                                                        }
                                                                                        if (!msg.canOpenViewOnce(currentUserId, chatExtras.consumedViewOnceMessageIds)) {
                                                                                            onNotify("This photo has already been opened")
                                                                                            return@ViewOnceMessageBubble
                                                                                        }
                                                                                        if (loadingViewOnceIds[msg.id] == true) return@ViewOnceMessageBubble
                                                                                        loadingViewOnceIds[msg.id] = true
                                                                                        scope.launch {
                                                                                            val decodedBmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                                                                                MediaUtils.decodeBase64ToBitmap(msg.mediaData)
                                                                                            }
                                                                                            if (decodedBmp == null) {
                                                                                                loadingViewOnceIds.remove(msg.id)
                                                                                                onNotify("Unable to open photo right now. Please try again.")
                                                                                                return@launch
                                                                                            }
                                                                                            onConsumeViewOnce(activeRoom.id, msg.id) { res ->
                                                                                                loadingViewOnceIds.remove(msg.id)
                                                                                                res.onSuccess { newlyConsumed ->
                                                                                                    scope.launch {
                                                                                                        chatExtrasStore.markViewOnceConsumed(currentUserId, msg.id)
                                                                                                    }
                                                                                                    onEvictDecryptedMessage(msg.id)
                                                                                                    if (newlyConsumed) {
                                                                                                        activeViewOnceSender = msg.senderName.ifBlank { roomTitle }
                                                                                                        activeViewOnceBitmap = decodedBmp
                                                                                                    } else {
                                                                                                        onNotify("This photo has already been opened")
                                                                                                    }
                                                                                                }.onFailure {
                                                                                                    onNotify("Could not open View Once photo. Check your connection and try again.")
                                                                                                }
                                                                                            }
                                                                                        }
                                                                                    }
                                                                                )
                                                                            } else {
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
                                                                                }
                                                                            }
                                                                            if (msgDisplayText.isNotBlank()) {
                                                                                val linkHighlightColor = if (isFromMe && !useClassicLightChat) Color.White else effectiveAccent
                                                                                val matchBg = if (isSearchActiveMatch) Color(0xFFFFD54F) else Color(0xFFFFF59D).copy(alpha = 0.72f)
                                                                                ClickableMessageText(
                                                                                    text = msgDisplayText,
                                                                                    searchQuery = if (showInChatSearch) inChatSearchQuery else "",
                                                                                    isOutgoing = isFromMe,
                                                                                    textColor = textColor,
                                                                                    linkColor = linkHighlightColor,
                                                                                    highlightBg = matchBg,
                                                                                    highlightFg = Color(0xFF1A1A1A),
                                                                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp)
                                                                                )
                                                                            }
                                                                            }
                                                                        }
                                                                        MessageType.VOICE -> {
                                                                            if (msg.viewOnce) {
                                                                                val isConsumedForMe = msg.isViewOnceConsumedFor(
                                                                                    currentUid = currentUserId,
                                                                                    locallyConsumedIds = chatExtras.consumedViewOnceMessageIds
                                                                                )
                                                                                val isOpening = loadingViewOnceIds[msg.id] == true
                                                                                val isThisVoPlaying = activeViewOnceVoiceId == msg.id && isAudioPlaying
                                                                                ViewOnceMessageBubble(
                                                                                    message = msg,
                                                                                    isFromMe = isFromMe,
                                                                                    isConsumedForViewer = isConsumedForMe,
                                                                                    isLoading = isOpening,
                                                                                    isPlayingVoice = isThisVoPlaying,
                                                                                    playingProgress = if (playingMessageId == msg.id) playingProgress else 0f,
                                                                                    accentColor = effectiveAccent,
                                                                                    textColor = textColor,
                                                                                    metaColor = metaColor,
                                                                                    onOpen = {
                                                                                        val activeRoom = chat ?: return@ViewOnceMessageBubble
                                                                                        if (isFromMe) {
                                                                                            onNotify("You sent this View Once voice message")
                                                                                            return@ViewOnceMessageBubble
                                                                                        }
                                                                                        if (activeViewOnceVoiceId == msg.id) {
                                                                                            onNotify("View once voice playback cannot be paused, sought, or replayed")
                                                                                            return@ViewOnceMessageBubble
                                                                                        }
                                                                                        if (voicePlayer.isOneShotPlaying() || activeViewOnceVoiceId != null) {
                                                                                            onNotify("Finish listening to the current View Once voice message first")
                                                                                            return@ViewOnceMessageBubble
                                                                                        }
                                                                                        if (!msg.canOpenViewOnce(currentUserId, chatExtras.consumedViewOnceMessageIds)) {
                                                                                            onNotify("This voice message has already been listened to")
                                                                                            return@ViewOnceMessageBubble
                                                                                        }
                                                                                        if (loadingViewOnceIds[msg.id] == true) return@ViewOnceMessageBubble
                                                                                        loadingViewOnceIds[msg.id] = true
                                                                                        isPreviewPlaying = false
                                                                                        voicePlayer.stop()
                                                                                        scope.launch {
                                                                                            val tempAudio = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                                                                voicePlayer.prepareTempAudioFile(msg.id, msg.mediaData)
                                                                                            }
                                                                                            if (tempAudio == null) {
                                                                                                loadingViewOnceIds.remove(msg.id)
                                                                                                onNotify("Unable to load voice message right now. Please try again.")
                                                                                                return@launch
                                                                                            }
                                                                                            onConsumeViewOnce(activeRoom.id, msg.id) { res ->
                                                                                                loadingViewOnceIds.remove(msg.id)
                                                                                                res.onSuccess { newlyConsumed ->
                                                                                                    scope.launch {
                                                                                                        chatExtrasStore.markViewOnceConsumed(currentUserId, msg.id)
                                                                                                    }
                                                                                                    onEvictDecryptedMessage(msg.id)
                                                                                                    if (newlyConsumed) {
                                                                                                        activeViewOnceVoiceId = msg.id
                                                                                                        voicePlayer.playOnceAuthorizedFile(
                                                                                                            messageId = msg.id,
                                                                                                            tempFile = tempAudio,
                                                                                                            onStateChanged = { activeId, prog, playing ->
                                                                                                                playingMessageId = activeId
                                                                                                                playingProgress = prog
                                                                                                                isAudioPlaying = playing
                                                                                                                if (activeId == null) {
                                                                                                                    activeViewOnceVoiceId = null
                                                                                                                }
                                                                                                            },
                                                                                                            onFinished = {
                                                                                                                activeViewOnceVoiceId = null
                                                                                                                playingMessageId = null
                                                                                                                playingProgress = 0f
                                                                                                                isAudioPlaying = false
                                                                                                                onNotify("Voice message listened")
                                                                                                            }
                                                                                                        )
                                                                                                    } else {
                                                                                                        runCatching { tempAudio.delete() }
                                                                                                        onNotify("This voice message has already been listened to")
                                                                                                    }
                                                                                                }.onFailure {
                                                                                                    runCatching { tempAudio.delete() }
                                                                                                    onNotify("Could not open voice message. Check your connection and try again.")
                                                                                                }
                                                                                            }
                                                                                        }
                                                                                    }
                                                                                )
                                                                            } else {
                                                                            val isThisActive = playingMessageId == msg.id
                                                                            val shownBubbleProgress = if (isThisActive) {
                                                                                playingProgress
                                                                            } else {
                                                                                pendingSeekByMessageId[msg.id] ?: 0f
                                                                            }
                                                                            VoiceNoteContent(
                                                                                message = msg,
                                                                                isFromMe = isFromMe,
                                                                                isPlaying = isThisActive && isAudioPlaying,
                                                                                progress = shownBubbleProgress,
                                                                                onTogglePlay = {
                                                                                    if (voicePlayer.isOneShotPlaying() || activeViewOnceVoiceId != null) {
                                                                                        onNotify("Finish listening to the View Once voice message first")
                                                                                        return@VoiceNoteContent
                                                                                    }
                                                                                    isPreviewPlaying = false
                                                                                    val startAt = if (isThisActive) {
                                                                                        playingProgress
                                                                                    } else {
                                                                                        pendingSeekByMessageId[msg.id] ?: 0f
                                                                                    }
                                                                                    voicePlayer.playOrToggle(
                                                                                        messageId = msg.id,
                                                                                        base64Audio = msg.mediaData,
                                                                                        speed = voicePlaybackSpeed,
                                                                                        initialProgress = startAt
                                                                                    ) { activeId, prog, playing ->
                                                                                        playingMessageId = activeId
                                                                                        playingProgress = prog
                                                                                        isAudioPlaying = playing
                                                                                        if (activeId == null) {
                                                                                            pendingSeekByMessageId.remove(msg.id)
                                                                                        } else if (playing) {
                                                                                            pendingSeekByMessageId.remove(msg.id)
                                                                                        }
                                                                                    }
                                                                                },
                                                                                activeColorOverride = if (useClassicLightChat) ChatAccentGreen else textColor,
                                                                                playbackSpeed = voicePlaybackSpeed,
                                                                                onCycleSpeed = {
                                                                                    val next = when {
                                                                                        voicePlaybackSpeed < 1.25f -> 1.5f
                                                                                        voicePlaybackSpeed < 1.75f -> 2f
                                                                                        else -> 1f
                                                                                    }
                                                                                    voicePlaybackSpeed = next
                                                                                    voicePlayer.setPlaybackSpeed(next)
                                                                                },
                                                                                onSeekTo = { fraction ->
                                                                                    val clamped = fraction.coerceIn(0f, 1f)
                                                                                    if (playingMessageId == msg.id) {
                                                                                        val updated = voicePlayer.seekToFraction(msg.id, clamped)
                                                                                        playingProgress = updated
                                                                                        pendingSeekByMessageId[msg.id] = updated
                                                                                    } else {
                                                                                        pendingSeekByMessageId[msg.id] = clamped
                                                                                    }
                                                                                }
                                                                            )
                                                                            }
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
                                                                            val linkHighlightColor = if (isFromMe && !useClassicLightChat) Color.White else effectiveAccent
                                                                            val matchBg = if (isSearchActiveMatch) Color(0xFFFFD54F) else Color(0xFFFFF59D).copy(alpha = 0.72f)
                                                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                                                ClickableMessageText(
                                                                                    text = msgDisplayText,
                                                                                    searchQuery = if (showInChatSearch) inChatSearchQuery else "",
                                                                                    isOutgoing = isFromMe,
                                                                                    textColor = textColor,
                                                                                    linkColor = linkHighlightColor,
                                                                                    highlightBg = matchBg,
                                                                                    highlightFg = Color(0xFF1A1A1A),
                                                                                    style = MaterialTheme.typography.bodyLarge.copy(
                                                                                        fontSize = chatTextSize.bodySp.sp,
                                                                                        lineHeight = chatTextSize.lineHeightSp.sp
                                                                                    )
                                                                                )
                                                                                if (firstMsgLink != null) {
                                                                                    LinkPreviewCard(
                                                                                        link = firstMsgLink,
                                                                                        isInsideOutgoingBubble = isFromMe && !useClassicLightChat,
                                                                                        accentColor = effectiveAccent
                                                                                    )
                                                                                }
                                                                            }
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
                                                                        MessageType.POLL -> {
                                                                            PollMessageBubble(
                                                                                message = msg,
                                                                                currentUserId = currentUserId,
                                                                                accentColor = effectiveAccent,
                                                                                textColor = textColor,
                                                                                metaColor = metaColor,
                                                                                isOutgoing = isFromMe && !useClassicLightChat,
                                                                                onVoteOption = { optionIdx ->
                                                                                    chat?.let { activeRoom ->
                                                                                        onVotePoll(activeRoom.id, msg, optionIdx)
                                                                                    }
                                                                                }
                                                                            )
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
                                                                    isEdited = isMsgEdited,
                                                                    isStarred = isMsgStarred,
                                                                    hasReminder = chatExtras.remindersByMessageId.containsKey(msg.id),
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

                                                    // Interactive Reactions Row (tap to toggle, long-press to inspect who reacted)
                                                    if (msg.reactions.isNotEmpty() && chat != null) {
                                                        MessageReactionPillsRow(
                                                            reactions = msg.reactions,
                                                            currentUserId = currentUserId,
                                                            isFromMe = isFromMe,
                                                            useClassicLightStyle = useClassicLightChat,
                                                            onToggleEmoji = { emoji ->
                                                                onToggleReaction(chat.id, msg, emoji)
                                                            },
                                                            onInspectReactions = {
                                                                reactionDetailsMessageId = msg.id
                                                            }
                                                        )
                                                    }

                                                    if (!msg.deleted && chat != null) {
                                                        MessageReactionActionPopup(
                                                            expanded = msgMenuExpanded,
                                                            isFromMe = isFromMe,
                                                            canForward = !msg.viewOnce && msg.decryptionError.isBlank(),
                                                            canCopy = !msg.viewOnce && msg.decryptionError.isBlank() && msgDisplayText.isNotBlank(),
                                                            canEdit = isFromMe &&
                                                                !msg.viewOnce &&
                                                                msg.messageType == MessageType.TEXT &&
                                                                msg.decryptionError.isBlank() &&
                                                                !msg.isServerManagedEncrypted,
                                                            isStarred = isMsgStarred,
                                                            isPinned = isMsgPinned,
                                                            currentUserReaction = msg.reactions[currentUserId],
                                                            onDismiss = { msgMenuExpanded = false },
                                                            onSelectReaction = { emoji ->
                                                                onToggleReaction(chat.id, msg, emoji)
                                                            },
                                                            onOpenFullPicker = {
                                                                reactionPickerMessageId = msg.id
                                                            },
                                                            onReply = { onSetReply(msg) },
                                                            onCopy = {
                                                                clipboardManager.setText(AnnotatedString(msgDisplayText))
                                                                onNotify("Message copied")
                                                            },
                                                            onEdit = { onSetEditingMessage(msg) },
                                                            onToggleStar = if (msg.viewOnce) null else ({
                                                                scope.launch {
                                                                    val starred = chatExtrasStore.toggleStar(
                                                                        userId = currentUserId,
                                                                        messageId = msg.id,
                                                                        chatId = chat.id,
                                                                        chatTitle = roomTitle,
                                                                        senderName = if (isFromMe) "You" else msg.senderName.ifBlank { roomTitle },
                                                                        previewText = msgDisplayText
                                                                    )
                                                                    onNotify(if (starred) "Message starred" else "Removed from starred")
                                                                }
                                                            }),
                                                            onTogglePin = if (msg.viewOnce) null else ({
                                                                scope.launch {
                                                                    val pinned = chatExtrasStore.togglePinnedMessage(currentUserId, chat.id, msg.id)
                                                                    onNotify(if (pinned) "Message pinned" else "Message unpinned")
                                                                }
                                                            }),
                                                            onForward = { onSetForward(msg) },
                                                            onRemind = if (msg.viewOnce) null else ({ reminderTargetMessage = msg }),
                                                            onSelect = { selectedMessageIds = selectedMessageIds + msg.id },
                                                            onMessageInfo = { inspectReadInfoMessageId = msg.id },
                                                            onDelete = { onDeleteMessage(chat.id, msg.id) },
                                                            onReport = {
                                                                reportMessageContext = msg
                                                                reportTarget = Triple(
                                                                    msg.senderId,
                                                                    msg.senderName.ifBlank { roomTitle },
                                                                    ReportCategory.INAPPROPRIATE_CONTENT
                                                                )
                                                            },
                                                            onReportSpam = {
                                                                reportMessageContext = msg
                                                                reportTarget = Triple(
                                                                    msg.senderId,
                                                                    msg.senderName.ifBlank { roomTitle },
                                                                    ReportCategory.SPAM
                                                                )
                                                            }
                                                        )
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

                    val showScrollToBottom by remember {
                        derivedStateOf {
                            val total = listState.layoutInfo.totalItemsCount
                            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            total > 0 && lastVisible < total - 2
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showScrollToBottom,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 12.dp)
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            SmallFloatingActionButton(
                                onClick = {
                                    scope.launch {
                                        val lastIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                                        listState.animateScrollToItem(lastIdx)
                                    }
                                },
                                shape = CircleShape,
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = effectiveAccent,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("chat_scroll_to_bottom_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Scroll to latest messages"
                                )
                            }
                            if (initialUnreadCount > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = effectiveAccent,
                                    modifier = Modifier.padding(top = 2.dp, end = 2.dp)
                                ) {
                                    Text(
                                        text = if (initialUnreadCount > 99) "99+" else initialUnreadCount.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = effectiveOnAccent,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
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

                    androidx.compose.animation.AnimatedVisibility(visible = editingMessage != null) {
                        editingMessage?.let { target ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                tonalElevation = 2.dp,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("editing_message_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(30.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(effectiveAccent)
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = null,
                                        tint = effectiveAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Editing message",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = effectiveAccent
                                        )
                                        Text(
                                            text = target.displayText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            inputText = ""
                                            onSetEditingMessage(null)
                                        },
                                        modifier = Modifier.testTag("cancel_edit_message_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Cancel edit"
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (chat?.isGroup == true) {
                        val activeRoom = chat
                        val mentionCandidates = remember(activeRoom.memberUids, activeRoom.memberNames, usersMap, currentUserId) {
                            buildMentionCandidates(
                                memberUids = activeRoom.memberUids,
                                memberNames = activeRoom.memberNames,
                                usersMap = usersMap,
                                currentUserId = currentUserId
                            )
                        }
                        val mentionQuery = remember(inputText) { extractActiveMentionQuery(inputText) }
                        GroupMentionSuggestionsBar(
                            members = mentionCandidates,
                            query = mentionQuery,
                            accentColor = effectiveAccent,
                            onSelectMember = { candidate ->
                                val next = applyMentionSelection(inputText, candidate.displayName)
                                inputText = next
                                onComposerTextChanged(activeRoom.id, next)
                            }
                        )
                    }

                    RichComposerFormattingBar(
                        visible = showFormattingBar,
                        accentColor = effectiveAccent,
                        onApplyMarker = { marker ->
                            val next = applyFormatMarker(inputText, marker)
                            inputText = next
                            chat?.let { room -> onComposerTextChanged(room.id, next) }
                        },
                        onOpenSchedule = {
                            editingScheduledEntry = null
                            showScheduleSheet = true
                        },
                        onDismiss = { showFormattingBar = false }
                    )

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
                        recordingWaveform = recordedWaveform.toList(),
                        isRecordingPaused = isRecordingPaused,
                        isPreviewReady = previewVoiceFile != null,
                        isPreviewPlaying = isPreviewPlaying,
                        previewProgress = previewProgress,
                        onCancelRecording = {
                            voicePlayer.stop()
                            isPreviewPlaying = false
                            previewProgress = 0f
                            previewVoiceFile = null
                            voiceRecorder.stopAndDiscard()
                            isRecording = false
                            isRecordingPaused = false
                            pendingVoiceViewOnce = false
                            recordingDurationMs = 0L
                            recordedWaveform.clear()
                        },
                        onPauseOrResumeRecording = {
                            if (previewVoiceFile == null) {
                                voiceRecorder.stopForPreview()
                                    .onSuccess { (file, totalMs) ->
                                        previewVoiceFile = file
                                        previewProgress = 0f
                                        recordingDurationMs = totalMs
                                        isRecordingPaused = true
                                    }
                                    .onFailure { onNotify("Could not pause recording") }
                            }
                        },
                        onTogglePreviewRecording = {
                            if (voicePlayer.isOneShotPlaying() || activeViewOnceVoiceId != null) {
                                onNotify("Finish listening to the View Once voice message first")
                                return@WhatsAppComposerBar
                            }
                            val file = previewVoiceFile ?: return@WhatsAppComposerBar
                            playingMessageId = null
                            isAudioPlaying = false
                            voicePlayer.playOrToggleFile(
                                fileId = "__voice_preview__",
                                file = file,
                                speed = voicePlaybackSpeed,
                                initialProgress = previewProgress
                            ) { activeId, prog, playing ->
                                isPreviewPlaying = playing && activeId == "__voice_preview__"
                                previewProgress = if (activeId == "__voice_preview__") prog else 0f
                            }
                        },
                        onSeekPreview = { fraction ->
                            previewProgress = voicePlayer.seekToFraction("__voice_preview__", fraction)
                        },
                        onSendRecording = {
                            val room = chat ?: return@WhatsAppComposerBar
                            voicePlayer.stop()
                            isPreviewPlaying = false
                            previewProgress = 0f
                            val sendAsViewOnce = pendingVoiceViewOnce
                            val snapshotBars = recordedWaveform.toList().ifEmpty { listOf(20, 45, 70, 40) }
                            voiceRecorder.stopAndEncode()
                                .onSuccess { (b64, durMs, sizeBytes) ->
                                    isRecording = false
                                    isRecordingPaused = false
                                    pendingVoiceViewOnce = false
                                    previewVoiceFile = null
                                    recordingDurationMs = 0L
                                    recordedWaveform.clear()
                                    initialUnreadFirstId = null
                                    initialUnreadCount = 0
                                    if (sendAsViewOnce) {
                                        onSendViewOnceVoice(
                                            room,
                                            b64,
                                            "voice_once.m4a",
                                            "audio/mp4",
                                            sizeBytes,
                                            durMs,
                                            snapshotBars
                                        )
                                    } else {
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
                                }
                                .onFailure { e ->
                                    isRecording = false
                                    isRecordingPaused = false
                                    pendingVoiceViewOnce = false
                                    previewVoiceFile = null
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
                            val activeEdit = editingMessage
                            if (activeEdit != null) {
                                val trimmedEdit = body.trim()
                                onSubmitEditMessage(room, activeEdit, body)
                                if (trimmedEdit.isNotEmpty() &&
                                    trimmedEdit != activeEdit.displayText.trim() &&
                                    !activeEdit.isServerManagedEncrypted
                                ) {
                                    scope.launch {
                                        chatExtrasStore.markMessageEdited(currentUserId, activeEdit.id)
                                    }
                                }
                            } else {
                                scope.launch {
                                    chatExtrasStore.clearDraft(currentUserId, room.id)
                                }
                                initialUnreadFirstId = null
                                initialUnreadCount = 0
                                onSendText(room, body)
                            }
                        },
                        onStartRecording = {
                            showEmojiBar = false
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                if (voicePlayer.isOneShotPlaying() || activeViewOnceVoiceId != null) {
                                    onNotify("Finish listening to the View Once voice message first")
                                    return@WhatsAppComposerBar
                                }
                                voicePlayer.stop()
                                isPreviewPlaying = false
                                previewProgress = 0f
                                previewVoiceFile = null
                                isRecordingPaused = false
                                pendingVoiceViewOnce = false
                                recordingDurationMs = 0L
                                recordedWaveform.clear()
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
                        applyImePadding = false,
                        viewOnceVoiceEnabled = pendingVoiceViewOnce,
                        onToggleViewOnceVoice = {
                            pendingVoiceViewOnce = !pendingVoiceViewOnce
                        }
                    )
                }
            }
        }
    }
    }

    // Extracted Attachment Action Bottom Sheet
    if (showAttachSheet && chat != null) {
        ChatDetailAttachmentSheet(
            isGroup = chat.isGroup,
            onPickGallery = {
                multiPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onOpenCamera = {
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
            onPickVideo = {
                videoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            },
            onPickDocument = {
                documentPicker.launch(arrayOf("*/*"))
            },
            onOpenLocation = { showLocationPinDialog = true },
            onOpenQuickReply = { showQuickRepliesSheet = true },
            onOpenSchedule = {
                editingScheduledEntry = null
                showScheduleSheet = true
            },
            onToggleFormattingBar = { showFormattingBar = !showFormattingBar },
            onOpenCreatePoll = { showCreatePollSheet = true },
            onDismiss = { showAttachSheet = false }
        )
    }

    if (showScheduleSheet && chat != null) {
        val activeRoom = chat
        ScheduleMessageBottomSheet(
            initialText = inputText,
            existingEntry = editingScheduledEntry,
            chatTitle = roomTitle,
            onConfirm = { text, scheduledAtMs ->
                val id = editingScheduledEntry?.id
                    ?: "sched_${java.util.UUID.randomUUID().toString().replace("-", "").take(16)}"
                val entry = ScheduledMessageEntry(
                    id = id,
                    chatId = activeRoom.id,
                    chatTitle = roomTitle,
                    text = text,
                    scheduledAtEpochMs = scheduledAtMs
                )
                val wasEditing = editingScheduledEntry != null
                showScheduleSheet = false
                editingScheduledEntry = null
                if (!wasEditing && inputText.trim() == text.trim()) {
                    inputText = ""
                    onComposerTextChanged(activeRoom.id, "")
                }
                scope.launch {
                    chatExtrasStore.upsertScheduledMessage(currentUserId, entry)
                    ScheduledMessageScheduler.schedule(context, currentUserId, entry)
                    onNotify(if (wasEditing) "Schedule updated" else "Message scheduled")
                }
            },
            onDismiss = {
                showScheduleSheet = false
                editingScheduledEntry = null
            }
        )
    }

    if (showScheduledQueueSheet && chat != null) {
        val activeRoom = chat
        val queueItems = chatExtras.scheduledMessagesById.values
            .filter { it.chatId == activeRoom.id }
            .sortedBy { it.scheduledAtEpochMs }
        ScheduledMessagesQueueSheet(
            items = queueItems,
            onSendNow = { entry ->
                onSendText(activeRoom, entry.text)
                scope.launch {
                    chatExtrasStore.deleteScheduledMessage(currentUserId, entry.id)
                    ScheduledMessageScheduler.cancel(context, entry.id)
                }
                onNotify("Scheduled message sent")
            },
            onEdit = { entry ->
                showScheduledQueueSheet = false
                editingScheduledEntry = entry
                showScheduleSheet = true
            },
            onCancel = { entry ->
                scope.launch {
                    chatExtrasStore.deleteScheduledMessage(currentUserId, entry.id)
                    ScheduledMessageScheduler.cancel(context, entry.id)
                }
                onNotify("Scheduled message canceled")
            },
            onDismiss = { showScheduledQueueSheet = false }
        )
    }

    if (showCreatePollSheet && chat != null) {
        val activeRoom = chat
        CreatePollBottomSheet(
            onCreatePoll = { question, options, allowMultiple ->
                showCreatePollSheet = false
                onSendPoll(activeRoom, question, options, allowMultiple)
            },
            onDismiss = { showCreatePollSheet = false }
        )
    }

    if (showQuickRepliesSheet && chat != null) {
        QuickRepliesBottomSheet(
            replies = chatExtras.quickReplies,
            onSelectReply = { snippet ->
                inputText = if (inputText.isBlank()) snippet else "$inputText $snippet"
            },
            onAddReply = { snippet ->
                scope.launch {
                    chatExtrasStore.addQuickReply(currentUserId, snippet)
                    onNotify("Quick reply saved")
                }
            },
            onUpdateReply = { oldText, newText ->
                scope.launch {
                    chatExtrasStore.updateQuickReply(currentUserId, oldText, newText)
                    onNotify("Quick reply updated")
                }
            },
            onDeleteReply = { snippet ->
                scope.launch {
                    chatExtrasStore.removeQuickReply(currentUserId, snippet)
                }
            },
            onDismiss = { showQuickRepliesSheet = false }
        )
    }

    if (showLocationPinDialog && chat != null) {
        val room = chat
        LocationPinDialog(
            onSendLocationMessage = { locationText ->
                initialUnreadFirstId = null
                initialUnreadCount = 0
                onSendText(room, locationText)
            },
            onDismiss = { showLocationPinDialog = false }
        )
    }

    val pendingReminderMsg = reminderTargetMessage
    if (pendingReminderMsg != null && chat != null) {
        val room = chat
        val existing = chatExtras.remindersByMessageId[pendingReminderMsg.id]
        MessageReminderSheet(
            previewText = pendingReminderMsg.displayText,
            existingReminderEpochMs = existing?.remindAtEpochMs,
            onSelectReminderTime = { remindAt ->
                val entry = MessageReminderEntry(
                    messageId = pendingReminderMsg.id,
                    chatId = room.id,
                    chatTitle = roomTitle,
                    previewText = pendingReminderMsg.displayText.ifBlank { "Message" },
                    remindAtEpochMs = remindAt
                )
                scope.launch {
                    chatExtrasStore.setMessageReminder(
                        userId = currentUserId,
                        entry = entry
                    )
                    ReminderNotificationScheduler.scheduleReminder(context, currentUserId, entry)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onNotify("Reminder scheduled")
                    }
                }
            },
            onClearReminder = {
                scope.launch {
                    chatExtrasStore.clearMessageReminder(currentUserId, pendingReminderMsg.id)
                    ReminderNotificationScheduler.cancelReminder(context, pendingReminderMsg.id)
                    onNotify("Reminder cleared")
                }
            },
            onDismiss = { reminderTargetMessage = null }
        )
    }

    if (pendingMultiBitmaps.isNotEmpty() && chat != null) {
        MultiPhotoSendSheet(
            bitmaps = pendingMultiBitmaps,
            caption = pendingMultiCaption,
            accentColor = effectiveAccent,
            onAccentColor = effectiveOnAccent,
            onCaptionChange = { pendingMultiCaption = it },
            onRemoveAt = { idx ->
                if (idx in pendingMultiBitmaps.indices) pendingMultiBitmaps.removeAt(idx)
            },
            onAddMore = {
                multiPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            viewOnce = pendingMultiViewOnce,
            onToggleViewOnce = { pendingMultiViewOnce = !pendingMultiViewOnce },
            onSendAll = {
                val room = chat
                val batch = pendingMultiBitmaps.toList()
                val cap = pendingMultiCaption.trim()
                val sendVo = pendingMultiViewOnce
                pendingMultiBitmaps.clear()
                pendingMultiCaption = ""
                pendingMultiViewOnce = false
                initialUnreadFirstId = null
                initialUnreadCount = 0
                batch.forEachIndexed { idx, bmp ->
                    if (sendVo) {
                        onSendViewOnceBitmap(room, bmp)
                    } else {
                        onSendBitmap(room, bmp, if (idx == 0) cap else "", false)
                    }
                }
                onNotify(if (sendVo) "Sending ${batch.size} View Once photos" else "Sending ${batch.size} photos")
            },
            onDismiss = {
                pendingMultiBitmaps.clear()
                pendingMultiCaption = ""
                pendingMultiViewOnce = false
            }
        )
    }

    // Pre-send Image Preview Dialog
    val previewBmp = pendingPreviewBitmap
    if (previewBmp != null && chat != null) {
        AlertDialog(
            onDismissRequest = {
                pendingPreviewBitmap = null
                pendingSingleViewOnce = false
            },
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = pendingCaption,
                            onValueChange = { pendingCaption = it },
                            enabled = !pendingSingleViewOnce,
                            label = {
                                Text(
                                    if (pendingSingleViewOnce) "View once hides caption"
                                    else "Add a caption..."
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        ViewOnceToggleButton(
                            enabled = pendingSingleViewOnce,
                            accentColor = effectiveAccent,
                            onToggle = { pendingSingleViewOnce = !pendingSingleViewOnce },
                            testTag = "single_photo_view_once_toggle"
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val bmpToSend = previewBmp
                        val cap = pendingCaption
                        val sendVo = pendingSingleViewOnce
                        pendingPreviewBitmap = null
                        pendingCaption = ""
                        pendingSingleViewOnce = false
                        if (sendVo) {
                            onSendViewOnceBitmap(chat, bmpToSend)
                        } else {
                            onSendBitmap(chat, bmpToSend, cap, false)
                        }
                    },
                    modifier = Modifier.testTag("send_photo_confirm_button")
                ) {
                    Text(if (pendingSingleViewOnce) "Send View Once" else "Send Photo")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingPreviewBitmap = null
                        pendingSingleViewOnce = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Secure View Once Photo Viewer (FLAG_SECURE enforced, no save/share/forward)
    val voBmp = activeViewOnceBitmap
    if (voBmp != null) {
        ViewOncePhotoViewerDialog(
            bitmap = voBmp,
            senderName = activeViewOnceSender,
            onDismiss = {
                activeViewOnceBitmap = null
                activeViewOnceSender = ""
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

    // Full Categorized Reaction Emoji Picker Sheet
    val reactionPickerMsg = reactionPickerMessageId?.let { id -> messages.firstOrNull { it.id == id } }
    if (reactionPickerMsg != null && chat != null) {
        FullReactionEmojiSheet(
            currentUserReaction = reactionPickerMsg.reactions[currentUserId],
            onSelectEmoji = { emoji -> onToggleReaction(chat.id, reactionPickerMsg, emoji) },
            onDismiss = { reactionPickerMessageId = null }
        )
    }

    // Who Reacted Details Sheet
    val reactionDetailsMsg = reactionDetailsMessageId?.let { id -> messages.firstOrNull { it.id == id } }
    if (reactionDetailsMsg != null && chat != null) {
        ReactionDetailsSheet(
            message = reactionDetailsMsg,
            currentUserId = currentUserId,
            usersMap = usersMap,
            onRemoveOwnReaction = { emoji -> onToggleReaction(chat.id, reactionDetailsMsg, emoji) },
            onDismiss = { reactionDetailsMessageId = null }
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

    if (showWallpaperSheet && chat != null) {
        ChatWallpaperPickerSheet(
            title = "Chat Wallpaper",
            subtitle = roomTitle,
            initialTheme = chatTheme,
            isDarkTheme = isDarkTheme,
            onApplyTheme = onUpdateChatTheme,
            onDismiss = { showWallpaperSheet = false }
        )
    }

    if (showSharedMediaSheet && chat != null) {
        SharedMediaGallerySheet(
            chatTitle = roomTitle,
            messages = currentMessages,
            starredMessageIds = chatExtras.starredMessageIds,
            accentColor = effectiveAccent,
            onJumpToMessage = { target ->
                showSharedMediaSheet = false
                scrollToMessage(target.id)
            },
            onOpenImage = { imgMsg ->
                showSharedMediaSheet = false
                if (imgMsg.mediaUrl.isNotBlank()) {
                    viewerImageUrl = imgMsg.mediaUrl
                    viewerBitmap = null
                    viewerCaption = imgMsg.displayText
                    viewerIsAi = imgMsg.messageType == MessageType.AI_IMAGE
                } else {
                    val bmp = MediaUtils.decodeBase64ToBitmap(imgMsg.mediaData)
                    if (bmp != null) {
                        viewerBitmap = bmp
                        viewerImageUrl = null
                        viewerCaption = imgMsg.displayText
                        viewerIsAi = imgMsg.messageType == MessageType.AI_IMAGE
                    }
                }
            },
            onToggleStar = { target ->
                scope.launch {
                    val starred = chatExtrasStore.toggleStar(currentUserId, target.id)
                    onNotify(if (starred) "Message starred" else "Removed from starred")
                }
            },
            onDismiss = { showSharedMediaSheet = false }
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

    if (showRecoveryCodeDialog) {
        ChatRecoveryCodeDialog(
            initialTab = recoveryInitialTab,
            isBackupProtected = recoveryBackupState.isBackupProtected,
            isLockedOnThisDevice = recoveryBackupState.isLockedOnThisDevice,
            hasLocalRecoveryCode = recoveryBackupState.hasLocalRecoveryCode,
            onGenerateRecoveryCode = onGenerateRecoveryCode,
            onLoadLocalRecoveryCode = onLoadLocalRecoveryCode,
            onRestoreWithCode = onRestoreWithRecoveryCode,
            onDismiss = { showRecoveryCodeDialog = false }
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


