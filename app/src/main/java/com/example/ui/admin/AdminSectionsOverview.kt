package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.OnlinePrediction
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.data.model.AdminActivityLog
import com.example.data.model.AdminAnalyticsCalculator
import com.example.data.model.AdminAnalyticsSnapshot
import com.example.data.model.AdminSection
import com.example.data.model.PublicProfile
import com.example.data.model.ReportStatus
import com.example.data.model.ServerAdminOverview
import com.example.data.model.UserReport
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminDashboardSection(
    analytics: AdminAnalyticsSnapshot,
    serverOverview: ServerAdminOverview,
    recentProfiles: List<PublicProfile>,
    recentReports: List<UserReport>,
    recentActivity: List<AdminActivityLog>,
    onRefreshMetrics: () -> Unit,
    onNavigateSection: (AdminSection) -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    var useMonthlyRegistrations by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        AdminSectionHeader(
            title = "Dashboard",
            subtitle = when {
                serverOverview.backendReachable -> serverOverview.backendMessage
                serverOverview.backendMessage.isNotBlank() -> "Firestore live • Backend offline: ${serverOverview.backendMessage}"
                else -> "Firestore live • Backend metrics syncing..."
            },
            trailing = {
                IconButton(
                    onClick = onRefreshMetrics,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("dashboard_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh dashboard metrics",
                        tint = AdminTokens.AccentCyan
                    )
                }
            }
        )

        // Core KPI Grid
        FlowRow(
            maxItemsInEachRow = 4,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            AdminKpiCard(
                title = "Registered Users",
                value = "${analytics.totalUsers}",
                subtitle = "+${analytics.newRegistrations7d} in 7d • ${analytics.suspendedUsers} suspended",
                icon = Icons.Rounded.People,
                accent = AdminTokens.AccentCyan,
                modifier = Modifier.weight(1f, fill = false)
            )
            AdminKpiCard(
                title = "Daily Active (DAU)",
                value = "${analytics.dau}",
                subtitle = "${analytics.onlineUsers} online now • MAU ${analytics.mau}",
                icon = Icons.Rounded.OnlinePrediction,
                accent = AdminTokens.Emerald,
                modifier = Modifier.weight(1f, fill = false)
            )
            AdminKpiCard(
                title = "Offline Users",
                value = "${analytics.offlineUsers}",
                subtitle = "Idle or disconnected",
                icon = Icons.Rounded.PersonOff,
                accent = AdminTokens.TextSecondary,
                modifier = Modifier.weight(1f, fill = false)
            )
            AdminKpiCard(
                title = "Total Messages",
                value = analytics.totalMessages?.toString() ?: "${analytics.totalChats} Threads",
                subtitle = if (analytics.totalMessages != null) {
                    "Global encrypted message count"
                } else {
                    "Active Firestore threads tracked"
                },
                icon = Icons.AutoMirrored.Rounded.Message,
                accent = AdminTokens.AccentIndigo,
                modifier = Modifier.weight(1f, fill = false)
            )
            AdminKpiCard(
                title = "New Signups (30d)",
                value = "${analytics.newRegistrations30d}",
                subtitle = "${analytics.retentionPercent}% 30-day retention",
                icon = Icons.Rounded.PersonAdd,
                accent = AdminTokens.AccentViolet,
                modifier = Modifier.weight(1f, fill = false)
            )
            AdminKpiCard(
                title = "Total Calls",
                value = "${analytics.totalCalls}",
                subtitle = "${analytics.voiceCalls} voice • ${analytics.videoCalls} video",
                icon = Icons.Rounded.Call,
                accent = AdminTokens.AccentViolet,
                modifier = Modifier.weight(1f, fill = false)
            )
            AdminKpiCard(
                title = "Total Groups",
                value = "${analytics.totalGroups}",
                subtitle = "${analytics.totalDirectChats} direct chats",
                icon = Icons.Rounded.Group,
                accent = AdminTokens.AccentCyan,
                modifier = Modifier.weight(1f, fill = false)
            )
            AdminKpiCard(
                title = "Pending Reports",
                value = "${analytics.pendingReports}",
                subtitle = "${analytics.underReviewReports} under review",
                icon = Icons.Rounded.Flag,
                accent = if (analytics.pendingReports > 0) AdminTokens.Amber else AdminTokens.Emerald,
                modifier = Modifier.weight(1f, fill = false)
            )
        }

        // 1. Daily Active Users Trend (Area/Line Chart with interactive scrubbing)
        AdminLineTrendChart(
            title = "Daily Active Users (Last 7 Days)",
            subtitle = "Real daily active and registered accounts from Firestore timestamps",
            points = analytics.dailyUserActivity,
            lineColor = AdminTokens.AccentCyan,
            metricUnit = "active users",
            modifier = Modifier.testTag("dashboard_dau_chart"),
            headerActions = {
                AdminStatusPill(
                    label = "DAU ${analytics.dau} • MAU ${analytics.mau}",
                    color = AdminTokens.AccentCyan
                )
            }
        )

        // 2. Total Messages Volume Chart (Server collectionGroup total + Firestore active thread fallback)
        val hasServerDailyMessages = analytics.dailyMessagesSeries.isNotEmpty()
        val messageChartPoints = if (hasServerDailyMessages) {
            analytics.dailyMessagesSeries
        } else {
            analytics.dailyActiveMessageThreads
        }
        AdminBarTrendChart(
            title = if (hasServerDailyMessages) {
                "Total Messages Volume (Last 7 Days)"
            } else {
                "Daily Messaging Activity by Active Threads (Last 7 Days)"
            },
            subtitle = if (hasServerDailyMessages) {
                "Global E2EE message throughput aggregated via Admin SDK (content stays encrypted)"
            } else {
                "Real Firestore chat threads with recent message timestamps (connect backend for global message total)"
            },
            points = messageChartPoints,
            barColor = AdminTokens.AccentIndigo,
            trendOverlayColor = AdminTokens.AccentCyan,
            metricUnit = if (hasServerDailyMessages) "messages" else "active threads",
            modifier = Modifier.testTag("dashboard_messages_chart"),
            headerActions = {
                AdminStatusPill(
                    label = analytics.totalMessages?.let { "Total: $it" }
                        ?: "${analytics.totalChats} Chats",
                    color = AdminTokens.AccentIndigo
                )
            }
        )

        // 3. Registration Trends (7D / 6M Toggle) & Monthly Engagement (Responsive Grid)
        val regPoints = if (useMonthlyRegistrations) {
            analytics.monthlyRegistrations6m
        } else {
            analytics.dailyRegistrations7d
        }
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWide = maxWidth >= 880.dp
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    AdminBarTrendChart(
                        title = "Registration Trends",
                        subtitle = if (useMonthlyRegistrations) {
                            "New accounts registered per UTC month (Last 6 Months)"
                        } else {
                            "New accounts registered per UTC day (Last 7 Days)"
                        },
                        points = regPoints,
                        barColor = AdminTokens.Emerald,
                        trendOverlayColor = AdminTokens.Amber,
                        metricUnit = "signups",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_registrations_chart"),
                        headerActions = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DashboardWindowChip(
                                    label = "7D",
                                    selected = !useMonthlyRegistrations,
                                    onClick = { useMonthlyRegistrations = false },
                                    modifier = Modifier.testTag("dashboard_reg_window_7d")
                                )
                                DashboardWindowChip(
                                    label = "6M",
                                    selected = useMonthlyRegistrations,
                                    onClick = { useMonthlyRegistrations = true },
                                    modifier = Modifier.testTag("dashboard_reg_window_6m")
                                )
                            }
                        }
                    )
                    AdminBarTrendChart(
                        title = "Monthly Active Engagement (6 Months)",
                        subtitle = "Unique accounts active or registered per UTC month",
                        points = analytics.monthlyUserActivity,
                        barColor = AdminTokens.AccentViolet,
                        metricUnit = "users",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_mau_chart")
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    AdminBarTrendChart(
                        title = "Registration Trends",
                        subtitle = if (useMonthlyRegistrations) {
                            "New accounts registered per UTC month (Last 6 Months)"
                        } else {
                            "New accounts registered per UTC day (Last 7 Days)"
                        },
                        points = regPoints,
                        barColor = AdminTokens.Emerald,
                        trendOverlayColor = AdminTokens.Amber,
                        metricUnit = "signups",
                        modifier = Modifier.testTag("dashboard_registrations_chart"),
                        headerActions = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DashboardWindowChip(
                                    label = "7D",
                                    selected = !useMonthlyRegistrations,
                                    onClick = { useMonthlyRegistrations = false },
                                    modifier = Modifier.testTag("dashboard_reg_window_7d")
                                )
                                DashboardWindowChip(
                                    label = "6M",
                                    selected = useMonthlyRegistrations,
                                    onClick = { useMonthlyRegistrations = true },
                                    modifier = Modifier.testTag("dashboard_reg_window_6m")
                                )
                            }
                        }
                    )
                    AdminBarTrendChart(
                        title = "Monthly Active Engagement (6 Months)",
                        subtitle = "Unique accounts active or registered per UTC month",
                        points = analytics.monthlyUserActivity,
                        barColor = AdminTokens.AccentViolet,
                        metricUnit = "users",
                        modifier = Modifier.testTag("dashboard_mau_chart")
                    )
                }
            }
        }

        // Recent Activity Feeds
        AdminPanelCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent User Registrations",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AdminTokens.TextPrimary
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AdminTokens.BgElevated,
                    onClick = { onNavigateSection(AdminSection.USERS_MANAGEMENT) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = "View All",
                        style = MaterialTheme.typography.labelMedium,
                        color = AdminTokens.AccentCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            if (recentProfiles.isEmpty()) {
                Text(
                    text = "No registered users found yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdminTokens.TextMuted
                )
            } else {
                recentProfiles.take(5).forEach { profile ->
                    val isOnline = AdminAnalyticsCalculator.isUserCurrentlyOnline(profile)
                    val joined = profile.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Pending"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.displayName.ifBlank { profile.handle.ifBlank { profile.userId } },
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = AdminTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "@${profile.handle.ifBlank { "user" }} • Joined $joined",
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        AdminStatusPill(
                            label = if (isOnline) "Online" else "Offline",
                            color = if (isOnline) AdminTokens.Emerald else AdminTokens.TextMuted
                        )
                    }
                }
            }
        }

        AdminPanelCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Reports",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AdminTokens.TextPrimary
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AdminTokens.BgElevated,
                    onClick = { onNavigateSection(AdminSection.REPORTS_AND_MODERATION) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = "Moderate",
                        style = MaterialTheme.typography.labelMedium,
                        color = AdminTokens.Amber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            if (recentReports.isEmpty()) {
                Text(
                    text = "No safety reports submitted yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdminTokens.TextMuted
                )
            } else {
                recentReports.take(5).forEach { rep ->
                    val created = rep.createdAt?.toDate()?.let { dateFmt.format(it) }.orEmpty()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${rep.categoryEnum.label} • ${rep.reportedUserName.ifBlank { rep.reportedUserId }}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = AdminTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "By ${rep.reporterName.ifBlank { rep.reporterId }} • $created",
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.TextMuted,
                                maxLines = 1
                            )
                        }
                        AdminStatusPill(
                            label = rep.statusEnum.label,
                            color = colorForReportStatus(rep.statusEnum)
                        )
                    }
                }
            }
        }

        AdminPanelCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Admin Activity",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = AdminTokens.TextPrimary
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AdminTokens.BgElevated,
                    onClick = { onNavigateSection(AdminSection.ACTIVITY_LOGS) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = "Audit Trail",
                        style = MaterialTheme.typography.labelMedium,
                        color = AdminTokens.AccentCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            if (recentActivity.isEmpty()) {
                Text(
                    text = "No admin audit actions recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdminTokens.TextMuted
                )
            } else {
                recentActivity.take(5).forEach { log ->
                    val ts = log.createdAt?.toDate()?.let { dateFmt.format(it) }.orEmpty()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${log.action} • ${log.targetType}:${log.targetId.take(16)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = AdminTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${log.adminName} (${log.adminRole}) • $ts",
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminTokens.TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminAnalyticsSection(
    analytics: AdminAnalyticsSnapshot,
    serverOverview: ServerAdminOverview,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        AdminSectionHeader(
            title = "Analytics",
            subtitle = "Live user engagement, retention, messaging throughput, calls, groups, and moderation velocity",
            trailing = {
                IconButton(onClick = onRefresh, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh analytics",
                        tint = AdminTokens.AccentCyan
                    )
                }
            }
        )

        FlowRow(
            maxItemsInEachRow = 4,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            AdminKpiCard(
                title = "Daily Active (DAU)",
                value = "${analytics.dau}",
                subtitle = "Active within last 24h",
                icon = Icons.AutoMirrored.Rounded.TrendingUp,
                accent = AdminTokens.AccentCyan,
                modifier = Modifier.weight(1f, fill = false)
            )
            AdminKpiCard(
                title = "Monthly Active (MAU)",
                value = "${analytics.mau}",
                subtitle = "Active within last 30d",
                icon = Icons.Rounded.People,
                accent = AdminTokens.AccentIndigo,
                modifier = Modifier.weight(1f, fill = false)
            )
            AdminKpiCard(
                title = "New Registrations",
                value = "${analytics.newRegistrations7d} / ${analytics.newRegistrations30d}",
                subtitle = "7 days / 30 days",
                icon = Icons.Rounded.OnlinePrediction,
                accent = AdminTokens.Emerald,
                modifier = Modifier.weight(1f, fill = false)
            )
            AdminKpiCard(
                title = "30-Day Retention",
                value = "${analytics.retentionPercent}%",
                subtitle = "MAU / Total Users",
                icon = Icons.AutoMirrored.Rounded.TrendingUp,
                accent = AdminTokens.AccentViolet,
                modifier = Modifier.weight(1f, fill = false)
            )
        }

        AdminLineTrendChart(
            title = "Messages Sent Per Day (7 Days)",
            subtitle = if (serverOverview.backendReachable && serverOverview.messagesIndexReady) {
                "Server-side Firestore collectionGroup('messages') daily count (E2EE content stays private)"
            } else {
                serverOverview.backendMessage.ifBlank {
                    "Connect Node.js backend + collectionGroup('messages') index for server message counts"
                }
            },
            points = analytics.dailyMessagesSeries,
            lineColor = AdminTokens.Emerald,
            emptyMessage = if (serverOverview.backendReachable && !serverOverview.messagesIndexReady) {
                "Create a Firestore collectionGroup index on messages (createdAt ASC) in Firebase Console to chart daily volume."
            } else {
                "Server message counts require AUTH_BACKEND_BASE_URL pointing to your deployed Node.js backend."
            }
        )

        AdminDonutBreakdownCard(
            title = "Voice vs Video Call Statistics",
            subtitle = "${analytics.totalCalls} total calls recorded • Zero audio/video recorded",
            segments = listOf(
                DonutSegment("Voice Calls", analytics.voiceCalls, AdminTokens.AccentCyan),
                DonutSegment("Video Calls", analytics.videoCalls, AdminTokens.AccentViolet)
            )
        )

        AdminDonutBreakdownCard(
            title = "Call Outcome Distribution",
            subtitle = "Completed, missed, rejected, and failed sessions",
            segments = listOf(
                DonutSegment("Completed", analytics.completedCalls, AdminTokens.Emerald),
                DonutSegment("Missed", analytics.missedCalls, AdminTokens.Amber),
                DonutSegment("Rejected", analytics.rejectedCalls, AdminTokens.AccentIndigo),
                DonutSegment("Failed", analytics.failedCalls, AdminTokens.Rose)
            )
        )

        AdminBarTrendChart(
            title = "Group Creation Statistics (7 Days)",
            subtitle = "New group rooms created per day",
            points = analytics.groupCreationTrend,
            barColor = AdminTokens.AccentCyan
        )

        AdminBarTrendChart(
            title = "Report & Moderation Trends (7 Days)",
            subtitle = "Reports filed per day • ${analytics.resolvedReports} resolved, ${analytics.pendingReports} pending",
            points = analytics.reportTrend,
            barColor = AdminTokens.Amber
        )
    }
}

fun colorForReportStatus(status: ReportStatus) = when (status) {
    ReportStatus.PENDING -> AdminTokens.Amber
    ReportStatus.UNDER_REVIEW -> AdminTokens.AccentCyan
    ReportStatus.RESOLVED -> AdminTokens.Emerald
    ReportStatus.DISMISSED, ReportStatus.REJECTED -> AdminTokens.TextMuted
}

@Composable
private fun DashboardWindowChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) AdminTokens.AccentViolet.copy(alpha = 0.22f) else AdminTokens.BgElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) AdminTokens.AccentViolet else AdminTokens.BorderSubtle
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (selected) AdminTokens.AccentViolet else AdminTokens.TextMuted,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

