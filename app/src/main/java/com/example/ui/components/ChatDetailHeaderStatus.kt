package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ChatAccentGreen
import com.example.ui.theme.OnlineGreen

@Composable
fun ChatDetailHeaderStatus(
    mode: ChatHeaderStatusMode,
    pendingVoiceViewOnce: Boolean,
    isGroup: Boolean,
    typingSummary: String,
    statusSubtitle: String,
    peerVisibleOnline: Boolean,
    isPeerBlocked: Boolean,
    isBlockedEitherWay: Boolean,
    effectiveAccent: Color,
    headerSecondary: Color
) {
    AnimatedContent(
        targetState = mode,
        transitionSpec = {
            fadeIn(animationSpec = tween(180)) togetherWith
                fadeOut(animationSpec = tween(140))
        },
        label = "chat_header_typing_status"
    ) { activeMode ->
        when (activeMode) {
            ChatHeaderStatusMode.RECORDING,
            ChatHeaderStatusMode.RECORDING_PAUSED -> {
                val activeNow = activeMode == ChatHeaderStatusMode.RECORDING
                val waveColor = if (activeNow) {
                    MaterialTheme.colorScheme.error
                } else {
                    headerSecondary
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("top_bar_recording_status")
                ) {
                    AnimatedAudioWaveIndicator(
                        color = waveColor,
                        barCount = 5,
                        barWidth = 2.dp,
                        barSpacing = 1.8.dp,
                        maxHeight = 12.dp,
                        isActive = activeNow,
                        durationMillis = 780,
                        accessibilityLabel = if (activeNow) "Recording voice note" else "Voice note paused"
                    )
                    Text(
                        text = when {
                            !activeNow && pendingVoiceViewOnce -> "View Once • Paused"
                            !activeNow -> "Voice note paused"
                            pendingVoiceViewOnce -> "Recording View Once..."
                            else -> "Recording voice note..."
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.5.sp),
                        color = waveColor,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            ChatHeaderStatusMode.TYPING -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.testTag("top_bar_typing_status")
                ) {
                    AnimatedAudioWaveIndicator(
                        color = effectiveAccent,
                        barCount = 4,
                        barWidth = 2.dp,
                        barSpacing = 1.8.dp,
                        maxHeight = 11.dp,
                        isActive = true,
                        durationMillis = 980,
                        accessibilityLabel = "Typing indicator wave"
                    )
                    Text(
                        text = if (isGroup) "$typingSummary..." else "is typing...",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.5.sp),
                        color = effectiveAccent,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            ChatHeaderStatusMode.PRESENCE -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.testTag("chat_header_presence_status")
                ) {
                    if (peerVisibleOnline && !isBlockedEitherWay && !isGroup) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(OnlineGreen)
                                .testTag("chat_header_online_dot")
                        )
                    }
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.5.sp),
                        fontWeight = if (peerVisibleOnline && !isBlockedEitherWay && !isGroup) {
                            FontWeight.Medium
                        } else {
                            FontWeight.Normal
                        },
                        color = when {
                            isPeerBlocked -> MaterialTheme.colorScheme.error
                            peerVisibleOnline && !isGroup -> ChatAccentGreen
                            else -> headerSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
