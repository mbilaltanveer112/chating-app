package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChatMessage
import com.example.ui.theme.ChatAccentGreen
import com.example.ui.theme.ChatIncomingWhite
import com.example.ui.theme.ChatInkDark
import com.example.ui.theme.ChatMutedMeta
import com.example.ui.theme.ChatMutedSecondary
import com.example.ui.theme.ChatReplyBarDark
import com.example.ui.theme.ChatReplyBgIncoming
import com.example.ui.theme.ChatReplyBgOutgoing
import com.example.ui.theme.ChatWallpaperBeige
import com.example.ui.theme.ChatWallpaperDoodle
import com.example.util.MediaUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val WHATSAPP_BUBBLE_TAIL_WIDTH: Dp = 7.dp

private val PHONE_NUMBER_REGEX = Regex("""(?<!\d)(?:\+?\d[\d\s\-]{8,14}\d|\d{10,15})(?!\d)""")

fun isPurePhoneNumberMessage(text: String): Boolean {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return false
    return PHONE_NUMBER_REGEX.matches(trimmed)
}

fun buildFormattedChatText(text: String): AnnotatedString {
    val matches = PHONE_NUMBER_REGEX.findAll(text).toList()
    return buildAnnotatedString {
        append(text)
        applyInlineMarkdownStyles(text)
        matches.forEach { match ->
            addStyle(
                style = SpanStyle(textDecoration = TextDecoration.Underline),
                start = match.range.first,
                end = match.range.last + 1
            )
        }
    }
}

fun chatDateKey(date: Date): String {
    val cal = Calendar.getInstance().apply { time = date }
    return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
}

fun formatChatDateDivider(date: Date, nowMillis: Long = System.currentTimeMillis()): String {
    val targetCal = Calendar.getInstance().apply { time = date }
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    if (targetCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
        targetCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
    ) {
        return "Today"
    }
    val yesterdayCal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, -1)
    }
    if (targetCal.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
        targetCal.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR)
    ) {
        return "Yesterday"
    }
    val fmt = SimpleDateFormat("MMMM d, yyyy", Locale.getDefault())
    return fmt.format(date)
}

/**
 * Custom classic chat bubble shape with an authentic top-corner pointed speech tail
 * for the first bubble in a consecutive sender run, and clean 12dp rounded corners otherwise.
 */
fun whatsAppBubbleShape(
    isFromMe: Boolean,
    hasTail: Boolean,
    density: Density
): Shape {
    if (!hasTail) {
        return RoundedCornerShape(12.dp)
    }
    val tailPx = with(density) { WHATSAPP_BUBBLE_TAIL_WIDTH.toPx() }
    val radiusPx = with(density) { 12.dp.toPx() }
    val tailCurveHeightPx = with(density) { 11.dp.toPx() }
    val tipRadiusPx = with(density) { 2.dp.toPx() }

    return GenericShape { size, _ ->
        val w = size.width
        val h = size.height
        val r = radiusPx.coerceAtMost(minOf((w - tailPx) / 2f, h / 2f)).coerceAtLeast(1f)
        val tailDrop = tailCurveHeightPx.coerceAtMost((h - r).coerceAtLeast(r))

        if (isFromMe) {
            val bodyRight = (w - tailPx).coerceAtLeast(r * 2f)
            // Start at top-left after corner radius
            moveTo(r, 0f)
            // Top edge all the way to the speech tail tip on top-right
            lineTo(w - tipRadiusPx, 0f)
            // Soft rounded point at tip
            quadraticTo(w, 0f, w - tipRadiusPx * 0.7f, tipRadiusPx * 1.4f)
            // Concave sweep down into the bubble's right body edge
            quadraticTo(bodyRight + tailPx * 0.15f, tailDrop * 0.65f, bodyRight, tailDrop)
            // Right vertical edge down to bottom-right corner
            lineTo(bodyRight, h - r)
            arcTo(
                rect = Rect(bodyRight - 2 * r, h - 2 * r, bodyRight, h),
                startAngleDegrees = 0f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
            // Bottom edge to bottom-left corner
            lineTo(r, h)
            arcTo(
                rect = Rect(0f, h - 2 * r, 2 * r, h),
                startAngleDegrees = 90f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
            // Left vertical edge up to top-left corner
            lineTo(0f, r)
            arcTo(
                rect = Rect(0f, 0f, 2 * r, 2 * r),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
            close()
        } else {
            val bodyLeft = tailPx.coerceAtMost((w - r * 2f).coerceAtLeast(0f))
            // Start at tip on top-left
            moveTo(tipRadiusPx, 0f)
            // Top edge to top-right corner
            lineTo(w - r, 0f)
            arcTo(
                rect = Rect(w - 2 * r, 0f, w, 2 * r),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
            // Right edge to bottom-right corner
            lineTo(w, h - r)
            arcTo(
                rect = Rect(w - 2 * r, h - 2 * r, w, h),
                startAngleDegrees = 0f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
            // Bottom edge to bottom-left corner
            lineTo(bodyLeft + r, h)
            arcTo(
                rect = Rect(bodyLeft, h - 2 * r, bodyLeft + 2 * r, h),
                startAngleDegrees = 90f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
            // Left body edge up to tail curve start
            lineTo(bodyLeft, tailDrop)
            // Concave sweep up to top-left tip
            quadraticTo(bodyLeft - tailPx * 0.15f, tailDrop * 0.65f, tipRadiusPx * 0.7f, tipRadiusPx * 1.4f)
            quadraticTo(0f, 0f, tipRadiusPx, 0f)
            close()
        }
    }
}

/**
 * Classic warm beige chat wallpaper (#EFEAE2) with subtle, organically staggered vector doodles.
 */
@Composable
fun WhatsAppDoodleWallpaper(
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(ChatWallpaperBeige)
    ) {
        val strokeColor = ChatWallpaperDoodle.copy(alpha = 0.72f)
        val stroke = Stroke(
            width = 1.1.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        val cellW = 54.dp.toPx()
        val cellH = 54.dp.toPx()
        val iconSize = 22.dp.toPx()

        val cols = (size.width / cellW).toInt() + 2
        val rows = (size.height / cellH).toInt() + 2

        val rotations = floatArrayOf(-16f, 12f, -8f, 18f, -14f, 10f, -20f, 14f, -6f, 16f, -12f, 8f)

        for (row in 0..rows) {
            val staggerX = if (row % 2 == 1) cellW * 0.48f else 0f
            for (col in 0..cols) {
                val seed = row * 17 + col * 31
                val doodleType = ((seed % 12) + 12) % 12
                val angle = rotations[((row * 7 + col * 5) % rotations.size + rotations.size) % rotations.size]
                val jitterX = (((seed * 13) % 11) - 5) * 1.1.dp.toPx()
                val jitterY = (((seed * 19) % 11) - 5) * 1.1.dp.toPx()

                val cx = col * cellW + staggerX + jitterX
                val cy = row * cellH + jitterY

                translate(left = cx, top = cy) {
                    rotate(degrees = angle, pivot = Offset(iconSize / 2f, iconSize / 2f)) {
                        drawWallpaperDoodle(
                            type = doodleType,
                            s = iconSize,
                            color = strokeColor,
                            stroke = stroke
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawWallpaperDoodle(
    type: Int,
    s: Float,
    color: Color,
    stroke: Stroke
) {
    val half = s / 2f
    when (type) {
        0 -> {
            // Speech bubble
            drawRoundRect(
                color = color,
                topLeft = Offset(s * 0.1f, s * 0.14f),
                size = Size(s * 0.8f, s * 0.56f),
                cornerRadius = CornerRadius(s * 0.18f, s * 0.18f),
                style = stroke
            )
            val tail = Path().apply {
                moveTo(s * 0.28f, s * 0.70f)
                lineTo(s * 0.18f, s * 0.88f)
                lineTo(s * 0.44f, s * 0.70f)
            }
            drawPath(tail, color = color, style = stroke)
        }
        1 -> {
            // Smiley face
            drawCircle(color = color, radius = s * 0.40f, center = Offset(half, half), style = stroke)
            drawCircle(color = color, radius = s * 0.045f, center = Offset(s * 0.37f, s * 0.42f))
            drawCircle(color = color, radius = s * 0.045f, center = Offset(s * 0.63f, s * 0.42f))
            drawArc(
                color = color,
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(s * 0.30f, s * 0.36f),
                size = Size(s * 0.40f, s * 0.34f),
                style = stroke
            )
        }
        2 -> {
            // Heart
            val heart = Path().apply {
                moveTo(half, s * 0.82f)
                cubicTo(s * 0.10f, s * 0.58f, s * 0.12f, s * 0.22f, s * 0.34f, s * 0.22f)
                cubicTo(s * 0.44f, s * 0.22f, half, s * 0.34f, half, s * 0.34f)
                cubicTo(half, s * 0.34f, s * 0.56f, s * 0.22f, s * 0.66f, s * 0.22f)
                cubicTo(s * 0.88f, s * 0.22f, s * 0.90f, s * 0.58f, half, s * 0.82f)
            }
            drawPath(heart, color = color, style = stroke)
        }
        3 -> {
            // 5-point Star
            val star = Path()
            val outerR = s * 0.42f
            val innerR = s * 0.18f
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) outerR else innerR
                val theta = (-90.0 + i * 36.0) * PI / 180.0
                val px = half + (r * cos(theta)).toFloat()
                val py = half + (r * sin(theta)).toFloat()
                if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
            }
            star.close()
            drawPath(star, color = color, style = stroke)
        }
        4 -> {
            // Envelope
            drawRoundRect(
                color = color,
                topLeft = Offset(s * 0.10f, s * 0.22f),
                size = Size(s * 0.80f, s * 0.56f),
                cornerRadius = CornerRadius(s * 0.08f, s * 0.08f),
                style = stroke
            )
            val flap = Path().apply {
                moveTo(s * 0.12f, s * 0.26f)
                lineTo(half, s * 0.54f)
                lineTo(s * 0.88f, s * 0.26f)
            }
            drawPath(flap, color = color, style = stroke)
        }
        5 -> {
            // Camera
            drawRoundRect(
                color = color,
                topLeft = Offset(s * 0.10f, s * 0.28f),
                size = Size(s * 0.80f, s * 0.52f),
                cornerRadius = CornerRadius(s * 0.10f, s * 0.10f),
                style = stroke
            )
            drawCircle(color = color, radius = s * 0.15f, center = Offset(half, s * 0.54f), style = stroke)
            drawLine(color = color, start = Offset(s * 0.34f, s * 0.28f), end = Offset(s * 0.40f, s * 0.18f), strokeWidth = stroke.width)
            drawLine(color = color, start = Offset(s * 0.40f, s * 0.18f), end = Offset(s * 0.60f, s * 0.18f), strokeWidth = stroke.width)
            drawLine(color = color, start = Offset(s * 0.60f, s * 0.18f), end = Offset(s * 0.66f, s * 0.28f), strokeWidth = stroke.width)
        }
        6 -> {
            // Coffee cup
            drawRoundRect(
                color = color,
                topLeft = Offset(s * 0.18f, s * 0.34f),
                size = Size(s * 0.48f, s * 0.46f),
                cornerRadius = CornerRadius(s * 0.08f, s * 0.08f),
                style = stroke
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(s * 0.56f, s * 0.42f),
                size = Size(s * 0.24f, s * 0.26f),
                style = stroke
            )
            drawLine(color = color, start = Offset(s * 0.32f, s * 0.16f), end = Offset(s * 0.32f, s * 0.26f), strokeWidth = stroke.width)
            drawLine(color = color, start = Offset(s * 0.48f, s * 0.14f), end = Offset(s * 0.48f, s * 0.25f), strokeWidth = stroke.width)
        }
        7 -> {
            // Clock
            drawCircle(color = color, radius = s * 0.38f, center = Offset(half, half), style = stroke)
            drawLine(color = color, start = Offset(half, half), end = Offset(half, s * 0.26f), strokeWidth = stroke.width)
            drawLine(color = color, start = Offset(half, half), end = Offset(s * 0.70f, s * 0.58f), strokeWidth = stroke.width)
        }
        8 -> {
            // Paper plane
            val plane = Path().apply {
                moveTo(s * 0.10f, s * 0.46f)
                lineTo(s * 0.88f, s * 0.16f)
                lineTo(s * 0.64f, s * 0.86f)
                lineTo(s * 0.44f, s * 0.58f)
                close()
            }
            drawPath(plane, color = color, style = stroke)
            drawLine(color = color, start = Offset(s * 0.44f, s * 0.58f), end = Offset(s * 0.86f, s * 0.18f), strokeWidth = stroke.width)
        }
        9 -> {
            // Music note
            drawCircle(color = color, radius = s * 0.12f, center = Offset(s * 0.30f, s * 0.74f), style = stroke)
            drawCircle(color = color, radius = s * 0.12f, center = Offset(s * 0.68f, s * 0.66f), style = stroke)
            val stems = Path().apply {
                moveTo(s * 0.42f, s * 0.74f)
                lineTo(s * 0.42f, s * 0.24f)
                lineTo(s * 0.80f, s * 0.16f)
                lineTo(s * 0.80f, s * 0.66f)
            }
            drawPath(stems, color = color, style = stroke)
        }
        10 -> {
            // Calendar / Grid card
            drawRoundRect(
                color = color,
                topLeft = Offset(s * 0.14f, s * 0.20f),
                size = Size(s * 0.72f, s * 0.66f),
                cornerRadius = CornerRadius(s * 0.08f, s * 0.08f),
                style = stroke
            )
            drawLine(color = color, start = Offset(s * 0.14f, s * 0.40f), end = Offset(s * 0.86f, s * 0.40f), strokeWidth = stroke.width)
            drawLine(color = color, start = Offset(s * 0.34f, s * 0.12f), end = Offset(s * 0.34f, s * 0.26f), strokeWidth = stroke.width)
            drawLine(color = color, start = Offset(s * 0.66f, s * 0.12f), end = Offset(s * 0.66f, s * 0.26f), strokeWidth = stroke.width)
            drawCircle(color = color, radius = s * 0.04f, center = Offset(s * 0.34f, s * 0.58f))
            drawCircle(color = color, radius = s * 0.04f, center = Offset(s * 0.50f, s * 0.58f))
            drawCircle(color = color, radius = s * 0.04f, center = Offset(s * 0.66f, s * 0.58f))
        }
        else -> {
            // Shopping bag / Storefront icon
            drawRoundRect(
                color = color,
                topLeft = Offset(s * 0.18f, s * 0.32f),
                size = Size(s * 0.64f, s * 0.54f),
                cornerRadius = CornerRadius(s * 0.08f, s * 0.08f),
                style = stroke
            )
            drawArc(
                color = color,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(s * 0.34f, s * 0.14f),
                size = Size(s * 0.32f, s * 0.34f),
                style = stroke
            )
        }
    }
}

@Composable
fun ChatDatePill(
    label: String,
    dateKey: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = ChatIncomingWhite,
            shadowElevation = 0.8.dp,
            modifier = Modifier.testTag("chat_date_pill_$dateKey")
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = ChatMutedSecondary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
fun UnreadMessagesPill(
    count: Int,
    modifier: Modifier = Modifier
) {
    if (count <= 0) return
    val label = if (count == 1) "1 unread message" else "$count unread messages"
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ChatIncomingWhite,
            shadowElevation = 0.8.dp,
            modifier = Modifier.testTag("unread_messages_banner")
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = ChatInkDark,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
fun WhatsAppQuotedReplyBox(
    senderName: String,
    previewText: String,
    isInsideOutgoingBubble: Boolean,
    useDefaultLightStyle: Boolean,
    accentBarColor: Color = ChatReplyBarDark,
    modifier: Modifier = Modifier
) {
    val containerColor = when {
        !useDefaultLightStyle -> Color.Black.copy(alpha = 0.08f)
        isInsideOutgoingBubble -> ChatReplyBgOutgoing
        else -> ChatReplyBgIncoming
    }
    val senderColor = if (useDefaultLightStyle) ChatInkDark else MaterialTheme.colorScheme.onSurface
    val bodyColor = if (useDefaultLightStyle) ChatMutedSecondary else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accentBarColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = senderName,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = senderColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp
                    ),
                    color = bodyColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun WhatsAppComposerBar(
    inputText: String,
    onInputTextChanged: (String) -> Unit,
    showEmojiBar: Boolean,
    onToggleEmojiBar: () -> Unit,
    activePickerTab: PickerTab = PickerTab.EMOJI,
    onToggleStickerBar: (() -> Unit)? = null,
    quickEmojis: List<String> = emptyList(),
    onEmojiSelected: (String) -> Unit = {},
    replyingTo: ChatMessage?,
    replySenderLabel: String,
    onCancelReply: () -> Unit,
    isPeerBlocked: Boolean,
    roomTitle: String,
    onUnblockPeer: () -> Unit,
    isRecording: Boolean,
    recordingDurationMs: Long,
    recordingWaveform: List<Int> = emptyList(),
    isRecordingPaused: Boolean = false,
    isPreviewReady: Boolean = false,
    isPreviewPlaying: Boolean = false,
    previewProgress: Float = 0f,
    onCancelRecording: () -> Unit,
    onPauseOrResumeRecording: (() -> Unit)? = null,
    onTogglePreviewRecording: (() -> Unit)? = null,
    onSeekPreview: ((Float) -> Unit)? = null,
    playbackSpeed: Float = 1f,
    onCycleSpeed: (() -> Unit)? = null,
    onSendRecording: () -> Unit,
    onOpenAttachSheet: () -> Unit,
    onOpenCamera: () -> Unit,
    onSendText: () -> Unit,
    onStartRecording: () -> Unit,
    actionButtonColor: Color,
    actionIconColor: Color,
    accentColor: Color = ChatAccentGreen,
    inputFocusRequester: FocusRequester? = null,
    onInputFocused: () -> Unit = {},
    showInlineQuickEmojiStrip: Boolean = false,
    applyImePadding: Boolean = true,
    viewOnceVoiceEnabled: Boolean = false,
    onToggleViewOnceVoice: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (applyImePadding) Modifier.navigationBarsPadding().imePadding() else Modifier)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Floating Reply Banner
        AnimatedVisibility(visible = replyingTo != null) {
            val reply = replyingTo
            if (reply != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ChatIncomingWhite,
                    shadowElevation = 1.5.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        WhatsAppQuotedReplyBox(
                            senderName = replySenderLabel,
                            previewText = if (reply.viewOnce) {
                                reply.viewOncePreviewLabel()
                            } else {
                                reply.text.ifBlank { reply.decryptionError.ifBlank { reply.type } }
                            },
                            isInsideOutgoingBubble = false,
                            useDefaultLightStyle = true,
                            accentBarColor = ChatAccentGreen,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onCancelReply,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel reply",
                                tint = ChatMutedSecondary
                            )
                        }
                    }
                }
            }
        }

        // Optional legacy quick emoji strip (disabled when full Emoji/Sticker picker is active)
        AnimatedVisibility(visible = showInlineQuickEmojiStrip && showEmojiBar && quickEmojis.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = ChatIncomingWhite,
                shadowElevation = 1.5.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    quickEmojis.forEach { emoji ->
                        Text(
                            text = emoji,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier
                                .clickable { onEmojiSelected(emoji) }
                                .padding(6.dp)
                        )
                    }
                }
            }
        }

        if (isPeerBlocked) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ChatIncomingWhite,
                shadowElevation = 1.5.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "You blocked $roomTitle",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = ChatInkDark,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onUnblockPeer,
                        modifier = Modifier.testTag("chat_unblock_button")
                    ) {
                        Text("Unblock", color = ChatInkDark)
                    }
                }
            }
        } else if (isRecording) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = ChatIncomingWhite,
                    border = if (viewOnceVoiceEnabled) {
                        androidx.compose.foundation.BorderStroke(1.2.dp, actionButtonColor.copy(alpha = 0.65f))
                    } else null,
                    shadowElevation = 1.5.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                ) {
                    var isScrubbingPreview by remember(isPreviewReady) { mutableStateOf(false) }
                    var scrubPreviewFrac by remember(isPreviewReady) {
                        mutableFloatStateOf(previewProgress.coerceIn(0f, 1f))
                    }
                    val shownPreviewProgress = (if (isScrubbingPreview) scrubPreviewFrac else previewProgress)
                        .coerceIn(0f, 1f)
                    val totalDurMs = recordingDurationMs.coerceAtLeast(0L)
                    val timerText = if (isPreviewReady && (isPreviewPlaying || isScrubbingPreview || shownPreviewProgress > 0.01f)) {
                        val elapsed = (totalDurMs * shownPreviewProgress).toLong().coerceIn(0L, totalDurMs)
                        "${MediaUtils.formatDuration(elapsed)} / ${MediaUtils.formatDuration(totalDurMs)}"
                    } else {
                        MediaUtils.formatDuration(totalDurMs)
                    }

                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = onCancelRecording,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("cancel_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Cancel voice recording",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        if (isPreviewReady && onTogglePreviewRecording != null) {
                            IconButton(
                                onClick = onTogglePreviewRecording,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("preview_voice_play_button")
                            ) {
                                AnimatedContent(
                                    targetState = isPreviewPlaying,
                                    transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(120)) },
                                    label = "composer_preview_play_icon"
                                ) { playing ->
                                    Icon(
                                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (playing) "Pause preview" else "Play voice preview",
                                        tint = actionButtonColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier.padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                RecordingLiveDot(
                                    color = if (isRecordingPaused) ChatMutedSecondary else MaterialTheme.colorScheme.error,
                                    isActive = !isRecordingPaused
                                )
                            }
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = if (isPreviewReady) 10.dp else 2.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            InteractiveAudioWaveform(
                                bars = recordingWaveform,
                                progress = if (isPreviewReady) shownPreviewProgress else 0f,
                                isPlaying = isPreviewReady && isPreviewPlaying,
                                isRecordingLive = !isPreviewReady,
                                activeColor = if (isPreviewReady) actionButtonColor else MaterialTheme.colorScheme.error,
                                trackColor = ChatMutedSecondary.copy(alpha = 0.28f),
                                barCount = 24,
                                waveformHeight = 24.dp,
                                onSeekPreview = if (isPreviewReady && onSeekPreview != null) {
                                    { frac ->
                                        isScrubbingPreview = true
                                        scrubPreviewFrac = frac
                                    }
                                } else null,
                                onSeekCommit = if (isPreviewReady && onSeekPreview != null) {
                                    { frac ->
                                        isScrubbingPreview = false
                                        scrubPreviewFrac = frac
                                        onSeekPreview(frac)
                                    }
                                } else null,
                                scrubbingTestTag = if (isPreviewReady) "composer_preview_waveform" else "composer_live_waveform"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = timerText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ChatInkDark,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (!isPreviewReady) {
                                        AnimatedAudioWaveIndicator(
                                            color = if (isRecordingPaused) {
                                                ChatMutedSecondary
                                            } else if (viewOnceVoiceEnabled) {
                                                actionButtonColor
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                            barCount = 4,
                                            barWidth = 2.dp,
                                            barSpacing = 1.6.dp,
                                            maxHeight = 11.dp,
                                            isActive = !isRecordingPaused,
                                            durationMillis = 760,
                                            accessibilityLabel = if (isRecordingPaused) "Recording paused" else "Recording audio wave",
                                            modifier = Modifier.testTag("composer_recording_wave_indicator")
                                        )
                                    }
                                    if (isPreviewReady && onCycleSpeed != null) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = actionButtonColor.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable(onClick = onCycleSpeed)
                                                .testTag("composer_voice_speed_button")
                                        ) {
                                            AnimatedContent(
                                                targetState = voiceSpeedLabel(playbackSpeed),
                                                transitionSpec = { fadeIn(tween(110)) togetherWith fadeOut(tween(90)) },
                                                label = "composer_speed_transition"
                                            ) { label ->
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = actionButtonColor,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = when {
                                            isPreviewReady && isScrubbingPreview -> if (viewOnceVoiceEnabled) "View Once • Scrubbing" else "Scrubbing"
                                            isPreviewReady && isPreviewPlaying -> if (viewOnceVoiceEnabled) "View Once • Playing" else "Playing"
                                            isPreviewReady -> if (viewOnceVoiceEnabled) "View Once • Ready" else "Tap bar to scrub"
                                            isRecordingPaused -> if (viewOnceVoiceEnabled) "View Once • Paused" else "Paused"
                                            else -> if (viewOnceVoiceEnabled) "View Once • Recording..." else "Recording..."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (viewOnceVoiceEnabled) actionButtonColor else ChatMutedSecondary,
                                        fontWeight = if (viewOnceVoiceEnabled) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (onPauseOrResumeRecording != null && !isPreviewReady) {
                            IconButton(
                                onClick = onPauseOrResumeRecording,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("pause_resume_voice_button")
                            ) {
                                Icon(
                                    imageVector = if (isRecordingPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (isRecordingPaused) "Preview voice note" else "Pause recording",
                                    tint = ChatInkDark,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        if (onToggleViewOnceVoice != null) {
                            ViewOnceToggleButton(
                                enabled = viewOnceVoiceEnabled,
                                accentColor = actionButtonColor,
                                inactiveTint = ChatMutedSecondary,
                                onToggle = onToggleViewOnceVoice,
                                testTag = "voice_view_once_toggle"
                            )
                        }
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = actionButtonColor,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .clickable(onClick = onSendRecording)
                        .testTag("send_voice_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = if (viewOnceVoiceEnabled) "Send View Once voice note" else "Send voice note",
                            tint = actionIconColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // White rounded message pill
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = ChatIncomingWhite,
                    shadowElevation = 1.5.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val emojiActive = showEmojiBar && activePickerTab == PickerTab.EMOJI
                        val stickerActive = showEmojiBar && activePickerTab == PickerTab.STICKERS
                        IconButton(
                            onClick = onToggleEmojiBar,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .testTag("emoji_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (emojiActive) {
                                    Icons.Rounded.Keyboard
                                } else {
                                    Icons.Outlined.SentimentSatisfied
                                },
                                contentDescription = if (emojiActive) "Show keyboard" else "Open emoji picker",
                                tint = if (emojiActive) accentColor else ChatMutedSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        if (onToggleStickerBar != null) {
                            IconButton(
                                onClick = onToggleStickerBar,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(38.dp)
                                    .testTag("sticker_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (stickerActive) {
                                        Icons.Rounded.Keyboard
                                    } else {
                                        Icons.AutoMirrored.Rounded.StickyNote2
                                    },
                                    contentDescription = if (stickerActive) "Show keyboard" else "Open sticker panel",
                                    tint = if (stickerActive) accentColor else ChatMutedSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (inputText.isEmpty()) {
                                Text(
                                    text = "Message",
                                    style = TextStyle(
                                        fontSize = 16.sp,
                                        color = ChatMutedMeta
                                    ),
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = inputText,
                                onValueChange = onInputTextChanged,
                                textStyle = TextStyle(
                                    fontSize = 16.sp,
                                    color = ChatInkDark,
                                    lineHeight = 22.sp
                                ),
                                cursorBrush = SolidColor(accentColor),
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (inputFocusRequester != null) {
                                            Modifier.focusRequester(inputFocusRequester)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .onFocusChanged { state ->
                                        if (state.isFocused) onInputFocused()
                                    }
                                    .testTag("message_input")
                            )
                        }

                        IconButton(
                            onClick = onOpenAttachSheet,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .testTag("attach_media_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AttachFile,
                                contentDescription = "Attach media or AI image",
                                tint = ChatMutedSecondary,
                                modifier = Modifier
                                    .size(23.dp)
                                    .rotate(180f)
                            )
                        }

                        AnimatedVisibility(
                            visible = inputText.isBlank(),
                            enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(tween(150)),
                            exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut(tween(120))
                        ) {
                            IconButton(
                                onClick = onOpenCamera,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .testTag("composer_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoCamera,
                                    contentDescription = "Take photo",
                                    tint = ChatMutedSecondary,
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                        }
                    }
                }

                // Circular Send / Mic button with smooth scale/fade transition
                AnimatedContent(
                    targetState = inputText.isNotBlank(),
                    transitionSpec = {
                        (scaleIn(initialScale = 0.78f, animationSpec = tween(150)) + fadeIn(tween(130))) togetherWith
                            (scaleOut(targetScale = 0.78f, animationSpec = tween(110)) + fadeOut(tween(100)))
                    },
                    label = "composer_action_toggle"
                ) { hasText ->
                    if (hasText) {
                        Surface(
                            shape = CircleShape,
                            color = actionButtonColor,
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .clickable(onClick = onSendText)
                                .testTag("send_message_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send message",
                                    tint = actionIconColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = actionButtonColor,
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .clickable(onClick = onStartRecording)
                                .testTag("record_voice_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = "Record voice note",
                                    tint = actionIconColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
