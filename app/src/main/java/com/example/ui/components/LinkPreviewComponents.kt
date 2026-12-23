package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

data class ExtractedLinkInfo(
    val url: String,
    val host: String,
    val displayTitle: String,
    val displayPath: String,
    val startIndex: Int,
    val endIndex: Int
)

/**
 * Safely extracts and normalizes http/https URLs from message text while rejecting
 * unsafe schemes (`javascript:`, `data:`, `file:`) and loopback/private hosts.
 */
object LinkExtractor {
    private val URL_REGEX = Regex("""\b(https?://[^\s<>"{}|\\^`\[\]]+)""", RegexOption.IGNORE_CASE)

    fun isSafeWebUrl(raw: String): Boolean {
        val uri = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase()?.trim() ?: return false
        if (host.isBlank()) return false
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "169.254.169.254") {
            return false
        }
        return true
    }

    fun extractAllUrls(text: String): List<ExtractedLinkInfo> {
        if (text.isBlank() || (!text.contains("http://", ignoreCase = true) && !text.contains("https://", ignoreCase = true))) {
            return emptyList()
        }
        return URL_REGEX.findAll(text).mapNotNull { match ->
            val trimmed = match.value.trimEnd('.', ',', ')', ';', '!', '?', ']')
            if (!isSafeWebUrl(trimmed)) return@mapNotNull null
            val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return@mapNotNull null
            val host = uri.host.orEmpty().removePrefix("www.")
            val segments = uri.pathSegments.filter { it.isNotBlank() }
            val title = segments.lastOrNull()
                ?.replace('-', ' ')
                ?.replace('_', ' ')
                ?.replaceFirstChar { it.uppercase() }
                ?.take(60)
                ?: host.substringBefore('.').replaceFirstChar { it.uppercase() }
            val pathSummary = if (segments.isEmpty()) {
                host
            } else {
                "$host/${segments.joinToString("/")}".take(64)
            }
            ExtractedLinkInfo(
                url = trimmed,
                host = host,
                displayTitle = title,
                displayPath = pathSummary,
                startIndex = match.range.first,
                endIndex = match.range.first + trimmed.length
            )
        }.toList()
    }

    fun extractFirstUrl(text: String): ExtractedLinkInfo? = extractAllUrls(text).firstOrNull()
}

/**
 * Builds an [AnnotatedString] that styles both clickable web URLs and active in-chat
 * search query matches cleanly without losing contrast in light or dark bubbles.
 */
fun buildMessageAnnotatedText(
    text: String,
    searchQuery: String,
    isOutgoing: Boolean,
    linkColor: Color,
    highlightBg: Color,
    highlightFg: Color
): AnnotatedString = buildAnnotatedString {
    append(text)
    applyInlineMarkdownStyles(
        text = text,
        codeBgColor = if (isOutgoing) Color.Black.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f)
    )
    val links = LinkExtractor.extractAllUrls(text)
    links.forEach { link ->
        if (link.startIndex in text.indices && link.endIndex <= text.length) {
            addStyle(
                style = SpanStyle(
                    color = linkColor,
                    textDecoration = TextDecoration.Underline,
                    fontWeight = if (isOutgoing) FontWeight.Medium else FontWeight.Normal
                ),
                start = link.startIndex,
                end = link.endIndex
            )
        }
    }
    val mentionRegex = Regex("(?<=^|\\s)@[\\p{L}\\p{N}_.]{1,24}")
    mentionRegex.findAll(text).forEach { match ->
        val start = match.range.first
        val end = match.range.last + 1
        if (start in text.indices && end <= text.length &&
            links.none { start < it.endIndex && end > it.startIndex }
        ) {
            addStyle(
                style = SpanStyle(
                    color = linkColor,
                    fontWeight = FontWeight.SemiBold
                ),
                start = start,
                end = end
            )
        }
    }
    val q = searchQuery.trim()
    if (q.isNotEmpty()) {
        val lowerText = text.lowercase()
        val lowerQuery = q.lowercase()
        var idx = lowerText.indexOf(lowerQuery)
        while (idx >= 0) {
            val end = (idx + lowerQuery.length).coerceAtMost(text.length)
            addStyle(
                style = SpanStyle(
                    background = highlightBg,
                    color = highlightFg,
                    fontWeight = FontWeight.Bold
                ),
                start = idx,
                end = end
            )
            idx = lowerText.indexOf(lowerQuery, startIndex = end)
        }
    }
}

/**
 * Compact URL preview card rendered inside text bubbles and in the shared Links gallery.
 */
@Composable
fun LinkPreviewCard(
    link: ExtractedLinkInfo,
    isInsideOutgoingBubble: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val containerBg = if (isInsideOutgoingBubble) {
        Color.Black.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
    }
    val borderCol = if (isInsideOutgoingBubble) {
        Color.White.copy(alpha = 0.22f)
    } else {
        accentColor.copy(alpha = 0.28f)
    }
    val titleColor = if (isInsideOutgoingBubble) Color.White else MaterialTheme.colorScheme.onSurface
    val subColor = if (isInsideOutgoingBubble) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant
    val badgeBg = if (isInsideOutgoingBubble) Color.White.copy(alpha = 0.18f) else accentColor.copy(alpha = 0.14f)
    val badgeTint = if (isInsideOutgoingBubble) Color.White else accentColor

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerBg,
        border = BorderStroke(1.dp, borderCol),
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                if (LinkExtractor.isSafeWebUrl(link.url)) {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link.url))
                        context.startActivity(intent)
                    }
                }
            }
            .testTag("link_preview_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(badgeBg, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                    tint = badgeTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = link.host.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = link.displayTitle,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = link.displayPath,
                    style = MaterialTheme.typography.labelSmall,
                    color = subColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = { clipboard.setText(AnnotatedString(link.url)) }
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Copy link",
                    tint = subColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open link",
                tint = badgeTint,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Renders message text with highlighted search matches and tappable safe http/https URLs.
 * Passes taps outside links through cleanly without blocking long-press bubble menus.
 */
@Composable
fun ClickableMessageText(
    text: String,
    searchQuery: String,
    isOutgoing: Boolean,
    textColor: Color,
    linkColor: Color,
    highlightBg: Color,
    highlightFg: Color,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val links = remember(text) { LinkExtractor.extractAllUrls(text) }
    val annotated = remember(text, searchQuery, isOutgoing, linkColor, highlightBg, highlightFg) {
        buildMessageAnnotatedText(
            text = text,
            searchQuery = searchQuery,
            isOutgoing = isOutgoing,
            linkColor = linkColor,
            highlightBg = highlightBg,
            highlightFg = highlightFg
        )
    }
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = annotated,
        style = style,
        color = textColor,
        onTextLayout = { layoutResult = it },
        modifier = modifier.then(
            if (links.isNotEmpty()) {
                Modifier.pointerInput(links) {
                    detectTapGestures { offset ->
                        val layout = layoutResult ?: return@detectTapGestures
                        val charIndex = layout.getOffsetForPosition(offset)
                        val hit = links.firstOrNull { charIndex in it.startIndex until it.endIndex }
                        if (hit != null && LinkExtractor.isSafeWebUrl(hit.url)) {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(hit.url))
                                context.startActivity(intent)
                            }
                        }
                    }
                }
            } else {
                Modifier
            }
        )
    )
}

