package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PublicProfile

data class GroupMentionCandidate(
    val userId: String,
    val displayName: String,
    val avatarData: String = ""
)

/**
 * Returns the active "@query" token at the end of [text] (no spaces inside the token),
 * or null when the user is not currently typing a mention.
 */
fun extractActiveMentionQuery(text: String): String? {
    if (text.isEmpty()) return null
    val atIndex = text.lastIndexOf('@')
    if (atIndex < 0) return null
    if (atIndex > 0 && !text[atIndex - 1].isWhitespace()) return null
    val fragment = text.substring(atIndex + 1)
    if (fragment.any { it.isWhitespace() || it == '\n' }) return null
    if (fragment.length > 24) return null
    return fragment
}

/**
 * Replaces the trailing "@query" token with "@DisplayName " (preserving any preceding text).
 */
fun applyMentionSelection(text: String, memberName: String): String {
    val cleanName = memberName.trim().ifBlank { return text }
    val atIndex = text.lastIndexOf('@')
    val prefix = if (atIndex >= 0) text.substring(0, atIndex) else text
    val spacedPrefix = if (prefix.isNotEmpty() && !prefix.last().isWhitespace()) "$prefix " else prefix
    return "${spacedPrefix}@$cleanName "
}

@Composable
fun GroupMentionSuggestionsBar(
    members: List<GroupMentionCandidate>,
    query: String?,
    accentColor: Color,
    onSelectMember: (GroupMentionCandidate) -> Unit,
    modifier: Modifier = Modifier
) {
    val matches = remember(members, query) {
        if (query == null) {
            emptyList()
        } else if (query.isBlank()) {
            members.take(8)
        } else {
            val q = query.lowercase()
            members.filter { it.displayName.lowercase().contains(q) }.take(8)
        }
    }

    AnimatedVisibility(
        visible = query != null && matches.isNotEmpty(),
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mention_suggestions_bar")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Mention a member",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(matches, key = { it.userId }) { candidate ->
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = accentColor.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { onSelectMember(candidate) }
                                .testTag("mention_chip_${candidate.userId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(
                                    name = candidate.displayName,
                                    avatarData = candidate.avatarData,
                                    size = 32.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "@${candidate.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

fun buildMentionCandidates(
    memberUids: List<String>,
    memberNames: Map<String, String>,
    usersMap: Map<String, PublicProfile>,
    currentUserId: String
): List<GroupMentionCandidate> = memberUids
    .asSequence()
    .filter { it.isNotBlank() && it != currentUserId }
    .distinct()
    .map { uid ->
        val profile = usersMap[uid]
        val name = profile?.displayName?.ifBlank { null }
            ?: memberNames[uid]?.ifBlank { null }
            ?: "Member"
        GroupMentionCandidate(
            userId = uid,
            displayName = name,
            avatarData = profile?.avatarData.orEmpty()
        )
    }
    .sortedBy { it.displayName.lowercase() }
    .toList()
