package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.model.ChatMessage
import com.example.security.EncryptedMediaLoader
import com.example.security.EncryptedMediaRequest
import com.example.util.MediaUtils

/**
 * Renders chat image / custom sticker media safely across all 4 states:
 * 1. Encrypted Storage media (`PCEM1` AES-256-GCM): decrypted strictly in RAM via [EncryptedMediaLoader]
 *    with disk caching disabled.
 * 2. Locked encrypted remote media (missing/wrong key): displays a locked placeholder and NEVER
 *    attempts to download unencrypted bytes.
 * 3. Legacy unencrypted remote URL: displays via default Coil with an optional subtle badge.
 * 4. Inline E2EE / local optimistic Base64 bitmap.
 */
@Composable
fun EncryptedChatMediaImage(
    msg: ChatMessage,
    contentDescription: String,
    contentScale: ContentScale,
    accentColor: Color,
    modifier: Modifier = Modifier,
    fallbackBitmap: Bitmap? = null,
    showLegacyBadge: Boolean = true,
    compactMode: Boolean = false,
    errorFallback: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val resolvedFallback = fallbackBitmap ?: remember(msg.mediaData) {
        MediaUtils.decodeBase64ToBitmap(msg.mediaData)
    }
    val encryptedRequest = remember(
        msg.id,
        msg.chatId,
        msg.senderId,
        msg.mediaUrl,
        msg.encryptedMediaDescriptor
    ) {
        EncryptedMediaRequest.fromMessage(msg)
    }

    Box(modifier = modifier) {
        when {
            msg.isLockedEncryptedRemoteMedia -> {
                LockedEncryptedMediaPlaceholder(
                    compactMode = compactMode,
                    modifier = Modifier.fillMaxSize()
                )
            }

            encryptedRequest != null -> {
                val encryptedLoader = remember(context) { EncryptedMediaLoader.getImageLoader(context) }
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(encryptedRequest)
                        .diskCachePolicy(CachePolicy.DISABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .crossfade(true)
                        .build(),
                    imageLoader = encryptedLoader,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    loading = {
                        if (resolvedFallback != null) {
                            Image(
                                bitmap = resolvedFallback.asImageBitmap(),
                                contentDescription = contentDescription,
                                contentScale = contentScale,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = accentColor,
                                    strokeWidth = if (compactMode) 2.dp else 2.5.dp,
                                    modifier = Modifier.size(if (compactMode) 20.dp else 28.dp)
                                )
                            }
                        }
                    },
                    error = {
                        when {
                            resolvedFallback != null -> {
                                Image(
                                    bitmap = resolvedFallback.asImageBitmap(),
                                    contentDescription = contentDescription,
                                    contentScale = contentScale,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            errorFallback != null -> errorFallback()
                            else -> LockedEncryptedMediaPlaceholder(
                                compactMode = compactMode,
                                label = "Unable to decrypt",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            msg.mediaUrl.isNotBlank() -> {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(msg.mediaUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    loading = {
                        if (resolvedFallback != null) {
                            Image(
                                bitmap = resolvedFallback.asImageBitmap(),
                                contentDescription = contentDescription,
                                contentScale = contentScale,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = accentColor,
                                    strokeWidth = if (compactMode) 2.dp else 2.5.dp,
                                    modifier = Modifier.size(if (compactMode) 20.dp else 28.dp)
                                )
                            }
                        }
                    },
                    error = {
                        when {
                            resolvedFallback != null -> {
                                Image(
                                    bitmap = resolvedFallback.asImageBitmap(),
                                    contentDescription = contentDescription,
                                    contentScale = contentScale,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            errorFallback != null -> errorFallback()
                            else -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                if (showLegacyBadge && msg.isLegacyUnencryptedRemoteMedia) {
                    LegacyUnencryptedBadge(
                        compactMode = compactMode,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(if (compactMode) 4.dp else 8.dp)
                            .testTag("legacy_media_badge_${msg.id}")
                    )
                }
            }

            resolvedFallback != null -> {
                Image(
                    bitmap = resolvedFallback.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize()
                )
            }

            errorFallback != null -> errorFallback()
        }
    }
}

@Composable
private fun LockedEncryptedMediaPlaceholder(
    compactMode: Boolean,
    modifier: Modifier = Modifier,
    label: String = "Encrypted media\nkey unavailable"
) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(if (compactMode) 6.dp else 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compactMode) 2.dp else 6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = "Encrypted media unavailable",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(if (compactMode) 20.dp else 28.dp)
            )
            if (!compactMode) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun LegacyUnencryptedBadge(
    compactMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.9f),
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = modifier
    ) {
        androidx.compose.foundation.layout.Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = if (compactMode) 4.dp else 6.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Legacy unencrypted media",
                modifier = Modifier.size(if (compactMode) 10.dp else 12.dp)
            )
            if (!compactMode) {
                Text(
                    text = "Legacy",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 12.sp
                )
            }
        }
    }
}
