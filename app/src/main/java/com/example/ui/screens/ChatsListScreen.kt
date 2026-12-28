package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.PublicProfile
import com.example.security.PrivacyVisibilityResolver
import com.example.ui.components.ArchiveInactiveChatsBottomSheet
import com.example.ui.components.ChatThemeBottomSheet
import com.example.ui.components.ChatsListSkeleton
import com.example.ui.components.ClearChatConfirmDialog
import com.example.ui.components.DeleteChatConfirmDialog
import com.example.ui.components.JoinGroupByCodeDialog
import com.example.ui.components.PulseQrTarget
import com.example.ui.components.QrScannerSheet
import com.example.ui.theme.ChatThemePreference
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatsListScreen(
    currentUserId: String,
    chatsState: UiState<List<ChatRoom>>,
    usersState: UiState<List<PublicProfile>>,
    searchQuery: String,
    showArchived: Boolean,
    isDarkTheme: Boolean = true,
    chatThemes: Map<String, String> = emptyMap(),
    lockedChatIds: Set<String> = emptySet(),
    mutedChatIds: Set<String> = emptySet(),
    draftByChat: Map<String, String> = emptyMap(),
    clearedAtByChat: Map<String, Long> = emptyMap(),
    blockedUserIds: Set<String> = emptySet(),
    extraUsersMap: Map<String, PublicProfile> = emptyMap(),
    blockedEitherWayUserIds: Set<String> = blockedUserIds,
    onSearchChange: (String) -> Unit,
    onToggleArchived: (Boolean) -> Unit,
    onOpenChat: (ChatRoom) -> Unit,
    onStartDirectChat: (PublicProfile) -> Unit,
    onTogglePin: (ChatRoom) -> Unit,
    onToggleArchive: (ChatRoom) -> Unit,
    onBatchArchiveChats: (List<String>) -> Unit = {},
    onBatchUnarchiveChats: (List<String>) -> Unit = {},
    onToggleLockChat: (ChatRoom) -> Unit = {},
    onToggleMuteChat: (ChatRoom) -> Unit = {},
    onOpenLockedChatsVault: () -> Unit = {},
    onOpenGlobalStarred: () -> Unit = {},
    onClearChat: (ChatRoom) -> Unit = {},
    onDeleteChat: (ChatRoom) -> Unit,
    onUpdateChatTheme: (ChatRoom, ChatThemePreference?) -> Unit = { _, _ -> },
    onApplyGlobalChatTheme: (ChatThemePreference?) -> Unit = {},
    onJoinGroupByCode: (String) -> Unit = {},
    messagesByChat: Map<String, List<ChatMessage>> = emptyMap(),
    onOpenChatById: (String) -> Unit = {},
    onScanQrTarget: (PulseQrTarget) -> Unit = {},
    onNewChatClick: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var selectedTabFilter by remember { mutableStateOf(ChatListFilter.INBOX) }
    var showArchiveManager by remember { mutableStateOf(false) }
    var showJoinGroupDialog by remember { mutableStateOf(false) }
    var showQrScannerSheet by remember { mutableStateOf(false) }
    var themeSheetRoom by remember { mutableStateOf<ChatRoom?>(null) }
    var pendingDeleteRoom by remember { mutableStateOf<ChatRoom?>(null) }
    var pendingClearRoom by remember { mutableStateOf<ChatRoom?>(null) }
    val activeFilter = if (showArchived) ChatListFilter.ARCHIVED else selectedTabFilter

    val allContacts = remember(usersState) {
        (usersState as? UiState.Success)?.data.orEmpty()
    }
    val usersMap = remember(extraUsersMap, allContacts) {
        extraUsersMap + allContacts.associateBy { it.userId }
    }
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    var typingClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val allRooms = (chatsState as? UiState.Success)?.data.orEmpty()
    val activeInboxRooms = remember(allRooms, currentUserId, lockedChatIds) {
        allRooms.filter { !lockedChatIds.contains(it.id) && !it.isArchivedBy(currentUserId) }
    }
    val archivedRooms = remember(allRooms, currentUserId, lockedChatIds) {
        allRooms.filter { !lockedChatIds.contains(it.id) && it.isArchivedBy(currentUserId) }
    }
    val archivedUnreadCount = remember(archivedRooms, currentUserId) {
        archivedRooms.count { it.isUnreadFor(currentUserId) }
    }
    val anyRemoteTypingFlag = allRooms.any { room -> room.typingUids.any { it != currentUserId } }
    LaunchedEffect(anyRemoteTypingFlag, allRooms) {
        typingClockMs = System.currentTimeMillis()
        if (anyRemoteTypingFlag) {
            while (true) {
                delay(1000L)
                typingClockMs = System.currentTimeMillis()
            }
        }
    }

    var presenceClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val trackedProfiles = remember(allContacts, extraUsersMap) {
        (allContacts + extraUsersMap.values).distinctBy { it.userId }
    }
    val anyActivePeer = trackedProfiles.any {
        it.userId != currentUserId && PrivacyVisibilityResolver.isSessionActive(it, presenceClockMs)
    }
    LaunchedEffect(anyActivePeer, trackedProfiles) {
        val now = System.currentTimeMillis()
        presenceClockMs = now
        if (trackedProfiles.any { it.userId != currentUserId && PrivacyVisibilityResolver.isSessionActive(it, now) }) {
            while (true) {
                delay(5000L)
                presenceClockMs = System.currentTimeMillis()
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewChatClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag("new_chat_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddComment,
                    contentDescription = "New conversation"
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PulseChat",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = when (activeFilter) {
                            ChatListFilter.ARCHIVED -> "Archived conversations (messages preserved)"
                            ChatListFilter.UNREAD -> "Unread conversations"
                            ChatListFilter.MUTED -> "Muted conversations"
                            ChatListFilter.GROUPS -> "Active group conversations"
                            ChatListFilter.INBOX -> "Real-time messages"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showQrScannerSheet = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("scan_qr_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = "Scan PulseChat QR code",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { showJoinGroupDialog = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("join_group_invite_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GroupAdd,
                            contentDescription = "Join group with invite code",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onOpenGlobalStarred,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_global_starred_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Starred messages and reminders",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { showArchiveManager = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_archive_manager_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Archive,
                            contentDescription = "Archive old or inactive chats",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Always-visible top search bar for contacts & active group conversations
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        text = "Search contacts, groups, or messages...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchChange("") },
                            modifier = Modifier.testTag("clear_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .testTag("search_chats_input")
            )

            // Scrollable Filter Pills
            val unreadCount = remember(activeInboxRooms, currentUserId) {
                activeInboxRooms.count { it.isUnreadFor(currentUserId) }
            }
            val mutedCount = remember(activeInboxRooms, mutedChatIds) {
                activeInboxRooms.count { mutedChatIds.contains(it.id) }
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                item(key = "chip_inbox") {
                    FilterChip(
                        selected = activeFilter == ChatListFilter.INBOX,
                        onClick = {
                            selectedTabFilter = ChatListFilter.INBOX
                            onToggleArchived(false)
                        },
                        label = { Text("Inbox") },
                        modifier = Modifier.testTag("filter_chip_inbox")
                    )
                }
                item(key = "chip_unread") {
                    FilterChip(
                        selected = activeFilter == ChatListFilter.UNREAD,
                        onClick = {
                            selectedTabFilter = if (activeFilter == ChatListFilter.UNREAD) {
                                ChatListFilter.INBOX
                            } else {
                                ChatListFilter.UNREAD
                            }
                            onToggleArchived(false)
                        },
                        label = {
                            Text(if (unreadCount > 0) "Unread ($unreadCount)" else "Unread")
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.MarkChatUnread,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("filter_chip_unread")
                    )
                }
                item(key = "chip_muted") {
                    FilterChip(
                        selected = activeFilter == ChatListFilter.MUTED,
                        onClick = {
                            selectedTabFilter = if (activeFilter == ChatListFilter.MUTED) {
                                ChatListFilter.INBOX
                            } else {
                                ChatListFilter.MUTED
                            }
                            onToggleArchived(false)
                        },
                        label = {
                            Text(if (mutedCount > 0) "Muted ($mutedCount)" else "Muted")
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("filter_chip_muted")
                    )
                }
                item(key = "chip_groups") {
                    FilterChip(
                        selected = activeFilter == ChatListFilter.GROUPS,
                        onClick = {
                            selectedTabFilter = if (activeFilter == ChatListFilter.GROUPS) {
                                ChatListFilter.INBOX
                            } else {
                                ChatListFilter.GROUPS
                            }
                            onToggleArchived(false)
                        },
                        label = { Text("Groups") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Group,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("filter_chip_groups")
                    )
                }
                item(key = "chip_archived") {
                    FilterChip(
                        selected = activeFilter == ChatListFilter.ARCHIVED,
                        onClick = {
                            selectedTabFilter = ChatListFilter.INBOX
                            onToggleArchived(true)
                        },
                        label = {
                            Text(
                                if (archivedRooms.isNotEmpty()) "Archived (${archivedRooms.size})"
                                else "Archived"
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Archive,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("filter_chip_archived")
                    )
                }
            }

            when (chatsState) {
                is UiState.Loading -> {
                    ChatsListSkeleton(itemCount = 6)
                }
                is UiState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = chatsState.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is UiState.Success -> {
                    val isSearching = searchQuery.trim().isNotEmpty()
                    val lockedCount = remember(chatsState.data, lockedChatIds) {
                        chatsState.data.count { lockedChatIds.contains(it.id) }
                    }
                    val flatFilteredChats = remember(chatsState.data, searchQuery, activeFilter, currentUserId, usersMap, lockedChatIds, mutedChatIds) {
                        ChatSearchMatcher.filterChats(
                            chats = chatsState.data,
                            currentUserId = currentUserId,
                            query = searchQuery,
                            filter = activeFilter,
                            usersMap = usersMap,
                            lockedChatIds = lockedChatIds,
                            mutedChatIds = mutedChatIds
                        )
                    }
                    val combinedBlockedIds = remember(blockedUserIds, blockedEitherWayUserIds) {
                        blockedUserIds + blockedEitherWayUserIds
                    }
                    val searchResults = remember(chatsState.data, allContacts, searchQuery, activeFilter, currentUserId, usersMap, lockedChatIds, mutedChatIds, combinedBlockedIds) {
                        ChatSearchMatcher.searchAcrossChatsAndContacts(
                            chats = chatsState.data,
                            contacts = allContacts,
                            currentUserId = currentUserId,
                            query = searchQuery,
                            filter = activeFilter,
                            usersMap = usersMap,
                            lockedChatIds = lockedChatIds,
                            mutedChatIds = mutedChatIds,
                            blockedUserIds = combinedBlockedIds
                        )
                    }

                    val messageMatches = remember(messagesByChat, clearedAtByChat, chatsState.data, currentUserId, searchQuery, lockedChatIds) {
                        if (!isSearching) emptyList()
                        else {
                            val visibleMessagesByChat = if (clearedAtByChat.isEmpty()) {
                                messagesByChat
                            } else {
                                messagesByChat.mapValues { (cid, msgs) ->
                                    val clearedMs = clearedAtByChat[cid] ?: 0L
                                    if (clearedMs <= 0L) msgs
                                    else msgs.filter { m ->
                                        val msgMs = m.createdAt?.toDate()?.time
                                        msgMs == null || msgMs > clearedMs
                                    }
                                }
                            }
                            ChatSearchMatcher.searchMessagesAcrossChats(
                                messagesByChat = visibleMessagesByChat,
                                chats = chatsState.data,
                                currentUserId = currentUserId,
                                query = searchQuery,
                                lockedChatIds = lockedChatIds
                            )
                        }
                    }

                    val showLockedBanner = !isSearching && activeFilter == ChatListFilter.INBOX && lockedCount > 0
                    if (showLockedBanner) {
                        LockedChatsEntryBanner(
                            lockedCount = lockedCount,
                            onClick = onOpenLockedChatsVault
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                    }

                    val showArchivedEntryBanner = !isSearching && activeFilter == ChatListFilter.INBOX && archivedRooms.isNotEmpty()
                    if (showArchivedEntryBanner) {
                        ArchivedChatsEntryBanner(
                            archivedCount = archivedRooms.size,
                            unreadCount = archivedUnreadCount,
                            onClick = {
                                selectedTabFilter = ChatListFilter.INBOX
                                onToggleArchived(true)
                            }
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                    }

                    if (!isSearching && activeFilter == ChatListFilter.ARCHIVED && archivedRooms.isNotEmpty()) {
                        ArchivedSectionHeaderCard(
                            archivedCount = archivedRooms.size,
                            hasActiveInboxChats = activeInboxRooms.isNotEmpty(),
                            onOpenArchiveManager = { showArchiveManager = true },
                            onUnarchiveAll = {
                                onBatchUnarchiveChats(archivedRooms.map { it.id })
                            }
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                    }

                    val showEmptyState = if (isSearching) searchResults.isEmpty && messageMatches.isEmpty() else flatFilteredChats.isEmpty()

                    if (showEmptyState) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(68.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = when {
                                                isSearching -> Icons.Rounded.SearchOff
                                                activeFilter == ChatListFilter.ARCHIVED -> Icons.Rounded.Archive
                                                activeFilter == ChatListFilter.UNREAD -> Icons.Rounded.MarkChatUnread
                                                activeFilter == ChatListFilter.MUTED -> Icons.Rounded.NotificationsOff
                                                activeFilter == ChatListFilter.GROUPS -> Icons.Rounded.Group
                                                else -> Icons.Rounded.Forum
                                            },
                                            contentDescription = "No conversations",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = when {
                                        isSearching -> "No matches for \"${searchQuery.trim()}\""
                                        activeFilter == ChatListFilter.ARCHIVED -> "No archived chats"
                                        activeFilter == ChatListFilter.UNREAD -> "You're all caught up!"
                                        activeFilter == ChatListFilter.MUTED -> "No muted chats"
                                        activeFilter == ChatListFilter.GROUPS -> "No active group conversations"
                                        else -> "Start your first conversation"
                                    },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = when {
                                        isSearching -> "Try another contact name, group title, or message keyword."
                                        activeFilter == ChatListFilter.ARCHIVED -> "Swipe left on any conversation or tap Archive Inactive Chats to tuck old threads away without deleting messages."
                                        activeFilter == ChatListFilter.UNREAD -> "Unread messages from friends and groups appear here."
                                        activeFilter == ChatListFilter.MUTED -> "Chats you mute in Chat Info appear here."
                                        activeFilter == ChatListFilter.GROUPS -> "Tap + to create a group conversation with your contacts."
                                        else -> "Tap + to message someone, create a group, or open Saved Notes."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (isSearching) {
                                    TextButton(onClick = { onSearchChange("") }) {
                                        Text("Clear Search")
                                    }
                                } else if (activeFilter == ChatListFilter.ARCHIVED) {
                                    if (activeInboxRooms.isNotEmpty()) {
                                        TextButton(
                                            onClick = { showArchiveManager = true },
                                            modifier = Modifier.testTag("empty_archived_manage_button")
                                        ) {
                                            Text("Archive Inactive Chats")
                                        }
                                    } else {
                                        TextButton(onClick = { onToggleArchived(false) }) {
                                            Text("Back to Inbox")
                                        }
                                    }
                                } else if (activeFilter == ChatListFilter.UNREAD || activeFilter == ChatListFilter.MUTED) {
                                    TextButton(
                                        onClick = { selectedTabFilter = ChatListFilter.INBOX },
                                        modifier = Modifier.testTag("empty_filter_back_to_inbox_button")
                                    ) {
                                        Text("Back to Inbox")
                                    }
                                } else {
                                    TextButton(onClick = onNewChatClick) {
                                        Text("Start a Chat")
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isSearching) {
                                if (searchResults.groupChats.isNotEmpty()) {
                                    item(key = "section_groups") {
                                        SearchSectionHeader(title = "Group Conversations (${searchResults.groupChats.size})")
                                    }
                                    items(searchResults.groupChats, key = { "grp_${it.id}" }) { room ->
                                        ChatRoomListItem(
                                            room = room,
                                            allRooms = allRooms,
                                            currentUserId = currentUserId,
                                            usersMap = usersMap,
                                            blockedUserIds = blockedUserIds,
                                            blockedEitherWayUserIds = blockedEitherWayUserIds,
                                            isLocked = lockedChatIds.contains(room.id),
                                            isMuted = mutedChatIds.contains(room.id),
                                            draftText = draftByChat[room.id].orEmpty(),
                                            clearedAtMs = clearedAtByChat[room.id] ?: 0L,
                                            isDarkTheme = isDarkTheme,
                                            themeSpec = chatThemes[room.id],
                                            typingClockMs = typingClockMs,
                                            presenceClockMs = presenceClockMs,
                                            timeFormatter = timeFormatter,
                                            onOpenChat = onOpenChat,
                                            onTogglePin = onTogglePin,
                                            onToggleArchive = onToggleArchive,
                                            onToggleLock = onToggleLockChat,
                                            onToggleMute = onToggleMuteChat,
                                            onCustomizeTheme = { themeSheetRoom = it },
                                            onClearChat = { pendingClearRoom = it },
                                            onDeleteChat = { pendingDeleteRoom = it }
                                        )
                                    }
                                }

                                if (searchResults.directChats.isNotEmpty()) {
                                    item(key = "section_direct") {
                                        SearchSectionHeader(title = "Direct Conversations (${searchResults.directChats.size})")
                                    }
                                    items(searchResults.directChats, key = { "dm_${it.id}" }) { room ->
                                        ChatRoomListItem(
                                            room = room,
                                            allRooms = allRooms,
                                            currentUserId = currentUserId,
                                            usersMap = usersMap,
                                            blockedUserIds = blockedUserIds,
                                            blockedEitherWayUserIds = blockedEitherWayUserIds,
                                            isLocked = lockedChatIds.contains(room.id),
                                            isMuted = mutedChatIds.contains(room.id),
                                            draftText = draftByChat[room.id].orEmpty(),
                                            clearedAtMs = clearedAtByChat[room.id] ?: 0L,
                                            isDarkTheme = isDarkTheme,
                                            themeSpec = chatThemes[room.id],
                                            typingClockMs = typingClockMs,
                                            presenceClockMs = presenceClockMs,
                                            timeFormatter = timeFormatter,
                                            onOpenChat = onOpenChat,
                                            onTogglePin = onTogglePin,
                                            onToggleArchive = onToggleArchive,
                                            onToggleLock = onToggleLockChat,
                                            onToggleMute = onToggleMuteChat,
                                            onCustomizeTheme = { themeSheetRoom = it },
                                            onClearChat = { pendingClearRoom = it },
                                            onDeleteChat = { pendingDeleteRoom = it }
                                        )
                                    }
                                }

                                if (searchResults.contacts.isNotEmpty()) {
                                    item(key = "section_contacts") {
                                        SearchSectionHeader(title = "Contacts (${searchResults.contacts.size})")
                                    }
                                    items(searchResults.contacts, key = { "contact_${it.userId}" }) { contact ->
                                        val isContact = PrivacyVisibilityResolver.isContactOfViewer(
                                            viewerUid = currentUserId,
                                            targetUid = contact.userId,
                                            chats = allRooms
                                        )
                                        val visibleOnline = PrivacyVisibilityResolver.isEffectivelyOnline(
                                            target = contact,
                                            viewerUid = currentUserId,
                                            isBlockedEitherWay = blockedEitherWayUserIds.contains(contact.userId),
                                            isContact = isContact,
                                            nowMillis = presenceClockMs
                                        )
                                        ContactSearchResultItem(
                                            contact = contact,
                                            isOnline = visibleOnline,
                                            onClick = {
                                                focusManager.clearFocus()
                                                onStartDirectChat(contact)
                                            }
                                        )
                                    }
                                }

                                if (messageMatches.isNotEmpty()) {
                                    item(key = "section_global_messages") {
                                        SearchSectionHeader(title = "Messages (${messageMatches.size})")
                                    }
                                    items(messageMatches, key = { "msg_${it.chatId}_${it.messageId}" }) { match ->
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            tonalElevation = 1.dp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    focusManager.clearFocus()
                                                    onOpenChatById(match.chatId)
                                                }
                                                .testTag("global_message_match_${match.messageId}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = match.chatTitle,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (match.timestampMs > 0L) {
                                                        Text(
                                                            text = timeFormatter.format(java.util.Date(match.timestampMs)),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "${match.senderName}: ${match.snippet}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                items(flatFilteredChats, key = { it.id }) { room ->
                                    ChatRoomListItem(
                                        room = room,
                                        allRooms = allRooms,
                                        currentUserId = currentUserId,
                                        usersMap = usersMap,
                                        blockedUserIds = blockedUserIds,
                                        blockedEitherWayUserIds = blockedEitherWayUserIds,
                                        isLocked = lockedChatIds.contains(room.id),
                                        isMuted = mutedChatIds.contains(room.id),
                                        draftText = draftByChat[room.id].orEmpty(),
                                        clearedAtMs = clearedAtByChat[room.id] ?: 0L,
                                        isDarkTheme = isDarkTheme,
                                        themeSpec = chatThemes[room.id],
                                        typingClockMs = typingClockMs,
                                        presenceClockMs = presenceClockMs,
                                        timeFormatter = timeFormatter,
                                        onOpenChat = onOpenChat,
                                        onTogglePin = onTogglePin,
                                        onToggleArchive = onToggleArchive,
                                        onToggleLock = onToggleLockChat,
                                        onToggleMute = onToggleMuteChat,
                                        onCustomizeTheme = { themeSheetRoom = it },
                                        onClearChat = { pendingClearRoom = it },
                                        onDeleteChat = { pendingDeleteRoom = it }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showArchiveManager) {
        ArchiveInactiveChatsBottomSheet(
            activeChats = activeInboxRooms,
            currentUserId = currentUserId,
            usersMap = usersMap,
            onArchiveSelected = { ids -> onBatchArchiveChats(ids) },
            onDismiss = { showArchiveManager = false }
        )
    }

    val targetThemeRoom = themeSheetRoom
    if (targetThemeRoom != null) {
        val currentPref = remember(targetThemeRoom.id, chatThemes) {
            ChatThemePreference.resolveForChat(chatThemes, targetThemeRoom.id)
        }
        ChatThemeBottomSheet(
            chatTitle = targetThemeRoom.displayTitleFor(currentUserId),
            initialTheme = currentPref,
            isDarkTheme = isDarkTheme,
            onApplyTheme = { pref -> onUpdateChatTheme(targetThemeRoom, pref) },
            onApplyToAllChats = { pref -> onApplyGlobalChatTheme(pref) },
            onDismiss = { themeSheetRoom = null }
        )
    }

    if (showJoinGroupDialog) {
        JoinGroupByCodeDialog(
            onJoin = { code ->
                showJoinGroupDialog = false
                onJoinGroupByCode(code)
            },
            onScanQr = { showQrScannerSheet = true },
            onDismiss = { showJoinGroupDialog = false }
        )
    }

    if (showQrScannerSheet) {
        QrScannerSheet(
            onTargetDetected = { target ->
                showQrScannerSheet = false
                onScanQrTarget(target)
            },
            onDismiss = { showQrScannerSheet = false }
        )
    }

    val deleteTarget = pendingDeleteRoom
    if (deleteTarget != null) {
        DeleteChatConfirmDialog(
            roomTitle = deleteTarget.displayTitleFor(currentUserId),
            isGroup = deleteTarget.isGroup,
            onConfirm = {
                pendingDeleteRoom = null
                onDeleteChat(deleteTarget)
            },
            onDismiss = { pendingDeleteRoom = null }
        )
    }

    val clearTarget = pendingClearRoom
    if (clearTarget != null) {
        ClearChatConfirmDialog(
            roomTitle = clearTarget.displayTitleFor(currentUserId),
            onConfirm = {
                pendingClearRoom = null
                onClearChat(clearTarget)
            },
            onDismiss = { pendingClearRoom = null }
        )
    }
}
