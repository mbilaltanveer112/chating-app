package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.example.data.local.ChatExtrasState
import com.example.data.local.ChatExtrasStore
import com.example.data.local.MessageReminderEntry
import com.example.data.local.ScheduledMessageEntry
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MessageType
import com.example.data.model.PublicProfile
import com.example.data.model.ReportCategory
import com.example.ui.components.RecoveryDialogTab
import com.example.ui.theme.ChatThemePreference
import com.example.notifications.ReminderNotificationScheduler
import com.example.notifications.ScheduledMessageScheduler
import com.example.ui.components.BlockUserConfirmDialog
import com.example.ui.components.ChatDetailAttachmentSheet
import com.example.ui.components.ChatPickerBottomSheet
import com.example.ui.components.ChatRecoveryCodeDialog
import com.example.ui.components.ChatThemeBottomSheet
import com.example.ui.components.ChatWallpaperPickerSheet
import com.example.ui.components.CreatePollBottomSheet
import com.example.ui.components.DisappearingTimerDialog
import com.example.ui.components.FullReactionEmojiSheet
import com.example.ui.components.FullScreenImageDialog
import com.example.ui.components.LocationPinDialog
import com.example.ui.components.MessageReadInfoBottomSheet
import com.example.ui.components.MessageReminderSheet
import com.example.ui.components.MultiPhotoSendSheet
import com.example.ui.components.PreSendPhotoPreviewDialog
import com.example.ui.components.QuickRepliesBottomSheet
import com.example.ui.components.ReactionDetailsSheet
import com.example.ui.components.ReportDialog
import com.example.ui.components.SafetyNumberDialog
import com.example.ui.components.ScheduleMessageBottomSheet
import com.example.ui.components.ScheduledMessagesQueueSheet
import com.example.ui.components.SharedMediaGallerySheet
import com.example.ui.components.ViewOncePhotoViewerDialog
import com.example.security.EncryptedMediaLoader
import com.example.security.EncryptedMediaRequest
import com.example.ui.viewmodel.PulseChatViewModel
import com.example.util.MediaUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Modular host for all ChatDetailScreen modal dialogs and bottom sheets so ChatDetailScreen
 * stays focused on chat timeline and composer orchestration.
 */
@Composable
internal fun ChatDetailOverlays(
    context: Context,
    scope: CoroutineScope,
    chat: ChatRoom?,
    allChats: List<ChatRoom>,
    currentUserId: String,
    roomTitle: String,
    otherUid: String?,
    otherProfile: PublicProfile?,
    usersMap: Map<String, PublicProfile>,
    messages: List<ChatMessage>,
    currentMessages: List<ChatMessage>,
    blockedUserIds: Set<String>,
    blockedEitherWayUserIds: Set<String>,
    presenceClockMs: Long,
    chatExtras: ChatExtrasState,
    chatExtrasStore: ChatExtrasStore,
    chatTheme: ChatThemePreference,
    isDarkTheme: Boolean,
    effectiveAccent: Color,
    effectiveOnAccent: Color,
    safetyNumber: String,
    myKeyFingerprint: String,
    myKeyVersion: Int,
    peerHasKeyBundle: Boolean,
    recoveryBackupState: PulseChatViewModel.RecoveryBackupUiState,
    recoveryInitialTab: RecoveryDialogTab,
    inputText: String,
    onInputTextChanged: (String) -> Unit,
    onComposerTextChanged: (String, String) -> Unit,
    onClearUnreadMarkers: () -> Unit,
    scrollToMessage: (String) -> Unit,
    showAttachSheet: Boolean,
    onDismissAttachSheet: () -> Unit,
    showFormattingBar: Boolean,
    onToggleFormattingBar: () -> Unit,
    showScheduleSheet: Boolean,
    onShowScheduleSheetChange: (Boolean) -> Unit,
    editingScheduledEntry: ScheduledMessageEntry?,
    onEditingScheduledEntryChange: (ScheduledMessageEntry?) -> Unit,
    showScheduledQueueSheet: Boolean,
    onShowScheduledQueueSheetChange: (Boolean) -> Unit,
    showCreatePollSheet: Boolean,
    onShowCreatePollSheetChange: (Boolean) -> Unit,
    showQuickRepliesSheet: Boolean,
    onShowQuickRepliesSheetChange: (Boolean) -> Unit,
    showLocationPinDialog: Boolean,
    onShowLocationPinDialogChange: (Boolean) -> Unit,
    reminderTargetMessage: ChatMessage?,
    onDismissReminderSheet: () -> Unit,
    pendingMultiBitmaps: SnapshotStateList<Bitmap>,
    pendingMultiCaption: String,
    onPendingMultiCaptionChange: (String) -> Unit,
    pendingMultiViewOnce: Boolean,
    onPendingMultiViewOnceChange: (Boolean) -> Unit,
    pendingPreviewBitmap: Bitmap?,
    onDismissPreviewBitmap: () -> Unit,
    pendingCaption: String,
    onPendingCaptionChange: (String) -> Unit,
    pendingSingleViewOnce: Boolean,
    onPendingSingleViewOnceChange: (Boolean) -> Unit,
    activeViewOnceBitmap: Bitmap?,
    activeViewOnceSender: String,
    onDismissViewOnceViewer: () -> Unit,
    viewerBitmap: Bitmap?,
    viewerImageUrl: String?,
    viewerEncryptedRequest: EncryptedMediaRequest? = null,
    viewerIsLegacyUnencrypted: Boolean = false,
    viewerCaption: String,
    viewerIsAi: Boolean,
    onOpenImageViewer: (Bitmap?, String?, String, Boolean, EncryptedMediaRequest?, Boolean) -> Unit,
    onDismissImageViewer: () -> Unit,
    forwardingMessage: ChatMessage?,
    onConfirmForward: (ChatRoom) -> Unit,
    onSetForward: (ChatMessage?) -> Unit,
    inspectReadInfoMessageId: String?,
    onDismissReadInfo: () -> Unit,
    reactionPickerMessageId: String?,
    onDismissReactionPicker: () -> Unit,
    reactionDetailsMessageId: String?,
    onDismissReactionDetails: () -> Unit,
    showThemeSheet: Boolean,
    onDismissThemeSheet: () -> Unit,
    showWallpaperSheet: Boolean,
    onDismissWallpaperSheet: () -> Unit,
    showSharedMediaSheet: Boolean,
    onDismissSharedMediaSheet: () -> Unit,
    showSafetyNumberDialog: Boolean,
    onDismissSafetyNumberDialog: () -> Unit,
    showRecoveryCodeDialog: Boolean,
    onDismissRecoveryCodeDialog: () -> Unit,
    showDisappearingDialog: Boolean,
    onDismissDisappearingDialog: () -> Unit,
    showBlockConfirmDialog: Boolean,
    onDismissBlockConfirmDialog: () -> Unit,
    reportTarget: Triple<String, String, ReportCategory>?,
    reportMessageContext: ChatMessage?,
    onDismissReportDialog: () -> Unit,
    multiPhotoPicker: ManagedActivityResultLauncher<PickVisualMediaRequest, List<@JvmSuppressWildcards Uri>>,
    videoPicker: ManagedActivityResultLauncher<PickVisualMediaRequest, Uri?>,
    documentPicker: ManagedActivityResultLauncher<Array<String>, Uri?>,
    cameraLauncher: ManagedActivityResultLauncher<Uri, Boolean>,
    cameraPermissionLauncher: ManagedActivityResultLauncher<String, Boolean>,
    notificationPermissionLauncher: ManagedActivityResultLauncher<String, Boolean>,
    onCameraTempUriCreated: (Uri) -> Unit,
    onSendText: (ChatRoom, String) -> Unit,
    onSendPoll: (ChatRoom, String, List<String>, Boolean) -> Unit,
    onSendBitmap: (ChatRoom, Bitmap, String, Boolean) -> Unit,
    onSendViewOnceBitmap: (ChatRoom, Bitmap) -> Unit,
    onToggleReaction: (String, ChatMessage, String) -> Unit,
    onUpdateChatTheme: (ChatThemePreference?) -> Unit,
    onRotateE2eeKeys: () -> Unit,
    onGenerateRecoveryCode: ((Result<String>) -> Unit) -> Unit,
    onLoadLocalRecoveryCode: ((String?) -> Unit) -> Unit,
    onRestoreWithRecoveryCode: (String, (Boolean, String) -> Unit) -> Unit,
    onSetDisappearingTimer: (ChatRoom, Long) -> Unit,
    onBlockUser: (PublicProfile) -> Unit,
    onSubmitReport: (
        reportedUserId: String,
        reportedUserName: String,
        category: ReportCategory,
        description: String,
        chatId: String,
        messageId: String,
        messagePreview: String,
        onSubmitted: (String) -> Unit
    ) -> Unit,
    onNotify: (String) -> Unit
) {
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
                    onCameraTempUriCreated(uri)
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
            onOpenLocation = { onShowLocationPinDialogChange(true) },
            onOpenQuickReply = { onShowQuickRepliesSheetChange(true) },
            onOpenSchedule = {
                onEditingScheduledEntryChange(null)
                onShowScheduleSheetChange(true)
            },
            onToggleFormattingBar = onToggleFormattingBar,
            onOpenCreatePoll = { onShowCreatePollSheetChange(true) },
            onDismiss = onDismissAttachSheet
        )
    }

    if (showScheduleSheet && chat != null) {
        ScheduleMessageBottomSheet(
            initialText = inputText,
            existingEntry = editingScheduledEntry,
            chatTitle = roomTitle,
            onConfirm = { text, scheduledAtMs ->
                val id = editingScheduledEntry?.id
                    ?: "sched_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                val entry = ScheduledMessageEntry(
                    id = id,
                    chatId = chat.id,
                    chatTitle = roomTitle,
                    text = text,
                    scheduledAtEpochMs = scheduledAtMs
                )
                val wasEditing = editingScheduledEntry != null
                onShowScheduleSheetChange(false)
                onEditingScheduledEntryChange(null)
                if (!wasEditing && inputText.trim() == text.trim()) {
                    onInputTextChanged("")
                    onComposerTextChanged(chat.id, "")
                }
                scope.launch {
                    chatExtrasStore.upsertScheduledMessage(currentUserId, entry)
                    ScheduledMessageScheduler.schedule(context, currentUserId, entry)
                    onNotify(if (wasEditing) "Schedule updated" else "Message scheduled")
                }
            },
            onDismiss = {
                onShowScheduleSheetChange(false)
                onEditingScheduledEntryChange(null)
            }
        )
    }

    if (showScheduledQueueSheet && chat != null) {
        val queueItems = chatExtras.scheduledMessagesById.values
            .filter { it.chatId == chat.id }
            .sortedBy { it.scheduledAtEpochMs }
        ScheduledMessagesQueueSheet(
            items = queueItems,
            onSendNow = { entry ->
                onSendText(chat, entry.text)
                scope.launch {
                    chatExtrasStore.deleteScheduledMessage(currentUserId, entry.id)
                    ScheduledMessageScheduler.cancel(context, entry.id)
                }
                onNotify("Scheduled message sent")
            },
            onEdit = { entry ->
                onShowScheduledQueueSheetChange(false)
                onEditingScheduledEntryChange(entry)
                onShowScheduleSheetChange(true)
            },
            onCancel = { entry ->
                scope.launch {
                    chatExtrasStore.deleteScheduledMessage(currentUserId, entry.id)
                    ScheduledMessageScheduler.cancel(context, entry.id)
                }
                onNotify("Scheduled message canceled")
            },
            onDismiss = { onShowScheduledQueueSheetChange(false) }
        )
    }

    if (showCreatePollSheet && chat != null) {
        CreatePollBottomSheet(
            onCreatePoll = { question, options, allowMultiple ->
                onShowCreatePollSheetChange(false)
                onSendPoll(chat, question, options, allowMultiple)
            },
            onDismiss = { onShowCreatePollSheetChange(false) }
        )
    }

    if (showQuickRepliesSheet && chat != null) {
        QuickRepliesBottomSheet(
            replies = chatExtras.quickReplies,
            onSelectReply = { snippet ->
                val next = if (inputText.isBlank()) snippet else "$inputText $snippet"
                onInputTextChanged(next)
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
            onDismiss = { onShowQuickRepliesSheetChange(false) }
        )
    }

    if (showLocationPinDialog && chat != null) {
        LocationPinDialog(
            onSendLocationMessage = { locationText ->
                onClearUnreadMarkers()
                onSendText(chat, locationText)
            },
            onDismiss = { onShowLocationPinDialogChange(false) }
        )
    }

    val pendingReminderMsg = reminderTargetMessage
    if (pendingReminderMsg != null && chat != null) {
        val existing = chatExtras.remindersByMessageId[pendingReminderMsg.id]
        MessageReminderSheet(
            previewText = pendingReminderMsg.displayText,
            existingReminderEpochMs = existing?.remindAtEpochMs,
            onSelectReminderTime = { remindAt ->
                val entry = MessageReminderEntry(
                    messageId = pendingReminderMsg.id,
                    chatId = chat.id,
                    chatTitle = roomTitle,
                    previewText = pendingReminderMsg.displayText.ifBlank { "Message" },
                    remindAtEpochMs = remindAt
                )
                scope.launch {
                    chatExtrasStore.setMessageReminder(userId = currentUserId, entry = entry)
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
            onDismiss = onDismissReminderSheet
        )
    }

    if (pendingMultiBitmaps.isNotEmpty() && chat != null) {
        MultiPhotoSendSheet(
            bitmaps = pendingMultiBitmaps,
            caption = pendingMultiCaption,
            accentColor = effectiveAccent,
            onAccentColor = effectiveOnAccent,
            onCaptionChange = onPendingMultiCaptionChange,
            onRemoveAt = { idx ->
                if (idx in pendingMultiBitmaps.indices) pendingMultiBitmaps.removeAt(idx)
            },
            onAddMore = {
                multiPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            viewOnce = pendingMultiViewOnce,
            onToggleViewOnce = { onPendingMultiViewOnceChange(!pendingMultiViewOnce) },
            onSendAll = {
                val batch = pendingMultiBitmaps.toList()
                val cap = pendingMultiCaption.trim()
                val sendVo = pendingMultiViewOnce
                pendingMultiBitmaps.clear()
                onPendingMultiCaptionChange("")
                onPendingMultiViewOnceChange(false)
                onClearUnreadMarkers()
                batch.forEachIndexed { idx, bmp ->
                    if (sendVo) {
                        onSendViewOnceBitmap(chat, bmp)
                    } else {
                        onSendBitmap(chat, bmp, if (idx == 0) cap else "", false)
                    }
                }
                onNotify(if (sendVo) "Sending ${batch.size} View Once photos" else "Sending ${batch.size} photos")
            },
            onDismiss = {
                pendingMultiBitmaps.clear()
                onPendingMultiCaptionChange("")
                onPendingMultiViewOnceChange(false)
            }
        )
    }

    val previewBmp = pendingPreviewBitmap
    if (previewBmp != null && chat != null) {
        PreSendPhotoPreviewDialog(
            bitmap = previewBmp,
            caption = pendingCaption,
            viewOnceEnabled = pendingSingleViewOnce,
            accentColor = effectiveAccent,
            onCaptionChange = onPendingCaptionChange,
            onToggleViewOnce = { onPendingSingleViewOnceChange(!pendingSingleViewOnce) },
            onConfirmSend = {
                val cap = pendingCaption
                val sendVo = pendingSingleViewOnce
                onDismissPreviewBitmap()
                onPendingCaptionChange("")
                onPendingSingleViewOnceChange(false)
                if (sendVo) {
                    onSendViewOnceBitmap(chat, previewBmp)
                } else {
                    onSendBitmap(chat, previewBmp, cap, false)
                }
            },
            onDismiss = {
                onDismissPreviewBitmap()
                onPendingSingleViewOnceChange(false)
            }
        )
    }

    val voBmp = activeViewOnceBitmap
    if (voBmp != null) {
        ViewOncePhotoViewerDialog(
            bitmap = voBmp,
            senderName = activeViewOnceSender,
            onDismiss = onDismissViewOnceViewer
        )
    }

    val fsBmp = viewerBitmap
    val fsUrl = viewerImageUrl
    val fsEnc = viewerEncryptedRequest
    if (fsBmp != null || !fsUrl.isNullOrBlank() || fsEnc != null) {
        FullScreenImageDialog(
            bitmap = fsBmp,
            imageUrl = if (fsEnc != null) null else fsUrl,
            encryptedRequest = fsEnc,
            isLegacyUnencrypted = viewerIsLegacyUnencrypted,
            caption = viewerCaption,
            isAiImage = viewerIsAi,
            onDismiss = onDismissImageViewer,
            onSaveToGallery = {
                scope.launch {
                    val resolvedBmp = fsBmp
                        ?: fsEnc?.let { EncryptedMediaLoader.loadDecryptedBitmap(it) }
                        ?: fsUrl?.let { MediaUtils.downloadUrlToBitmap(it) }
                    if (resolvedBmp == null) {
                        onNotify("Unable to decrypt or download photo for saving")
                    } else {
                        MediaUtils.saveBitmapToGallery(context, resolvedBmp)
                            .onSuccess { onNotify("Saved to Photos/PulseChat") }
                            .onFailure { onNotify(it.localizedMessage ?: "Failed to save image") }
                    }
                }
            }
        )
    }

    if (forwardingMessage != null) {
        ChatPickerBottomSheet(
            title = "Forward message to...",
            chats = allChats,
            currentUserId = currentUserId,
            onSelectChat = onConfirmForward,
            onDismiss = { onSetForward(null) }
        )
    }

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
            onDismiss = onDismissReadInfo
        )
    }

    val reactionPickerMsg = reactionPickerMessageId?.let { id -> messages.firstOrNull { it.id == id } }
    if (reactionPickerMsg != null && chat != null) {
        FullReactionEmojiSheet(
            currentUserReaction = reactionPickerMsg.reactions[currentUserId],
            onSelectEmoji = { emoji -> onToggleReaction(chat.id, reactionPickerMsg, emoji) },
            onDismiss = onDismissReactionPicker
        )
    }

    val reactionDetailsMsg = reactionDetailsMessageId?.let { id -> messages.firstOrNull { it.id == id } }
    if (reactionDetailsMsg != null && chat != null) {
        ReactionDetailsSheet(
            message = reactionDetailsMsg,
            currentUserId = currentUserId,
            usersMap = usersMap,
            onRemoveOwnReaction = { emoji -> onToggleReaction(chat.id, reactionDetailsMsg, emoji) },
            onDismiss = onDismissReactionDetails
        )
    }

    if (showThemeSheet && chat != null) {
        ChatThemeBottomSheet(
            chatTitle = roomTitle,
            initialTheme = chatTheme,
            isDarkTheme = isDarkTheme,
            onApplyTheme = onUpdateChatTheme,
            onDismiss = onDismissThemeSheet
        )
    }

    if (showWallpaperSheet && chat != null) {
        ChatWallpaperPickerSheet(
            title = "Chat Wallpaper",
            subtitle = roomTitle,
            initialTheme = chatTheme,
            isDarkTheme = isDarkTheme,
            onApplyTheme = onUpdateChatTheme,
            onDismiss = onDismissWallpaperSheet
        )
    }

    if (showSharedMediaSheet && chat != null) {
        SharedMediaGallerySheet(
            chatTitle = roomTitle,
            messages = currentMessages,
            starredMessageIds = chatExtras.starredMessageIds,
            accentColor = effectiveAccent,
            onJumpToMessage = { target ->
                onDismissSharedMediaSheet()
                scrollToMessage(target.id)
            },
            onOpenImage = { imgMsg ->
                if (imgMsg.isLockedEncryptedRemoteMedia) {
                    onNotify("Encrypted media key unavailable on this device")
                } else {
                    onDismissSharedMediaSheet()
                    val encReq = EncryptedMediaRequest.fromMessage(imgMsg)
                    when {
                        encReq != null -> {
                            onOpenImageViewer(
                                null,
                                null,
                                imgMsg.displayText,
                                imgMsg.messageType == MessageType.AI_IMAGE,
                                encReq,
                                false
                            )
                        }
                        imgMsg.mediaUrl.isNotBlank() -> {
                            onOpenImageViewer(
                                null,
                                imgMsg.mediaUrl,
                                imgMsg.displayText,
                                imgMsg.messageType == MessageType.AI_IMAGE,
                                null,
                                imgMsg.isLegacyUnencryptedRemoteMedia
                            )
                        }
                        else -> {
                            val bmp = MediaUtils.decodeBase64ToBitmap(imgMsg.mediaData)
                            if (bmp != null) {
                                onOpenImageViewer(
                                    bmp,
                                    null,
                                    imgMsg.displayText,
                                    imgMsg.messageType == MessageType.AI_IMAGE,
                                    null,
                                    false
                                )
                            }
                        }
                    }
                }
            },
            onToggleStar = { target ->
                scope.launch {
                    val starred = chatExtrasStore.toggleStar(currentUserId, target.id)
                    onNotify(if (starred) "Message starred" else "Removed from starred")
                }
            },
            onDismiss = onDismissSharedMediaSheet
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
            onDismiss = onDismissSafetyNumberDialog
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
            onDismiss = onDismissRecoveryCodeDialog
        )
    }

    if (showDisappearingDialog && chat != null) {
        DisappearingTimerDialog(
            title = "Disappearing Messages",
            subtitle = "New messages in this conversation will automatically disappear and be removed after the selected timer.",
            currentDurationSeconds = chat.disappearingDurationSeconds,
            onSelectDuration = { seconds -> onSetDisappearingTimer(chat, seconds) },
            onDismiss = onDismissDisappearingDialog
        )
    }

    if (showBlockConfirmDialog && otherUid != null) {
        val target = otherProfile ?: PublicProfile(userId = otherUid, displayName = roomTitle)
        BlockUserConfirmDialog(
            displayName = target.displayName,
            onConfirmBlock = { onBlockUser(target) },
            onDismiss = onDismissBlockConfirmDialog
        )
    }

    val activeReportTarget = reportTarget
    if (activeReportTarget != null && chat != null) {
        val (targetUid, targetName, initialCat) = activeReportTarget
        ReportDialog(
            title = if (reportMessageContext != null) "Report Message" else "Report Account",
            targetUserName = targetName,
            messagePreview = reportMessageContext?.text.orEmpty(),
            initialCategory = initialCat,
            onSubmit = { category, description, done ->
                onSubmitReport(
                    targetUid,
                    targetName,
                    category,
                    description,
                    chat.id,
                    reportMessageContext?.id.orEmpty(),
                    reportMessageContext?.text.orEmpty(),
                    done
                )
            },
            onDismiss = onDismissReportDialog
        )
    }
}
