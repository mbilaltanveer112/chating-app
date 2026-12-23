package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.ChatMessage
import com.example.data.model.MessageType
import com.example.util.MediaUtils
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Shared Media, Docs, Links, and Starred Messages bottom sheet for any conversation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedMediaGallerySheet(
    chatTitle: String,
    messages: List<ChatMessage>,
    starredMessageIds: Set<String>,
    accentColor: Color,
    onJumpToMessage: (ChatMessage) -> Unit,
    onOpenImage: (ChatMessage) -> Unit,
    onToggleStar: (ChatMessage) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    val dateFormat = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

    val mediaMessages = remember(messages) {
        messages.filter {
            !it.deleted && !it.viewOnce && it.decryptionError.isBlank() && !it.isStickerMessage &&
                (it.messageType == MessageType.IMAGE ||
                    it.messageType == MessageType.AI_IMAGE ||
                    it.messageType == MessageType.VIDEO) &&
                (it.mediaUrl.isNotBlank() || it.mediaData.isNotBlank())
        }.reversed()
    }
    val docMessages = remember(messages) {
        messages.filter {
            !it.deleted && it.decryptionError.isBlank() && it.messageType == MessageType.DOCUMENT
        }.reversed()
    }
    val extractedLinks = remember(messages) {
        messages.filter { !it.deleted && !it.viewOnce && it.decryptionError.isBlank() }
            .reversed()
            .flatMap { msg ->
                LinkExtractor.extractAllUrls(msg.text).map { link -> msg to link }
            }
    }
    val starredMessages = remember(messages, starredMessageIds) {
        messages.filter { !it.deleted && !it.viewOnce && starredMessageIds.contains(it.id) }.reversed()
    }

    val tabs = listOf(
        "Media (${mediaMessages.size})",
        "Docs (${docMessages.size})",
        "Links (${extractedLinks.size})",
        "Starred (${starredMessages.size})"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("shared_media_gallery_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Media, docs & links",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = chatTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close gallery")
                }
            }

            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = accentColor,
                modifier = Modifier.fillMaxWidth()
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("gallery_tab_$idx")
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        if (mediaMessages.isEmpty()) {
                            GalleryEmptyState(Icons.Rounded.Image, "No photos or videos shared yet")
                        } else {
                            val context = LocalContext.current
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(mediaMessages, key = { it.id }) { msg ->
                                    Box(
                                        modifier = Modifier
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable {
                                                if (msg.messageType == MessageType.VIDEO) {
                                                    onJumpToMessage(msg)
                                                    onDismiss()
                                                } else {
                                                    onOpenImage(msg)
                                                }
                                            }
                                    ) {
                                        if (msg.mediaUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(msg.mediaUrl)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = "Shared media",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            val bmp = remember(msg.mediaData) {
                                                MediaUtils.decodeBase64ToBitmap(msg.mediaData)
                                            }
                                            if (bmp != null) {
                                                Image(
                                                    bitmap = bmp.asImageBitmap(),
                                                    contentDescription = "Shared media",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }
                                        if (msg.messageType == MessageType.VIDEO) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayCircle,
                                                contentDescription = "Video",
                                                tint = Color.White,
                                                modifier = Modifier
                                                    .align(Alignment.Center)
                                                    .size(30.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        if (docMessages.isEmpty()) {
                            GalleryEmptyState(Icons.Rounded.Description, "No documents shared yet")
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(docMessages, key = { it.id }) { msg ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onJumpToMessage(msg)
                                                onDismiss()
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .background(accentColor.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Description,
                                                    contentDescription = null,
                                                    tint = accentColor
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = msg.mediaFileName.ifBlank { "Document" },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val dateStr = msg.createdAt?.toDate()?.let { dateFormat.format(it) }.orEmpty()
                                                val sizeKb = if (msg.mediaSizeBytes > 0L) "${msg.mediaSizeBytes / 1024} KB • " else ""
                                                Text(
                                                    text = "$sizeKb$dateStr",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        if (extractedLinks.isEmpty()) {
                            GalleryEmptyState(Icons.Rounded.Link, "No links shared yet")
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(extractedLinks, key = { (msg, link) -> "${msg.id}_${link.url}" }) { (_, link) ->
                                    LinkPreviewCard(
                                        link = link,
                                        isInsideOutgoingBubble = false,
                                        accentColor = accentColor
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        if (starredMessages.isEmpty()) {
                            GalleryEmptyState(Icons.Rounded.Star, "Long-press any message to star it")
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(starredMessages, key = { it.id }) { msg ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onJumpToMessage(msg)
                                                onDismiss()
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                val dateStr = msg.createdAt?.toDate()?.let { dateFormat.format(it) }.orEmpty()
                                                Text(
                                                    text = "${msg.senderName.ifBlank { "Message" }} • $dateStr",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = accentColor
                                                )
                                                Text(
                                                    text = msg.text.replace("\u2063", "").ifBlank { msg.type.replaceFirstChar { it.uppercase() } },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(onClick = { onToggleStar(msg) }) {
                                                Icon(
                                                    Icons.Rounded.Star,
                                                    contentDescription = "Remove star",
                                                    tint = Color(0xFFF59E0B),
                                                    modifier = Modifier.size(20.dp)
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
}

@Composable
private fun GalleryEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(40.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp)
        )
    }
}
