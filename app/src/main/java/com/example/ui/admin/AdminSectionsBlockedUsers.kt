package com.example.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.AdminBlockHistoryEntry
import com.example.data.model.AdminBlockedUserEntry
import com.example.data.model.AdminBlockedUsersSnapshot
import com.example.data.model.AdminBlockedUsersUiState
import com.example.data.model.AdminRole
import com.example.data.model.AdminUserBlockStat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class BlockedFilterTab(val label: String, val backendStatus: String) {
    ACTIVE("Active Blocks", "active"),
    HISTORY_ALL("Block History", "all"),
    HISTORY_BLOCKED("Blocked Events", "blocked"),
    HISTORY_UNBLOCKED("Unblocked Events", "unblocked"),
    TOTALS("Totals per User", "all")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminBlockedUsersSection(
    currentAdminRole: AdminRole,
    blockedUsersState: AdminBlockedUsersUiState,
    onRefresh: (search: String, status: String, page: Int) -> Unit,
    onSubmitReview: (
        blockerUid: String,
        targetUid: String,
        reviewNotes: String,
        flagForSecurity: Boolean,
        onComplete: (Boolean) -> Unit
    ) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(BlockedFilterTab.ACTIVE) }
    var currentPage by remember { mutableIntStateOf(1) }
    var reviewTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var reviewTargetLabel by remember { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()) }

    val snapshot: AdminBlockedUsersSnapshot? = (blockedUsersState as? AdminBlockedUsersUiState.Success)?.snapshot

    val filteredActive = remember(snapshot, search) {
        val list = snapshot?.activeBlocks.orEmpty()
        val q = search.trim().lowercase(Locale.US)
        if (q.isEmpty()) list
        else list.filter { b ->
            listOf(
                b.blockerUid, b.blockerUsername, b.blockerDisplayName,
                b.blockedUid, b.blockedUsername, b.blockedDisplayName,
                b.reason
            ).any { it.lowercase(Locale.US).contains(q) }
        }
    }

    val filteredHistory = remember(snapshot, search, selectedTab) {
        val list = snapshot?.historyEvents.orEmpty()
        val q = search.trim().lowercase(Locale.US)
        list.filter { h ->
            val matchesTab = when (selectedTab) {
                BlockedFilterTab.HISTORY_BLOCKED -> !h.isUnblocked
                BlockedFilterTab.HISTORY_UNBLOCKED -> h.isUnblocked
                else -> true
            }
            val matchesQuery = q.isEmpty() || listOf(
                h.blockerUid, h.blockerUsername, h.blockerDisplayName,
                h.targetUid, h.targetUsername, h.targetDisplayName,
                h.reason, h.action
            ).any { it.lowercase(Locale.US).contains(q) }
            matchesTab && matchesQuery
        }
    }

    val filteredStats = remember(snapshot, search) {
        val list = snapshot?.userBlockStats.orEmpty()
        val q = search.trim().lowercase(Locale.US)
        if (q.isEmpty()) list
        else list.filter { s ->
            listOf(s.uid, s.username, s.displayName).any { it.lowercase(Locale.US).contains(q) }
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
                title = "Blocked Users",
                subtitle = "Read-only oversight of user blocking relationships, history, and totals",
                trailing = {
                    OutlinedButton(
                        onClick = {
                            currentPage = 1
                            onRefresh(search, selectedTab.backendStatus, 1)
                        },
                        modifier = Modifier.testTag("admin_blocked_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh blocked users", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Refresh")
                    }
                }
            )
        }

        // Strict safeguard banner
        item {
            AdminPanelCard(accentBorder = AdminTokens.AccentCyan.copy(alpha = 0.45f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = AdminTokens.AccentCyan)
                    Column {
                        Text(
                            text = "User Privacy & Non-Tampering Safeguard",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = AdminTokens.TextPrimary
                        )
                        Text(
                            text = "Administrators can audit blocking activity and record immutable review notes, but cannot silently unblock users or modify personal blocking preferences.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextSecondary
                        )
                    }
                }
            }
        }

        // KPI Summary row
        item {
            val summary = snapshot?.summary
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AdminKpiCard(
                    title = "Active Blocks",
                    value = (summary?.totalActiveBlocks ?: 0).toString(),
                    subtitle = "${summary?.uniqueBlockers ?: 0} unique blocker(s)",
                    icon = Icons.Rounded.Block,
                    accent = AdminTokens.Rose,
                    modifier = Modifier.width(168.dp)
                )
                AdminKpiCard(
                    title = "History Events",
                    value = (summary?.totalHistoryEvents ?: 0).toString(),
                    subtitle = "${summary?.totalUnblockedEvents ?: 0} unblocked event(s)",
                    icon = Icons.Rounded.History,
                    accent = AdminTokens.Amber,
                    modifier = Modifier.width(168.dp)
                )
                AdminKpiCard(
                    title = "Blocked Users",
                    value = (summary?.uniqueBlockedUsers ?: 0).toString(),
                    subtitle = "Currently blocked accounts",
                    icon = Icons.Rounded.People,
                    accent = AdminTokens.AccentIndigo,
                    modifier = Modifier.width(168.dp)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search blocker or blocked user, UID, or reason...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_blocked_search")
                )
                OutlinedButton(
                    onClick = {
                        currentPage = 1
                        onRefresh(search, selectedTab.backendStatus, 1)
                    },
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("admin_blocked_search_button")
                ) {
                    Text("Search")
                }
            }
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BlockedFilterTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = {
                            if (selectedTab != tab) {
                                selectedTab = tab
                                currentPage = 1
                                onRefresh(search, tab.backendStatus, 1)
                            }
                        },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("admin_blocked_tab_${tab.name.lowercase(Locale.US)}")
                    )
                }
            }
        }

        when (blockedUsersState) {
            AdminBlockedUsersUiState.Idle, AdminBlockedUsersUiState.Loading -> {
                item {
                    AdminPanelCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Loading blocking records from server...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AdminTokens.TextSecondary
                            )
                        }
                    }
                }
            }

            is AdminBlockedUsersUiState.Error -> {
                item {
                    AdminPanelCard(accentBorder = AdminTokens.Rose.copy(alpha = 0.5f)) {
                        Text(
                            text = "Unable to load blocked users",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = AdminTokens.Rose
                        )
                        Text(
                            text = blockedUsersState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.TextSecondary
                        )
                        OutlinedButton(onClick = { onRefresh(search, selectedTab.backendStatus, currentPage) }) {
                            Text("Retry")
                        }
                    }
                }
            }

            is AdminBlockedUsersUiState.Success -> {
                when (selectedTab) {
                    BlockedFilterTab.ACTIVE -> {
                        if (filteredActive.isEmpty()) {
                            item {
                                AdminPanelCard {
                                    Text(
                                        text = "No active blocking records found.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AdminTokens.TextMuted
                                    )
                                }
                            }
                        } else {
                            items(filteredActive, key = { it.id }) { entry ->
                                ActiveBlockCard(
                                    entry = entry,
                                    dateFmt = dateFmt,
                                    canReview = currentAdminRole.canModerateReports,
                                    onReview = {
                                        reviewTarget = entry.blockerUid to entry.blockedUid
                                        reviewTargetLabel =
                                            "${displayLabel(entry.blockerDisplayName, entry.blockerUsername, entry.blockerUid)} -> " +
                                                displayLabel(entry.blockedDisplayName, entry.blockedUsername, entry.blockedUid)
                                    }
                                )
                            }
                        }
                    }

                    BlockedFilterTab.HISTORY_ALL,
                    BlockedFilterTab.HISTORY_BLOCKED,
                    BlockedFilterTab.HISTORY_UNBLOCKED -> {
                        if (filteredHistory.isEmpty()) {
                            item {
                                AdminPanelCard {
                                    Text(
                                        text = "No block history events match your filters.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AdminTokens.TextMuted
                                    )
                                }
                            }
                        } else {
                            items(filteredHistory, key = { "${it.blockerUid}_${it.id}" }) { event ->
                                BlockHistoryCard(event = event, dateFmt = dateFmt)
                            }
                        }
                    }

                    BlockedFilterTab.TOTALS -> {
                        if (filteredStats.isEmpty()) {
                            item {
                                AdminPanelCard {
                                    Text(
                                        text = "No per-user block statistics recorded yet.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = AdminTokens.TextMuted
                                    )
                                }
                            }
                        } else {
                            items(filteredStats, key = { it.uid }) { stat ->
                                UserBlockStatCard(stat = stat)
                            }
                        }
                    }
                }

                item {
                    val pag = blockedUsersState.snapshot.pagination
                    val activeHasMore = when (selectedTab) {
                        BlockedFilterTab.ACTIVE -> pag.hasMoreActive
                        BlockedFilterTab.TOTALS -> pag.hasMoreStats
                        else -> pag.hasMoreHistory
                    }
                    val totalItems = when (selectedTab) {
                        BlockedFilterTab.ACTIVE -> pag.totalActiveBlocks
                        BlockedFilterTab.TOTALS -> pag.totalStats
                        else -> pag.totalHistoryEvents
                    }
                    AdminPanelCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                enabled = pag.page > 1,
                                onClick = {
                                    val prev = (pag.page - 1).coerceAtLeast(1)
                                    currentPage = prev
                                    onRefresh(search, selectedTab.backendStatus, prev)
                                },
                                modifier = Modifier.testTag("admin_blocked_prev_page")
                            ) {
                                Text("Previous")
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Page ${pag.page} • $totalItems record(s)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AdminTokens.TextPrimary
                                )
                                if (pag.scannedUsers > 0) {
                                    Text(
                                        text = "Scanned ${pag.scannedUsers} user(s)" +
                                            if (pag.truncated) " (cap reached)" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (pag.truncated) AdminTokens.Amber else AdminTokens.TextMuted
                                    )
                                }
                            }
                            OutlinedButton(
                                enabled = activeHasMore,
                                onClick = {
                                    val next = pag.page + 1
                                    currentPage = next
                                    onRefresh(search, selectedTab.backendStatus, next)
                                },
                                modifier = Modifier.testTag("admin_blocked_next_page")
                            ) {
                                Text("Next")
                            }
                        }
                    }
                }
            }
        }
    }

    reviewTarget?.let { (blockerUid, targetUid) ->
        ReviewBlockDialog(
            relationshipLabel = reviewTargetLabel,
            onDismiss = { reviewTarget = null },
            onSubmit = { notes, flagSecurity, done ->
                onSubmitReview(blockerUid, targetUid, notes, flagSecurity) { ok ->
                    done()
                    if (ok) reviewTarget = null
                }
            }
        )
    }
}

@Composable
private fun ActiveBlockCard(
    entry: AdminBlockedUserEntry,
    dateFmt: SimpleDateFormat,
    canReview: Boolean,
    onReview: () -> Unit
) {
    val ts = if (entry.blockedAtEpochMs > 0L) dateFmt.format(Date(entry.blockedAtEpochMs)) else "Unknown date"
    AdminPanelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Block, contentDescription = null, tint = AdminTokens.Rose, modifier = Modifier.size(18.dp))
                Text(
                    text = "Active Block",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = AdminTokens.TextPrimary
                )
            }
            AdminStatusPill(label = "ACTIVE", color = AdminTokens.Rose)
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = AdminTokens.BgElevated,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Blocker: ${entry.blockerDisplayName.ifBlank { "User" }}" +
                        if (entry.blockerUsername.isNotBlank()) " (@${entry.blockerUsername})" else "",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AdminTokens.TextPrimary
                )
                Text(
                    text = "UID: ${entry.blockerUid}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = AdminTokens.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "blocked",
                        tint = AdminTokens.Rose,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Blocked: ${entry.blockedDisplayName.ifBlank { "User" }}" +
                            if (entry.blockedUsername.isNotBlank()) " (@${entry.blockedUsername})" else "",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = AdminTokens.TextPrimary
                    )
                }
                Text(
                    text = "UID: ${entry.blockedUid}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = AdminTokens.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Text(
            text = "Blocked on: $ts • Reason: ${entry.reason.ifBlank { "Blocked by user" }}",
            style = MaterialTheme.typography.bodySmall,
            color = AdminTokens.TextSecondary
        )

        if (canReview) {
            OutlinedButton(
                onClick = onReview,
                modifier = Modifier.testTag("admin_blocked_review_${entry.id}")
            ) {
                Icon(Icons.Rounded.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Log Administrative Review")
            }
        }
    }
}

@Composable
private fun BlockHistoryCard(
    event: AdminBlockHistoryEntry,
    dateFmt: SimpleDateFormat
) {
    val ts = if (event.createdAtEpochMs > 0L) dateFmt.format(Date(event.createdAtEpochMs)) else "Unknown date"
    val accent = if (event.isUnblocked) AdminTokens.Emerald else AdminTokens.Rose
    val icon = if (event.isUnblocked) Icons.Rounded.CheckCircle else Icons.Rounded.Block

    AdminPanelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(
                    text = "${displayLabel(event.blockerDisplayName, event.blockerUsername, event.blockerUid)} -> " +
                        displayLabel(event.targetDisplayName, event.targetUsername, event.targetUid),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = AdminTokens.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            AdminStatusPill(
                label = if (event.isUnblocked) "UNBLOCKED" else "BLOCKED",
                color = accent
            )
        }
        Text(
            text = "Blocker UID: ${event.blockerUid} • Target UID: ${event.targetUid}",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = AdminTokens.TextMuted
        )
        Text(
            text = "$ts" + if (event.reason.isNotBlank()) " • ${event.reason}" else "",
            style = MaterialTheme.typography.bodySmall,
            color = AdminTokens.TextSecondary
        )
    }
}

@Composable
private fun UserBlockStatCard(stat: AdminUserBlockStat) {
    AdminPanelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stat.displayName.ifBlank { "PulseChat User" } +
                        if (stat.username.isNotBlank()) " (@${stat.username})" else "",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = AdminTokens.TextPrimary
                )
                Text(
                    text = "UID: ${stat.uid}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = AdminTokens.TextMuted
                )
            }
            if (stat.activeTimesBlocked > 0) {
                AdminStatusPill(label = "Blocked by ${stat.activeTimesBlocked}", color = AdminTokens.Rose)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Active blocks issued: ${stat.activeBlocksCount}",
                style = MaterialTheme.typography.bodySmall,
                color = AdminTokens.TextSecondary
            )
            Text(
                text = "Total blocks issued: ${stat.totalBlockedByUser}",
                style = MaterialTheme.typography.bodySmall,
                color = AdminTokens.TextSecondary
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Total times blocked: ${stat.totalTimesBlocked}",
                style = MaterialTheme.typography.bodySmall,
                color = AdminTokens.Amber
            )
            Text(
                text = "Unblocks issued: ${stat.totalUnblocksIssued}",
                style = MaterialTheme.typography.bodySmall,
                color = AdminTokens.Emerald
            )
        }
    }
}

@Composable
private fun ReviewBlockDialog(
    relationshipLabel: String,
    onDismiss: () -> Unit,
    onSubmit: (notes: String, flagSecurity: Boolean, done: () -> Unit) -> Unit
) {
    var notes by remember { mutableStateOf("") }
    var flagForSecurity by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text("Record Blocking Review") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = relationshipLabel,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = AdminTokens.TextPrimary
                )
                Text(
                    text = "This records an immutable audit entry in Activity Logs. It does NOT unblock either user or modify personal blocking preferences.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AdminTokens.TextMuted
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = {
                        notes = it
                        errorMsg = null
                    },
                    label = { Text("Review Notes (required)") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_blocked_review_notes")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Checkbox(
                        checked = flagForSecurity,
                        onCheckedChange = { flagForSecurity = it }
                    )
                    Text(
                        text = "Also flag for Security & Privacy review",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = AdminTokens.Rose
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !submitting,
                onClick = {
                    val trimmed = notes.trim()
                    if (trimmed.length < 3) {
                        errorMsg = "Enter at least 3 characters for audit notes."
                        return@Button
                    }
                    submitting = true
                    onSubmit(trimmed, flagForSecurity) { submitting = false }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AdminTokens.AccentCyan),
                modifier = Modifier.testTag("admin_blocked_review_submit")
            ) {
                Text(if (submitting) "Logging..." else "Save Review Log")
            }
        },
        dismissButton = {
            TextButton(enabled = !submitting, onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

private fun displayLabel(name: String, username: String, uid: String): String {
    val cleanName = name.ifBlank { uid.take(10) }
    return if (username.isNotBlank()) "$cleanName (@$username)" else cleanName
}
