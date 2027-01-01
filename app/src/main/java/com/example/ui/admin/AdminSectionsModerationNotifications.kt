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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AssignmentInd
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.example.data.model.AdminAccountRecord
import com.example.data.model.AdminAnnouncement
import com.example.data.model.AdminRole
import com.example.data.model.ChatRoom
import com.example.data.model.PublicProfile
import com.example.data.model.ReportStatus
import com.example.data.model.UserReport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminReportsModerationSection(
    currentAdminUid: String,
    currentAdminName: String,
    currentAdminRole: AdminRole,
    reports: List<UserReport>,
    adminAccounts: List<AdminAccountRecord>,
    onUpdateReportModeration: (
        report: UserReport,
        nextStatus: ReportStatus,
        reviewNotes: String,
        internalNotes: String,
        assignedToUid: String,
        assignedToName: String,
        actionTaken: String
    ) -> Unit
) {
    var statusTab by remember { mutableStateOf("pending") } // pending | under_review | resolved | rejected | all
    var reportSearch by remember { mutableStateOf("") }
    var activeReport by remember { mutableStateOf<UserReport?>(null) }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()) }

    val pendingCount = remember(reports) { reports.count { it.statusEnum == ReportStatus.PENDING } }
    val reviewCount = remember(reports) { reports.count { it.statusEnum == ReportStatus.UNDER_REVIEW } }
    val resolvedCount = remember(reports) { reports.count { it.statusEnum == ReportStatus.RESOLVED } }
    val rejectedCount = remember(reports) {
        reports.count { it.statusEnum == ReportStatus.REJECTED || it.statusEnum == ReportStatus.DISMISSED }
    }

    val filtered = remember(reports, statusTab, reportSearch) {
        val q = reportSearch.trim().lowercase(Locale.US)
        reports.filter { rep ->
            val matchesTab = when (statusTab) {
                "pending" -> rep.statusEnum == ReportStatus.PENDING
                "under_review" -> rep.statusEnum == ReportStatus.UNDER_REVIEW
                "resolved" -> rep.statusEnum == ReportStatus.RESOLVED
                "rejected" -> rep.statusEnum == ReportStatus.REJECTED || rep.statusEnum == ReportStatus.DISMISSED
                else -> true
            }
            val matchesSearch = q.isEmpty() ||
                rep.id.lowercase(Locale.US).contains(q) ||
                rep.reporterName.lowercase(Locale.US).contains(q) ||
                rep.reportedUserName.lowercase(Locale.US).contains(q) ||
                rep.reportedUserId.lowercase(Locale.US).contains(q) ||
                rep.categoryEnum.label.lowercase(Locale.US).contains(q) ||
                rep.description.lowercase(Locale.US).contains(q) ||
                rep.messagePreview.lowercase(Locale.US).contains(q)
            matchesTab && matchesSearch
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
                title = "Reports & Moderation",
                subtitle = "Review submitted evidence, assign moderators, record internal notes, and log actions"
            )
        }

        item {
            OutlinedTextField(
                value = reportSearch,
                onValueChange = { reportSearch = it },
                placeholder = { Text("Search report ID, user, category, or reason...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_reports_search")
            )
        }

        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "pending" to "Pending ($pendingCount)",
                    "under_review" to "Under Review ($reviewCount)",
                    "resolved" to "Resolved ($resolvedCount)",
                    "rejected" to "Rejected ($rejectedCount)",
                    "all" to "All (${reports.size})"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = statusTab == key,
                        onClick = { statusTab = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("admin_reports_filter_$key")
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                AdminPanelCard {
                    Text(
                        text = "No reports in this moderation queue.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AdminTokens.TextMuted
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { report ->
                val createdStr = report.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Pending"
                AdminPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${report.categoryEnum.label} • #${report.id.takeLast(6).uppercase(Locale.US)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = AdminTokens.TextPrimary
                            )
                            Text(
                                text = "Reported: ${report.reportedUserName.ifBlank { report.reportedUserId }} • By ${report.reporterName.ifBlank { report.reporterId }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.TextSecondary
                            )
                        }
                        AdminStatusPill(
                            label = report.statusEnum.label,
                            color = colorForReportStatus(report.statusEnum)
                        )
                    }

                    if (report.description.isNotBlank()) {
                        Text(
                            text = report.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AdminTokens.TextPrimary
                        )
                    }

                    if (report.messagePreview.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AdminTokens.BgElevated,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Submitted Message Evidence",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AdminTokens.AccentCyan
                                )
                                Text(
                                    text = "\"${report.messagePreview}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AdminTokens.TextPrimary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Assigned: ${report.assignedToName.ifBlank { "Unassigned" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AdminTokens.AccentIndigo
                        )
                        Text(
                            text = createdStr,
                            style = MaterialTheme.typography.labelSmall,
                            color = AdminTokens.TextMuted
                        )
                    }

                    if (report.actionTaken.isNotBlank()) {
                        Text(
                            text = "Action Taken: ${report.actionTaken}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AdminTokens.Emerald
                        )
                    }
                    if (report.internalNotes.isNotBlank()) {
                        Text(
                            text = "Internal Notes: ${report.internalNotes}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.Amber
                        )
                    }
                    if (report.actionHistory.isNotEmpty()) {
                        Text(
                            text = "Latest History: ${report.actionHistory.last()}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = AdminTokens.TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = { activeReport = report },
                        colors = ButtonDefaults.buttonColors(containerColor = AdminTokens.AccentCyan),
                        modifier = Modifier.testTag("admin_moderate_report_${report.id}")
                    ) {
                        Icon(Icons.Rounded.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Review & Moderate", color = AdminTokens.BgCanvas)
                    }
                }
            }
        }
    }

    activeReport?.let { report ->
        ReportModerationDialog(
            report = report,
            currentAdminUid = currentAdminUid,
            currentAdminName = currentAdminName,
            currentAdminRole = currentAdminRole,
            adminAccounts = adminAccounts,
            onDismiss = { activeReport = null },
            onSave = { nextStatus, reviewNotes, internalNotes, assigneeUid, assigneeName, actionTaken ->
                onUpdateReportModeration(
                    report,
                    nextStatus,
                    reviewNotes,
                    internalNotes,
                    assigneeUid,
                    assigneeName,
                    actionTaken
                )
                activeReport = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportModerationDialog(
    report: UserReport,
    currentAdminUid: String,
    currentAdminName: String,
    currentAdminRole: AdminRole,
    adminAccounts: List<AdminAccountRecord>,
    onDismiss: () -> Unit,
    onSave: (
        nextStatus: ReportStatus,
        reviewNotes: String,
        internalNotes: String,
        assignedToUid: String,
        assignedToName: String,
        actionTaken: String
    ) -> Unit
) {
    var selectedStatus by remember(report.id) { mutableStateOf(report.statusEnum) }
    var assignedUid by remember(report.id) { mutableStateOf(report.assignedToUid) }
    var assignedName by remember(report.id) { mutableStateOf(report.assignedToName) }
    var internalNotes by remember(report.id) { mutableStateOf(report.internalNotes) }
    var reviewNotes by remember(report.id) { mutableStateOf(report.reviewNotes) }
    var actionTaken by remember(report.id) { mutableStateOf(report.actionTaken) }

    val availableStatuses = remember(currentAdminRole) {
        if (currentAdminRole.canModerateReports) {
            listOf(
                ReportStatus.PENDING,
                ReportStatus.UNDER_REVIEW,
                ReportStatus.RESOLVED,
                ReportStatus.REJECTED,
                ReportStatus.DISMISSED
            )
        } else {
            listOf(ReportStatus.PENDING, ReportStatus.UNDER_REVIEW)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Moderate Report #${report.id.takeLast(6).uppercase(Locale.US)}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Reported User: ${report.reportedUserName.ifBlank { report.reportedUserId }}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (report.messagePreview.isNotBlank()) {
                    Text(
                        text = "Evidence: \"${report.messagePreview}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminTokens.TextSecondary
                    )
                }

                Text("Assign Moderator", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = assignedUid == currentAdminUid,
                        onClick = {
                            assignedUid = currentAdminUid
                            assignedName = currentAdminName
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.AssignmentInd, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Assign to Me") }
                    )
                    adminAccounts.filter { it.isAccountActive && it.resolvedUid != currentAdminUid }.take(12).forEach { mod ->
                        FilterChip(
                            selected = assignedUid == mod.resolvedUid,
                            onClick = {
                                assignedUid = mod.resolvedUid
                                assignedName = mod.displayName.ifBlank { mod.username }
                            },
                            label = { Text(mod.displayName.ifBlank { mod.username }) }
                        )
                    }
                }

                Text("Moderation Status", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableStatuses.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.label) }
                        )
                    }
                }

                Text("Moderation Action", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Warning Issued", "User Suspended", "Group Removed", "No Violation").forEach { preset ->
                        FilterChip(
                            selected = actionTaken == preset,
                            onClick = { actionTaken = preset },
                            label = { Text(preset) }
                        )
                    }
                }

                OutlinedTextField(
                    value = actionTaken,
                    onValueChange = { actionTaken = it },
                    label = { Text("Action Taken (Custom or Preset)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = internalNotes,
                    onValueChange = { internalNotes = it },
                    label = { Text("Internal Moderation Notes (Admins Only)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = reviewNotes,
                    onValueChange = { reviewNotes = it },
                    label = { Text("Reporter Decision Summary") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (report.actionHistory.isNotEmpty()) {
                    HorizontalDivider(color = AdminTokens.BorderSubtle)
                    Text("Audit History", style = MaterialTheme.typography.labelMedium)
                    report.actionHistory.asReversed().take(5).forEach { entry ->
                        Text(
                            text = "• $entry",
                            style = MaterialTheme.typography.labelSmall,
                            color = AdminTokens.TextMuted
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(selectedStatus, reviewNotes, internalNotes, assignedUid, assignedName, actionTaken)
                }
            ) {
                Text("Save Moderation")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminNotificationsSection(
    currentAdminRole: AdminRole,
    isBackendConfigured: Boolean,
    announcements: List<AdminAnnouncement>,
    chats: List<ChatRoom>,
    profiles: List<PublicProfile>,
    onSendAnnouncement: (
        title: String,
        body: String,
        targetAudience: String,
        targetGroupId: String,
        targetUserIds: List<String>,
        scheduledAtEpochMs: Long,
        onComplete: (Boolean) -> Unit
    ) -> Unit,
    onDispatchPendingAnnouncement: (AdminAnnouncement) -> Unit = {}
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var targetAudience by remember { mutableStateOf("all") } // all | online | group | selected
    var selectedGroupId by remember { mutableStateOf("") }
    var recipientSearch by remember { mutableStateOf("") }
    val selectedUserIds = remember { mutableStateListOf<String>() }
    var scheduleLater by remember { mutableStateOf(false) }
    var scheduleOffsetHours by remember { mutableLongStateOf(1L) }

    val groups = remember(chats) { chats.filter { it.isGroup } }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            AdminSectionHeader(
                title = "Notifications",
                subtitle = "Dispatch system announcements immediately or save pending scheduled drafts"
            )
        }

        if (!currentAdminRole.canBroadcastNotifications) {
            item {
                AdminPanelCard(accentBorder = AdminTokens.Amber.copy(alpha = 0.5f)) {
                    Text(
                        text = "Role '${currentAdminRole.label}' has read-only access to notification history. Admin or Super Admin role is required to dispatch broadcasts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminTokens.Amber
                    )
                }
            }
        } else {
            item {
                AdminPanelCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = AdminTokens.AccentCyan
                        )
                        Text(
                            text = "Compose System Announcement",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = AdminTokens.TextPrimary
                        )
                    }

                    if (!isBackendConfigured) {
                        Text(
                            text = "Note: AUTH_BACKEND_BASE_URL is not configured. Announcements will be saved as drafts in Firestore until your Node.js FCM server is connected.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.Amber
                        )
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Notification Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("admin_announcement_title")
                    )

                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Announcement Message") },
                        minLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("admin_announcement_body")
                    )

                    Text("Target Audience", style = MaterialTheme.typography.labelMedium, color = AdminTokens.TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "all" to "All Users",
                            "online" to "Active Users (24h)",
                            "group" to "Specific Group",
                            "selected" to "Selected Users"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = targetAudience == key,
                                onClick = { targetAudience = key },
                                label = { Text(label) }
                            )
                        }
                    }

                    if (targetAudience == "group") {
                        if (groups.isEmpty()) {
                            Text("No groups available.", style = MaterialTheme.typography.bodySmall, color = AdminTokens.TextMuted)
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                groups.forEach { g ->
                                    FilterChip(
                                        selected = selectedGroupId == g.id,
                                        onClick = { selectedGroupId = g.id },
                                        label = { Text(g.title.ifBlank { g.id.take(10) }) }
                                    )
                                }
                            }
                        }
                    } else if (targetAudience == "selected") {
                        OutlinedTextField(
                            value = recipientSearch,
                            onValueChange = { recipientSearch = it },
                            label = { Text("Search users to target") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        val candidateUsers = remember(profiles, recipientSearch) {
                            val q = recipientSearch.trim().lowercase(Locale.US)
                            val list = if (q.isEmpty()) profiles else profiles.filter { u ->
                                u.displayName.lowercase(Locale.US).contains(q) ||
                                    u.handle.lowercase(Locale.US).contains(q) ||
                                    u.userId.lowercase(Locale.US).contains(q)
                            }
                            list.take(30)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            candidateUsers.forEach { user ->
                                val isSelected = selectedUserIds.contains(user.userId)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        if (isSelected) selectedUserIds.remove(user.userId)
                                        else selectedUserIds.add(user.userId)
                                    },
                                    label = { Text(user.displayName.ifBlank { user.handle.ifBlank { user.userId.take(8) } }) }
                                )
                            }
                        }
                        if (selectedUserIds.isNotEmpty()) {
                            Text(
                                text = "${selectedUserIds.size} user(s) selected",
                                style = MaterialTheme.typography.labelSmall,
                                color = AdminTokens.AccentCyan
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = AdminTokens.TextSecondary)
                            Text("Schedule for Later", style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(
                            checked = scheduleLater,
                            onCheckedChange = { scheduleLater = it }
                        )
                    }

                    if (scheduleLater) {
                        Text(
                            text = "Note: Scheduled announcements are saved as PENDING until manually dispatched or a backend scheduler is configured. Cloud Functions are not required.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdminTokens.Amber
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1L to "+1 Hour", 6L to "+6 Hours", 24L to "+24 Hours").forEach { (hrs, label) ->
                                FilterChip(
                                    selected = scheduleOffsetHours == hrs,
                                    onClick = { scheduleOffsetHours = hrs },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val scheduledMs = if (scheduleLater) {
                                System.currentTimeMillis() + scheduleOffsetHours * 3_600_000L
                            } else {
                                0L
                            }
                            onSendAnnouncement(
                                title,
                                body,
                                targetAudience,
                                selectedGroupId,
                                selectedUserIds.toList(),
                                scheduledMs
                            ) { success ->
                                if (success) {
                                    title = ""
                                    body = ""
                                    selectedUserIds.clear()
                                    recipientSearch = ""
                                }
                            }
                        },
                        enabled = title.isNotBlank() && body.isNotBlank() &&
                            (targetAudience != "group" || selectedGroupId.isNotBlank()) &&
                            (targetAudience != "selected" || selectedUserIds.isNotEmpty()),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_send_announcement_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (scheduleLater) "Save as Pending Scheduled" else "Dispatch Announcement Now")
                    }
                }
            }
        }

        item {
            Text(
                text = "Announcement Delivery History (${announcements.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = AdminTokens.TextPrimary
            )
        }

        if (announcements.isEmpty()) {
            item {
                AdminPanelCard {
                    Text("No announcements dispatched yet.", color = AdminTokens.TextMuted)
                }
            }
        } else {
            items(announcements, key = { it.id }) { ann ->
                val isPendingScheduled = ann.status == "scheduled" || ann.deliveryPending
                val statusColor = when {
                    ann.status == "sent" -> AdminTokens.Emerald
                    isPendingScheduled -> AdminTokens.Amber
                    ann.status == "failed" -> AdminTokens.Rose
                    else -> AdminTokens.AccentCyan
                }
                val statusLabel = if (isPendingScheduled) "PENDING SEND" else ann.status.uppercase(Locale.US)
                val ts = if (ann.scheduledAtEpochMs > 0L && isPendingScheduled) {
                    "Target: ${dateFmt.format(Date(ann.scheduledAtEpochMs))} • Pending manual dispatch"
                } else {
                    ann.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Pending"
                }

                AdminPanelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ann.title.ifBlank { "Announcement" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AdminTokens.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        AdminStatusPill(label = statusLabel, color = statusColor)
                    }
                    Text(
                        text = ann.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminTokens.TextSecondary
                    )
                    if (isPendingScheduled) {
                        Text(
                            text = ann.deliveryNote.ifBlank {
                                "Pending manual dispatch — automated scheduled sending is not configured yet."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AdminTokens.Amber
                        )
                        if (currentAdminRole.canBroadcastNotifications && isBackendConfigured) {
                            OutlinedButton(
                                onClick = { onDispatchPendingAnnouncement(ann) },
                                modifier = Modifier.testTag("admin_dispatch_pending_${ann.id}")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Dispatch Now")
                            }
                        }
                    }
                    Text(
                        text = "Audience: ${ann.targetAudience} • Sent: ${ann.sentCount} • Failed: ${ann.failedCount} • By ${ann.createdByName.ifBlank { "Admin" }} • $ts",
                        style = MaterialTheme.typography.labelSmall,
                        color = AdminTokens.TextMuted
                    )
                }
            }
        }
    }
}
