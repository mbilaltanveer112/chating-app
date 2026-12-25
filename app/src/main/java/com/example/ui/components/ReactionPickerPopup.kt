package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.data.model.ChatMessage
import com.example.data.model.PublicProfile

val QUICK_REACTION_EMOJIS = listOf("👍", "❤️", "😂", "😮", "😢", "🙏", "🔥")

private data class ReactionCategory(
    val id: String,
    val label: String,
    val icon: String,
    val emojis: List<Pair<String, String>>
)

private val REACTION_CATEGORIES = listOf(
    ReactionCategory(
        id = "smileys",
        label = "Smileys",
        icon = "😀",
        emojis = listOf(
            "😀" to "grin happy smile", "😂" to "laugh joy tears", "🤣" to "rofl laugh",
            "😊" to "warm blush smile", "😍" to "love heart eyes", "🥰" to "adore love",
            "😘" to "kiss", "😎" to "cool sunglasses", "🤩" to "star amazed",
            "🤔" to "think hmm", "😮" to "wow surprise", "🤯" to "mind blown",
            "😴" to "sleep tired", "😢" to "sad cry", "😭" to "sob cry",
            "😤" to "frustrated", "😡" to "angry mad", "🥳" to "party celebrate",
            "🤗" to "hug", "😅" to "sweat relief", "😉" to "wink",
            "🙃" to "upside down", "😬" to "awkward grimace", "🥹" to "touched happy"
        )
    ),
    ReactionCategory(
        id = "hearts",
        label = "Hearts",
        icon = "❤️",
        emojis = listOf(
            "❤️" to "red heart love", "🧡" to "orange heart", "💛" to "yellow heart",
            "💚" to "green heart", "💙" to "blue heart", "💜" to "purple heart",
            "🖤" to "black heart", "🤍" to "white heart", "🤎" to "brown heart",
            "💖" to "sparkling heart", "💗" to "growing heart", "💓" to "beating heart",
            "💕" to "two hearts", "💞" to "revolving hearts", "💔" to "broken heart",
            "❣️" to "heart exclamation", "💯" to "hundred perfect", "✨" to "sparkles"
        )
    ),
    ReactionCategory(
        id = "gestures",
        label = "Gestures",
        icon = "👍",
        emojis = listOf(
            "👍" to "thumbs up yes good", "👎" to "thumbs down no", "👏" to "clap applause",
            "🙌" to "celebrate hooray", "🙏" to "please thanks pray", "🤝" to "handshake deal",
            "💪" to "strong muscle", "👌" to "ok perfect", "✌️" to "peace victory",
            "🤞" to "fingers crossed luck", "🫶" to "heart hands", "🫡" to "salute respect",
            "👋" to "wave hello bye", "🤙" to "call me", "👀" to "eyes look",
            "☝️" to "point up", "🤦" to "facepalm", "🤷" to "shrug"
        )
    ),
    ReactionCategory(
        id = "party",
        label = "Celebrate",
        icon = "🎉",
        emojis = listOf(
            "🎉" to "party popper celebrate", "🎊" to "confetti", "🔥" to "fire hot lit",
            "⭐" to "star", "🌟" to "glowing star", "⚡" to "lightning pulse",
            "🏆" to "trophy win", "🥇" to "gold medal first", "🎯" to "target bullseye",
            "🚀" to "rocket launch", "💎" to "gem diamond", "👑" to "crown king queen",
            "🎵" to "music note", "☀️" to "sun bright", "🌈" to "rainbow",
            "🍀" to "clover luck", "☕" to "coffee", "🍕" to "pizza"
        )
    )
)

/**
 * Floating pill reaction bar + action card shown when long-pressing a message.
 * Highlights the user's currently selected reaction and offers a '+' button for 75+ emojis.
 */
@Composable
fun MessageReactionActionPopup(
    expanded: Boolean,
    isFromMe: Boolean,
    canForward: Boolean,
    currentUserReaction: String?,
    onDismiss: () -> Unit,
    onSelectReaction: (String) -> Unit,
    onOpenFullPicker: () -> Unit,
    onReply: () -> Unit,
    onForward: () -> Unit,
    onMessageInfo: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onReportSpam: (() -> Unit)? = null,
    canCopy: Boolean = false,
    canEdit: Boolean = false,
    isStarred: Boolean = false,
    isPinned: Boolean = false,
    onCopy: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onToggleStar: (() -> Unit)? = null,
    onTogglePin: (() -> Unit)? = null,
    onSelect: (() -> Unit)? = null,
    onRemind: (() -> Unit)? = null
) {
    if (!expanded) return

    val haptics = LocalHapticFeedback.current
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    Popup(
        alignment = if (isFromMe) Alignment.TopEnd else Alignment.TopStart,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true)
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + scaleIn(
                initialScale = 0.86f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ),
            exit = fadeOut() + scaleOut(targetScale = 0.90f)
        ) {
            Column(
                horizontalAlignment = if (isFromMe) Alignment.End else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("message_reaction_popup")
            ) {
                // Floating Quick Reaction Pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 8.dp,
                    shadowElevation = 10.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val popupScope = rememberCoroutineScope()
                        QUICK_REACTION_EMOJIS.forEachIndexed { idx, emoji ->
                            val isSelected = currentUserReaction == emoji
                            val enterAnim = remember(emoji) { Animatable(0f) }
                            LaunchedEffect(emoji, visible) {
                                if (visible) {
                                    delay(idx * 22L)
                                    enterAnim.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            }
                            val baseScale by animateFloatAsState(
                                targetValue = if (isSelected) 1.12f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "reaction_base_scale"
                            )
                            val tapPulse = remember(emoji) { Animatable(1f) }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .graphicsLayer {
                                        val s = baseScale * tapPulse.value * (0.65f + 0.35f * enterAnim.value)
                                        scaleX = s
                                        scaleY = s
                                        alpha = enterAnim.value.coerceIn(0f, 1f)
                                        translationY = (1f - enterAnim.value) * 14f
                                    }
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        popupScope.launch {
                                            tapPulse.animateTo(
                                                targetValue = 1.28f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessHigh
                                                )
                                            )
                                            tapPulse.animateTo(
                                                targetValue = 1f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMedium
                                                )
                                            )
                                        }
                                        onSelectReaction(emoji)
                                        popupScope.launch {
                                            delay(110L)
                                            onDismiss()
                                        }
                                    }
                                    .testTag("quick_reaction_$emoji")
                            ) {
                                Text(
                                    text = emoji,
                                    fontSize = 21.sp
                                )
                            }
                        }

                        // '+' button to expand full categorized emoji picker
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable {
                                    onDismiss()
                                    onOpenFullPicker()
                                }
                                .testTag("open_full_reaction_picker_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "More reactions",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Compact Message Actions Card
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                    modifier = Modifier.widthIn(min = 196.dp, max = 230.dp)
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        PopupActionRow(
                            label = "Reply",
                            icon = Icons.AutoMirrored.Rounded.Reply,
                            onClick = {
                                onDismiss()
                                onReply()
                            }
                        )
                        if (canCopy && onCopy != null) {
                            PopupActionRow(
                                label = "Copy",
                                icon = Icons.Rounded.ContentCopy,
                                onClick = {
                                    onDismiss()
                                    onCopy()
                                }
                            )
                        }
                        if (canEdit && onEdit != null) {
                            PopupActionRow(
                                label = "Edit",
                                icon = Icons.Rounded.Edit,
                                onClick = {
                                    onDismiss()
                                    onEdit()
                                }
                            )
                        }
                        if (onToggleStar != null) {
                            PopupActionRow(
                                label = if (isStarred) "Unstar" else "Star",
                                icon = if (isStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                onClick = {
                                    onDismiss()
                                    onToggleStar()
                                }
                            )
                        }
                        if (onTogglePin != null) {
                            PopupActionRow(
                                label = if (isPinned) "Unpin" else "Pin",
                                icon = Icons.Rounded.PushPin,
                                onClick = {
                                    onDismiss()
                                    onTogglePin()
                                }
                            )
                        }
                        if (canForward) {
                            PopupActionRow(
                                label = "Forward",
                                icon = Icons.AutoMirrored.Rounded.Forward,
                                onClick = {
                                    onDismiss()
                                    onForward()
                                }
                            )
                        }
                        if (onRemind != null) {
                            PopupActionRow(
                                label = "Remind",
                                icon = Icons.Rounded.NotificationsActive,
                                onClick = {
                                    onDismiss()
                                    onRemind()
                                }
                            )
                        }
                        if (onSelect != null) {
                            PopupActionRow(
                                label = "Select",
                                icon = Icons.Rounded.CheckCircle,
                                onClick = {
                                    onDismiss()
                                    onSelect()
                                }
                            )
                        }
                        if (isFromMe) {
                            PopupActionRow(
                                label = "Message Info",
                                icon = Icons.Rounded.Info,
                                onClick = {
                                    onDismiss()
                                    onMessageInfo()
                                }
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 2.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                            )
                            PopupActionRow(
                                label = "Delete",
                                icon = Icons.Rounded.Delete,
                                isDestructive = true,
                                onClick = {
                                    onDismiss()
                                    onDelete()
                                }
                            )
                        } else {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 2.dp),
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                            )
                            PopupActionRow(
                                label = "Report message",
                                icon = Icons.Rounded.Report,
                                isDestructive = true,
                                onClick = {
                                    onDismiss()
                                    onReport()
                                }
                            )
                            if (onReportSpam != null) {
                                PopupActionRow(
                                    label = "Report as spam",
                                    icon = Icons.Rounded.Warning,
                                    isDestructive = true,
                                    onClick = {
                                        onDismiss()
                                        onReportSpam()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupActionRow(
    label: String,
    icon: ImageVector,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = tint
        )
    }
}

/**
 * Interactive grouped reaction chips beneath a message bubble.
 * - Tap any chip to toggle your own reaction with that emoji.
 * - Long-press any chip to inspect who reacted.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun MessageReactionPillsRow(
    reactions: Map<String, String>,
    currentUserId: String,
    isFromMe: Boolean,
    useClassicLightStyle: Boolean,
    onToggleEmoji: (String) -> Unit,
    onInspectReactions: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (reactions.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val grouped = remember(reactions) {
        reactions.values
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
    }
    val myEmoji = reactions[currentUserId]

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(
            space = 4.dp,
            alignment = if (isFromMe) Alignment.End else Alignment.Start
        ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.padding(top = 3.dp)
    ) {
        val rowScope = rememberCoroutineScope()
        grouped.forEach { (emoji, count) ->
            key(emoji) {
                val isMine = myEmoji == emoji
                val pillScale = remember { Animatable(0.72f) }
                val previousCount = remember { mutableIntStateOf(count) }
                val initialized = remember { mutableStateOf(false) }

                // Pop-in spring when a reaction pill is first added
                LaunchedEffect(Unit) {
                    pillScale.animateTo(
                        targetValue = 1.16f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                    pillScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    initialized.value = true
                }

                // Subtle bounce whenever count changes (e.g. another member adds/removes)
                LaunchedEffect(count) {
                    if (initialized.value && count != previousCount.intValue) {
                        previousCount.intValue = count
                        pillScale.animateTo(
                            targetValue = 1.18f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessHigh
                            )
                        )
                        pillScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                    } else {
                        previousCount.intValue = count
                    }
                }

                val bg = when {
                    isMine -> MaterialTheme.colorScheme.primaryContainer
                    useClassicLightStyle -> Color.White
                    else -> MaterialTheme.colorScheme.surface
                }
                val border = when {
                    isMine -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                    else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                }
                val textColor = when {
                    isMine -> MaterialTheme.colorScheme.onPrimaryContainer
                    useClassicLightStyle -> Color(0xFF111B21)
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = bg,
                    border = border,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .scale(pillScale.value)
                        .clip(RoundedCornerShape(50))
                        .combinedClickable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                rowScope.launch {
                                    pillScale.animateTo(
                                        targetValue = 1.2f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessHigh
                                        )
                                    )
                                    pillScale.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                                onToggleEmoji(emoji)
                            },
                            onLongClick = onInspectReactions
                        )
                        .testTag("reaction_pill_$emoji")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(text = emoji, fontSize = 13.sp)
                        if (count > 1) {
                            AnimatedContent(
                                targetState = count,
                                transitionSpec = {
                                    (fadeIn() + scaleIn(initialScale = 0.7f)) togetherWith
                                        (fadeOut() + scaleOut(targetScale = 0.7f))
                                },
                                label = "reaction_count_transition"
                            ) { animatedCount ->
                                Text(
                                    text = animatedCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full categorized emoji reaction picker bottom sheet with instant search.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullReactionEmojiSheet(
    currentUserReaction: String?,
    onSelectEmoji: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf(REACTION_CATEGORIES.first().id) }
    val haptics = LocalHapticFeedback.current

    val displayedEmojis = remember(searchQuery, selectedCategoryId) {
        val q = searchQuery.trim().lowercase()
        if (q.isNotBlank()) {
            REACTION_CATEGORIES
                .flatMap { it.emojis }
                .filter { (emoji, keywords) -> emoji.contains(q) || keywords.contains(q) }
                .distinctBy { it.first }
                .map { it.first }
        } else {
            REACTION_CATEGORIES.firstOrNull { it.id == selectedCategoryId }?.emojis?.map { it.first }.orEmpty()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("full_reaction_emoji_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pick a reaction",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close reaction picker")
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search reactions (love, fire, laugh...)") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reaction_emoji_search_input")
            )

            if (searchQuery.isBlank()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(REACTION_CATEGORIES, key = { it.id }) { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text("${cat.icon} ${cat.label}") },
                            modifier = Modifier.testTag("reaction_cat_${cat.id}")
                        )
                    }
                }
            }

            if (displayedEmojis.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching reactions",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val gridScope = rememberCoroutineScope()
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 52.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                ) {
                    items(displayedEmojis, key = { it }) { emoji ->
                        val isSelected = currentUserReaction == emoji
                        val cellScale = remember(emoji) { Animatable(1f) }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .scale(cellScale.value)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    gridScope.launch {
                                        cellScale.animateTo(
                                            targetValue = 1.24f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessHigh
                                            )
                                        )
                                        cellScale.animateTo(
                                            targetValue = 1f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                    }
                                    onSelectEmoji(emoji)
                                    gridScope.launch {
                                        delay(100L)
                                        onDismiss()
                                    }
                                }
                        ) {
                            Text(text = emoji, fontSize = 26.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Bottom sheet showing everyone who reacted to a message, allowing current user to tap to remove.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReactionDetailsSheet(
    message: ChatMessage,
    currentUserId: String,
    usersMap: Map<String, PublicProfile>,
    onRemoveOwnReaction: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val entries = remember(message.reactions) {
        message.reactions.entries.sortedByDescending { it.key == currentUserId }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("reaction_details_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Reactions (${entries.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(entries, key = { it.key }) { (uid, emoji) ->
                    val isMe = uid == currentUserId
                    val profile = usersMap[uid]
                    val displayName = if (isMe) "You" else profile?.displayName?.ifBlank { "Member" } ?: "Member"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = isMe
                            ) {
                                onRemoveOwnReaction(emoji)
                                onDismiss()
                            }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        UserAvatar(
                            name = displayName,
                            avatarData = profile?.avatarData.orEmpty(),
                            photoUrl = profile?.photoUrl.orEmpty(),
                            size = 40.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (isMe) {
                                Text(
                                    text = "Tap to remove",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(text = emoji, fontSize = 22.sp)
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
