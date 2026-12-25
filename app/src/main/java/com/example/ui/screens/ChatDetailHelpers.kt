package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import com.example.data.model.ChatMessage
import com.example.data.model.MessageType
import com.example.ui.components.PinnedMessageBanner
import java.text.BreakIterator

/** Deletes the last visible grapheme cluster (handles multi-codepoint emojis & ZWJ sequences). */
internal fun deleteLastGraphemeCluster(text: String): String {
    if (text.isEmpty()) return text
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(text)
    val end = iterator.last()
    val start = iterator.previous()
    return if (start != BreakIterator.DONE && end != BreakIterator.DONE && start >= 0) {
        text.substring(0, start)
    } else {
        text.dropLast(1)
    }
}

internal fun formatPinnedPreviewText(pinnedMsg: ChatMessage): String =
    pinnedMsg.displayText.ifBlank {
        when (pinnedMsg.messageType) {
            MessageType.IMAGE, MessageType.AI_IMAGE -> if (pinnedMsg.isStickerMessage) "Sticker" else "Photo"
            MessageType.VIDEO -> "Video"
            MessageType.VOICE -> "Voice note"
            MessageType.DOCUMENT -> pinnedMsg.mediaFileName.ifBlank { "Document" }
            else -> "Pinned message"
        }
    }

/**
 * Animated slide-down wrapper for the sticky in-chat pinned message banner.
 */
@Composable
internal fun ChatDetailPinnedBanner(
    visible: Boolean,
    pinnedMessage: ChatMessage?,
    currentUserId: String,
    fallbackSenderName: String,
    accentColor: Color,
    onJumpToMessage: (String) -> Unit,
    onUnpin: () -> Unit
) {
    AnimatedVisibility(
        visible = visible && pinnedMessage != null,
        enter = expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
        ) + slideInVertically(
            initialOffsetY = { -it / 2 },
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(durationMillis = 160)),
        exit = shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
        ) + slideOutVertically(
            targetOffsetY = { -it / 2 },
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(durationMillis = 120))
    ) {
        pinnedMessage?.let { pinnedMsg ->
            val senderLabel = when {
                pinnedMsg.senderId == currentUserId -> "You"
                pinnedMsg.senderName.isNotBlank() -> pinnedMsg.senderName
                else -> fallbackSenderName
            }
            PinnedMessageBanner(
                message = pinnedMsg,
                previewText = formatPinnedPreviewText(pinnedMsg),
                senderLabel = senderLabel,
                accentColor = accentColor,
                onJumpToMessage = { onJumpToMessage(pinnedMsg.id) },
                onUnpin = onUnpin
            )
        }
    }
}
