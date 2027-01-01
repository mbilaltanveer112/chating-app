package com.example.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminAnalyticsCalculator
import com.example.data.model.AdminChatListItem
import com.example.data.model.AdminChatSummary
import com.example.data.model.AdminChatsPage
import com.example.data.model.AdminRole
import com.example.data.model.AdminUserBlockStat
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.ChatRoom
import com.example.data.model.E2EE_ADMIN_CONTENT_NOTICE
import com.example.data.model.PublicProfile
import com.google.firebase.Timestamp
import com.example.data.model.UserModerationRecord
import com.example.data.model.UserReport
import com.example.data.model.formatCallDuration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminUsersSection(
    currentAdminUid: String,
    currentAdminRole: AdminRole,
    profiles: List<PublicProfile>,
    moderationMap: Map<String, UserModerationRecord>,
    reports: List<UserReport>,
    blockStatsMap: Map<String, AdminUserBlockStat> = emptyMap(),
    onUpdateUserStatus: (String, String, String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("all") } // all, online, suspended, reported
    var inspectTarget by remember { mutableStateOf<PublicProfile?>(null) }
    var actionTarget by remember { mutableStateOf<Pair<PublicProfile, String>?>(null) }
    var actionReason by remember { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()) }

    val reportedCounts = remember(reports) {
        reports.groupingBy { it.reportedUserId }.eachCount()
    }

    val filtered = remember(profiles, moderationMap, reportedCounts, search, filterMode) {
        val q = search.trim().lowercase(Locale.US)
        profiles.filter { profile ->
            val mod = moderationMap[profile.userId]
            val online = AdminAnalyticsCalculator.isUserCurrentlyOnline(profile)
            val isSusp = mod?.isSuspended == true
            val isSuspicious = mod?.isFlagged == true || (reportedCounts[profile.userId] ?: 0) > 0

            val matchesFilter = when (filterMode) {
                "online" -> online && !isSusp
                "suspended" -> isSusp
                "reported" -> isSuspicious
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                profile.displayName.lowercase(Locale.US).contains(q) ||
                profile.handle.lowercase(Locale.US).contains(q) ||
                profile.userId.lowercase(Locale.US).contains(q)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionHeader(
                title = "Users Management",
                subtitle = "${profiles.size} registered profile(s) • Passwords and private E2EE keys are never accessible"
            )
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search by username, display name, or UID...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("admin_users_search")
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "all" to "All (${profiles.size})",
                    "online" to "Online",
                    "suspended" to "Suspended",
                    "reported" to "Reported / Flagged"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = filterMode == key,
                        onClick = { filterMode = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                AdminPanelCard {
                    Text(
                        text = "No matching user accounts found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AdminTokens.TextMuted
                    )
                }
            }
        } else {
            items(filtered, key = { it.userId }) { profile ->
                val mod = moderationMap[profile.userId]
                val isOnline = AdminAnalyticsCalculator.isUserCurrentlyOnline(profile)
                val repCount = reportedCounts[profile.userId] ?: 0
                val lastSeenStr = profile.lastSeen?.toDate()?.let { dateFmt.format(it) } ?: "Never"
                val createdStr = profile.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Unknown"

                AdminPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.displayName.ifBlank { "PulseChat User" },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = AdminTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "@${profile.handle.ifBlank { "user" }} • UID: ${profile.userId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.TextSecondary,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (mod?.isSuspended == true) {
                                AdminStatusPill(label = "Suspended", color = AdminTokens.Rose)
                            } else if (mod?.isFlagged == true) {
                                AdminStatusPill(label = "Flagged", color = AdminTokens.Amber)
                            } else {
                                AdminStatusPill(
                                    label = if (isOnline) "Online" else "Offline",
                                    color = if (isOnline) AdminTokens.Emerald else AdminTokens.TextMuted
                                )
                            }
                            if (repCount > 0) {
                                AdminStatusPill(label = "$repCount report(s)", color = AdminTokens.Amber)
                            }
                        }
                    }

                    Text(
                        text = "Last seen: $lastSeenStr • Created: $createdStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminTokens.TextMuted
                    )
                    if (!mod?.reason.isNullOrBlank()) {
                        Text(
                            text = "Moderation note: ${mod?.reason.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.Amber
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { inspectTarget = profile }) {
                            Text("View Profile")
                        }
                        if (currentAdminRole.canManageUsers && profile.userId != currentAdminUid) {
                            if (mod?.isSuspended == true) {
                                Button(
                                    onClick = {
                                        actionReason = ""
                                        actionTarget = profile to "active"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AdminTokens.Emerald)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(" Reactivate")
                                }
                            } else if (mod?.isFlagged == true) {
                                OutlinedButton(
                                    onClick = {
                                        actionReason = ""
                                        actionTarget = profile to "active"
                                    },
                                    modifier = Modifier.testTag("admin_user_clear_flag_${profile.userId}")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(" Clear Flag")
                                }
                                Button(
                                    onClick = {
                                        actionReason = ""
                                        actionTarget = profile to "suspended"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AdminTokens.Rose)
                                ) {
                                    Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(" Suspend")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        actionReason = ""
                                        actionTarget = profile to "flagged"
                                    },
                                    modifier = Modifier.testTag("admin_user_flag_${profile.userId}")
                                ) {
                                    Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(" Flag")
                                }
                                Button(
                                    onClick = {
                                        actionReason = ""
                                        actionTarget = profile to "suspended"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AdminTokens.Rose)
                                ) {
                                    Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(" Suspend")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectTarget?.let { user ->
        val mod = moderationMap[user.userId]
        val blkStat = blockStatsMap[user.userId]
        val userReportsCount = reportedCounts[user.userId] ?: 0
        val createdStr = user.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Unknown"
        val lastSeenStr = user.lastSeen?.toDate()?.let { dateFmt.format(it) } ?: "Never"
        AlertDialog(
            onDismissRequest = { inspectTarget = null },
            title = { Text(user.displayName.ifBlank { user.userId }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("UID: ${user.userId}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    Text("Handle: @${user.handle}", style = MaterialTheme.typography.bodySmall)
                    Text("Bio: ${user.bio.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                    Text("Registered: $createdStr", style = MaterialTheme.typography.bodySmall)
                    Text("Last seen: $lastSeenStr", style = MaterialTheme.typography.bodySmall)
                    Text("Discoverable directory: ${user.discoverable}", style = MaterialTheme.typography.bodySmall)
                    Text("Last seen visibility: ${user.lastSeenVisibility}", style = MaterialTheme.typography.bodySmall)
                    Text("Account status: ${mod?.status ?: "active"}", style = MaterialTheme.typography.bodySmall)
                    Text("Reports against user: $userReportsCount", style = MaterialTheme.typography.bodySmall)
                    if (blkStat != null) {
                        Text(
                            "Blocking totals: ${blkStat.totalBlockedByUser} blocked by user • ${blkStat.totalTimesBlocked} times blocked",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (!mod?.reason.isNullOrBlank()) {
                        Text(
                            "Moderation history note: ${mod?.reason.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.Amber
                        )
                    }
                    Text(
                        "Privacy Protection: Passwords, PIN hashes, and private E2EE keys are isolated on device / secure backend and hidden from administrators.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AdminTokens.TextMuted
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectTarget = null }) { Text("Close") }
            }
        )
    }

    actionTarget?.let { (user, nextStatus) ->
        AlertDialog(
            onDismissRequest = { actionTarget = null },
            title = {
                Text(
                    when (nextStatus) {
                        "suspended" -> "Suspend @${user.handle.ifBlank { user.userId }}?"
                        "flagged" -> "Flag Suspicious Account?"
                        else -> "Reactivate Account?"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = when (nextStatus) {
                            "suspended" -> "Suspending disables login tokens and restricts chat/call access immediately."
                            "flagged" -> "Marks account as suspicious in moderation queues without blocking access."
                            else -> "Restores active access for this user account."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = actionReason,
                        onValueChange = { actionReason = it },
                        label = { Text("Audit Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateUserStatus(user.userId, nextStatus, actionReason)
                        actionTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (nextStatus == "suspended") AdminTokens.Rose else AdminTokens.AccentCyan
                    )
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { actionTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun AdminMessagesChatsSection(
    chats: List<ChatRoom>,
    reports: List<UserReport>,
    paginatedChats: AdminChatsPage = AdminChatsPage(),
    paginatedChatsLoading: Boolean = false,
    chatsError: String? = null,
    isBackendConfigured: Boolean = false,
    onSearchServerChats: ((search: String, typeFilter: String, reset: Boolean) -> Unit)? = null,
    onInspectChatSummary: (suspend (ChatRoom) -> AdminChatSummary)? = null,
    onOpenReportInModeration: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("all") } // all | direct | group
    var tab by remember { mutableStateOf("metadata") } // metadata | reported_evidence
    var inspectedRoom by remember { mutableStateOf<ChatRoom?>(null) }
    var inspectedSummary by remember { mutableStateOf<AdminChatSummary?>(null) }
    var isLoadingSummary by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    LaunchedEffect(inspectedRoom) {
        val room = inspectedRoom ?: return@LaunchedEffect
        isLoadingSummary = true
        inspectedSummary = if (onInspectChatSummary != null) {
            onInspectChatSummary(room)
        } else {
            AdminChatSummary(
                chatId = room.id,
                type = if (room.isGroup) "group" else "direct",
                title = if (room.isGroup) room.title.ifBlank { "Untitled Group" } else "Direct Conversation",
                participantCount = room.memberUids.size,
                messageCount = null,
                createdAtEpochMs = room.createdAt?.toDate()?.time ?: 0L,
                lastActivityEpochMs = room.lastActivityEpochMs(),
                encryptionStatus = "end_to_end_encrypted",
                contentNotice = E2EE_ADMIN_CONTENT_NOTICE
            )
        }
        isLoadingSummary = false
    }

    val reportedChatContent = remember(reports) {
        reports.filter { it.chatId.isNotBlank() || it.messagePreview.isNotBlank() }
    }

    val useServerPaginated = isBackendConfigured &&
        onSearchServerChats != null &&
        (paginatedChats.scannedCount > 0 || paginatedChats.chats.isNotEmpty() || paginatedChatsLoading)

    val filteredChats = remember(chats, search, typeFilter) {
        val q = search.trim().lowercase(Locale.US)
        chats.filter { room ->
            val matchesType = when (typeFilter) {
                "direct" -> !room.isGroup
                "group" -> room.isGroup
                else -> true
            }
            val matchesSearch = q.isEmpty() ||
                room.id.lowercase(Locale.US).contains(q) ||
                room.title.lowercase(Locale.US).contains(q) ||
                room.memberUids.any { it.lowercase(Locale.US).contains(q) } ||
                room.memberNames.values.any { it.lowercase(Locale.US).contains(q) }
            matchesType && matchesSearch
        }
    }

    val displayedCount = if (useServerPaginated) paginatedChats.chats.size else chats.size

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionHeader(
                title = "Messages & Chats",
                subtitle = "Conversation metadata & user-submitted report evidence"
            )
        }

        // Strict E2EE Privacy Safeguard Card
        item {
            AdminPanelCard(accentBorder = AdminTokens.AccentCyan.copy(alpha = 0.45f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EnhancedEncryption,
                        contentDescription = null,
                        tint = AdminTokens.AccentCyan
                    )
                    Column {
                        Text(
                            text = "End-to-End Encryption Enforced",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = AdminTokens.TextPrimary
                        )
                        Text(
                            text = "Admins cannot read private chat messages or access encryption keys. Only metadata and message excerpts explicitly attached to user safety reports are displayed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextSecondary
                        )
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = tab == "metadata",
                    onClick = { tab = "metadata" },
                    label = { Text("Chat Metadata ($displayedCount)") }
                )
                FilterChip(
                    selected = tab == "reported_evidence",
                    onClick = { tab = "reported_evidence" },
                    label = { Text("Reported Content (${reportedChatContent.size})") }
                )
            }
        }

        if (tab == "metadata") {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search participants, group title, or chat ID...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("admin_chats_search")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("all" to "All", "direct" to "Direct", "group" to "Groups").forEach { (key, label) ->
                            FilterChip(
                                selected = typeFilter == key,
                                onClick = {
                                    typeFilter = key
                                    onSearchServerChats?.invoke(search, key, true)
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("admin_chats_type_$key")
                            )
                        }
                    }
                    if (isBackendConfigured && onSearchServerChats != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (paginatedChats.scannedCount > 0) {
                                    "Scanned ${paginatedChats.scannedCount} chat(s)" +
                                        if (paginatedChats.hasMore) " • more available" else ""
                                } else {
                                    "Search all conversations on server"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.TextMuted,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onSearchServerChats(search, typeFilter, true) },
                                enabled = !paginatedChatsLoading,
                                modifier = Modifier.testTag("admin_chats_search_server")
                            ) {
                                Text("Search All")
                            }
                        }
                    }
                }
            }

            if (!chatsError.isNullOrBlank()) {
                item {
                    AdminPanelCard(accentBorder = AdminTokens.Rose.copy(alpha = 0.5f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = chatsError,
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.Rose,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { onSearchServerChats?.invoke(search, typeFilter, true) },
                                enabled = !paginatedChatsLoading
                            ) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }

            if (useServerPaginated) {
                if (paginatedChatsLoading && paginatedChats.chats.isEmpty()) {
                    item {
                        AdminPanelCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("Searching conversations...", color = AdminTokens.TextSecondary)
                            }
                        }
                    }
                } else if (paginatedChats.chats.isEmpty()) {
                    item {
                        AdminPanelCard {
                            Text("No conversations match your search.", color = AdminTokens.TextMuted)
                        }
                    }
                } else {
                    items(paginatedChats.chats, key = { it.chatId }) { item ->
                        AdminServerChatMetadataCard(
                            item = item,
                            dateFmt = dateFmt,
                            onInspect = {
                                inspectedSummary = null
                                inspectedRoom = item.toMetadataChatRoom()
                            }
                        )
                    }
                    if (paginatedChats.hasMore) {
                        item {
                            OutlinedButton(
                                onClick = { onSearchServerChats?.invoke(search, typeFilter, false) },
                                enabled = !paginatedChatsLoading,
                                modifier = Modifier.fillMaxWidth().testTag("admin_chats_load_more")
                            ) {
                                if (paginatedChatsLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text(" Loading...")
                                } else {
                                    Text("Load More Conversations")
                                }
                            }
                        }
                    }
                }
            } else if (filteredChats.isEmpty()) {
                item {
                    AdminPanelCard {
                        Text("No conversations match your search.", color = AdminTokens.TextMuted)
                    }
                }
            } else {
                items(filteredChats, key = { it.id }) { room ->
                    val participants = room.memberUids.joinToString(", ") { uid ->
                        room.memberNames[uid]?.takeIf { it.isNotBlank() } ?: uid.take(10)
                    }
                    val lastAct = room.lastMessageAt?.toDate()?.let { dateFmt.format(it) }
                        ?: room.createdAt?.toDate()?.let { dateFmt.format(it) }
                        ?: "Pending"
                    AdminPanelCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (room.isGroup) room.title.ifBlank { "Untitled Group" } else "Direct Conversation",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = AdminTokens.TextPrimary
                                )
                                Text(
                                    text = "ID: ${room.id} • Last activity: $lastAct",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AdminTokens.TextMuted,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            AdminStatusPill(
                                label = if (room.isGroup) "Group (${room.memberUids.size})" else "Direct (${room.memberUids.size})",
                                color = if (room.isGroup) AdminTokens.AccentIndigo else AdminTokens.AccentCyan
                            )
                        }
                        Text(
                            text = "Participants: $participants",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextSecondary
                        )
                        Text(
                            text = E2EE_ADMIN_CONTENT_NOTICE,
                            style = MaterialTheme.typography.labelSmall,
                            color = AdminTokens.TextMuted
                        )
                        OutlinedButton(
                            onClick = {
                                inspectedSummary = null
                                inspectedRoom = room
                            },
                            modifier = Modifier.testTag("admin_chat_inspect_${room.id}")
                        ) {
                            Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(" Inspect Metadata")
                        }
                    }
                }
            }
        } else {
            if (reportedChatContent.isEmpty()) {
                item {
                    AdminPanelCard {
                        Text(
                            text = "No reported chat excerpts submitted by users.",
                            color = AdminTokens.TextMuted
                        )
                    }
                }
            } else {
                items(reportedChatContent, key = { it.id }) { rep ->
                    AdminPanelCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${rep.categoryEnum.label} • Report #${rep.id.takeLast(6).uppercase(Locale.US)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = AdminTokens.TextPrimary
                            )
                            AdminStatusPill(label = rep.statusEnum.label, color = colorForReportStatus(rep.statusEnum))
                        }
                        Text(
                            text = "Reporter: ${rep.reporterName} • Reported User: ${rep.reportedUserName.ifBlank { rep.reportedUserId }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextSecondary
                        )
                        if (rep.chatId.isNotBlank()) {
                            Text(
                                text = "Chat ID: ${rep.chatId}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = AdminTokens.TextMuted
                            )
                        }
                        if (rep.messagePreview.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AdminTokens.BgElevated,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "User-Submitted Evidence: \"${rep.messagePreview}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AdminTokens.TextPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        OutlinedButton(onClick = onOpenReportInModeration) {
                            Text("Review in Moderation Queue")
                        }
                    }
                }
            }
        }
    }

    inspectedRoom?.let { room ->
        val summary = inspectedSummary
        val createdStr = (summary?.createdAtEpochMs?.takeIf { it > 0L } ?: room.createdAt?.toDate()?.time)
            ?.let { dateFmt.format(Date(it)) } ?: "Unknown"
        val lastActStr = (summary?.lastActivityEpochMs?.takeIf { it > 0L } ?: room.lastActivityEpochMs().takeIf { it > 0L })
            ?.let { dateFmt.format(Date(it)) } ?: "Pending"
        AlertDialog(
            onDismissRequest = { inspectedRoom = null },
            title = {
                Text(if (room.isGroup) room.title.ifBlank { "Untitled Group" } else "Direct Conversation Metadata")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AdminTokens.BgElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EnhancedEncryption,
                                contentDescription = "End-to-end encrypted",
                                tint = AdminTokens.AccentCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = summary?.contentNotice?.ifBlank { E2EE_ADMIN_CONTENT_NOTICE }
                                    ?: E2EE_ADMIN_CONTENT_NOTICE,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = AdminTokens.TextPrimary
                            )
                        }
                    }
                    if (isLoadingSummary) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text("Loading metadata...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text("Chat ID: ${room.id}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    Text("Type: ${if (room.isGroup) "Group" else "Direct"}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Participants (${room.memberUids.size}): " +
                            room.memberUids.joinToString(", ") { uid ->
                                room.memberNames[uid]?.takeIf { it.isNotBlank() } ?: uid.take(10)
                            },
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Message Count: ${summary?.messageCount?.toString() ?: "Connect backend for exact count"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("Created: $createdStr • Last activity: $lastActStr", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Encryption Status: End-to-End Encrypted (zero-knowledge; admin decryption blocked)",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("Disappearing Timer: ${room.disappearingOption.shortLabel}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedRoom = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun AdminServerChatMetadataCard(
    item: AdminChatListItem,
    dateFmt: SimpleDateFormat,
    onInspect: () -> Unit
) {
    val isGroup = item.type.equals("group", ignoreCase = true)
    val participants = item.participants.joinToString(", ") { p ->
        p.displayName.ifBlank { p.username.ifBlank { p.uid.take(10) } }
    }
    val lastAct = item.lastActivityEpochMs.takeIf { it > 0L }?.let { dateFmt.format(Date(it)) }
        ?: item.createdAtEpochMs.takeIf { it > 0L }?.let { dateFmt.format(Date(it)) }
        ?: "Pending"
    AdminPanelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isGroup) item.title.ifBlank { "Untitled Group" } else "Direct Conversation",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AdminTokens.TextPrimary
                )
                Text(
                    text = "ID: ${item.chatId} • Last activity: $lastAct",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdminTokens.TextMuted,
                    fontFamily = FontFamily.Monospace
                )
            }
            AdminStatusPill(
                label = if (isGroup) "Group (${item.participantCount})" else "Direct (${item.participantCount})",
                color = if (isGroup) AdminTokens.AccentIndigo else AdminTokens.AccentCyan
            )
        }
        Text(
            text = "Participants: ${participants.ifBlank { "${item.participantCount} member(s)" }} • ${item.messageCount} msg(s)",
            style = MaterialTheme.typography.bodySmall,
            color = AdminTokens.TextSecondary
        )
        Text(
            text = E2EE_ADMIN_CONTENT_NOTICE,
            style = MaterialTheme.typography.labelSmall,
            color = AdminTokens.TextMuted
        )
        OutlinedButton(
            onClick = onInspect,
            modifier = Modifier.testTag("admin_chat_inspect_${item.chatId}")
        ) {
            Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(" Inspect Metadata")
        }
    }
}

private fun AdminChatListItem.toMetadataChatRoom(): ChatRoom {
    val names = participants.associate { p ->
        p.uid to p.displayName.ifBlank { p.username.ifBlank { p.uid.take(10) } }
    }
    return ChatRoom(
        id = chatId,
        type = type,
        title = title,
        memberUids = participants.map { it.uid },
        memberNames = names,
        createdAt = createdAtEpochMs.takeIf { it > 0L }?.let { Timestamp(Date(it)) },
        lastMessageAt = lastActivityEpochMs.takeIf { it > 0L }?.let { Timestamp(Date(it)) }
    )
}

@Composable
fun AdminCallsSection(
    calls: List<CallSession>
) {
    var statusFilter by remember { mutableStateOf("all") }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()) }

    val filtered = remember(calls, statusFilter) {
        when (statusFilter) {
            "completed" -> calls.filter { it.callStatus == CallStatus.ENDED }
            "missed" -> calls.filter { it.callStatus == CallStatus.MISSED }
            "rejected" -> calls.filter { it.callStatus == CallStatus.REJECTED }
            "failed" -> calls.filter { it.callStatus == CallStatus.FAILED }
            else -> calls
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionHeader(
                title = "Calls Management",
                subtitle = "${calls.size} call records • Audio, video streams, and SDP are strictly private"
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "all" to "All (${calls.size})",
                    "completed" to "Completed",
                    "missed" to "Missed",
                    "rejected" to "Rejected",
                    "failed" to "Failed"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = statusFilter == key,
                        onClick = { statusFilter = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                AdminPanelCard {
                    Text("No call records match the selected status.", color = AdminTokens.TextMuted)
                }
            }
        } else {
            items(filtered, key = { it.id }) { call ->
                val timestamp = call.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Pending"
                val statusColor = when (call.callStatus) {
                    CallStatus.ENDED, CallStatus.CONNECTED -> AdminTokens.Emerald
                    CallStatus.MISSED -> AdminTokens.Amber
                    CallStatus.REJECTED -> AdminTokens.AccentIndigo
                    CallStatus.FAILED -> AdminTokens.Rose
                    else -> AdminTokens.AccentCyan
                }
                AdminPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (call.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                contentDescription = null,
                                tint = if (call.isVideo) AdminTokens.AccentViolet else AdminTokens.AccentCyan
                            )
                            Column {
                                Text(
                                    text = "${call.callerName} -> ${call.calleeName}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = AdminTokens.TextPrimary
                                )
                                Text(
                                    text = "${call.type.displayLabel} • $timestamp",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AdminTokens.TextMuted
                                )
                            }
                        }
                        AdminStatusPill(
                            label = if (call.callStatus == CallStatus.ENDED) "Completed" else call.callStatus.displayLabel,
                            color = statusColor
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Duration: ${formatCallDuration(call.durationSeconds)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = AdminTokens.TextSecondary
                        )
                        Text(
                            text = "Chat ID: ${call.chatId.take(14)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = AdminTokens.TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AdminGroupsSection(
    currentAdminRole: AdminRole,
    chats: List<ChatRoom>,
    reports: List<UserReport>,
    onDeleteGroup: (String, String, String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var membersGroup by remember { mutableStateOf<ChatRoom?>(null) }
    var deleteCandidate by remember { mutableStateOf<ChatRoom?>(null) }
    var deleteReason by remember { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    val groups = remember(chats) { chats.filter { it.isGroup } }
    val reportedGroupIds = remember(reports) {
        reports.mapNotNull { it.chatId.takeIf { id -> id.isNotBlank() } }.groupingBy { it }.eachCount()
    }
    val filtered = remember(groups, search) {
        val q = search.trim().lowercase(Locale.US)
        if (q.isEmpty()) groups
        else groups.filter { g ->
            g.title.lowercase(Locale.US).contains(q) || g.id.lowercase(Locale.US).contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AdminSectionHeader(
                title = "Groups Management",
                subtitle = "${groups.size} active group(s)"
            )
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search groups by name or ID...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (filtered.isEmpty()) {
            item {
                AdminPanelCard {
                    Text("No group chats found.", color = AdminTokens.TextMuted)
                }
            }
        } else {
            items(filtered, key = { it.id }) { group ->
                val created = group.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Unknown"
                val reportCount = reportedGroupIds[group.id] ?: 0
                AdminPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Group, contentDescription = null, tint = AdminTokens.AccentIndigo)
                            Column {
                                Text(
                                    text = group.title.ifBlank { "Untitled Group" },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = AdminTokens.TextPrimary
                                )
                                Text(
                                    text = "${group.memberUids.size} members • Created $created",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AdminTokens.TextSecondary
                                )
                            }
                        }
                        if (reportCount > 0) {
                            AdminStatusPill(label = "$reportCount report(s)", color = AdminTokens.Amber)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { membersGroup = group }) {
                            Text("View Members (${group.memberUids.size})")
                        }
                        if (currentAdminRole.canDeleteGroups) {
                            Button(
                                onClick = {
                                    deleteReason = ""
                                    deleteCandidate = group
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminTokens.Rose)
                            ) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Remove Group")
                            }
                        }
                    }
                }
            }
        }
    }

    membersGroup?.let { group ->
        AlertDialog(
            onDismissRequest = { membersGroup = null },
            title = { Text("${group.title} Members") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.memberUids.forEach { uid ->
                        val name = group.memberNames[uid]?.takeIf { it.isNotBlank() } ?: uid
                        val creatorTag = if (uid == group.createdBy) " (Creator)" else ""
                        Text(
                            text = "• $name$creatorTag\n  UID: $uid",
                            style = MaterialTheme.typography.bodySmall
                        )
                        HorizontalDivider(color = AdminTokens.BorderSubtle)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { membersGroup = null }) { Text("Close") }
            }
        )
    }

    deleteCandidate?.let { group ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Remove Group '${group.title}'?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Permanently removes this abusive group and logs the action in Activity Logs.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = deleteReason,
                        onValueChange = { deleteReason = it },
                        label = { Text("Removal reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteGroup(group.id, group.title, deleteReason)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminTokens.Rose)
                ) {
                    Text("Delete Group")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            }
        )
    }
}
