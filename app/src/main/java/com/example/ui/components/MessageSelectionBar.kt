package com.example.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Contextual top app bar displayed inside ChatDetailScreen while multi-select mode is active.
 * Enforces 48.dp touch targets on every batch action control.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageSelectionTopBar(
    selectedCount: Int,
    allStarred: Boolean,
    canCopy: Boolean,
    canForward: Boolean,
    canDelete: Boolean,
    containerColor: Color,
    contentColor: Color,
    onClearSelection: () -> Unit,
    onToggleStarSelected: () -> Unit,
    onCopySelected: () -> Unit,
    onForwardSelected: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = containerColor,
            navigationIconContentColor = contentColor,
            titleContentColor = contentColor,
            actionIconContentColor = contentColor
        ),
        navigationIcon = {
            IconButton(
                onClick = onClearSelection,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("message_selection_close_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Exit message selection",
                    tint = contentColor
                )
            }
        },
        title = {
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                modifier = Modifier.testTag("message_selection_count")
            )
        },
        actions = {
            IconButton(
                onClick = onToggleStarSelected,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("message_selection_star_button")
            ) {
                Icon(
                    imageVector = if (allStarred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (allStarred) "Unstar selected messages" else "Star selected messages",
                    tint = contentColor
                )
            }
            if (canCopy) {
                IconButton(
                    onClick = onCopySelected,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("message_selection_copy_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy selected messages",
                        tint = contentColor
                    )
                }
            }
            if (canForward) {
                IconButton(
                    onClick = onForwardSelected,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("message_selection_forward_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Forward,
                        contentDescription = "Forward selected message",
                        tint = contentColor
                    )
                }
            }
            if (canDelete) {
                IconButton(
                    onClick = onDeleteSelected,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("message_selection_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete selected messages",
                        tint = contentColor
                    )
                }
            }
        }
    )
}
