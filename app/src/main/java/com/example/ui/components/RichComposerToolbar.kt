package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

/**
 * Applies a WhatsApp-style inline formatting wrapper (e.g. `*`, `_`, `~`, `` ` ``)
 * cleanly to the trailing word or appends an empty pair ready for typing.
 */
fun applyFormatMarker(currentText: String, marker: String): String {
    if (currentText.isBlank()) return "$marker$marker"
    if (currentText.endsWith(" ")) return "$currentText$marker$marker"
    val lastSpace = currentText.lastIndexOf(' ')
    val prefix = if (lastSpace >= 0) currentText.substring(0, lastSpace + 1) else ""
    val token = if (lastSpace >= 0) currentText.substring(lastSpace + 1) else currentText
    return if (token.startsWith(marker) && token.endsWith(marker) && token.length >= 2) {
        prefix + token.removeSurrounding(marker)
    } else {
        "$prefix$marker$token$marker"
    }
}

data class InlineFormatSpan(
    val start: Int,
    val end: Int,
    val style: SpanStyle
)

private val INLINE_BOLD_REGEX = Regex("(?<!\\*)\\*([^\\s*][^*]*?)\\*(?!\\*)")
private val INLINE_ITALIC_REGEX = Regex("(?<!_)_([^\\s_][^_]*?)_(?!_)")
private val INLINE_STRIKE_REGEX = Regex("(?<!~)~([^\\s~][^~]*?)~(?!~)")
private val INLINE_CODE_REGEX = Regex("`([^`]+)`")

fun extractInlineFormatSpans(
    text: String,
    codeBgColor: Color = Color.Black.copy(alpha = 0.08f)
): List<InlineFormatSpan> = buildList {
    INLINE_BOLD_REGEX.findAll(text).forEach { match ->
        add(InlineFormatSpan(match.range.first, match.range.last + 1, SpanStyle(fontWeight = FontWeight.Bold)))
    }
    INLINE_ITALIC_REGEX.findAll(text).forEach { match ->
        add(InlineFormatSpan(match.range.first, match.range.last + 1, SpanStyle(fontStyle = FontStyle.Italic)))
    }
    INLINE_STRIKE_REGEX.findAll(text).forEach { match ->
        add(InlineFormatSpan(match.range.first, match.range.last + 1, SpanStyle(textDecoration = TextDecoration.LineThrough)))
    }
    INLINE_CODE_REGEX.findAll(text).forEach { match ->
        add(
            InlineFormatSpan(
                match.range.first,
                match.range.last + 1,
                SpanStyle(fontFamily = FontFamily.Monospace, background = codeBgColor)
            )
        )
    }
}

fun AnnotatedString.Builder.applyInlineMarkdownStyles(
    text: String,
    codeBgColor: Color = Color.Black.copy(alpha = 0.08f)
) {
    extractInlineFormatSpans(text, codeBgColor).forEach { span ->
        if (span.start in text.indices && span.end <= text.length) {
            addStyle(span.style, span.start, span.end)
        }
    }
}

@Composable
fun RichComposerFormattingBar(
    visible: Boolean,
    accentColor: Color,
    onApplyMarker: (String) -> Unit,
    onOpenSchedule: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rich_formatting_toolbar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FormatToolbarChip(
                    icon = Icons.Rounded.FormatBold,
                    contentDescription = "Bold",
                    testTag = "format_bold_button",
                    onClick = { onApplyMarker("*") }
                )
                FormatToolbarChip(
                    icon = Icons.Rounded.FormatItalic,
                    contentDescription = "Italic",
                    testTag = "format_italic_button",
                    onClick = { onApplyMarker("_") }
                )
                FormatToolbarChip(
                    icon = Icons.Rounded.FormatStrikethrough,
                    contentDescription = "Strikethrough",
                    testTag = "format_strike_button",
                    onClick = { onApplyMarker("~") }
                )
                FormatToolbarChip(
                    icon = Icons.Rounded.Code,
                    contentDescription = "Code",
                    testTag = "format_code_button",
                    onClick = { onApplyMarker("`") }
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.12f),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(onClick = onOpenSchedule)
                        .testTag("toolbar_schedule_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Schedule message",
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Schedule",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor
                        )
                    }
                }
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close formatting bar",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatToolbarChip(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp)
        )
    }
}
