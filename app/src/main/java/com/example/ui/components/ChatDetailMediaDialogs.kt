package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * Pre-send photo preview dialog with optional caption and View Once toggle.
 * Extracted from ChatDetailScreen to keep the main chat screen focused and modular.
 */
@Composable
fun PreSendPhotoPreviewDialog(
    bitmap: Bitmap,
    caption: String,
    viewOnceEnabled: Boolean,
    accentColor: Color,
    onCaptionChange: (String) -> Unit,
    onToggleViewOnce: () -> Unit,
    onConfirmSend: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Preview Photo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Photo preview before sending",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = caption,
                        onValueChange = onCaptionChange,
                        enabled = !viewOnceEnabled,
                        label = {
                            Text(
                                if (viewOnceEnabled) "View once hides caption"
                                else "Add a caption..."
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    ViewOnceToggleButton(
                        enabled = viewOnceEnabled,
                        accentColor = accentColor,
                        onToggle = onToggleViewOnce,
                        testTag = "single_photo_view_once_toggle"
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmSend,
                modifier = Modifier.testTag("send_photo_confirm_button")
            ) {
                Text(if (viewOnceEnabled) "Send View Once" else "Send Photo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
