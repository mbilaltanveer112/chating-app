package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.local.STATUS_AUDIENCE_EVERYONE
import com.example.data.model.PublicProfile
import com.example.data.model.StatusType
import com.example.data.model.StatusUpdate
import com.example.data.model.formatStatusTimestamp
import com.example.ui.theme.StatusRingUnviewed
import com.example.ui.theme.StatusRingViewed
import com.example.util.MediaUtils

private val STATUS_QUICK_REACTIONS = listOf("❤️", "😂", "😮", "😢", "🔥", "👏")

internal fun parseStatusBgColor(hex: String): Color {
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }
        .getOrDefault(Color(0xFF075E54))
}

@Composable
fun SegmentedStatusRingAvatar(
    name: String,
    avatarData: String,
    photoUrl: String,
    segmentCount: Int,
    hasUnviewed: Boolean,
    ringSize: Dp = 58.dp,
    avatarSize: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val ringColor = if (hasUnviewed) StatusRingUnviewed else StatusRingViewed
    val safeSegments = segmentCount.coerceIn(1, 12)

    Box(
        modifier = modifier.size(ringSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 2.4.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            if (safeSegments == 1) {
                drawArc(
                    color = ringColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            } else {
                val gapDegrees = 8f
                val sweep = (360f - gapDegrees * safeSegments) / safeSegments
                for (i in 0 until safeSegments) {
                    val start = -90f + i * (sweep + gapDegrees)
                    drawArc(
                        color = ringColor,
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
        }

        UserAvatar(
            name = name,
            avatarData = avatarData,
            photoUrl = photoUrl,
            isOnline = false,
            isGroup = false,
            size = avatarSize
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddStatusBottomSheet(
    pendingPhotoBitmap: Bitmap?,
    isPosting: Boolean,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onPostText: (text: String, bgHex: String) -> Unit,
    onPostPhoto: (bitmap: Bitmap, caption: String) -> Unit,
    onDismiss: () -> Unit,
    audienceLabel: String? = null,
    onOpenPrivacy: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var statusText by remember { mutableStateOf("") }
    var selectedGradient by remember { mutableStateOf(StatusStyleCodec.GRADIENTS.first()) }
    var selectedFont by remember { mutableStateOf(StatusFontStyle.BOLD) }

    ModalBottomSheet(
        onDismissRequest = { if (!isPosting) onDismiss() },
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("add_status_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (pendingPhotoBitmap != null) "Photo Status" else "Add Status",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = onPickPhoto,
                    enabled = !isPosting,
                    modifier = Modifier.testTag("status_pick_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoCamera,
                        contentDescription = "Choose photo",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (pendingPhotoBitmap != null) "Change" else "Photo")
                }
            }

            if (!audienceLabel.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    onClick = { onOpenPrivacy?.invoke() },
                    enabled = !isPosting && onOpenPrivacy != null,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("add_status_audience_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Visible to: $audienceLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (pendingPhotoBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                ) {
                    Image(
                        bitmap = pendingPhotoBitmap.asImageBitmap(),
                        contentDescription = "Selected status photo preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    IconButton(
                        onClick = onClearPhoto,
                        enabled = !isPosting,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove selected photo",
                            tint = Color.White
                        )
                    }
                }

                OutlinedTextField(
                    value = statusText,
                    onValueChange = { if (it.length <= 200) statusText = it },
                    label = { Text("Add a caption (optional)") },
                    singleLine = false,
                    maxLines = 3,
                    enabled = !isPosting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("status_caption_input")
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(selectedGradient.brush())
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = statusText.ifBlank { "Share a quick update with your contacts..." },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 21.sp,
                            fontFamily = selectedFont.family,
                            fontWeight = selectedFont.weight,
                            lineHeight = 28.sp
                        ),
                        color = if (statusText.isBlank()) Color.White.copy(alpha = 0.72f) else Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Multi-stop gradient swatches
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(StatusStyleCodec.GRADIENTS, key = { it.code }) { grad ->
                        val isSelected = grad.code == selectedGradient.code
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(grad.brush())
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.35f),
                                    shape = CircleShape
                                )
                                .clickable { selectedGradient = grad }
                                .testTag("status_gradient_${grad.code}")
                        )
                    }
                }

                // Font style pills
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(StatusFontStyle.entries, key = { it.code }) { fontStyle ->
                        FilterChip(
                            selected = selectedFont == fontStyle,
                            onClick = { selectedFont = fontStyle },
                            label = {
                                Text(
                                    text = fontStyle.label,
                                    fontFamily = fontStyle.family,
                                    fontWeight = fontStyle.weight
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("status_font_${fontStyle.code}")
                        )
                    }
                }

                OutlinedTextField(
                    value = statusText,
                    onValueChange = { if (it.length <= 300) statusText = it },
                    label = { Text("Type a status") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null
                        )
                    },
                    singleLine = false,
                    maxLines = 4,
                    enabled = !isPosting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("status_text_input")
                )
            }

            Button(
                onClick = {
                    if (pendingPhotoBitmap != null) {
                        onPostPhoto(pendingPhotoBitmap, statusText)
                    } else {
                        val encodedStyle = StatusStyleCodec.encode(selectedGradient.code, selectedFont)
                        onPostText(statusText, encodedStyle)
                    }
                },
                enabled = !isPosting && (pendingPhotoBitmap != null || statusText.isNotBlank()),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StatusRingUnviewed,
                    contentColor = Color.Black
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("post_status_button")
            ) {
                if (isPosting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Color.Black
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Post Status",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun StatusStoryViewerDialog(
    ownerName: String,
    ownerAvatarData: String,
    ownerPhotoUrl: String,
    statuses: List<StatusUpdate>,
    initialIndex: Int,
    isOwnStatus: Boolean,
    onMarkViewed: (StatusUpdate) -> Unit,
    onDeleteStatus: (StatusUpdate) -> Unit,
    onReplyToStatus: ((StatusUpdate, String) -> Unit)? = null,
    onReactToStatus: ((StatusUpdate, String) -> Unit)? = null,
    currentUserId: String = "",
    usersMap: Map<String, PublicProfile> = emptyMap(),
    statusAudienceMode: String = STATUS_AUDIENCE_EVERYONE,
    statusHiddenUserIds: Set<String> = emptySet(),
    onSaveStatusPrivacy: ((String, Set<String>) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    if (statuses.isEmpty()) {
        onDismiss()
        return
    }
    var currentIndex by remember(statuses) {
        mutableIntStateOf(initialIndex.coerceIn(0, statuses.lastIndex))
    }
    val currentStatus = statuses.getOrNull(currentIndex) ?: run {
        onDismiss()
        return
    }

    var progressFraction by remember(currentStatus.id) { mutableFloatStateOf(0f) }
    var isHoldingToPause by remember { mutableStateOf(false) }
    var replyText by remember(currentStatus.id) { mutableStateOf("") }
    var showViewersSheet by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }
    val audienceMode = remember(statusAudienceMode) {
        StatusAudienceMode.fromKey(statusAudienceMode)
    }
    val audienceSubtitle = remember(audienceMode, statusHiddenUserIds) {
        if (audienceMode == StatusAudienceMode.EXCEPT_SELECTED && statusHiddenUserIds.isNotEmpty()) {
            "${statusHiddenUserIds.size} excluded"
        } else {
            audienceMode.label
        }
    }
    val viewerCount = remember(currentStatus, currentUserId) {
        computeUniqueStatusViewerUids(listOf(currentStatus), currentUserId).size
    }
    val isPaused = isHoldingToPause || replyText.isNotEmpty() || showViewersSheet || showPrivacySheet
    val storyDurationMs = 5500f

    LaunchedEffect(currentStatus.id) {
        progressFraction = 0f
        if (!isOwnStatus) {
            onMarkViewed(currentStatus)
        }
    }

    // Smooth frame-based timer that cleanly pauses on hold or while composing a DM reply
    LaunchedEffect(currentStatus.id, isPaused) {
        if (isPaused) return@LaunchedEffect
        var lastNanos = 0L
        while (progressFraction < 1f) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val deltaMs = (now - lastNanos) / 1_000_000f
                    progressFraction = (progressFraction + deltaMs / storyDurationMs).coerceAtMost(1f)
                }
                lastNanos = now
            }
        }
        if (currentIndex < statuses.lastIndex) {
            currentIndex += 1
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val (textBrush, textFont) = remember(currentStatus.backgroundColorHex) {
            StatusStyleCodec.decode(currentStatus.backgroundColorHex)
        }
        val decodedPhoto = remember(currentStatus.mediaData) {
            if (currentStatus.mediaData.isNotBlank()) MediaUtils.decodeBase64ToBitmap(currentStatus.mediaData) else null
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (currentStatus.statusType == StatusType.TEXT) {
                        Modifier.background(textBrush)
                    } else {
                        Modifier.background(Color.Black)
                    }
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .pointerInput(currentIndex, statuses.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downTime = System.currentTimeMillis()
                        isHoldingToPause = true
                        val up = waitForUpOrCancellation()
                        isHoldingToPause = false
                        val heldMs = System.currentTimeMillis() - downTime
                        // Treat short taps (< 220ms) as prev/next navigation; longer holds simply resume
                        if (up != null && heldMs < 220L) {
                            if (down.position.x < size.width * 0.35f) {
                                if (currentIndex > 0) currentIndex -= 1
                            } else {
                                if (currentIndex < statuses.lastIndex) {
                                    currentIndex += 1
                                } else {
                                    onDismiss()
                                }
                            }
                        }
                    }
                }
                .testTag("status_viewer_dialog")
        ) {
            // Story body
            if (currentStatus.statusType == StatusType.IMAGE) {
                when {
                    decodedPhoto != null -> {
                        Image(
                            bitmap = decodedPhoto.asImageBitmap(),
                            contentDescription = currentStatus.text.ifBlank { "$ownerName status photo" },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    currentStatus.mediaUrl.isNotBlank() -> {
                        AsyncImage(
                            model = currentStatus.mediaUrl,
                            contentDescription = currentStatus.text.ifBlank { "$ownerName status photo" },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = currentStatus.text,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 27.sp,
                            fontFamily = textFont.family,
                            fontWeight = textFont.weight,
                            lineHeight = 36.sp
                        ),
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Top progress bars + header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.36f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    statuses.forEachIndexed { idx, _ ->
                        val fraction = when {
                            idx < currentIndex -> 1f
                            idx == currentIndex -> progressFraction
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.32f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction)
                                    .background(Color.White)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UserAvatar(
                        name = ownerName,
                        avatarData = ownerAvatarData,
                        photoUrl = ownerPhotoUrl,
                        isOnline = false,
                        size = 40.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isOwnStatus) "My Status" else ownerName,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isHoldingToPause) {
                                Icon(
                                    imageVector = Icons.Rounded.Pause,
                                    contentDescription = "Paused",
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Text(
                            text = when {
                                isHoldingToPause -> "Paused"
                                isOwnStatus -> "${formatStatusTimestamp(currentStatus.createdEpochMs)} • $audienceSubtitle"
                                else -> formatStatusTimestamp(currentStatus.createdEpochMs)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isOwnStatus) {
                        if (onSaveStatusPrivacy != null) {
                            IconButton(
                                onClick = { showPrivacySheet = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("status_viewer_privacy_button")
                            ) {
                                Icon(
                                    imageVector = audienceMode.icon,
                                    contentDescription = "Status privacy settings",
                                    tint = Color.White
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDeleteStatus(currentStatus) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("delete_status_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete status",
                                tint = Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_status_viewer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close status viewer",
                            tint = Color.White
                        )
                    }
                }
            }

            // Bottom caption / reactions / DM reply bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.52f))
                    .then(
                        if (isOwnStatus) {
                            Modifier.pointerInput(currentStatus.id) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    if (dragAmount < -18f) {
                                        showViewersSheet = true
                                    }
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (currentStatus.statusType == StatusType.IMAGE && currentStatus.text.isNotBlank()) {
                    Text(
                        text = currentStatus.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }

                if (isOwnStatus) {
                    Surface(
                        onClick = { showViewersSheet = true },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("status_viewer_views_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Open status viewers",
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(18.dp)
                            )
                            Icon(
                                imageVector = Icons.Outlined.Visibility,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (viewerCount == 1) "1 view" else "$viewerCount views",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                } else {
                    if (onReactToStatus != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            STATUS_QUICK_REACTIONS.forEach { emoji ->
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable {
                                            onReactToStatus(currentStatus, emoji)
                                            onDismiss()
                                        }
                                        .testTag("status_quick_react_$emoji")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(text = emoji, fontSize = 20.sp)
                                    }
                                }
                            }
                        }
                    }

                    if (onReplyToStatus != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = replyText,
                                onValueChange = { if (it.length <= 240) replyText = it },
                                placeholder = {
                                    Text(
                                        text = "Reply to $ownerName...",
                                        color = Color.White.copy(alpha = 0.65f)
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(24.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color.White.copy(alpha = 0.85f),
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.4f),
                                    cursorColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("status_reply_input")
                            )
                            IconButton(
                                onClick = {
                                    val clean = replyText.trim()
                                    if (clean.isNotEmpty()) {
                                        replyText = ""
                                        onReplyToStatus(currentStatus, clean)
                                        onDismiss()
                                    }
                                },
                                enabled = replyText.trim().isNotEmpty(),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (replyText.trim().isNotEmpty()) StatusRingUnviewed
                                        else Color.White.copy(alpha = 0.2f)
                                    )
                                    .testTag("status_reply_send_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send status reply",
                                    tint = if (replyText.trim().isNotEmpty()) Color.Black else Color.White.copy(alpha = 0.6f)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isOwnStatus && showViewersSheet) {
            StatusViewersSheet(
                myStatuses = listOf(currentStatus),
                currentUserId = currentUserId,
                usersMap = usersMap,
                audienceModeKey = statusAudienceMode,
                excludedCount = statusHiddenUserIds.size,
                isSingleStatus = true,
                onOpenPrivacy = onSaveStatusPrivacy?.let {
                    {
                        showViewersSheet = false
                        showPrivacySheet = true
                    }
                },
                onDismiss = { showViewersSheet = false }
            )
        }

        if (isOwnStatus && showPrivacySheet && onSaveStatusPrivacy != null) {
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
                }
            )
        }
    }
}

