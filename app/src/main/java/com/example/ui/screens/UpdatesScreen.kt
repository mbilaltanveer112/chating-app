package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PublicProfile
import com.example.data.model.StatusUpdate
import com.example.data.model.UserPrivate
import com.example.data.model.UserStatusGroup
import com.example.data.model.formatStatusTimestamp
import com.example.data.model.groupStatusesForFeed
import com.example.data.local.STATUS_AUDIENCE_EVERYONE
import com.example.ui.components.AddStatusBottomSheet
import com.example.ui.components.SegmentedStatusRingAvatar
import com.example.ui.components.StatusAudienceMode
import com.example.ui.components.StatusPrivacySheet
import com.example.ui.components.StatusStoryViewerDialog
import com.example.ui.components.StatusViewersSheet
import com.example.ui.components.UserAvatar
import com.example.ui.theme.StatusAddCircleBgDark
import com.example.ui.theme.StatusAddCircleBgLight
import com.example.ui.theme.StatusAvatarBgDark
import com.example.ui.theme.StatusDividerDark
import com.example.ui.theme.StatusRingUnviewed
import com.example.ui.theme.StatusSectionHeaderDark
import com.example.ui.theme.StatusSubtitleDark
import com.example.ui.theme.StatusSurfaceDark
import com.example.ui.viewmodel.UiState
import com.example.util.MediaUtils
import kotlinx.coroutines.launch

private data class ActiveStatusViewerState(
    val ownerName: String,
    val ownerAvatarData: String,
    val ownerPhotoUrl: String,
    val statuses: List<StatusUpdate>,
    val initialIndex: Int,
    val isOwnStatus: Boolean
)

@Composable
fun UpdatesScreen(
    currentUserId: String,
    privateUser: UserPrivate?,
    statusesState: UiState<List<StatusUpdate>>,
    usersMap: Map<String, PublicProfile>,
    blockedUserIds: Set<String>,
    isDarkTheme: Boolean,
    isPosting: Boolean,
    onPostTextStatus: (text: String, bgHex: String, onDone: () -> Unit) -> Unit,
    onPostPhotoStatus: (bitmap: Bitmap, caption: String, onDone: () -> Unit) -> Unit,
    onMarkStatusViewed: (StatusUpdate) -> Unit,
    onDeleteStatus: (StatusUpdate, onDone: () -> Unit) -> Unit,
    onReplyToStatus: (ownerUid: String, ownerName: String, statusPreview: String, replyText: String) -> Unit = { _, _, _, _ -> },
    onReactToStatus: (ownerUid: String, ownerName: String, statusPreview: String, emoji: String) -> Unit = { _, _, _, _ -> },
    mutedStatusUserIds: Set<String> = emptySet(),
    onToggleMuteStatusUser: (userId: String, userName: String) -> Unit = { _, _ -> },
    statusAudienceMode: String = STATUS_AUDIENCE_EVERYONE,
    statusHiddenUserIds: Set<String> = emptySet(),
    onSaveStatusPrivacy: (modeKey: String, hiddenUserIds: Set<String>) -> Unit = { _, _ -> },
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val surfaceBg = if (isDarkTheme) StatusSurfaceDark else MaterialTheme.colorScheme.background
    val titleColor = if (isDarkTheme) Color.White else MaterialTheme.colorScheme.onBackground
    val subtitleColor = if (isDarkTheme) StatusSubtitleDark else MaterialTheme.colorScheme.onSurfaceVariant
    val sectionColor = if (isDarkTheme) StatusSectionHeaderDark else MaterialTheme.colorScheme.onSurfaceVariant
    val dividerColor = if (isDarkTheme) StatusDividerDark else MaterialTheme.colorScheme.outlineVariant
    val addCircleBg = if (isDarkTheme) StatusAddCircleBgDark else StatusAddCircleBgLight

    var showAddSheet by remember { mutableStateOf(false) }
    var showMutedSection by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    var showViewersSheet by remember { mutableStateOf(false) }
    var pendingPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var activeViewer by remember { mutableStateOf<ActiveStatusViewerState?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = MediaUtils.uriToBitmap(context, uri, maxDimension = 1200)
                if (bmp != null) {
                    pendingPhotoBitmap = bmp
                    showAddSheet = true
                } else {
                    onNotify("Unable to load selected photo")
                }
            }
        }
    }

    val allStatuses = (statusesState as? UiState.Success)?.data.orEmpty()
    val partition = remember(allStatuses, currentUserId, blockedUserIds, usersMap) {
        groupStatusesForFeed(
            allStatuses = allStatuses,
            currentUserId = currentUserId,
            blockedUserIds = blockedUserIds,
            usersMap = usersMap
        )
    }
    val unmutedRecent = remember(partition.recentUpdates, mutedStatusUserIds) {
        partition.recentUpdates.filterNot { it.userId in mutedStatusUserIds }
    }
    val unmutedViewed = remember(partition.viewedUpdates, mutedStatusUserIds) {
        partition.viewedUpdates.filterNot { it.userId in mutedStatusUserIds }
    }
    val mutedGroups = remember(partition.recentUpdates, partition.viewedUpdates, mutedStatusUserIds) {
        (partition.recentUpdates + partition.viewedUpdates).filter { it.userId in mutedStatusUserIds }
    }

    // Keep viewer synced if user deletes one of their own statuses while viewing
    val viewer = activeViewer
    val syncedViewer = remember(viewer, allStatuses) {
        if (viewer == null) null
        else {
            val remaining = if (viewer.isOwnStatus) {
                partition.myStatuses
            } else {
                val ownerUid = viewer.statuses.firstOrNull()?.userId
                (partition.recentUpdates + partition.viewedUpdates)
                    .firstOrNull { it.userId == ownerUid }
                    ?.statuses
                    ?: viewer.statuses
            }
            if (remaining.isEmpty()) null else viewer.copy(statuses = remaining)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("updates_screen"),
        color = surfaceBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top Bar: "Updates" + Camera icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Updates",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = titleColor
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showPrivacySheet = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("status_privacy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Status privacy settings",
                            tint = titleColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("updates_camera_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoCamera,
                            contentDescription = "Add photo status",
                            tint = titleColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                // My Status Row
                item(key = "my_status_row") {
                    MyStatusRow(
                        privateUser = privateUser,
                        myStatuses = partition.myStatuses,
                        isDarkTheme = isDarkTheme,
                        titleColor = titleColor,
                        subtitleColor = subtitleColor,
                        addCircleBg = addCircleBg,
                        onRowClick = {
                            if (partition.myStatuses.isNotEmpty()) {
                                activeViewer = ActiveStatusViewerState(
                                    ownerName = privateUser?.displayName?.ifBlank { "My Status" } ?: "My Status",
                                    ownerAvatarData = privateUser?.avatarData.orEmpty(),
                                    ownerPhotoUrl = privateUser?.photoUrl.orEmpty(),
                                    statuses = partition.myStatuses,
                                    initialIndex = 0,
                                    isOwnStatus = true
                                )
                            } else {
                                pendingPhotoBitmap = null
                                showAddSheet = true
                            }
                        },
                        onAddClick = {
                            pendingPhotoBitmap = null
                            showAddSheet = true
                        },
                        currentUserId = currentUserId,
                        statusAudienceMode = statusAudienceMode,
                        onOpenViewers = { showViewersSheet = true }
                    )
                }

                item(key = "divider_top") {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = dividerColor,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                // Loading / Error indicator
                if (statusesState is UiState.Loading) {
                    item(key = "statuses_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = StatusRingUnviewed,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp
                            )
                        }
                    }
                } else if (statusesState is UiState.Error) {
                    item(key = "statuses_error") {
                        Text(
                            text = statusesState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                    }
                } else {
                    // RECENT UPDATES section
                    item(key = "recent_header") {
                        SectionHeading(
                            label = "RECENT UPDATES",
                            color = sectionColor
                        )
                    }

                    if (unmutedRecent.isEmpty()) {
                        item(key = "recent_empty") {
                            Text(
                                text = "No recent updates from contacts right now.",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = subtitleColor,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    } else {
                        items(
                            items = unmutedRecent,
                            key = { "recent_${it.userId}" }
                        ) { group ->
                            StatusUpdateContactRow(
                                group = group,
                                hasUnviewed = true,
                                isMuted = false,
                                titleColor = titleColor,
                                subtitleColor = subtitleColor,
                                onToggleMute = { onToggleMuteStatusUser(group.userId, group.userName) },
                                onClick = {
                                    activeViewer = ActiveStatusViewerState(
                                        ownerName = group.userName,
                                        ownerAvatarData = group.avatarData,
                                        ownerPhotoUrl = group.photoUrl,
                                        statuses = group.statuses,
                                        initialIndex = group.firstUnviewedIndexFor(currentUserId),
                                        isOwnStatus = false
                                    )
                                }
                            )
                        }
                    }

                    item(key = "divider_mid") {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = dividerColor,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }

                    // VIEWED UPDATES section
                    item(key = "viewed_header") {
                        SectionHeading(
                            label = "VIEWED UPDATES",
                            color = sectionColor
                        )
                    }

                    if (unmutedViewed.isEmpty()) {
                        item(key = "viewed_empty") {
                            Text(
                                text = "Statuses you've already viewed appear here.",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = subtitleColor,
                                modifier = Modifier
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("viewed_updates_empty_text")
                            )
                        }
                    } else {
                        items(
                            items = unmutedViewed,
                            key = { "viewed_${it.userId}" }
                        ) { group ->
                            StatusUpdateContactRow(
                                group = group,
                                hasUnviewed = false,
                                isMuted = false,
                                titleColor = titleColor,
                                subtitleColor = subtitleColor,
                                onToggleMute = { onToggleMuteStatusUser(group.userId, group.userName) },
                                onClick = {
                                    activeViewer = ActiveStatusViewerState(
                                        ownerName = group.userName,
                                        ownerAvatarData = group.avatarData,
                                        ownerPhotoUrl = group.photoUrl,
                                        statuses = group.statuses,
                                        initialIndex = 0,
                                        isOwnStatus = false
                                    )
                                }
                            )
                        }
                    }

                    if (mutedGroups.isNotEmpty()) {
                        item(key = "muted_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showMutedSection = !showMutedSection }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("muted_status_section_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "MUTED UPDATES (${mutedGroups.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = sectionColor
                                )
                                Icon(
                                    imageVector = if (showMutedSection) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showMutedSection) "Hide muted updates" else "Show muted updates",
                                    tint = sectionColor
                                )
                            }
                        }
                        if (showMutedSection) {
                            items(
                                items = mutedGroups,
                                key = { "muted_${it.userId}" }
                            ) { group ->
                                StatusUpdateContactRow(
                                    group = group,
                                    hasUnviewed = false,
                                    isMuted = true,
                                    titleColor = titleColor.copy(alpha = 0.72f),
                                    subtitleColor = subtitleColor,
                                    onToggleMute = { onToggleMuteStatusUser(group.userId, group.userName) },
                                    onClick = {
                                        activeViewer = ActiveStatusViewerState(
                                            ownerName = group.userName,
                                            ownerAvatarData = group.avatarData,
                                            ownerPhotoUrl = group.photoUrl,
                                            statuses = group.statuses,
                                            initialIndex = 0,
                                            isOwnStatus = false
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        val addAudienceMode = remember(statusAudienceMode) {
            StatusAudienceMode.fromKey(statusAudienceMode)
        }
        val addAudienceLabel = remember(addAudienceMode, statusHiddenUserIds) {
            if (addAudienceMode == StatusAudienceMode.EXCEPT_SELECTED && statusHiddenUserIds.isNotEmpty()) {
                "Except ${statusHiddenUserIds.size}"
            } else {
                addAudienceMode.label
            }
        }
        AddStatusBottomSheet(
            pendingPhotoBitmap = pendingPhotoBitmap,
            isPosting = isPosting,
            audienceLabel = addAudienceLabel,
            onOpenPrivacy = { showPrivacySheet = true },
            onPickPhoto = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onClearPhoto = { pendingPhotoBitmap = null },
            onPostText = { text, bgHex ->
                onPostTextStatus(text, bgHex) {
                    showAddSheet = false
                    pendingPhotoBitmap = null
                }
            },
            onPostPhoto = { bitmap, caption ->
                onPostPhotoStatus(bitmap, caption) {
                    showAddSheet = false
                    pendingPhotoBitmap = null
                }
            },
            onDismiss = {
                showAddSheet = false
                pendingPhotoBitmap = null
            }
        )
    }

    if (syncedViewer != null) {
        StatusStoryViewerDialog(
            ownerName = syncedViewer.ownerName,
            ownerAvatarData = syncedViewer.ownerAvatarData,
            ownerPhotoUrl = syncedViewer.ownerPhotoUrl,
            statuses = syncedViewer.statuses,
            initialIndex = syncedViewer.initialIndex,
            isOwnStatus = syncedViewer.isOwnStatus,
            onMarkViewed = onMarkStatusViewed,
            onDeleteStatus = { status ->
                onDeleteStatus(status) {
                    if (syncedViewer.statuses.size <= 1) {
                        activeViewer = null
                    }
                }
            },
            onReplyToStatus = { status, reply ->
                val preview = status.text.ifBlank { "Photo status" }.take(60)
                onReplyToStatus(status.userId, syncedViewer.ownerName, preview, reply)
            },
            onReactToStatus = { status, emoji ->
                val preview = status.text.ifBlank { "Photo status" }.take(60)
                onReactToStatus(status.userId, syncedViewer.ownerName, preview, emoji)
            },
            currentUserId = currentUserId,
            usersMap = usersMap,
            statusAudienceMode = statusAudienceMode,
            statusHiddenUserIds = statusHiddenUserIds,
            onSaveStatusPrivacy = { modeKey, hiddenIds ->
                onSaveStatusPrivacy(modeKey, hiddenIds)
                onNotify("Status privacy updated")
            },
            onDismiss = { activeViewer = null }
        )
    }

    if (showPrivacySheet) {
        val availableContacts = remember(usersMap, currentUserId) {
            usersMap.values
                .filter { it.userId.ifBlank { it.id } != currentUserId }
                .sortedBy { it.displayName.lowercase() }
        }
        StatusPrivacySheet(
            currentModeKey = statusAudienceMode,
            currentHiddenUserIds = statusHiddenUserIds,
            availableContacts = availableContacts,
            onDismiss = { showPrivacySheet = false },
            onSave = { modeKey, hiddenIds ->
                onSaveStatusPrivacy(modeKey, hiddenIds)
                showPrivacySheet = false
                onNotify("Status privacy updated")
            }
        )
    }

    if (showViewersSheet) {
        StatusViewersSheet(
            myStatuses = partition.myStatuses,
            currentUserId = currentUserId,
            usersMap = usersMap,
            audienceModeKey = statusAudienceMode,
            excludedCount = statusHiddenUserIds.size,
            onOpenPrivacy = {
                showViewersSheet = false
                showPrivacySheet = true
            },
            onDismiss = { showViewersSheet = false }
        )
    }
}

@Composable
private fun MyStatusRow(
    privateUser: UserPrivate?,
    myStatuses: List<StatusUpdate>,
    isDarkTheme: Boolean,
    titleColor: Color,
    subtitleColor: Color,
    addCircleBg: Color,
    onRowClick: () -> Unit,
    onAddClick: () -> Unit,
    currentUserId: String = "",
    statusAudienceMode: String = STATUS_AUDIENCE_EVERYONE,
    onOpenViewers: () -> Unit = {}
) {
    val hasActive = myStatuses.isNotEmpty()
    val latestMs = myStatuses.lastOrNull()?.createdEpochMs ?: 0L
    val viewerCount = remember(myStatuses, currentUserId) {
        myStatuses
            .flatMap { it.viewedByUids }
            .filter { it.isNotBlank() && it != currentUserId }
            .distinct()
            .size
    }
    val audienceLabel = remember(statusAudienceMode) {
        StatusAudienceMode.fromKey(statusAudienceMode).label
    }
    val subtitle = if (!hasActive) {
        "Tap to add status • $audienceLabel"
    } else {
        val countLabel = if (myStatuses.size == 1) "1 update" else "${myStatuses.size} updates"
        "${formatStatusTimestamp(latestMs)} • $countLabel • $audienceLabel"
    }
    val hasCustomPhoto = !privateUser?.avatarData.isNullOrBlank() || !privateUser?.photoUrl.isNullOrBlank()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 14.dp)
            .testTag("my_status_row"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasActive) {
            SegmentedStatusRingAvatar(
                name = privateUser?.displayName.orEmpty().ifBlank { "Me" },
                avatarData = privateUser?.avatarData.orEmpty(),
                photoUrl = privateUser?.photoUrl.orEmpty(),
                segmentCount = myStatuses.size,
                hasUnviewed = true,
                ringSize = 58.dp,
                avatarSize = 48.dp
            )
        } else if (hasCustomPhoto) {
            UserAvatar(
                name = privateUser?.displayName.orEmpty().ifBlank { "Me" },
                avatarData = privateUser?.avatarData.orEmpty(),
                photoUrl = privateUser?.photoUrl.orEmpty(),
                isOnline = false,
                size = 56.dp
            )
        } else {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(if (isDarkTheme) StatusAvatarBgDark else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = "My Status",
                    tint = if (isDarkTheme) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "My Status",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (hasActive) {
            Surface(
                onClick = onOpenViewers,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .padding(end = 2.dp)
                    .testTag("my_status_viewers_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = "Viewers",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "$viewerCount",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        IconButton(
            onClick = onAddClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("add_status_plus_button")
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(addCircleBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add new status",
                    tint = StatusRingUnviewed,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SectionHeading(
    label: String,
    color: Color
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        ),
        color = color,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)
    )
}

@Composable
private fun StatusUpdateContactRow(
    group: UserStatusGroup,
    hasUnviewed: Boolean,
    isMuted: Boolean,
    titleColor: Color,
    subtitleColor: Color,
    onToggleMute: () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
            .testTag("status_row_${group.userId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SegmentedStatusRingAvatar(
            name = group.userName,
            avatarData = group.avatarData,
            photoUrl = group.photoUrl,
            segmentCount = group.statuses.size,
            hasUnviewed = hasUnviewed,
            ringSize = 58.dp,
            avatarSize = 48.dp
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = group.userName,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatStatusTimestamp(group.latestTimestampMs),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        androidx.compose.material3.IconButton(
            onClick = onToggleMute,
            modifier = Modifier.testTag("status_mute_toggle_${group.userId}")
        ) {
            Icon(
                imageVector = if (isMuted) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                contentDescription = if (isMuted) "Unmute updates" else "Mute updates",
                tint = subtitleColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
