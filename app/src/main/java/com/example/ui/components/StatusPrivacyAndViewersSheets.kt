package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.STATUS_AUDIENCE_CONTACTS
import com.example.data.local.STATUS_AUDIENCE_EVERYONE
import com.example.data.local.STATUS_AUDIENCE_EXCEPT
import com.example.data.model.PublicProfile
import com.example.data.model.StatusUpdate

enum class StatusAudienceMode(
    val key: String,
    val label: String,
    val description: String,
    val icon: ImageVector
) {
    EVERYONE(
        key = STATUS_AUDIENCE_EVERYONE,
        label = "Everyone",
        description = "Visible to all people who can discover your status updates.",
        icon = Icons.Rounded.Public
    ),
    CONTACTS(
        key = STATUS_AUDIENCE_CONTACTS,
        label = "My contacts",
        description = "Only people you have an active conversation with.",
        icon = Icons.Rounded.Groups
    ),
    EXCEPT_SELECTED(
        key = STATUS_AUDIENCE_EXCEPT,
        label = "My contacts except…",
        description = "Hide your future statuses from selected people.",
        icon = Icons.Rounded.PersonOff
    );

    companion object {
        fun fromKey(key: String?): StatusAudienceMode = when (key?.lowercase()) {
            STATUS_AUDIENCE_CONTACTS -> CONTACTS
            STATUS_AUDIENCE_EXCEPT -> EXCEPT_SELECTED
            else -> EVERYONE
        }
    }
}

/**
 * Evaluates whether [viewerUid] is permitted to see the author's status under local audience settings.
 */
fun isStatusVisibleToAudience(
    mode: StatusAudienceMode,
    viewerUid: String,
    authorUid: String,
    contactUids: Set<String>,
    hiddenUserIds: Set<String>
): Boolean {
    if (viewerUid.isBlank()) return false
    if (viewerUid == authorUid) return true
    return when (mode) {
        StatusAudienceMode.EVERYONE -> true
        StatusAudienceMode.CONTACTS -> contactUids.contains(viewerUid)
        StatusAudienceMode.EXCEPT_SELECTED -> !hiddenUserIds.contains(viewerUid)
    }
}

/**
 * Returns unique, non-blank viewer UIDs excluding the status author ([currentUserId]).
 */
fun computeUniqueStatusViewerUids(
    statuses: List<StatusUpdate>,
    currentUserId: String
): List<String> = statuses
    .flatMap { it.viewedByUids }
    .filter { it.isNotBlank() && it != currentUserId }
    .distinct()

/**
 * Filters selectable contacts in Status Privacy by display name or @handle.
 */
fun filterContactsForStatusPrivacy(
    contacts: List<PublicProfile>,
    query: String
): List<PublicProfile> {
    val clean = query.trim().removePrefix("@").lowercase()
    if (clean.isEmpty()) return contacts
    return contacts.filter { profile ->
        profile.displayName.lowercase().contains(clean) ||
            profile.handle.removePrefix("@").lowercase().contains(clean)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusPrivacySheet(
    currentModeKey: String,
    currentHiddenUserIds: Set<String>,
    availableContacts: List<PublicProfile>,
    onDismiss: () -> Unit,
    onSave: (modeKey: String, hiddenUserIds: Set<String>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedMode by remember(currentModeKey) {
        mutableStateOf(StatusAudienceMode.fromKey(currentModeKey))
    }
    var hiddenIds by remember(currentHiddenUserIds) {
        mutableStateOf(currentHiddenUserIds)
    }
    var contactQuery by remember { mutableStateOf("") }
    val filteredContacts = remember(availableContacts, contactQuery) {
        filterContactsForStatusPrivacy(availableContacts, contactQuery)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Status privacy",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Saved privately on this device. Choose who your status updates are intended for.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("status_privacy_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column {
                    StatusAudienceMode.entries.forEachIndexed { index, mode ->
                        val isSelected = selectedMode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedMode = mode }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("status_audience_option_${mode.key}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { selectedMode = mode }
                            )
                            Icon(
                                imageVector = mode.icon,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                                Text(
                                    text = if (mode == StatusAudienceMode.EXCEPT_SELECTED && hiddenIds.isNotEmpty()) {
                                        "${hiddenIds.size} contact${if (hiddenIds.size == 1) "" else "s"} excluded"
                                    } else {
                                        mode.description
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (index < StatusAudienceMode.entries.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }

            if (selectedMode == StatusAudienceMode.EXCEPT_SELECTED) {
                Text(
                    text = "Hide from selected people",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (availableContacts.isEmpty()) {
                    Text(
                        text = "No contacts available to exclude yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (availableContacts.size > 5) {
                        OutlinedTextField(
                            value = contactQuery,
                            onValueChange = { contactQuery = it },
                            placeholder = { Text("Search contacts") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                if (contactQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { contactQuery = "" },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("status_privacy_contact_search")
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        if (filteredContacts.isEmpty()) {
                            Text(
                                text = "No matching contacts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
                            ) {
                                items(filteredContacts, key = { it.userId.ifBlank { it.id } }) { contact ->
                                val contactUid = contact.userId.ifBlank { contact.id }
                                val isHidden = hiddenIds.contains(contactUid)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            hiddenIds = if (isHidden) {
                                                hiddenIds - contactUid
                                            } else {
                                                hiddenIds + contactUid
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                        .testTag("status_exclude_contact_$contactUid"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(
                                        name = contact.displayName.ifBlank { "Member" },
                                        avatarData = contact.avatarData,
                                        photoUrl = contact.photoUrl,
                                        size = 36.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = contact.displayName.ifBlank { "PulseChat user" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (contact.handle.isNotBlank()) {
                                            Text(
                                                text = "@${contact.handle.removePrefix("@")}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Checkbox(
                                        checked = isHidden,
                                        onCheckedChange = { checked ->
                                            hiddenIds = if (checked) {
                                                hiddenIds + contactUid
                                            } else {
                                                hiddenIds - contactUid
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val sanitizedHidden = if (selectedMode == StatusAudienceMode.EXCEPT_SELECTED) {
                        hiddenIds
                    } else {
                        emptySet()
                    }
                    onSave(selectedMode.key, sanitizedHidden)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("save_status_privacy_button")
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save status privacy")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusViewersSheet(
    myStatuses: List<StatusUpdate>,
    currentUserId: String,
    usersMap: Map<String, PublicProfile>,
    audienceModeKey: String? = null,
    excludedCount: Int = 0,
    isSingleStatus: Boolean = false,
    onOpenPrivacy: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val uniqueViewerUids = remember(myStatuses, currentUserId) {
        computeUniqueStatusViewerUids(myStatuses, currentUserId)
    }
    val audienceMode = audienceModeKey?.let { StatusAudienceMode.fromKey(it) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("status_viewers_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Visibility,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Viewed by ${uniqueViewerUids.size}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isSingleStatus) {
                            "Views for this status update"
                        } else {
                            "Across ${myStatuses.size} active status update${if (myStatuses.size == 1) "" else "s"}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("status_viewers_close_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            if (audienceMode != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        val audienceSummary = if (audienceMode == StatusAudienceMode.EXCEPT_SELECTED && excludedCount > 0) {
                            "Audience: Except $excludedCount contact${if (excludedCount == 1) "" else "s"}"
                        } else {
                            "Audience: ${audienceMode.label}"
                        }
                        Text(
                            text = audienceSummary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (onOpenPrivacy != null) {
                            TextButton(
                                onClick = onOpenPrivacy,
                                modifier = Modifier.testTag("status_viewers_edit_privacy_button")
                            ) {
                                Text("Edit")
                            }
                        }
                    }
                }
            }

            if (uniqueViewerUids.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "No views yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "When contacts view your status, they will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    ) {
                        items(uniqueViewerUids, key = { it }) { viewerUid ->
                            val profile = usersMap[viewerUid]
                            val seenCount = myStatuses.count { it.viewedByUids.contains(viewerUid) }
                            val name = profile?.displayName?.ifBlank { "PulseChat user" } ?: "PulseChat user"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("status_viewer_row_$viewerUid"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(
                                    name = name,
                                    avatarData = profile?.avatarData.orEmpty(),
                                    photoUrl = profile?.photoUrl.orEmpty(),
                                    size = 40.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val handleSuffix = profile?.handle?.removePrefix("@")
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let { " • @$it" }
                                        .orEmpty()
                                    Text(
                                        text = if (isSingleStatus || myStatuses.size <= 1) {
                                            "Viewed your update$handleSuffix"
                                        } else {
                                            "Viewed $seenCount of ${myStatuses.size} updates$handleSuffix"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (viewerUid != uniqueViewerUids.last()) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
