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
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.model.StatusType
import com.example.data.model.StatusUpdate
import com.example.data.model.formatStatusTimestamp
import com.example.ui.theme.StatusRingUnviewed
import com.example.ui.theme.StatusRingViewed
import com.example.util.MediaUtils

private val StatusColorSwatches = listOf(
    "#075E54" to Color(0xFF075E54),
    "#128C7E" to Color(0xFF128C7E),
    "#1E3A8A" to Color(0xFF1E3A8A),
    "#6D28D9" to Color(0xFF6D28D9),
    "#9D174D" to Color(0xFF9D174D),
    "#B45309" to Color(0xFFB45309)
)

internal fun parseStatusBgColor(hex: String): Color {
    return StatusColorSwatches.firstOrNull { it.first.equals(hex, ignoreCase = true) }?.second
        ?: runCatching { Color(android.graphics.Color.parseColor(hex)) }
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
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var statusText by remember { mutableStateOf("") }
    var selectedHex by remember { mutableStateOf(StatusColorSwatches.first().first) }
    val selectedColor = remember(selectedHex) { parseStatusBgColor(selectedHex) }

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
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
                            .size(40.dp)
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
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = selectedColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = statusText.ifBlank { "Share a quick update with your contacts..." },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (statusText.isBlank()) Color.White.copy(alpha = 0.65f) else Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusColorSwatches.forEach { (hex, color) ->
                        val isSelected = hex == selectedHex
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.3f),
                                    shape = CircleShape
                                )
                                .clickable { selectedHex = hex }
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
                        onPostText(statusText, selectedHex)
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
    val progress = remember(currentStatus.id) { Animatable(0f) }

    LaunchedEffect(currentStatus.id) {
        if (!isOwnStatus) {
            onMarkViewed(currentStatus)
        }
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 5000, easing = LinearEasing)
        )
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
        val bgColor = if (currentStatus.statusType == StatusType.TEXT) {
            parseStatusBgColor(currentStatus.backgroundColorHex)
        } else {
            Color.Black
        }
        val decodedPhoto = remember(currentStatus.mediaData) {
            if (currentStatus.mediaData.isNotBlank()) MediaUtils.decodeBase64ToBitmap(currentStatus.mediaData) else null
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .pointerInput(currentIndex, statuses.size) {
                    detectTapGestures { offset ->
                        if (offset.x < size.width * 0.35f) {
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
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 34.sp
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
                    .background(Color.Black.copy(alpha = 0.35f))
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
                            idx == currentIndex -> progress.value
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
                        Text(
                            text = if (isOwnStatus) "My Status" else ownerName,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatStatusTimestamp(currentStatus.createdEpochMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }

                    if (isOwnStatus) {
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

            // Bottom caption / viewer count bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Visibility,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                        val count = currentStatus.viewedByUids.size
                        Text(
                            text = if (count == 1) "1 view" else "$count views",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                    }
                }
            }
        }
    }
}
