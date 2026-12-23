package com.example.ui.components

import android.graphics.Bitmap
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Multi-photo review sheet allowing users to preview multiple gallery images,
 * remove unwanted picks, add more, attach an optional caption, and send them as a batch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiPhotoSendSheet(
    bitmaps: List<Bitmap>,
    caption: String,
    accentColor: Color,
    onAccentColor: Color,
    onCaptionChange: (String) -> Unit,
    onRemoveAt: (Int) -> Unit,
    onAddMore: () -> Unit,
    onSendAll: () -> Unit,
    onDismiss: () -> Unit,
    viewOnce: Boolean = false,
    onToggleViewOnce: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedIdx by remember { mutableIntStateOf(0) }

    LaunchedEffect(bitmaps.size) {
        if (bitmaps.isEmpty()) {
            onDismiss()
        } else if (selectedIdx >= bitmaps.size) {
            selectedIdx = bitmaps.lastIndex
        }
    }

    if (bitmaps.isEmpty()) return
    val activeBitmap = bitmaps[selectedIdx.coerceIn(0, bitmaps.lastIndex)]
    val countLabel = if (bitmaps.size == 1) "1 photo" else "${bitmaps.size} photos"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("multi_photo_send_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Send $countLabel",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Previewing ${selectedIdx + 1} of ${bitmaps.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("multi_photo_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close photo preview")
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
            ) {
                Image(
                    bitmap = activeBitmap.asImageBitmap(),
                    contentDescription = "Selected photo ${selectedIdx + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(bitmaps) { idx, bmp ->
                    val isSelected = idx == selectedIdx
                    Box(modifier = Modifier.size(64.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = if (isSelected) BorderStroke(2.5.dp, accentColor) else null,
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { selectedIdx = idx }
                                .testTag("multi_photo_thumb_$idx")
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Thumbnail ${idx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (bitmaps.size > 1) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.68f))
                                    .clickable { onRemoveAt(idx) }
                                    .testTag("multi_photo_remove_$idx")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove photo ${idx + 1}",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }

                if (bitmaps.size < 10) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .size(64.dp)
                                .clickable(onClick = onAddMore)
                                .testTag("multi_photo_add_more")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = "Add more photos",
                                    tint = accentColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = caption,
                    onValueChange = onCaptionChange,
                    enabled = !viewOnce,
                    placeholder = {
                        Text(
                            if (viewOnce) "View once photos hide captions"
                            else "Add a caption (applied to first photo)..."
                        )
                    },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("multi_photo_caption_input")
                )
                if (onToggleViewOnce != null) {
                    ViewOnceToggleButton(
                        enabled = viewOnce,
                        accentColor = accentColor,
                        onToggle = onToggleViewOnce,
                        testTag = "multi_photo_view_once_toggle"
                    )
                }
            }

            Button(
                onClick = onSendAll,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = onAccentColor
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("multi_photo_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (viewOnce) "Send $countLabel • View Once" else "Send $countLabel",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
