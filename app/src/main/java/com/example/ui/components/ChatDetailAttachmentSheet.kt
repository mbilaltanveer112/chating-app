package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TextFormat
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * Extracted Share/Create bottom sheet for ChatDetailScreen to keep the main chat screen modular.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailAttachmentSheet(
    isGroup: Boolean,
    onPickGallery: () -> Unit,
    onOpenCamera: () -> Unit,
    onPickVideo: () -> Unit,
    onPickDocument: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenQuickReply: () -> Unit,
    onOpenSchedule: () -> Unit,
    onToggleFormattingBar: () -> Unit,
    onOpenCreatePoll: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Share or Create",
                style = MaterialTheme.typography.titleLarge
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AttachmentTile(
                    icon = Icons.Rounded.PhotoLibrary,
                    label = "Gallery",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attach_gallery_photo_button"),
                    onClick = {
                        onDismiss()
                        onPickGallery()
                    }
                )
                AttachmentTile(
                    icon = Icons.Rounded.CameraAlt,
                    label = "Camera",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenCamera()
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AttachmentTile(
                    icon = Icons.Rounded.Videocam,
                    label = "Video",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onPickVideo()
                    }
                )
                AttachmentTile(
                    icon = Icons.Rounded.Description,
                    label = "Document",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onPickDocument()
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AttachmentTile(
                    icon = Icons.Rounded.LocationOn,
                    label = "Location",
                    highlight = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attach_location_pin_button"),
                    onClick = {
                        onDismiss()
                        onOpenLocation()
                    }
                )
                AttachmentTile(
                    icon = Icons.Rounded.FlashOn,
                    label = "Quick Reply",
                    highlight = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attach_quick_reply_button"),
                    onClick = {
                        onDismiss()
                        onOpenQuickReply()
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AttachmentTile(
                    icon = Icons.Rounded.Schedule,
                    label = "Schedule",
                    highlight = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attach_schedule_button"),
                    onClick = {
                        onDismiss()
                        onOpenSchedule()
                    }
                )
                AttachmentTile(
                    icon = Icons.Rounded.TextFormat,
                    label = "Format Text",
                    highlight = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attach_format_text_button"),
                    onClick = {
                        onDismiss()
                        onToggleFormattingBar()
                    }
                )
            }
            if (isGroup) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AttachmentTile(
                        icon = Icons.Rounded.Poll,
                        label = "Poll",
                        highlight = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("attach_poll_button"),
                        onClick = {
                            onDismiss()
                            onOpenCreatePoll()
                        }
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
