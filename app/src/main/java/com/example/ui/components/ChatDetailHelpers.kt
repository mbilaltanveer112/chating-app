package com.example.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChatMessage
import com.example.data.model.MessageType
import com.example.data.model.ReadReceiptStatus
import java.text.SimpleDateFormat
import java.util.Locale

data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

@Composable
fun AttachmentTile(
    icon: ImageVector,
    label: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (highlight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .height(86.dp)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ChatTimestampAndTicks(
    timeStr: String,
    isEncrypted: Boolean,
    hasExpiry: Boolean,
    isEdited: Boolean = false,
    isStarred: Boolean = false,
    hasReminder: Boolean = false,
    receiptStatus: ReadReceiptStatus?,
    messageId: String,
    metaColor: Color,
    readTickColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (hasReminder) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = "Reminder set",
                tint = Color(0xFFFFB300),
                modifier = Modifier.size(11.dp)
            )
        }
        if (isStarred) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = "Starred message",
                tint = Color(0xFFFFC107),
                modifier = Modifier.size(11.dp)
            )
        }
        if (isEncrypted) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "Encrypted",
                tint = metaColor,
                modifier = Modifier.size(11.dp)
            )
        }
        if (hasExpiry) {
            Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = "Disappearing message",
                tint = metaColor,
                modifier = Modifier.size(11.dp)
            )
        }
        if (isEdited) {
            Text(
                text = "Edited",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontStyle = FontStyle.Italic
                ),
                color = metaColor,
                maxLines = 1
            )
        }
        if (timeStr.isNotBlank()) {
            Text(
                text = timeStr,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 13.sp
                ),
                color = metaColor,
                maxLines = 1
            )
        }
        if (receiptStatus != null) {
            val (icon, desc, tint, iconSize) = when (receiptStatus) {
                ReadReceiptStatus.SENDING -> Quadruple(Icons.Rounded.Schedule, "Sending", metaColor, 13.dp)
                ReadReceiptStatus.SENT -> Quadruple(Icons.Rounded.Done, "Sent", metaColor, 15.dp)
                ReadReceiptStatus.DELIVERED -> Quadruple(Icons.Rounded.DoneAll, "Delivered", metaColor, 16.dp)
                ReadReceiptStatus.READ -> Quadruple(Icons.Rounded.DoneAll, "Read", readTickColor, 16.dp)
            }
            Icon(
                imageVector = icon,
                contentDescription = desc,
                tint = tint,
                modifier = Modifier
                    .size(iconSize)
                    .testTag("message_receipt_icon_$messageId")
            )
        }
    }
}

/**
 * Formats readable chat messages into a clean plain-text transcript and launches
 * the Android share sheet without requiring any broad storage permissions.
 */
object ChatExportHelper {
    fun shareTranscript(
        context: Context,
        roomTitle: String,
        messages: List<ChatMessage>,
        currentUserId: String,
        onResult: (String) -> Unit
    ) {
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val exportable = messages.filter { !it.deleted && it.decryptionError.isBlank() }
        if (exportable.isEmpty()) {
            onResult("No readable messages to export")
            return
        }
        val sb = StringBuilder()
        sb.appendLine("PulseChat Transcript — $roomTitle")
        sb.appendLine("Exported: ${formatter.format(System.currentTimeMillis())}")
        sb.appendLine("----------------------------------------")
        exportable.forEach { msg ->
            val stamp = msg.createdAt?.toDate()?.let { formatter.format(it) } ?: "--"
            val sender = if (msg.senderId == currentUserId) "You" else msg.senderName.ifBlank { "Member" }
            val body = if (msg.viewOnce) {
                when (msg.messageType) {
                    MessageType.VOICE -> "[Voice Message • View Once]"
                    MessageType.IMAGE, MessageType.AI_IMAGE -> "[Photo • View Once]"
                    else -> "[View Once]"
                }
            } else {
                when (msg.messageType) {
                    MessageType.IMAGE, MessageType.AI_IMAGE -> "[Photo] ${msg.displayText}".trim()
                    MessageType.VIDEO -> "[Video] ${msg.displayText}".trim()
                    MessageType.VOICE -> "[Voice note]"
                    MessageType.DOCUMENT -> "[Document: ${msg.mediaFileName.ifBlank { "file" }}]"
                    MessageType.CALL -> "[Call] ${msg.displayText}".trim()
                    MessageType.POLL -> "[Poll] ${msg.pollQuestion.ifBlank { msg.displayText }}".trim()
                    MessageType.SYSTEM -> msg.displayText
                    MessageType.TEXT -> msg.displayText
                }
            }
            if (body.isNotBlank()) {
                sb.appendLine("[$stamp] $sender: $body")
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "PulseChat Transcript — $roomTitle")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Export chat transcript"))
        }.onFailure {
            onResult("No share app available")
        }
    }
}
