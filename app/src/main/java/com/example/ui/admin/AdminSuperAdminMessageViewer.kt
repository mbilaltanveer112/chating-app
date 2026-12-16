package com.example.ui.admin

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Attachment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminChatListItem
import com.example.data.model.AdminChatMessagesPage
import com.example.data.model.AdminInspectedMedia
import com.example.data.model.AdminInspectedMessage
import com.example.data.model.AdminMigrationReport
import com.example.data.model.SERVER_MANAGED_ADMIN_NOTICE
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminSuperAdminMessageViewerSection(
    onLoadChats: (String, String, (Result<List<AdminChatListItem>>) -> Unit) -> Unit,
    onInspectMessages: (String, String, String?, (Result<AdminChatMessagesPage>) -> Unit) -> Unit,
    onInspectMedia: (String, String, String, (Result<AdminInspectedMedia>) -> Unit) -> Unit,
    onMigrateChat: (String, Boolean, String, (Result<AdminMigrationReport>) -> Unit) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("all") }
    var chats by remember { mutableStateOf<List<AdminChatListItem>>(emptyList()) }
    var isLoadingChats by remember { mutableStateOf(false) }
    var listError by remember { mutableStateOf<String?>(null) }

    var pendingChatToInspect by remember { mutableStateOf<AdminChatListItem?>(null) }
    var inspectionReasonInput by remember { mutableStateOf("") }

    var activeChat by remember { mutableStateOf<AdminChatListItem?>(null) }
    var activeReason by remember { mutableStateOf("") }
    var activePageMeta by remember { mutableStateOf<AdminChatMessagesPage?>(null) }
    var loadedMessages by remember { mutableStateOf<List<AdminInspectedMessage>>(emptyList()) }
    var isLoadingMessages by remember { mutableStateOf(false) }
    var messageError by remember { mutableStateOf<String?>(null) }

    var inspectedMedia by remember { mutableStateOf<AdminInspectedMedia?>(null) }
    var mediaError by remember { mutableStateOf<String?>(null) }

    var migrationReport by remember { mutableStateOf<AdminMigrationReport?>(null) }
    var isMigrating by remember { mutableStateOf(false) }
    var migrationError by remember { mutableStateOf<String?>(null) }

    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()) }

    fun refreshChatList() {
        isLoadingChats = true
        listError = null
        onLoadChats(searchQuery, typeFilter) { res ->
            isLoadingChats = false
            res.onSuccess { chats = it }
                .onFailure { listError = it.message ?: "Unable to load conversations." }
        }
    }

    fun openMessages(chat: AdminChatListItem, reason: String, cursor: String? = null) {
        isLoadingMessages = true
        messageError = null
        onInspectMessages(chat.chatId, reason, cursor) { res ->
            isLoadingMessages = false
            res.onSuccess { page ->
                activeChat = chat
                activeReason = reason
                activePageMeta = page
                loadedMessages = if (cursor == null) {
                    page.messages
                } else {
                    (page.messages + loadedMessages).distinctBy { it.messageId }
                }
            }.onFailure { err ->
                messageError = err.message ?: "Unable to inspect messages."
            }
        }
    }

    LaunchedEffect(typeFilter) {
        refreshChatList()
    }

    if (activeChat != null) {
        val chat = activeChat!!
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = {
                        activeChat = null
                        activePageMeta = null
                        loadedMessages = emptyList()
                        messageError = null
                    },
                    modifier = Modifier.testTag("admin_chat_viewer_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to conversations"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chat.title.ifBlank { chat.chatId },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AdminTokens.TextPrimary
                    )
                    Text(
                        text = "${activePageMeta?.totalMessageCount ?: chat.messageCount} messages • Audit reason: $activeReason",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminTokens.TextSecondary
                    )
                }
                OutlinedButton(
                    onClick = {
                        isMigrating = true
                        migrationError = null
                        onMigrateChat(chat.chatId, true, activeReason) { res ->
                            isMigrating = false
                            res.onSuccess { migrationReport = it }
                                .onFailure { migrationError = it.message ?: "Dry-run failed." }
                        }
                    },
                    enabled = !isMigrating,
                    modifier = Modifier.testTag("admin_chat_migrate_dryrun_btn")
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Migrate Legacy")
                }
            }

            if (!messageError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = messageError.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (activePageMeta?.hasMore == true && !activePageMeta?.nextCursor.isNullOrBlank()) {
                OutlinedButton(
                    onClick = { openMessages(chat, activeReason, activePageMeta?.nextCursor) },
                    enabled = !isLoadingMessages,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("admin_load_older_messages")
                ) {
                    Text(if (isLoadingMessages) "Loading older..." else "Load Older Messages")
                }
            }

            if (isLoadingMessages && loadedMessages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AdminTokens.AccentCyan)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(loadedMessages, key = { it.messageId }) { msg ->
                        AdminReadableMessageCard(
                            msg = msg,
                            dateText = if (msg.createdAtEpochMs > 0L) dateFmt.format(Date(msg.createdAtEpochMs)) else "Pending",
                            onViewMedia = {
                                mediaError = null
                                onInspectMedia(chat.chatId, msg.messageId, activeReason) { res ->
                                    res.onSuccess { inspectedMedia = it }
                                        .onFailure { mediaError = it.message ?: "Unable to load media." }
                                }
                            }
                        )
                    }
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                AdminSectionHeader(
                    title = "Chat Admin — Super Admin Message Viewer",
                    subtitle = "${chats.size} conversations • Human-readable server-managed encryption inspection"
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AdminTokens.BgElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = "Super Admin Access",
                            tint = AdminTokens.AccentCyan
                        )
                        Text(
                            text = SERVER_MANAGED_ADMIN_NOTICE,
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextSecondary
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search by username, UID, or chat ID") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_chat_search_input")
                    )
                    Button(
                        onClick = ::refreshChatList,
                        enabled = !isLoadingChats,
                        modifier = Modifier.testTag("admin_chat_search_button")
                    ) {
                        Text("Search")
                    }
                    IconButton(
                        onClick = ::refreshChatList,
                        modifier = Modifier.testTag("admin_chat_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh conversations")
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("all" to "All", "direct" to "Direct", "group" to "Groups").forEach { (key, label) ->
                        FilterChip(
                            selected = typeFilter == key,
                            onClick = { typeFilter = key },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (!listError.isNullOrBlank()) {
                item {
                    Text(
                        text = listError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (isLoadingChats) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AdminTokens.AccentCyan)
                    }
                }
            } else {
                items(chats, key = { it.chatId }) { chat ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AdminTokens.BgElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                inspectionReasonInput = ""
                                pendingChatToInspect = chat
                            }
                            .testTag("admin_chat_row_${chat.chatId}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = chat.title.ifBlank { chat.chatId },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AdminTokens.TextPrimary
                                )
                                Text(
                                    text = "${chat.messageCount} msgs",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AdminTokens.AccentCyan
                                )
                            }
                            Text(
                                text = "ID: ${chat.chatId} • ${chat.type.uppercase(Locale.US)}",
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.labelSmall,
                                color = AdminTokens.TextSecondary
                            )
                            Text(
                                text = chat.participants.joinToString(", ") { p ->
                                    if (p.username.isNotBlank()) "${p.displayName} (@${p.username})" else p.displayName
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    pendingChatToInspect?.let { chat ->
        AlertDialog(
            onDismissRequest = { pendingChatToInspect = null },
            title = { Text("Audited Super Admin Inspection") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Every message inspection is immutably logged with your Super Admin UID, chat ID, timestamp, and reason.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = inspectionReasonInput,
                        onValueChange = { inspectionReasonInput = it },
                        label = { Text("Inspection Reason (required)") },
                        placeholder = { Text("e.g., Abuse report #42 review") },
                        singleLine = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_inspection_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val reason = inspectionReasonInput.trim()
                        pendingChatToInspect = null
                        openMessages(chat, reason, null)
                    },
                    enabled = inspectionReasonInput.trim().length >= 3,
                    modifier = Modifier.testTag("admin_confirm_inspect_button")
                ) {
                    Text("View Readable Messages")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingChatToInspect = null }) { Text("Cancel") }
            }
        )
    }

    inspectedMedia?.let { media ->
        val decodedBitmap = remember(media.mediaData) {
            runCatching {
                val raw = media.mediaData.substringAfter("base64,", media.mediaData)
                val bytes = Base64.decode(raw, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
        AlertDialog(
            onDismissRequest = { inspectedMedia = null },
            title = { Text(media.mediaFileName.ifBlank { "Inspected Media (${media.type})" }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (decodedBitmap != null) {
                        Image(
                            bitmap = decodedBitmap,
                            contentDescription = "Decrypted chat media",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    } else if (media.mediaUrl.isNotBlank()) {
                        Text("Media URL: ${media.mediaUrl}", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("MIME: ${media.mediaMimeType.ifBlank { "unknown" }} • Duration: ${media.durationMs}ms", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { inspectedMedia = null }) { Text("Close") } }
        )
    }

    migrationReport?.let { report ->
        AlertDialog(
            onDismissRequest = { migrationReport = null },
            title = { Text(if (report.dryRun) "Legacy Migration Feasibility" else "Migration Complete") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Scanned: ${report.totalScanned}")
                    Text("Already server-managed: ${report.alreadyServerManagedCount}")
                    Text("Recoverable legacy E2EE: ${report.recoverableCount}")
                    Text("Unrecoverable (missing key): ${report.unrecoverableCount}")
                    if (!report.dryRun) Text("Migrated now: ${report.migratedCount}", fontWeight = FontWeight.Bold)
                    Text(
                        text = if (report.allParticipantsConsented) {
                            "Consent: All participants accepted"
                        } else {
                            "Consent: Waiting for all participants to accept before migration can run"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (!migrationError.isNullOrBlank()) {
                        Text(migrationError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                if (report.dryRun && report.allParticipantsConsented && report.recoverableCount > 0) {
                    Button(
                        onClick = {
                            isMigrating = true
                            onMigrateChat(report.chatId, false, activeReason) { res ->
                                isMigrating = false
                                res.onSuccess {
                                    migrationReport = it
                                    activeChat?.let { c -> openMessages(c, activeReason, null) }
                                }.onFailure { migrationError = it.message }
                            }
                        }
                    ) {
                        Text("Run Migration")
                    }
                } else {
                    TextButton(onClick = { migrationReport = null }) { Text("Close") }
                }
            },
            dismissButton = {
                TextButton(onClick = { migrationReport = null }) { Text("Dismiss") }
            }
        )
    }
}

@Composable
private fun AdminReadableMessageCard(
    msg: AdminInspectedMessage,
    dateText: String,
    onViewMedia: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = AdminTokens.BgElevated,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildString {
                        append(msg.senderName.ifBlank { msg.senderId.take(10) })
                        if (msg.senderUsername.isNotBlank()) append(" (@${msg.senderUsername})")
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = AdminTokens.AccentCyan
                )
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = AdminTokens.TextSecondary
                )
            }
            if (msg.replyToPreview.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AdminTokens.BgSurface, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Reply to ${msg.replyToSenderName.ifBlank { "message" }}: ${msg.replyToPreview}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AdminTokens.TextSecondary
                    )
                }
            }
            Text(
                text = msg.text.ifBlank { "[${msg.type} message]" },
                style = MaterialTheme.typography.bodyMedium,
                color = AdminTokens.TextPrimary
            )
            if (msg.hasMedia) {
                OutlinedButton(
                    onClick = onViewMedia,
                    modifier = Modifier.testTag("admin_inspect_media_${msg.messageId}")
                ) {
                    Icon(Icons.Rounded.Attachment, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Inspect ${msg.type} media", style = MaterialTheme.typography.labelSmall)
                }
            }
            HorizontalDivider(color = AdminTokens.BorderSubtle.copy(alpha = 0.4f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(12.dp), tint = AdminTokens.TextSecondary)
                Text(
                    text = "Mode: ${msg.encryptionMode} • Status: ${msg.decryptionStatus}${if (msg.migratedFromLegacy) " • Migrated" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AdminTokens.TextSecondary
                )
            }
        }
    }
}
