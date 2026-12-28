package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatRoom
import com.example.data.model.PublicProfile
import com.example.data.model.ReadReceiptStatus
import com.example.security.PresenceFormatter
import com.example.security.PrivacyVisibilityResolver
import com.example.ui.components.AnimatedAudioWaveIndicator
import com.example.ui.components.ChatCategoryBadge
import com.example.ui.components.TypingDots
import com.example.ui.components.UserAvatar
import com.example.ui.theme.ChatAccentOption
import com.example.ui.theme.ChatCategoryTag
import com.example.ui.theme.ChatThemePreference
import com.example.ui.theme.OnlineGreen
import java.text.SimpleDateFormat

@Composable
internal fun ArchivedChatsEntryBanner(
    archivedCount: Int,
    unreadCount: Int,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("archived_chats_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Archive,
                    contentDescription = "Archived Chats",
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Archived",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$archivedCount saved conversation(s) • Out of main inbox",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (unreadCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "$unreadCount unread",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "View",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun ArchivedSectionHeaderCard(
    archivedCount: Int,
    hasActiveInboxChats: Boolean,
    onOpenArchiveManager: () -> Unit,
    onUnarchiveAll: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("archived_section_info_card")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$archivedCount archived • Swipe left or tap icon to restore",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Messages and history stay safely preserved.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasActiveInboxChats) {
                    TextButton(
                        onClick = onOpenArchiveManager,
                        modifier = Modifier.testTag("archived_header_add_button")
                    ) {
                        Text("Archive more")
                    }
                }
                if (archivedCount > 1) {
                    TextButton(
                        onClick = onUnarchiveAll,
                        modifier = Modifier.testTag("unarchive_all_button")
                    ) {
                        Text("Restore all")
                    }
                }
            }
        }
    }
}

@Composable
internal fun LockedChatsEntryBanner(
    lockedCount: Int,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("locked_chats_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Locked Chats",
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Locked Chats",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$lockedCount hidden conversation(s) • Biometric or PIN required",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = "Open",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun SearchSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
    )
}

@Composable
internal fun ContactSearchResultItem(
    contact: PublicProfile,
    isOnline: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("contact_search_item_${contact.userId}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            UserAvatar(
                name = contact.displayName,
                avatarData = contact.avatarData,
                photoUrl = contact.photoUrl,
                isOnline = isOnline,
                size = 48.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = contact.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = contact.bio.ifBlank { "@${contact.handle}" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Message",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ChatRoomListItem(
    room: ChatRoom,
    allRooms: List<ChatRoom>,
    currentUserId: String,
    usersMap: Map<String, PublicProfile>,
    blockedUserIds: Set<String>,
    blockedEitherWayUserIds: Set<String>,
    isLocked: Boolean,
    isMuted: Boolean = false,
    draftText: String = "",
    clearedAtMs: Long = 0L,
    isDarkTheme: Boolean,
    themeSpec: String?,
    typingClockMs: Long,
    presenceClockMs: Long,
    timeFormatter: SimpleDateFormat,
    onOpenChat: (ChatRoom) -> Unit,
    onTogglePin: (ChatRoom) -> Unit,
    onToggleArchive: (ChatRoom) -> Unit,
    onToggleLock: (ChatRoom) -> Unit,
    onToggleMute: (ChatRoom) -> Unit,
    onCustomizeTheme: (ChatRoom) -> Unit,
    onClearChat: (ChatRoom) -> Unit = {},
    onDeleteChat: (ChatRoom) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val otherUid = room.otherMemberUid(currentUserId)
    val otherProfile = otherUid?.let { usersMap[it] }
    val isBlockedByMe = otherUid != null && blockedUserIds.contains(otherUid)
    val isBlockedEitherWay = otherUid != null && (blockedUserIds.contains(otherUid) || blockedEitherWayUserIds.contains(otherUid))
    val isContact = remember(otherUid, allRooms, currentUserId) {
        if (otherUid == null) false
        else PrivacyVisibilityResolver.isContactOfViewer(currentUserId, otherUid, allRooms)
    }
    val isPeerOnline = remember(otherProfile, otherUid, isBlockedEitherWay, isContact, currentUserId, presenceClockMs) {
        if (otherProfile == null) false
        else {
            PrivacyVisibilityResolver.isEffectivelyOnline(
                target = otherProfile,
                viewerUid = currentUserId,
                isBlockedEitherWay = isBlockedEitherWay,
                isContact = isContact,
                nowMillis = presenceClockMs
            )
        }
    }
    val presenceLabel = remember(otherProfile, otherUid, isBlockedEitherWay, isContact, currentUserId, presenceClockMs) {
        if (otherProfile == null || isBlockedEitherWay) {
            ""
        } else {
            val lastSeenMs = PrivacyVisibilityResolver.effectiveLastSeenMillis(otherProfile)
            val formatted = lastSeenMs?.let {
                PresenceFormatter.formatRelativeLastSeen(it, nowMillis = presenceClockMs)
            }.orEmpty()
            PrivacyVisibilityResolver.resolvePresenceSubtitle(
                target = otherProfile,
                viewerUid = currentUserId,
                isBlockedEitherWay = isBlockedEitherWay,
                isContact = isContact,
                formattedLastSeen = formatted,
                nowMillis = presenceClockMs
            )
        }
    }
    val roomTitle = room.displayTitleFor(currentUserId)
    val isPinned = room.isPinnedBy(currentUserId)
    val isArchived = room.isArchivedBy(currentUserId)
    val isLocallyCleared = clearedAtMs > 0L &&
        (room.lastMessageAt?.toDate()?.time?.let { it <= clearedAtMs } ?: true)
    val isUnread = !isLocallyCleared && room.isUnreadFor(currentUserId)
    val roomTheme = remember(themeSpec) { ChatThemePreference.fromWireString(themeSpec) }
    val roomAccent = if (roomTheme.accent == ChatAccentOption.DEFAULT) {
        MaterialTheme.colorScheme.primary
    } else {
        roomTheme.accent.accentColor(isDarkTheme)
    }
    val hasCustomTheme = !roomTheme.isDefault
    val excludedTypingUids = remember(blockedUserIds, blockedEitherWayUserIds) {
        blockedUserIds + blockedEitherWayUserIds
    }
    val activeTypers = room.activeTypingUids(currentUserId, typingClockMs, excludedUids = excludedTypingUids)
    val othersTyping = activeTypers.isNotEmpty() && !isBlockedEitherWay
    val typingText = if (room.isGroup) {
        "${room.typingSummaryLabel(currentUserId, usersMap, typingClockMs, excludedUids = excludedTypingUids)}..."
    } else {
        "is typing..."
    }
    val haptics = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleArchive(room)
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDeleteChat(room)
                }
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        }
    )

    Box {
        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromStartToEnd = true,
            enableDismissFromEndToStart = true,
            backgroundContent = {
                val direction = dismissState.dismissDirection
                if (direction == SwipeToDismissBoxValue.Settled) {
                    Spacer(modifier = Modifier.fillMaxSize())
                } else {
                    val isArchiveSwipe = direction == SwipeToDismissBoxValue.StartToEnd
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                when {
                                    isArchiveSwipe && isArchived -> MaterialTheme.colorScheme.primaryContainer
                                    isArchiveSwipe -> roomAccent.copy(alpha = 0.2f)
                                    else -> MaterialTheme.colorScheme.errorContainer
                                }
                            )
                            .padding(horizontal = 20.dp),
                        contentAlignment = if (isArchiveSwipe) Alignment.CenterStart else Alignment.CenterEnd
                    ) {
                        if (isArchiveSwipe) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                    contentDescription = if (isArchived) "Unarchive chat" else "Archive chat",
                                    tint = if (isArchived) MaterialTheme.colorScheme.onPrimaryContainer else roomAccent
                                )
                                Text(
                                    text = if (isArchived) "Unarchive" else "Archive",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isArchived) MaterialTheme.colorScheme.onPrimaryContainer else roomAccent
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Delete",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Delete chat",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }
        ) {
            val baseSurface = MaterialTheme.colorScheme.surface
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = when {
                    isUnread -> roomAccent.copy(alpha = 0.14f).compositeOver(baseSurface)
                    hasCustomTheme -> roomAccent.copy(alpha = if (isDarkTheme) 0.08f else 0.05f).compositeOver(baseSurface)
                    else -> baseSurface
                },
                border = if (hasCustomTheme) {
                    BorderStroke(1.5.dp, roomAccent.copy(alpha = 0.55f))
                } else {
                    null
                },
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onOpenChat(room) },
                        onLongClick = { menuExpanded = true }
                    )
                    .testTag("chat_item_${room.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    UserAvatar(
                        name = roomTitle,
                        avatarData = if (room.isGroup) room.avatarData else otherProfile?.avatarData.orEmpty(),
                        photoUrl = if (room.isGroup) "" else otherProfile?.photoUrl.orEmpty(),
                        isOnline = isPeerOnline,
                        isGroup = room.isGroup,
                        size = 48.dp
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isPinned) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = "Pinned",
                                        tint = roomAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = roomTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (isUnread) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (roomTheme.tag != ChatCategoryTag.NONE) {
                                    ChatCategoryBadge(
                                        tag = roomTheme.tag,
                                        accentColor = roomAccent
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (room.disappearingDurationSeconds > 0L) {
                                    Icon(
                                        imageVector = Icons.Rounded.Timer,
                                        contentDescription = "Disappearing messages active",
                                        tint = roomAccent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                if (isBlockedByMe) {
                                    Icon(
                                        imageVector = Icons.Rounded.Block,
                                        contentDescription = "Blocked user",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                if (isMuted) {
                                    Icon(
                                        imageVector = Icons.Rounded.NotificationsOff,
                                        contentDescription = "Chat muted",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                val timeStr = room.lastMessageAt?.toDate()?.let { timeFormatter.format(it) }.orEmpty()
                                Text(
                                    text = timeStr,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isUnread) roomAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (!room.isGroup && presenceLabel.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.testTag("chat_list_presence_${room.id}")
                            ) {
                                if (isPeerOnline) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(OnlineGreen)
                                            .testTag("chat_list_online_dot_${room.id}")
                                    )
                                }
                                Text(
                                    text = presenceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isPeerOnline) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isPeerOnline) OnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (othersTyping) {
                                    TypingDots(
                                        color = roomAccent,
                                        dotSize = 4.dp
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                } else if (!isLocallyCleared && room.lastMessageSenderId == currentUserId) {
                                    val receiptStatus = room.lastMessageStatusFor(currentUserId) ?: ReadReceiptStatus.SENT
                                    val (icon, desc, statusPrefix) = when (receiptStatus) {
                                        ReadReceiptStatus.SENDING -> Triple(Icons.Rounded.Schedule, "Sending", "Sending •")
                                        ReadReceiptStatus.SENT -> Triple(Icons.Rounded.Done, "Sent", "Sent •")
                                        ReadReceiptStatus.DELIVERED -> Triple(Icons.Rounded.DoneAll, "Delivered", "Delivered •")
                                        ReadReceiptStatus.READ -> Triple(Icons.Rounded.DoneAll, "Read", "Read •")
                                    }
                                    val isRead = receiptStatus == ReadReceiptStatus.READ
                                    val tintColor = if (isRead) roomAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.testTag("chat_list_receipt_${room.id}")
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = desc,
                                            tint = tintColor,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = statusPrefix,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isRead) FontWeight.SemiBold else FontWeight.Normal,
                                            color = tintColor
                                        )
                                    }
                                }
                                val normalizedPreview = if (room.lastMessageText == "[Encrypted message]") {
                                    "Encrypted message"
                                } else {
                                    room.lastMessageText
                                }
                                val isEncryptedPreview = !othersTyping && !isLocallyCleared && (
                                    room.lastMessageText == "[Encrypted message]" ||
                                        room.lastMessageText == "Encrypted message" ||
                                        room.lastMessageText.startsWith("Encrypted ")
                                    )
                                if (isEncryptedPreview) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Server-managed encrypted",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                val hasDraft = !othersTyping && draftText.isNotBlank()
                                if (hasDraft) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.testTag("chat_list_draft_${room.id}")
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = roomAccent.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "Draft",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = roomAccent,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                        Text(
                                            text = draftText.trim().replace('\n', ' '),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else if (othersTyping) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.testTag("chat_list_typing_${room.id}")
                                    ) {
                                        AnimatedAudioWaveIndicator(
                                            color = roomAccent,
                                            barCount = 4,
                                            barWidth = 1.8.dp,
                                            barSpacing = 1.5.dp,
                                            maxHeight = 10.dp,
                                            isActive = true,
                                            durationMillis = 980,
                                            accessibilityLabel = "Typing indicator wave"
                                        )
                                        Text(
                                            text = typingText,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = roomAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else {
                                    Text(
                                        text = when {
                                            isLocallyCleared -> "Chat cleared"
                                            normalizedPreview.isNotBlank() -> normalizedPreview
                                            else -> "Say hello!"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (isArchived) {
                                IconButton(
                                    onClick = { onToggleArchive(room) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("quick_unarchive_${room.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Unarchive,
                                        contentDescription = "Unarchive chat",
                                        tint = roomAccent
                                    )
                                }
                            } else if (isUnread) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = roomAccent,
                                    modifier = Modifier.size(10.dp)
                                ) {}
                            }
                        }
                    }
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("Customize theme") },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = roomAccent
                    )
                },
                onClick = {
                    menuExpanded = false
                    onCustomizeTheme(room)
                }
            )
            DropdownMenuItem(
                text = { Text(if (isPinned) "Unpin chat" else "Pin chat") },
                leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                onClick = {
                    menuExpanded = false
                    onTogglePin(room)
                }
            )
            DropdownMenuItem(
                text = { Text(if (isMuted) "Unmute chat" else "Mute chat") },
                leadingIcon = {
                    Icon(
                        if (isMuted) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff,
                        contentDescription = null
                    )
                },
                onClick = {
                    menuExpanded = false
                    onToggleMute(room)
                }
            )
            DropdownMenuItem(
                text = { Text(if (isLocked) "Unlock chat" else "Lock chat") },
                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                onClick = {
                    menuExpanded = false
                    onToggleLock(room)
                }
            )
            DropdownMenuItem(
                text = { Text(if (isArchived) "Unarchive" else "Archive") },
                leadingIcon = {
                    Icon(
                        if (isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                        contentDescription = null
                    )
                },
                onClick = {
                    menuExpanded = false
                    onToggleArchive(room)
                }
            )
            DropdownMenuItem(
                text = { Text("Clear chat") },
                leadingIcon = { Icon(Icons.Rounded.CleaningServices, contentDescription = null) },
                onClick = {
                    menuExpanded = false
                    onClearChat(room)
                }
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
                    menuExpanded = false
                    onDeleteChat(room)
                }
            )
        }
    }
}
