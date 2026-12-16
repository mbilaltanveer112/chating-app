package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.model.ChatMessage
import com.example.data.model.EmojiStickerCatalog
import com.example.data.model.ReadReceiptStatus
import com.example.data.model.StickerItem
import com.example.ui.theme.ChatAccentGreen
import com.example.ui.theme.ChatInkDark
import com.example.ui.theme.ChatReadTickBlue
import com.example.util.MediaUtils
import java.io.File

/**
 * Renders any PulseChat sticker: bundled PNG drawable, animated WebP (API 28+ native decoder),
 * static local file / remote URL (PNG, WebP, JPG), or illustrated die-cut badge sticker.
 */
@Composable
fun StickerArtwork(
    sticker: StickerItem,
    modifier: Modifier = Modifier,
    contentDescription: String = sticker.label
) {
    val context = LocalContext.current
    val localFile = remember(sticker.localFilePath) {
        sticker.localFilePath?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
    }

    when {
        sticker.drawableRes != null -> {
            Image(
                painter = painterResource(id = sticker.drawableRes),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = modifier
            )
        }

        localFile != null && sticker.isAnimated && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
            AnimatedWebpImageView(
                file = localFile,
                contentDescription = contentDescription,
                modifier = modifier
            )
        }

        localFile != null -> {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(localFile)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                loading = {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    }
                },
                error = { StickerFallbackIcon(contentDescription = contentDescription) },
                modifier = modifier
            )
        }

        !sticker.remoteUrl.isNullOrBlank() -> {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(sticker.remoteUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                loading = {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    }
                },
                error = { StickerFallbackIcon(contentDescription = contentDescription) },
                modifier = modifier
            )
        }

        sticker.badgeEmoji.isNotBlank() -> {
            DieCutBadgeSticker(
                emoji = sticker.badgeEmoji,
                subtext = sticker.badgeSubtext.ifBlank { sticker.label.uppercase() },
                startColor = Color(sticker.accentStartHex),
                endColor = Color(sticker.accentEndHex),
                contentDescription = contentDescription,
                modifier = modifier
            )
        }

        else -> {
            Box(modifier = modifier, contentAlignment = Alignment.Center) {
                StickerFallbackIcon(contentDescription = contentDescription)
            }
        }
    }
}

@Composable
private fun DieCutBadgeSticker(
    emoji: String,
    subtext: String,
    startColor: Color,
    endColor: Color,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(3.dp, Color.White),
        shadowElevation = 3.dp,
        color = Color.Transparent,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(colors = listOf(startColor, endColor))
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = emoji,
                    fontSize = 30.sp,
                    textAlign = TextAlign.Center
                )
                if (subtext.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.24f)
                    ) {
                        Text(
                            text = subtext,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedWebpImageView(
    file: File,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                this.contentDescription = contentDescription
            }
        },
        update = { imageView ->
            imageView.contentDescription = contentDescription
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching {
                    val source = ImageDecoder.createSource(file)
                    val drawable = ImageDecoder.decodeDrawable(source)
                    imageView.setImageDrawable(drawable)
                    if (drawable is AnimatedImageDrawable) {
                        drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        drawable.start()
                    }
                }
            }
        },
        modifier = modifier
    )
}

@Composable
private fun StickerFallbackIcon(contentDescription: String) {
    Icon(
        imageVector = Icons.Rounded.SentimentSatisfiedAlt,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(36.dp)
    )
}

/**
 * WhatsApp-style floating sticker message displayed inside chat conversations.
 * Supports bundled stickers, custom uploaded PNG/WebP/animated WebP stickers,
 * upload progress overlay, quoted replies, delivery/read receipts, and E2EE lock badge.
 */
@Composable
fun StickerMessageBubble(
    msg: ChatMessage,
    isFromMe: Boolean,
    timeStr: String,
    receiptStatus: ReadReceiptStatus?,
    uploadProgress: Float?,
    isDarkTheme: Boolean,
    useClassicLightChat: Boolean,
    effectiveAccent: Color,
    isGroup: Boolean,
    displayReplySender: String,
    modifier: Modifier = Modifier,
    stickerSize: Dp = 148.dp
) {
    val context = LocalContext.current
    val builtInSticker = remember(msg.stickerKey) {
        EmojiStickerCatalog.findBuiltInStickerByKey(msg.stickerKey)
    }
    val thumbBitmap: Bitmap? = remember(msg.mediaData) {
        if (msg.mediaData.isNotBlank()) MediaUtils.decodeBase64ToBitmap(msg.mediaData) else null
    }
    val pillBg = if (isDarkTheme) {
        Color(0xCC1E262B)
    } else {
        Color(0xD9FFFFFF)
    }
    val pillContentColor = if (isDarkTheme) Color(0xFFE9EDEF) else ChatInkDark
    val readColor = if (useClassicLightChat) ChatReadTickBlue else effectiveAccent

    Column(
        horizontalAlignment = if (isFromMe) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .widthIn(max = 220.dp)
            .testTag("sticker_message_content_${msg.id}")
    ) {
        if (!isFromMe && isGroup && msg.senderName.isNotBlank()) {
            Surface(shape = RoundedCornerShape(10.dp), color = pillBg) {
                Text(
                    text = msg.senderName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = effectiveAccent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        if (msg.forwardedFrom.isNotBlank()) {
            Surface(shape = RoundedCornerShape(10.dp), color = pillBg) {
                Text(
                    text = "Forwarded from ${msg.forwardedFrom}",
                    style = MaterialTheme.typography.labelSmall,
                    fontStyle = FontStyle.Italic,
                    color = pillContentColor.copy(alpha = 0.78f),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        if (msg.replyToPreview.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = pillBg,
                shadowElevation = 0.5.dp
            ) {
                Box(modifier = Modifier.padding(6.dp)) {
                    WhatsAppQuotedReplyBox(
                        senderName = displayReplySender,
                        previewText = msg.replyToPreview,
                        isInsideOutgoingBubble = isFromMe,
                        useDefaultLightStyle = useClassicLightChat,
                        accentBarColor = ChatAccentGreen
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(stickerSize)
                .clip(RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            when {
                builtInSticker != null -> {
                    StickerArtwork(
                        sticker = builtInSticker,
                        contentDescription = builtInSticker.label,
                        modifier = Modifier
                            .fillMaxSize()
                            .shadow(0.dp)
                    )
                }

                msg.mediaUrl.isNotBlank() -> {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(msg.mediaUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = msg.text.ifBlank { "Sticker" },
                        contentScale = ContentScale.Fit,
                        loading = {
                            if (thumbBitmap != null) {
                                Image(
                                    bitmap = thumbBitmap.asImageBitmap(),
                                    contentDescription = msg.text.ifBlank { "Sticker loading" },
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                CircularProgressIndicator(
                                    color = effectiveAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        },
                        error = {
                            if (thumbBitmap != null) {
                                Image(
                                    bitmap = thumbBitmap.asImageBitmap(),
                                    contentDescription = msg.text.ifBlank { "Sticker" },
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                StickerFallbackIcon(contentDescription = "Sticker")
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                thumbBitmap != null -> {
                    Image(
                        bitmap = thumbBitmap.asImageBitmap(),
                        contentDescription = msg.text.ifBlank { "Sticker" },
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                else -> {
                    DieCutBadgeSticker(
                        emoji = "💝",
                        subtext = msg.text.ifBlank { "STICKER" }.take(12).uppercase(),
                        startColor = Color(0xFFFF7EB3),
                        endColor = Color(0xFFC9184A),
                        contentDescription = msg.text.ifBlank { "Sticker" },
                        modifier = Modifier.size(116.dp)
                    )
                }
            }

            if (uploadProgress != null && uploadProgress in 0f..0.999f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = { uploadProgress.coerceIn(0.05f, 1f) },
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        // Translucent WhatsApp-style timestamp + receipt pill
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = pillBg,
            shadowElevation = 0.6.dp
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                if (msg.isEncrypted) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Server-managed encrypted",
                        tint = pillContentColor.copy(alpha = 0.65f),
                        modifier = Modifier.size(10.dp)
                    )
                }
                if (msg.expiresAtEpochMs > 0L) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = "Disappearing message",
                        tint = pillContentColor.copy(alpha = 0.65f),
                        modifier = Modifier.size(10.dp)
                    )
                }
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = pillContentColor.copy(alpha = 0.8f)
                )
                if (isFromMe && receiptStatus != null) {
                    val tickIcon = when (receiptStatus) {
                        ReadReceiptStatus.SENDING -> Icons.Rounded.Schedule
                        ReadReceiptStatus.SENT -> Icons.Rounded.Done
                        ReadReceiptStatus.DELIVERED, ReadReceiptStatus.READ -> Icons.Rounded.DoneAll
                    }
                    val tickTint = if (receiptStatus == ReadReceiptStatus.READ) {
                        readColor
                    } else {
                        pillContentColor.copy(alpha = 0.72f)
                    }
                    Icon(
                        imageVector = tickIcon,
                        contentDescription = receiptStatus.name,
                        tint = tickTint,
                        modifier = Modifier
                            .size(13.dp)
                            .testTag("read_receipt_icon_${msg.id}")
                    )
                }
            }
        }
    }
}
