package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.PublicProfile
import com.example.ui.components.ChatCategoryBadge
import com.example.ui.components.ChatDetailHeaderStatus
import com.example.ui.components.ChatExportHelper
import com.example.ui.components.UserAvatar
import com.example.ui.components.resolveChatHeaderStatusMode
import com.example.ui.theme.ChatCategoryTag
import com.example.ui.theme.ChatThemePreference

/**
 * Extracted TopAppBar for ChatDetailScreen containing the peer/group identity header,
 * live status/recording wave subtitle, call menu, and chat options overflow menu
 * (including separate Clear chat and confirmation-gated Delete chat actions).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatDetailTopBar(
    context: Context,
    chat: ChatRoom?,
    roomTitle: String,
    currentUserId: String,
    otherUid: String?,
    otherProfile: PublicProfile?,
    currentMessages: List<ChatMessage>,
    chatTheme: ChatThemePreference,
    effectiveAccent: Color,
    headerBg: Color,
    headerContent: Color,
    headerSecondary: Color,
    peerVisibleOnline: Boolean,
    isPeerBlocked: Boolean,
    isBlockedEitherWay: Boolean,
    isChatLocked: Boolean,
    isRecording: Boolean,
    isRecordingPaused: Boolean,
    isPreviewReady: Boolean,
    pendingVoiceViewOnce: Boolean,
    othersTyping: Boolean,
    typingSummary: String,
    statusSubtitle: String,
    showCallMenu: Boolean,
    onShowCallMenuChange: (Boolean) -> Unit,
    showHeaderMenu: Boolean,
    onShowHeaderMenuChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenChatInfo: () -> Unit,
    onStartVoiceCall: (ChatRoom, PublicProfile) -> Unit,
    onStartVideoCall: (ChatRoom, PublicProfile) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSharedMedia: () -> Unit,
    onOpenDisappearing: () -> Unit,
    onToggleLockChat: (ChatRoom) -> Unit,
    onOpenSafetyNumber: () -> Unit,
    onOpenThemeSheet: () -> Unit,
    onOpenWallpaperSheet: () -> Unit,
    onTogglePin: (ChatRoom) -> Unit,
    onToggleArchive: (ChatRoom) -> Unit,
    onUnblockUser: (String, String) -> Unit,
    onRequestBlockConfirm: () -> Unit,
    onRequestReportUser: (String, String) -> Unit,
    onRequestClearChat: () -> Unit,
    onRequestDeleteChat: () -> Unit,
    onNotify: (String) -> Unit
) {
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
                    .clickable(enabled = chat != null) { onOpenChatInfo() }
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
                    val headerStatusMode = resolveChatHeaderStatusMode(
                        isRecording = isRecording,
                        isRecordingPaused = isRecordingPaused,
                        isPreviewReady = isPreviewReady,
                        othersTyping = othersTyping
                    )
                    ChatDetailHeaderStatus(
                        mode = headerStatusMode,
                        pendingVoiceViewOnce = pendingVoiceViewOnce,
                        isGroup = chat?.isGroup == true,
                        typingSummary = typingSummary,
                        statusSubtitle = statusSubtitle,
                        peerVisibleOnline = peerVisibleOnline,
                        isPeerBlocked = isPeerBlocked,
                        isBlockedEitherWay = isBlockedEitherWay,
                        effectiveAccent = effectiveAccent,
                        headerSecondary = headerSecondary
                    )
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
                                .clickable { onShowCallMenuChange(true) }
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
                            onDismissRequest = { onShowCallMenuChange(false) }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Voice call") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Call, contentDescription = "Start voice call")
                                },
                                onClick = {
                                    onShowCallMenuChange(false)
                                    onStartVoiceCall(chat, callTargetProfile)
                                },
                                modifier = Modifier.testTag("voice_call_button")
                            )
                            DropdownMenuItem(
                                text = { Text("Video call") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Videocam, contentDescription = "Start video call")
                                },
                                onClick = {
                                    onShowCallMenuChange(false)
                                    onStartVideoCall(chat, callTargetProfile)
                                },
                                modifier = Modifier.testTag("video_call_button")
                            )
                        }
                    }
                }
                Box {
                    IconButton(
                        onClick = { onShowHeaderMenuChange(true) },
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
                        onDismissRequest = { onShowHeaderMenuChange(false) }
                    ) {
                        val pinned = chat.isPinnedBy(currentUserId)
                        val archived = chat.isArchivedBy(currentUserId)
                        DropdownMenuItem(
                            text = { Text("Search in chat") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            onClick = {
                                onShowHeaderMenuChange(false)
                                onOpenSearch()
                            },
                            modifier = Modifier.testTag("chat_search_menu_item")
                        )
                        DropdownMenuItem(
                            text = { Text("Media, docs & links") },
                            leadingIcon = { Icon(Icons.Rounded.PermMedia, contentDescription = null) },
                            onClick = {
                                onShowHeaderMenuChange(false)
                                onOpenSharedMedia()
                            },
                            modifier = Modifier.testTag("chat_media_gallery_menu_item")
                        )
                        DropdownMenuItem(
                            text = { Text("Disappearing messages (${chat.disappearingOption.shortLabel})") },
                            leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                            onClick = {
                                onShowHeaderMenuChange(false)
                                onOpenDisappearing()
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
                                onShowHeaderMenuChange(false)
                                onToggleLockChat(chat)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Encryption & Safety Number") },
                            leadingIcon = { Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null) },
                            onClick = {
                                onShowHeaderMenuChange(false)
                                onOpenSafetyNumber()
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
                                onShowHeaderMenuChange(false)
                                onOpenThemeSheet()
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
                                onShowHeaderMenuChange(false)
                                onOpenWallpaperSheet()
                            },
                            modifier = Modifier.testTag("chat_wallpaper_button")
                        )
                        DropdownMenuItem(
                            text = { Text(if (pinned) "Unpin" else "Pin chat") },
                            leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                            onClick = {
                                onShowHeaderMenuChange(false)
                                onTogglePin(chat)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Export chat transcript") },
                            leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                            onClick = {
                                onShowHeaderMenuChange(false)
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
                                onShowHeaderMenuChange(false)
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
                                    onShowHeaderMenuChange(false)
                                    if (isPeerBlocked) {
                                        onUnblockUser(otherUid, roomTitle)
                                    } else {
                                        onRequestBlockConfirm()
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
                                    onShowHeaderMenuChange(false)
                                    onRequestReportUser(otherUid, roomTitle)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Clear chat") },
                            leadingIcon = {
                                Icon(Icons.Rounded.CleaningServices, contentDescription = null)
                            },
                            onClick = {
                                onShowHeaderMenuChange(false)
                                onRequestClearChat()
                            },
                            modifier = Modifier.testTag("chat_clear_menu_item")
                        )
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
                                onShowHeaderMenuChange(false)
                                onRequestDeleteChat()
                            },
                            modifier = Modifier.testTag("chat_delete_menu_item")
                        )
                    }
                }
            }
        }
    )
}
