package com.example.ui.components

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.WindowSecurityController
import com.example.data.model.ChatMessage
import com.example.data.model.MessageType
import com.example.security.AppLockController
import com.example.util.MediaUtils

/**
 * Circular "1" View Once badge rendered with a crisp half-solid / half-dashed ring
 * inspired by modern disappearing media indicators.
 */
@Composable
fun ViewOnceRingBadge(
    isFilled: Boolean,
    ringColor: Color,
    fillColor: Color = ringColor,
    textColor: Color = if (isFilled) Color.White else ringColor,
    size: Dp = 26.dp,
    isConsumed: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isFilled && !isConsumed) fillColor else Color.Transparent)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 1.9.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = androidx.compose.ui.geometry.Size(
                width = this.size.width - strokePx,
                height = this.size.height - strokePx
            )
            if (isConsumed) {
                drawArc(
                    color = ringColor.copy(alpha = 0.55f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(
                        width = strokePx * 0.9f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                )
            } else if (!isFilled) {
                // Solid left semicircle + dashed right semicircle
                drawArc(
                    color = ringColor,
                    startAngle = 95f,
                    sweepAngle = 170f,
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                drawArc(
                    color = ringColor,
                    startAngle = 285f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(
                        width = strokePx,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                    )
                )
            }
        }
        if (!isConsumed) {
            Text(
                text = "1",
                color = textColor,
                fontSize = (size.value * 0.48f).sp,
                fontWeight = FontWeight.Bold,
                lineHeight = (size.value * 0.52f).sp
            )
        }
    }
}

/**
 * Interactive circular "1" toggle control for photo previews and voice recording bars.
 * Reserves a minimum 48.dp touch target for accessibility.
 */
@Composable
fun ViewOnceToggleButton(
    enabled: Boolean,
    accentColor: Color,
    inactiveTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onToggle: () -> Unit,
    testTag: String = "view_once_toggle_button",
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (enabled) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "view_once_toggle_scale"
    )
    val ringColor by animateColorAsState(
        targetValue = if (enabled) accentColor else inactiveTint,
        animationSpec = tween(180),
        label = "view_once_ring_color"
    )
    val label = if (enabled) "View once enabled" else "Enable view once"

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Switch) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggle()
            }
            .semantics { contentDescription = label }
            .testTag(testTag)
    ) {
        ViewOnceRingBadge(
            isFilled = enabled,
            ringColor = ringColor,
            fillColor = accentColor,
            textColor = if (enabled) Color.White else inactiveTint,
            size = 28.dp,
            modifier = Modifier.scale(scale)
        )
    }
}

/**
 * Chat bubble content for View Once photo and voice messages.
 * Displays:
 * - "Photo • View Once" / "Voice Message • View Once" before consumption
 * - "Playing once..." while a View Once voice note is actively playing (no seek / no replay)
 * - "Opened" / "Listened" permanently after consumption
 */
@Composable
fun ViewOnceMessageBubble(
    message: ChatMessage,
    isFromMe: Boolean,
    isConsumedForViewer: Boolean,
    isLoading: Boolean,
    isPlayingVoice: Boolean,
    playingProgress: Float,
    accentColor: Color,
    textColor: Color,
    metaColor: Color,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isVoice = message.messageType == MessageType.VOICE
    val isVisuallyConsumed = isConsumedForViewer && !isPlayingVoice
    val isSenderFullyConsumed = isFromMe && message.isViewOnceConsumedByAllRecipients()
    val canTapToOpen = !isFromMe && !isConsumedForViewer && !isLoading && !isPlayingVoice
    val primaryLabel = when {
        isPlayingVoice -> "Playing once..."
        isFromMe -> message.viewOnceStatusLabelForSender()
        isConsumedForViewer -> message.viewOnceOpenedLabel()
        else -> message.viewOnceUnopenedLabel()
    }
    val secondaryLabel = when {
        isPlayingVoice -> {
            if (message.durationMs > 0L) {
                val elapsedMs = (message.durationMs * playingProgress.coerceIn(0f, 1f))
                    .toLong()
                    .coerceIn(0L, message.durationMs)
                "${MediaUtils.formatDuration(elapsedMs)} / ${MediaUtils.formatDuration(message.durationMs)} • Single play"
            } else {
                "Single play • Cannot pause, seek, or replay"
            }
        }
        isLoading -> "Opening securely..."
        isSenderFullyConsumed -> "No longer available"
        isFromMe -> if (isVoice) "Sent • Voice" else "Sent • Photo"
        isVisuallyConsumed -> if (isVoice) "Voice message expired" else "Photo expired"
        isVoice -> {
            val dur = if (message.durationMs > 0L) "${MediaUtils.formatDuration(message.durationMs)} • " else ""
            "${dur}Tap to listen once"
        }
        else -> "Tap to view once"
    }

    val badgeColor = when {
        isVisuallyConsumed || isSenderFullyConsumed -> metaColor
        else -> accentColor
    }
    val containerColor = when {
        isPlayingVoice -> accentColor.copy(alpha = 0.16f)
        isVisuallyConsumed -> Color.Transparent
        else -> accentColor.copy(alpha = if (isFromMe) 0.10f else 0.13f)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = canTapToOpen || isPlayingVoice || (!isFromMe && isConsumedForViewer)) {
                onOpen()
            }
            .semantics {
                contentDescription = "$primaryLabel. $secondaryLabel"
            }
            .testTag("view_once_bubble_${message.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(30.dp)
                ) {
                    when {
                        isLoading -> CircularProgressIndicator(
                            color = badgeColor,
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        isPlayingVoice -> RecordingLiveDot(
                            color = accentColor,
                            isActive = true
                        )
                        else -> ViewOnceRingBadge(
                            isFilled = !isVisuallyConsumed && !isFromMe,
                            ringColor = badgeColor,
                            fillColor = accentColor,
                            textColor = if (!isVisuallyConsumed && !isFromMe) Color.White else badgeColor,
                            size = 26.dp,
                            isConsumed = isVisuallyConsumed || isSenderFullyConsumed
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (!isVisuallyConsumed) {
                            Icon(
                                imageVector = if (isVoice) Icons.Rounded.Mic else Icons.Rounded.PhotoCamera,
                                contentDescription = null,
                                tint = if (isPlayingVoice) accentColor else textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = primaryLabel,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                            fontWeight = if (isVisuallyConsumed) FontWeight.Normal else FontWeight.SemiBold,
                            fontStyle = if (isVisuallyConsumed) FontStyle.Italic else FontStyle.Normal,
                            color = if (isVisuallyConsumed) metaColor else textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = secondaryLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPlayingVoice) accentColor else metaColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isVisuallyConsumed && !isPlayingVoice && !isLoading) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Protected View Once media",
                        tint = metaColor.copy(alpha = 0.8f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            if (isVoice && isPlayingVoice) {
                // Non-interactive progress bar — seeking is disabled for View Once voice notes.
                InteractiveAudioWaveform(
                    bars = message.waveform,
                    progress = playingProgress.coerceIn(0f, 1f),
                    isPlaying = true,
                    isRecordingLive = false,
                    activeColor = accentColor,
                    trackColor = metaColor.copy(alpha = 0.25f),
                    barCount = 24,
                    waveformHeight = 20.dp,
                    onSeekPreview = null,
                    onSeekCommit = null,
                    scrubbingTestTag = "view_once_voice_waveform_${message.id}"
                )
            }
        }
    }
}

/**
 * Full-screen secure viewer for a View Once photo.
 * - Enforces FLAG_SECURE both on the Dialog window and Activity window (restoring App Lock state on exit).
 * - Provides zero download, save, forward, or share affordances.
 * - Wipes the bitmap reference via [onDismiss] immediately when closed.
 */
@Composable
fun ViewOncePhotoViewerDialog(
    bitmap: Bitmap,
    senderName: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    DisposableEffect(activity) {
        WindowSecurityController.setFlagSecure(activity, true)
        onDispose {
            if (!AppLockController.isEnabled() && !AppLockController.isLocked.value) {
                WindowSecurityController.setFlagSecure(activity, false)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            securePolicy = SecureFlagPolicy.SecureOn
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("view_once_photo_viewer")
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "View Once photo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 72.dp)
            )

            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .align(Alignment.TopCenter),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ViewOnceRingBadge(
                        isFilled = true,
                        ringColor = Color.White,
                        fillColor = Color(0xFF00A884),
                        textColor = Color.White,
                        size = 26.dp
                    )
                    Column {
                        Text(
                            text = senderName.ifBlank { "View Once" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Text(
                            text = "Photo • Closes permanently",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("view_once_photo_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close View Once photo",
                        tint = Color.White
                    )
                }
            }

            // Bottom honest privacy notice (never claims external cameras are 100% blocked)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "Screen capture protection active on supported devices",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
            }
        }
    }
}
