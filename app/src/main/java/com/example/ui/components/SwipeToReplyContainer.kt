package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatMessage
import com.example.data.model.MessageType
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MESSAGE_GROUP_WINDOW_MS = 5 * 60 * 1000L

/**
 * Returns true when [current] should visually start a fresh bubble group (tail + wider spacing).
 * Breaks groups on sender change, system events, date/unread dividers, or >5 min time gap.
 */
fun shouldStartNewMessageGroup(
    prev: ChatMessage?,
    current: ChatMessage,
    showDatePill: Boolean,
    showUnreadPill: Boolean
): Boolean {
    if (prev == null) return true
    if (prev.messageType == MessageType.SYSTEM) return true
    if (prev.senderId != current.senderId) return true
    if (showDatePill || showUnreadPill) return true
    val prevTime = prev.createdAt?.toDate()?.time
    val currTime = current.createdAt?.toDate()?.time
    if (prevTime != null && currTime != null && (currTime - prevTime) > MESSAGE_GROUP_WINDOW_MS) {
        return true
    }
    return false
}

/**
 * Directional swipe-to-reply wrapper with rubber-band resistance, spring-back, and haptics.
 * - Incoming messages ([swipeLeftToReply] = false): swipe right to reply.
 * - Outgoing messages ([swipeLeftToReply] = true): swipe left to reply.
 */
@Composable
fun SwipeToReplyContainer(
    enabled: Boolean,
    swipeLeftToReply: Boolean = false,
    onReply: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (!enabled) {
        Box(modifier = modifier.fillMaxWidth()) {
            content()
        }
        return
    }

    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestOnReply by rememberUpdatedState(onReply)
    val latestSwipeLeft by rememberUpdatedState(swipeLeftToReply)

    val thresholdPx = remember(density) { with(density) { 56.dp.toPx() } }
    val maxDragPx = remember(density) { with(density) { 88.dp.toPx() } }
    val offsetX = remember { Animatable(0f) }
    val thresholdReached = remember { BooleanArray(1) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(enabled, swipeLeftToReply) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        val swipeLeft = latestSwipeLeft
                        val rawCurrent = offsetX.value
                        val factor = if (abs(rawCurrent) >= thresholdPx) 0.28f else 0.72f
                        val candidate = rawCurrent + dragAmount * factor
                        val next = if (swipeLeft) {
                            candidate.coerceIn(-maxDragPx, 0f)
                        } else {
                            candidate.coerceIn(0f, maxDragPx)
                        }

                        if (next != 0f || rawCurrent != 0f) {
                            change.consume()
                            scope.launch {
                                offsetX.snapTo(next)
                            }
                            val distance = abs(next)
                            if (distance >= thresholdPx && !thresholdReached[0]) {
                                thresholdReached[0] = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (distance < thresholdPx * 0.85f) {
                                thresholdReached[0] = false
                            }
                        }
                    },
                    onDragEnd = {
                        val shouldTrigger = abs(offsetX.value) >= thresholdPx
                        thresholdReached[0] = false
                        scope.launch {
                            offsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        }
                        if (shouldTrigger) {
                            latestOnReply()
                        }
                    },
                    onDragCancel = {
                        thresholdReached[0] = false
                        scope.launch {
                            offsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium)
                            )
                        }
                    }
                )
            }
    ) {
        val progress = (abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f)
        if (progress > 0.05f) {
            Surface(
                shape = CircleShape,
                color = if (progress >= 1f) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                tonalElevation = if (progress >= 1f) 4.dp else 2.dp,
                shadowElevation = if (progress >= 1f) 3.dp else 1.dp,
                modifier = Modifier
                    .align(if (swipeLeftToReply) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(
                        start = if (swipeLeftToReply) 0.dp else 6.dp,
                        end = if (swipeLeftToReply) 6.dp else 0.dp
                    )
                    .size(34.dp)
                    .alpha(progress)
                    .scale(if (progress >= 1f) 1.12f else 0.65f + (0.40f * progress))
                    .testTag("swipe_reply_indicator")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = "Reply to message",
                        tint = if (progress >= 1f) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
        ) {
            content()
        }
    }
}
