package com.example.ui.admin

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AdminAccountRecord
import com.example.data.model.AdminSection
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminSidebarScaffold(
    currentSection: AdminSection,
    adminRecord: AdminAccountRecord?,
    isOnline: Boolean,
    pendingReportsCount: Int,
    snackbarHostState: SnackbarHostState,
    onSelectSection: (AdminSection) -> Unit,
    onReturnToChatApp: () -> Unit,
    onSignOut: () -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    var isCollapsed by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AdminTokens.BgCanvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val isWideScreen = maxWidth >= 720.dp

        if (isWideScreen) {
            val sidebarWidth by animateDpAsState(
                targetValue = if (isCollapsed) 78.dp else 264.dp,
                label = "admin_sidebar_width"
            )
            Scaffold(
                containerColor = AdminTokens.BgCanvas,
                snackbarHost = { SnackbarHost(snackbarHostState) }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    AdminSidebarContent(
                        currentSection = currentSection,
                        adminRecord = adminRecord,
                        isOnline = isOnline,
                        pendingReportsCount = pendingReportsCount,
                        collapsed = isCollapsed,
                        showCollapseButton = true,
                        onToggleCollapse = { isCollapsed = !isCollapsed },
                        onSelectSection = onSelectSection,
                        onReturnToChatApp = onReturnToChatApp,
                        onSignOut = onSignOut,
                        modifier = Modifier
                            .width(sidebarWidth)
                            .fillMaxHeight()
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        content(Modifier.fillMaxSize())
                    }
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = AdminTokens.BgSidebar,
                        modifier = Modifier.width(284.dp)
                    ) {
                        AdminSidebarContent(
                            currentSection = currentSection,
                            adminRecord = adminRecord,
                            isOnline = isOnline,
                            pendingReportsCount = pendingReportsCount,
                            collapsed = false,
                            showCollapseButton = false,
                            onToggleCollapse = {},
                            onSelectSection = { section ->
                                onSelectSection(section)
                                scope.launch { drawerState.close() }
                            },
                            onReturnToChatApp = {
                                scope.launch { drawerState.close() }
                                onReturnToChatApp()
                            },
                            onSignOut = {
                                scope.launch { drawerState.close() }
                                onSignOut()
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            ) {
                Scaffold(
                    containerColor = AdminTokens.BgCanvas,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = AdminTokens.BgSidebar,
                                titleContentColor = AdminTokens.TextPrimary,
                                navigationIconContentColor = AdminTokens.TextPrimary
                            ),
                            navigationIcon = {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("admin_drawer_toggle_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Menu,
                                        contentDescription = "Open CHAT ADMIN menu"
                                    )
                                }
                            },
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = currentSection.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            actions = {
                                OnlineStatusIndicatorPill(
                                    isOnline = isOnline,
                                    compact = true,
                                    modifier = Modifier.padding(end = 12.dp)
                                )
                            }
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        content(Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSidebarContent(
    currentSection: AdminSection,
    adminRecord: AdminAccountRecord?,
    isOnline: Boolean,
    pendingReportsCount: Int,
    collapsed: Boolean,
    showCollapseButton: Boolean,
    onToggleCollapse: () -> Unit,
    onSelectSection: (AdminSection) -> Unit,
    onReturnToChatApp: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = AdminTokens.BgSidebar,
        border = BorderStroke(1.dp, AdminTokens.BorderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 14.dp, horizontal = if (collapsed) 8.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // PulseChat Logo + CHAT ADMIN Header + Collapse toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = if (collapsed && showCollapseButton) {
                        Modifier.clickable(onClick = onToggleCollapse)
                    } else Modifier
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AdminTokens.AccentCyan,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "PulseChat Logo",
                                tint = AdminTokens.BgCanvas,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    if (!collapsed) {
                        Column {
                            Text(
                                text = "PulseChat",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = AdminTokens.TextPrimary
                            )
                            Text(
                                text = "CHAT ADMIN",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.2.sp
                                ),
                                color = AdminTokens.AccentCyan
                            )
                        }
                    }
                }
                if (showCollapseButton && !collapsed) {
                    IconButton(
                        onClick = onToggleCollapse,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("admin_sidebar_collapse_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuOpen,
                            contentDescription = "Collapse sidebar",
                            tint = AdminTokens.TextSecondary
                        )
                    }
                }
            }

            // 1. Online Status Indicator (First item under CHAT ADMIN)
            OnlineStatusIndicatorPill(
                isOnline = isOnline,
                compact = collapsed,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 4.dp)
                    .testTag("admin_online_status_indicator")
            )

            HorizontalDivider(color = AdminTokens.BorderSubtle)

            // Exact Navigation Menu Items
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AdminSection.entries.forEach { section ->
                    val selected = section == currentSection
                    val badgeCount = if (section == AdminSection.REPORTS_AND_MODERATION) pendingReportsCount else 0
                    AdminSidebarNavItem(
                        section = section,
                        selected = selected,
                        collapsed = collapsed,
                        badgeCount = badgeCount,
                        onClick = { onSelectSection(section) }
                    )
                }
            }

            HorizontalDivider(color = AdminTokens.BorderSubtle)

            if (!collapsed && adminRecord != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AdminTokens.BgElevated,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(
                            text = adminRecord.displayName.ifBlank { "PulseChat Admin" },
                            style = MaterialTheme.typography.labelLarge,
                            color = AdminTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = adminRecord.roleEnum.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = AdminTokens.AccentCyan
                        )
                    }
                }
            }

            SidebarFooterButton(
                icon = Icons.Rounded.Forum,
                label = "Open PulseChat App",
                collapsed = collapsed,
                tint = AdminTokens.AccentCyan,
                tag = "admin_switch_to_chat_button",
                onClick = onReturnToChatApp
            )

            SidebarFooterButton(
                icon = Icons.AutoMirrored.Rounded.Logout,
                label = "Sign Out",
                collapsed = collapsed,
                tint = AdminTokens.Rose,
                tag = "admin_sign_out_button",
                onClick = onSignOut
            )
        }
    }
}

@Composable
private fun OnlineStatusIndicatorPill(
    isOnline: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val dotColor = if (isOnline) AdminTokens.Emerald else AdminTokens.Amber
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = dotColor.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (compact) Arrangement.Center else Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .background(dotColor, CircleShape)
            )
            if (!compact) {
                Text(
                    text = if (isOnline) "Online Status: Live" else "Online Status: Reconnecting",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = dotColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun AdminSidebarNavItem(
    section: AdminSection,
    selected: Boolean,
    collapsed: Boolean,
    badgeCount: Int,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) AdminTokens.AccentCyan.copy(alpha = 0.14f) else Color.Transparent,
        label = "nav_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) AdminTokens.AccentCyan else AdminTokens.TextSecondary,
        label = "nav_fg"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag("admin_nav_${section.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = iconForAdminSection(section),
            contentDescription = section.title,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        if (!collapsed) {
            Text(
                text = section.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) AdminTokens.TextPrimary else AdminTokens.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (badgeCount > 0) {
                AdminStatusPill(
                    label = "$badgeCount",
                    color = AdminTokens.Amber
                )
            }
        }
    }
}

@Composable
private fun SidebarFooterButton(
    icon: ImageVector,
    label: String,
    collapsed: Boolean,
    tint: Color,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        if (!collapsed) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun iconForAdminSection(section: AdminSection): ImageVector = when (section) {
    AdminSection.DASHBOARD -> Icons.Rounded.Dashboard
    AdminSection.USERS_MANAGEMENT -> Icons.Rounded.People
    AdminSection.BLOCKED_USERS -> Icons.Rounded.Block
    AdminSection.MESSAGES_AND_CHATS -> Icons.AutoMirrored.Rounded.Chat
    AdminSection.CALLS_MANAGEMENT -> Icons.Rounded.Call
    AdminSection.GROUPS_MANAGEMENT -> Icons.Rounded.Group
    AdminSection.REPORTS_AND_MODERATION -> Icons.Rounded.Flag
    AdminSection.ANALYTICS -> Icons.Rounded.Analytics
    AdminSection.NOTIFICATIONS -> Icons.Rounded.Notifications
    AdminSection.SECURITY_AND_PRIVACY -> Icons.Rounded.Security
    AdminSection.ADMIN_ROLES -> Icons.Rounded.AdminPanelSettings
    AdminSection.ACTIVITY_LOGS -> Icons.Rounded.History
    AdminSection.APP_SETTINGS -> Icons.Rounded.Settings
}
