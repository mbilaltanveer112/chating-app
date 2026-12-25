package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.RemoveModerator
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MessageType
import com.example.data.model.PublicProfile
import com.example.ui.components.GroupInviteQrSheet
import com.example.ui.components.LeaveGroupDialog
import com.example.ui.components.LinkExtractor
import com.example.ui.components.TransferOwnershipDialog
import com.example.ui.components.UserAvatar
import com.example.ui.theme.ChatThemePreference
import com.example.util.MediaUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dedicated card-based Chat & Group Info screen displaying profile/bio details,
 * quick actions, shared media/docs/links strip, per-chat settings, security controls,
 * and group member administration (for group creators).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatInfoScreen(
    chat: ChatRoom,
    currentUserId: String,
    roomTitle: String,
    statusSubtitle: String,
    otherProfile: PublicProfile?,
    peerVisibleOnline: Boolean,
    messages: List<ChatMessage>,
    usersMap: Map<String, PublicProfile>,
    allDiscoverableUsers: List<PublicProfile>,
    starredMessageIds: Set<String>,
    chatTheme: ChatThemePreference,
    isMuted: Boolean,
    isChatLocked: Boolean,
    isPeerBlocked: Boolean,
    accentColor: Color,
    onBack: () -> Unit,
    onStartVoiceCall: () -> Unit,
    onStartVideoCall: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSharedGallery: () -> Unit,
    onOpenImage: (ChatMessage) -> Unit,
    onToggleMute: () -> Unit,
    onToggleLock: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenTheme: () -> Unit,
    onOpenDisappearing: () -> Unit,
    onOpenSafetyNumber: () -> Unit,
    onOpenRecoveryCode: () -> Unit,
    onStartDirectChatWithMember: (PublicProfile) -> Unit,
    onRenameGroup: (String) -> Unit,
    onUpdateGroupDescription: (String) -> Unit = {},
    onUpdateGroupAvatar: (String) -> Unit = {},
    onSetGroupMemberAdmin: (String, Boolean) -> Unit = { _, _ -> },
    onAddGroupMembers: (List<PublicProfile>) -> Unit,
    onRemoveGroupMember: (String) -> Unit,
    onEnsureGroupInviteCode: (Boolean, (String) -> Unit) -> Unit = { _, _ -> },
    onTransferGroupOwnership: (String) -> Unit = {},
    onLeaveGroup: () -> Unit = {},
    onNotify: (String) -> Unit = {},
    onToggleBlock: () -> Unit,
    onOpenReport: () -> Unit,
    onExportChat: () -> Unit = {},
    onDeleteChat: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isGroupAdmin = chat.isGroupAdmin(currentUserId)
    val isGroupOwner = chat.isGroup && chat.createdBy == currentUserId
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember(chat.title) { mutableStateOf(chat.title) }
    var showDescriptionDialog by remember { mutableStateOf(false) }
    var descriptionDraft by remember(chat.description) { mutableStateOf(chat.description) }
    var showAddMembersSheet by remember { mutableStateOf(false) }
    var showInviteQrSheet by remember { mutableStateOf(false) }
    var activeInviteCode by remember(chat.inviteCode) { mutableStateOf(chat.inviteCode) }
    var isInviteLoading by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var memberToRemove by remember { mutableStateOf<Pair<String, String>?>(null) }
    var memberMenuUid by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val groupAvatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null || !chat.isGroup || !isGroupAdmin) return@rememberLauncherForActivityResult
        scope.launch {
            val encoded = withContext(Dispatchers.IO) {
                val bitmap = MediaUtils.uriToBitmap(context, uri, maxDimension = 320)
                bitmap?.let { MediaUtils.encodeBitmapToBase64(it, maxDimension = 320, quality = 72) }
            }
            if (!encoded.isNullOrBlank() && encoded.length <= 245_000) {
                onUpdateGroupAvatar(encoded)
            } else {
                onNotify("Could not load that image. Choose a smaller photo.")
            }
        }
    }

    val mediaMessages = remember(messages) {
        messages.filter {
            !it.deleted && !it.viewOnce && it.decryptionError.isBlank() && !it.isStickerMessage &&
                (it.messageType == MessageType.IMAGE ||
                    it.messageType == MessageType.AI_IMAGE ||
                    it.messageType == MessageType.VIDEO) &&
                (it.mediaUrl.isNotBlank() || it.mediaData.isNotBlank())
        }.reversed()
    }
    val docsCount = remember(messages) {
        messages.count { !it.deleted && it.decryptionError.isBlank() && it.messageType == MessageType.DOCUMENT }
    }
    val linksCount = remember(messages) {
        messages.filter { !it.deleted && !it.viewOnce && it.decryptionError.isBlank() }
            .sumOf { LinkExtractor.extractAllUrls(it.displayText).size }
    }
    val starredCount = remember(messages, starredMessageIds) {
        messages.count { !it.deleted && !it.viewOnce && starredMessageIds.contains(it.id) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (chat.isGroup) "Group Info" else "Contact Info",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("chat_info_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to chat"
                        )
                    }
                },
                actions = {
                    if (isGroupAdmin) {
                        IconButton(
                            onClick = {
                                renameDraft = chat.title
                                showRenameDialog = true
                            },
                            modifier = Modifier.testTag("chat_info_rename_group_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Rename group"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Profile / Group Header Card
            item(key = "hero_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            UserAvatar(
                                name = roomTitle,
                                avatarData = if (chat.isGroup) chat.avatarData else otherProfile?.avatarData.orEmpty(),
                                photoUrl = if (chat.isGroup) "" else otherProfile?.photoUrl.orEmpty(),
                                isOnline = peerVisibleOnline,
                                isGroup = chat.isGroup,
                                size = 86.dp
                            )
                            if (chat.isGroup && isGroupAdmin) {
                                Surface(
                                    onClick = {
                                        groupAvatarPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = CircleShape,
                                    color = accentColor,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("change_group_avatar_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.CameraAlt,
                                            contentDescription = "Change group photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (chat.isGroup && isGroupAdmin && chat.avatarData.isNotBlank()) {
                            TextButton(
                                onClick = { onUpdateGroupAvatar("") },
                                modifier = Modifier.testTag("remove_group_avatar_button")
                            ) {
                                Text("Remove photo")
                            }
                        }
                        Text(
                            text = roomTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val handleOrCount = if (chat.isGroup) {
                            "Group • ${chat.memberUids.size} members"
                        } else {
                            otherProfile?.handle?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                ?: statusSubtitle
                        }
                        if (handleOrCount.isNotBlank()) {
                            Text(
                                text = handleOrCount,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (peerVisibleOnline && !chat.isGroup) accentColor
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val bioText = otherProfile?.bio?.takeIf { !chat.isGroup && it.isNotBlank() }
                        val groupDesc = chat.description.takeIf { chat.isGroup && it.isNotBlank() }
                        if (bioText != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = bioText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        } else if (chat.isGroup && (groupDesc != null || isGroupAdmin)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isGroupAdmin) {
                                            Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    descriptionDraft = chat.description
                                                    showDescriptionDialog = true
                                                }
                                                .testTag("chat_info_edit_group_description")
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = groupDesc ?: "Add group description",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (groupDesc != null) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = if (isGroupAdmin) TextAlign.Start else TextAlign.Center,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isGroupAdmin) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit group description",
                                            tint = accentColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!chat.isGroup) {
                                QuickInfoActionTile(
                                    icon = Icons.Rounded.Call,
                                    label = "Voice",
                                    accentColor = accentColor,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("chat_info_voice_call"),
                                    onClick = onStartVoiceCall
                                )
                                QuickInfoActionTile(
                                    icon = Icons.Rounded.Videocam,
                                    label = "Video",
                                    accentColor = accentColor,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("chat_info_video_call"),
                                    onClick = onStartVideoCall
                                )
                            }
                            QuickInfoActionTile(
                                icon = Icons.Rounded.Search,
                                label = "Search",
                                accentColor = accentColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_info_search"),
                                onClick = onOpenSearch
                            )
                            QuickInfoActionTile(
                                icon = if (isMuted) Icons.Rounded.NotificationsOff else Icons.Rounded.Notifications,
                                label = if (isMuted) "Unmute" else "Mute",
                                accentColor = accentColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_info_mute_quick"),
                                onClick = onToggleMute
                            )
                            QuickInfoActionTile(
                                icon = Icons.Rounded.Download,
                                label = "Export",
                                accentColor = accentColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_info_export_quick"),
                                onClick = onExportChat
                            )
                        }
                    }
                }
            }

            // Embedded Media, Docs & Links Strip Card
            item(key = "shared_media_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenSharedGallery)
                                .padding(horizontal = 16.dp)
                                .testTag("chat_info_open_gallery"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PermMedia,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Media, docs & links",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${mediaMessages.size + docsCount + linksCount}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (mediaMessages.isNotEmpty()) {
                            val context = LocalContext.current
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(mediaMessages.take(8), key = { it.id }) { imgMsg ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clickable { onOpenImage(imgMsg) }
                                    ) {
                                        if (imgMsg.mediaUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(imgMsg.mediaUrl)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = imgMsg.displayText.ifBlank { "Shared media" },
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            val bmp = remember(imgMsg.mediaData) {
                                                MediaUtils.decodeBase64ToBitmap(imgMsg.mediaData)
                                            }
                                            if (bmp != null) {
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = imgMsg.displayText.ifBlank { "Shared media" },
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SharedStatPill(
                                icon = Icons.Rounded.Description,
                                label = "$docsCount Docs",
                                modifier = Modifier.weight(1f),
                                onClick = onOpenSharedGallery
                            )
                            SharedStatPill(
                                icon = Icons.Rounded.Link,
                                label = "$linksCount Links",
                                modifier = Modifier.weight(1f),
                                onClick = onOpenSharedGallery
                            )
                            SharedStatPill(
                                icon = Icons.Rounded.Star,
                                label = "$starredCount Starred",
                                modifier = Modifier.weight(1f),
                                onClick = onOpenSharedGallery
                            )
                        }
                    }
                }
            }

            // Chat Settings Card
            item(key = "settings_card") {
                val pinned = chat.isPinnedBy(currentUserId)
                val archived = chat.isArchivedBy(currentUserId)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        InfoToggleRow(
                            icon = if (isMuted) Icons.Rounded.NotificationsOff else Icons.Rounded.Notifications,
                            title = "Mute notifications",
                            subtitle = if (isMuted) "Muted on this device" else "Notifications active",
                            checked = isMuted,
                            accentColor = accentColor,
                            onCheckedChange = { onToggleMute() }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        InfoActionRow(
                            icon = Icons.Rounded.Wallpaper,
                            title = "Chat wallpaper",
                            subtitle = chatTheme.background.label,
                            tint = accentColor,
                            onClick = onOpenWallpaper
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        InfoActionRow(
                            icon = Icons.Rounded.Palette,
                            title = "Chat theme",
                            subtitle = chatTheme.accent.label,
                            tint = accentColor,
                            onClick = onOpenTheme
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        InfoActionRow(
                            icon = Icons.Rounded.Timer,
                            title = "Disappearing messages",
                            subtitle = chat.disappearingOption.label,
                            tint = accentColor,
                            onClick = onOpenDisappearing
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        InfoToggleRow(
                            icon = if (isChatLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            title = "Lock chat",
                            subtitle = if (isChatLocked) "Hidden behind biometrics / PIN" else "Unlocked",
                            checked = isChatLocked,
                            accentColor = accentColor,
                            onCheckedChange = { onToggleLock() }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        InfoToggleRow(
                            icon = Icons.Rounded.PushPin,
                            title = "Pin chat",
                            subtitle = if (pinned) "Pinned to top of Chats" else "Standard order",
                            checked = pinned,
                            accentColor = accentColor,
                            onCheckedChange = { onTogglePin() }
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        InfoToggleRow(
                            icon = Icons.Rounded.Archive,
                            title = "Archive chat",
                            subtitle = if (archived) "Stored in Archived" else "Visible in Inbox",
                            checked = archived,
                            accentColor = accentColor,
                            onCheckedChange = { onToggleArchive() }
                        )
                    }
                }
            }

            // Security Card
            item(key = "security_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        InfoActionRow(
                            icon = Icons.Rounded.EnhancedEncryption,
                            title = "Encryption & Safety Number",
                            subtitle = "Verify security code with this chat",
                            tint = accentColor,
                            onClick = onOpenSafetyNumber
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        InfoActionRow(
                            icon = Icons.Rounded.Lock,
                            title = "Chat Recovery Code",
                            subtitle = "Back up or restore older encrypted chats",
                            tint = accentColor,
                            onClick = onOpenRecoveryCode
                        )
                    }
                }
            }

            // Group Invite Link & QR Code Card
            if (chat.isGroup) {
                item(key = "group_invite_card") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        InfoActionRow(
                            icon = Icons.Rounded.QrCode2,
                            title = "Invite link & QR code",
                            subtitle = "Share a link or scannable card to invite people",
                            tint = accentColor,
                            onClick = {
                                showInviteQrSheet = true
                                isInviteLoading = true
                                onEnsureGroupInviteCode(false) { code ->
                                    activeInviteCode = code
                                    isInviteLoading = false
                                }
                            }
                        )
                    }
                }
            }

            // Group Members Card
            if (chat.isGroup) {
                item(key = "group_members_card") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(vertical = 8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${chat.memberUids.size} members",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (isGroupAdmin) {
                                    TextButton(
                                        onClick = { showAddMembersSheet = true },
                                        modifier = Modifier.testTag("group_add_members_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.GroupAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add")
                                    }
                                }
                            }

                            chat.memberUids.forEachIndexed { idx, uid ->
                                val profile = usersMap[uid]
                                val displayName = when {
                                    uid == currentUserId -> "You"
                                    !profile?.displayName.isNullOrBlank() -> profile!!.displayName
                                    !chat.memberNames[uid].isNullOrBlank() -> chat.memberNames[uid].orEmpty()
                                    else -> "Member"
                                }
                                val isOwner = uid == chat.createdBy
                                val isMemberAdmin = chat.isGroupAdmin(uid)
                                if (idx > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        thickness = 0.5.dp
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = uid != currentUserId && profile != null) {
                                            if (profile != null) onStartDirectChatWithMember(profile)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    UserAvatar(
                                        name = displayName,
                                        avatarData = profile?.avatarData.orEmpty(),
                                        photoUrl = profile?.photoUrl.orEmpty(),
                                        isOnline = profile?.isOnline == true && uid != currentUserId,
                                        size = 42.dp
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isMemberAdmin) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = accentColor.copy(alpha = if (isOwner) 0.2f else 0.14f)
                                                ) {
                                                    Text(
                                                        text = if (isOwner) "Owner" else "Admin",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = accentColor,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        val sub = profile?.bio?.takeIf { it.isNotBlank() }
                                            ?: profile?.handle?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                            ?: if (uid == currentUserId) "Tap to stay updated" else "Tap to message"
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isGroupAdmin && uid != currentUserId && !isOwner) {
                                        Box {
                                            IconButton(
                                                onClick = { memberMenuUid = uid },
                                                modifier = Modifier.testTag("group_member_actions_$uid")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MoreVert,
                                                    contentDescription = "Manage $displayName"
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = memberMenuUid == uid,
                                                onDismissRequest = { memberMenuUid = null }
                                            ) {
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(if (isMemberAdmin) "Remove admin" else "Make admin")
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = if (isMemberAdmin) Icons.Rounded.RemoveModerator else Icons.Rounded.AdminPanelSettings,
                                                            contentDescription = null
                                                        )
                                                    },
                                                    onClick = {
                                                        memberMenuUid = null
                                                        onSetGroupMemberAdmin(uid, !isMemberAdmin)
                                                    },
                                                    modifier = Modifier.testTag(
                                                        if (isMemberAdmin) "demote_member_$uid" else "promote_member_$uid"
                                                    )
                                                )
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = "Remove from group",
                                                            color = MaterialTheme.colorScheme.error
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Rounded.PersonRemove,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.error
                                                        )
                                                    },
                                                    onClick = {
                                                        memberMenuUid = null
                                                        memberToRemove = uid to displayName
                                                    },
                                                    modifier = Modifier.testTag("remove_member_$uid")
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

            // Danger Zone Card
            item(key = "danger_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        if (!chat.isGroup && otherProfile != null) {
                            InfoActionRow(
                                icon = Icons.Rounded.Block,
                                title = if (isPeerBlocked) "Unblock $roomTitle" else "Block $roomTitle",
                                subtitle = if (isPeerBlocked) "Allow messages and calls again" else "Stop messages and calls",
                                tint = MaterialTheme.colorScheme.error,
                                isDestructive = true,
                                onClick = onToggleBlock
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        }
                        if (!chat.isGroup && otherProfile != null) {
                            InfoActionRow(
                                icon = Icons.Rounded.Report,
                                title = "Report $roomTitle",
                                subtitle = "Flag abuse or suspicious behavior",
                                tint = MaterialTheme.colorScheme.error,
                                isDestructive = true,
                                onClick = onOpenReport
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        }
                        if (chat.isGroup && isGroupOwner && chat.memberUids.size > 1) {
                            InfoActionRow(
                                icon = Icons.Rounded.SwapHoriz,
                                title = "Transfer ownership",
                                subtitle = "Assign a new owner for this group",
                                tint = MaterialTheme.colorScheme.primary,
                                onClick = { showTransferDialog = true }
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        }
                        if (chat.isGroup) {
                            InfoActionRow(
                                icon = Icons.AutoMirrored.Rounded.Logout,
                                title = "Leave group",
                                subtitle = if (isGroupOwner) "Transfer ownership first to leave" else "Exit this group conversation",
                                tint = MaterialTheme.colorScheme.error,
                                isDestructive = true,
                                onClick = { showLeaveDialog = true }
                            )
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)
                        }
                        InfoActionRow(
                            icon = Icons.Rounded.Delete,
                            title = "Delete chat",
                            subtitle = "Remove this conversation",
                            tint = MaterialTheme.colorScheme.error,
                            isDestructive = true,
                            onClick = { showDeleteConfirm = true }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename group") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it.take(80) },
                    label = { Text("Group name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val next = renameDraft.trim()
                        if (next.isNotEmpty()) {
                            onRenameGroup(next)
                            showRenameDialog = false
                        }
                    },
                    enabled = renameDraft.trim().isNotEmpty()
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDescriptionDialog) {
        AlertDialog(
            onDismissRequest = { showDescriptionDialog = false },
            title = { Text("Group description") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = descriptionDraft,
                        onValueChange = { descriptionDraft = it.take(300) },
                        label = { Text("Description") },
                        placeholder = { Text("Tell members what this group is about") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("group_description_input")
                    )
                    Text(
                        text = "${descriptionDraft.length}/300",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateGroupDescription(descriptionDraft.trim())
                        showDescriptionDialog = false
                    },
                    modifier = Modifier.testTag("group_description_save_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDescriptionDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val pendingRemove = memberToRemove
    if (pendingRemove != null) {
        AlertDialog(
            onDismissRequest = { memberToRemove = null },
            title = { Text("Remove ${pendingRemove.second}?") },
            text = { Text("They will no longer receive new messages in this group.") },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveGroupMember(pendingRemove.first)
                        memberToRemove = null
                    }
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { memberToRemove = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete chat?") },
            text = { Text("This will remove \"$roomTitle\" from your chat list. Other participants keep the chat and messages.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteChat()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showInviteQrSheet && chat.isGroup) {
        GroupInviteQrSheet(
            chat = chat,
            inviteCode = activeInviteCode,
            isLoading = isInviteLoading,
            isGroupAdmin = isGroupAdmin,
            onResetInvite = {
                isInviteLoading = true
                onEnsureGroupInviteCode(true) { code ->
                    activeInviteCode = code
                    isInviteLoading = false
                }
            },
            onNotify = onNotify,
            onDismiss = { showInviteQrSheet = false }
        )
    }

    if (showTransferDialog && chat.isGroup && isGroupOwner) {
        TransferOwnershipDialog(
            chat = chat,
            currentUserId = currentUserId,
            usersMap = usersMap,
            onConfirm = { newOwnerUid ->
                showTransferDialog = false
                onTransferGroupOwnership(newOwnerUid)
            },
            onDismiss = { showTransferDialog = false }
        )
    }

    if (showLeaveDialog && chat.isGroup) {
        LeaveGroupDialog(
            chatTitle = roomTitle,
            isOwner = isGroupOwner,
            onConfirmLeave = {
                showLeaveDialog = false
                onLeaveGroup()
            },
            onOpenTransfer = { showTransferDialog = true },
            onDismiss = { showLeaveDialog = false }
        )
    }

    if (showAddMembersSheet) {
        val candidates = remember(allDiscoverableUsers, chat.memberUids) {
            allDiscoverableUsers.filter { it.userId != currentUserId && it.userId !in chat.memberUids }
        }
        val selected = remember { mutableStateListOf<PublicProfile>() }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAddMembersSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Add group members",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (candidates.isEmpty()) {
                    Text(
                        text = "Everyone available is already in this group.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(candidates, key = { it.userId }) { user ->
                            val isChecked = selected.any { it.userId == user.userId }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (isChecked) selected.removeAll { it.userId == user.userId }
                                        else selected.add(user)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = {
                                        if (it) {
                                            if (selected.none { p -> p.userId == user.userId }) selected.add(user)
                                        } else {
                                            selected.removeAll { p -> p.userId == user.userId }
                                        }
                                    }
                                )
                                UserAvatar(
                                    name = user.displayName,
                                    avatarData = user.avatarData,
                                    photoUrl = user.photoUrl,
                                    size = 38.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName.ifBlank { user.handle },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (user.handle.isNotBlank()) {
                                        Text(
                                            text = "@${user.handle}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = {
                            onAddGroupMembers(selected.toList())
                            showAddMembersSheet = false
                        },
                        enabled = selected.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(if (selected.isEmpty()) "Select members" else "Add ${selected.size} selected")
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickInfoActionTile(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accentColor.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.18f)),
        modifier = modifier
            .height(64.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accentColor
            )
        }
    }
}

@Composable
private fun SharedStatPill(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier
            .height(38.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InfoActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.12f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (isDestructive) tint else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun InfoToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accentColor.copy(alpha = 0.12f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
