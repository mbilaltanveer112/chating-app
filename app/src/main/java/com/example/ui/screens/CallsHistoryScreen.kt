package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.AddIcCall
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CallDirection
import com.example.data.model.CallSession
import com.example.data.model.CallType
import com.example.data.model.ChatRoom
import com.example.data.model.PublicProfile
import com.example.security.PrivacyVisibilityResolver
import com.example.ui.components.CallDiagnosticsSheet
import com.example.ui.components.UserAvatar
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import java.text.SimpleDateFormat
import java.util.Locale

enum class CallHistoryFilter(val label: String) {
    ALL("All"),
    MISSED("Missed"),
    VOICE("Voice"),
    VIDEO("Video"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing")
}

/**
 * Pure filter helper for call history entries matching direction/type chips and search text.
 */
fun filterCallHistory(
    sessions: List<CallSession>,
    filter: CallHistoryFilter,
    searchQuery: String,
    currentUserId: String,
    usersMap: Map<String, PublicProfile>
): List<CallSession> {
    val q = searchQuery.trim().lowercase()
    return sessions.filter { session ->
        val dir = session.directionFor(currentUserId)
        val matchesFilter = when (filter) {
            CallHistoryFilter.ALL -> true
            CallHistoryFilter.MISSED -> dir == CallDirection.MISSED || dir == CallDirection.REJECTED
            CallHistoryFilter.VOICE -> !session.isVideo
            CallHistoryFilter.VIDEO -> session.isVideo
            CallHistoryFilter.INCOMING -> dir == CallDirection.INCOMING
            CallHistoryFilter.OUTGOING -> dir == CallDirection.OUTGOING
        }
        if (!matchesFilter) return@filter false
        if (q.isEmpty()) return@filter true
        val peerUid = session.peerUidFor(currentUserId)
        val profile = usersMap[peerUid]
        val name = profile?.displayName ?: session.peerNameFor(currentUserId)
        val handle = profile?.handle.orEmpty()
        name.lowercase().contains(q) || handle.lowercase().contains(q)
    }
}

private data class GroupedCallEntry(
    val latest: CallSession,
    val sessions: List<CallSession>,
    val peerUid: String,
    val direction: CallDirection
) {
    val count: Int get() = sessions.size
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsHistoryScreen(
    currentUserId: String,
    callHistoryState: UiState<List<CallSession>>,
    usersState: UiState<List<PublicProfile>>,
    allChats: List<ChatRoom> = emptyList(),
    blockedUserIds: Set<String> = emptySet(),
    extraUsersMap: Map<String, PublicProfile> = emptyMap(),
    blockedEitherWayUserIds: Set<String> = blockedUserIds,
    onStartCall: (PublicProfile, CallType) -> Unit,
    onMessagePeer: (PublicProfile) -> Unit = {},
    onSendQuickReplyToPeer: (PublicProfile, String) -> Unit = { profile, _ -> onMessagePeer(profile) },
    onDeleteEntry: (String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(CallHistoryFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showNewCallSheet by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var quickReplyTarget by remember { mutableStateOf<Pair<PublicProfile, Boolean>?>(null) }
    val dateFormat = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val usersMap = remember(extraUsersMap, users) { extraUsersMap + users.associateBy { it.userId } }
    val trackedProfiles = remember(users, extraUsersMap) {
        (users + extraUsersMap.values).distinctBy { it.userId }
    }
    var presenceClockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(trackedProfiles) {
        val now = System.currentTimeMillis()
        presenceClockMs = now
        if (trackedProfiles.any { it.userId != currentUserId && PrivacyVisibilityResolver.isSessionActive(it, now) }) {
            while (true) {
                delay(5000L)
                presenceClockMs = System.currentTimeMillis()
            }
        }
    }
    val callableContacts = remember(users, currentUserId, blockedUserIds) {
        users.filter { it.userId != currentUserId && !blockedUserIds.contains(it.userId) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Calls",
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(
                        onClick = { showDiagnostics = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("call_history_diagnostics_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = "Call connection diagnostics"
                        )
                    }
                    IconButton(
                        onClick = { showNewCallSheet = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("new_call_top_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddIcCall,
                            contentDescription = "Start new call"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewCallSheet = true },
                modifier = Modifier.testTag("new_call_fab")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddIcCall,
                    contentDescription = "New call"
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search calls by name or @handle") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear call search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("calls_search_input")
            )

            val missedCount = remember(callHistoryState, currentUserId) {
                val list = (callHistoryState as? UiState.Success)?.data.orEmpty()
                list.count {
                    val dir = it.directionFor(currentUserId)
                    dir == CallDirection.MISSED || dir == CallDirection.REJECTED
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(CallHistoryFilter.entries) { filter ->
                    val chipLabel = if (filter == CallHistoryFilter.MISSED && missedCount > 0) {
                        "${filter.label} ($missedCount)"
                    } else {
                        filter.label
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(chipLabel) },
                        modifier = Modifier.testTag("call_filter_${filter.name.lowercase()}")
                    )
                }
            }

            when (callHistoryState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = callHistoryState.message,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                is UiState.Success -> {
                    val grouped = remember(callHistoryState.data, selectedFilter, searchQuery, currentUserId, usersMap) {
                        val filtered = filterCallHistory(
                            sessions = callHistoryState.data,
                            filter = selectedFilter,
                            searchQuery = searchQuery,
                            currentUserId = currentUserId,
                            usersMap = usersMap
                        )
                        // Group consecutive repeated calls with same peer & direction bucket (e.g. "Bilal (3)")
                        val result = ArrayList<GroupedCallEntry>()
                        for (session in filtered) {
                            val peerUid = session.peerUidFor(currentUserId)
                            val dir = session.directionFor(currentUserId)
                            val bucketMissed = dir == CallDirection.MISSED || dir == CallDirection.REJECTED
                            val prev = result.lastOrNull()
                            val prevMissed = prev != null && (prev.direction == CallDirection.MISSED || prev.direction == CallDirection.REJECTED)
                            if (prev != null && prev.peerUid == peerUid && prevMissed == bucketMissed &&
                                (bucketMissed || prev.direction == dir) &&
                                prev.latest.isVideo == session.isVideo
                            ) {
                                result[result.lastIndex] = prev.copy(sessions = prev.sessions + session)
                            } else {
                                result.add(GroupedCallEntry(latest = session, sessions = listOf(session), peerUid = peerUid, direction = dir))
                            }
                        }
                        result
                    }

                    if (grouped.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.widthIn(max = 360.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(56.dp)
                                )
                                Text(
                                    text = if (searchQuery.isNotBlank()) "No matching calls"
                                    else if (selectedFilter == CallHistoryFilter.ALL) "No calls yet"
                                    else "No ${selectedFilter.label.lowercase()} calls",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (searchQuery.isNotBlank()) "Try a different name or handle."
                                    else "Start clear voice or video calls directly with any contact.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = { showNewCallSheet = true },
                                    modifier = Modifier.testTag("empty_start_call_button")
                                ) {
                                    Icon(Icons.Rounded.AddIcCall, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Start a Call")
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(grouped, key = { it.latest.id }) { group ->
                                val session = group.latest
                                val peerUid = group.peerUid
                                val peerProfile = usersMap[peerUid] ?: PublicProfile(
                                    userId = peerUid,
                                    displayName = session.peerNameFor(currentUserId),
                                    avatarData = session.peerAvatarDataFor(currentUserId),
                                    photoUrl = session.peerPhotoUrlFor(currentUserId)
                                )
                                val direction = group.direction
                                val isMissed = direction == CallDirection.MISSED || direction == CallDirection.REJECTED
                                val dateStr = (session.createdAt ?: session.startedAt)
                                    ?.toDate()
                                    ?.let { dateFormat.format(it) }
                                    ?: "Just now"
                                val displayLabel = if (group.count > 1) {
                                    "${peerProfile.displayName} (${group.count})"
                                } else {
                                    peerProfile.displayName
                                }

                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isMissed) {
                                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        }
                                    ),
                                    border = if (isMissed) {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.28f))
                                    } else {
                                        null
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("call_history_item_${session.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        val isContact = PrivacyVisibilityResolver.isContactOfViewer(
                                            viewerUid = currentUserId,
                                            targetUid = peerUid,
                                            chats = allChats
                                        )
                                        val isBlocked = blockedUserIds.contains(peerUid) ||
                                            blockedEitherWayUserIds.contains(peerUid)
                                        val peerOnline = PrivacyVisibilityResolver.isEffectivelyOnline(
                                            target = usersMap[peerUid],
                                            viewerUid = currentUserId,
                                            isBlockedEitherWay = isBlocked,
                                            isContact = isContact,
                                            nowMillis = presenceClockMs
                                        )
                                        UserAvatar(
                                            name = peerProfile.displayName,
                                            avatarData = peerProfile.avatarData,
                                            photoUrl = peerProfile.photoUrl,
                                            isOnline = peerOnline,
                                            size = 48.dp
                                        )

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = displayLabel,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = when (direction) {
                                                        CallDirection.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
                                                        CallDirection.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
                                                        CallDirection.MISSED, CallDirection.REJECTED -> Icons.AutoMirrored.Rounded.CallMissed
                                                    },
                                                    contentDescription = direction.label,
                                                    tint = if (isMissed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = session.historySubtitle(currentUserId),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = dateStr,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                            )
                                            if (isMissed) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                val retryType = if (session.isVideo) CallType.VIDEO else CallType.VOICE
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    FilledTonalButton(
                                                        onClick = { onStartCall(peerProfile, retryType) },
                                                        colors = ButtonDefaults.filledTonalButtonColors(
                                                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                                            contentColor = MaterialTheme.colorScheme.error
                                                        ),
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                        modifier = Modifier.testTag("call_back_missed_${session.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = if (session.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = if (session.isVideo) "Video back" else "Call back",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                    FilledTonalButton(
                                                        onClick = { quickReplyTarget = peerProfile to session.isVideo },
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                        modifier = Modifier.testTag("missed_quick_reply_btn_${session.id}")
                                                    ) {
                                                        Text(
                                                            text = "Quick reply",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onMessagePeer(peerProfile) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("message_peer_${session.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ChatBubbleOutline,
                                                    contentDescription = "Message ${peerProfile.displayName}",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            IconButton(
                                                onClick = { onStartCall(peerProfile, CallType.VOICE) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("redial_voice_${session.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Call,
                                                    contentDescription = "Voice call ${peerProfile.displayName}",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            IconButton(
                                                onClick = { onStartCall(peerProfile, CallType.VIDEO) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("redial_video_${session.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Videocam,
                                                    contentDescription = "Video call ${peerProfile.displayName}",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    group.sessions.forEach { onDeleteEntry(it.id) }
                                                },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("delete_call_${session.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete call record",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewCallSheet) {
        ModalBottomSheet(
            onDismissRequest = { showNewCallSheet = false }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Start a Call",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (callableContacts.isEmpty()) {
                    Text(
                        text = "No other contacts found yet. Invite another account to start calling.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(340.dp)
                    ) {
                        items(callableContacts, key = { it.userId }) { contact ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val isContact = PrivacyVisibilityResolver.isContactOfViewer(
                                    viewerUid = currentUserId,
                                    targetUid = contact.userId,
                                    chats = allChats
                                )
                                val isBlocked = blockedUserIds.contains(contact.userId) ||
                                    blockedEitherWayUserIds.contains(contact.userId)
                                val visibleOnline = PrivacyVisibilityResolver.isEffectivelyOnline(
                                    target = contact,
                                    viewerUid = currentUserId,
                                    isBlockedEitherWay = isBlocked,
                                    isContact = isContact,
                                    nowMillis = presenceClockMs
                                )
                                UserAvatar(
                                    name = contact.displayName,
                                    avatarData = contact.avatarData,
                                    photoUrl = contact.photoUrl,
                                    isOnline = visibleOnline,
                                    size = 44.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (visibleOnline) "Online" else "@${contact.handle}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        showNewCallSheet = false
                                        onStartCall(contact, CallType.VOICE)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("sheet_voice_call_${contact.userId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Call,
                                        contentDescription = "Voice call ${contact.displayName}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        showNewCallSheet = false
                                        onStartCall(contact, CallType.VIDEO)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("sheet_video_call_${contact.userId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = "Video call ${contact.displayName}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDiagnostics) {
        CallDiagnosticsSheet(onDismiss = { showDiagnostics = false })
    }

    val qrTarget = quickReplyTarget
    if (qrTarget != null) {
        val (peerProfile, wasVideo) = qrTarget
        com.example.ui.components.MissedCallQuickReplySheet(
            peerName = peerProfile.displayName.ifBlank { "Contact" },
            isVideo = wasVideo,
            onCallBackVoice = { onStartCall(peerProfile, CallType.VOICE) },
            onCallBackVideo = { onStartCall(peerProfile, CallType.VIDEO) },
            onSendQuickReply = { reply -> onSendQuickReplyToPeer(peerProfile, reply) },
            onDismiss = { quickReplyTarget = null }
        )
    }
}
