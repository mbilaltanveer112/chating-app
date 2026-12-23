package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChatMessage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePollBottomSheet(
    onCreatePoll: (question: String, options: List<String>, allowMultiple: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }
    var allowMultiple by remember { mutableStateOf(false) }

    val validOptions = options.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val canSend = question.trim().isNotEmpty() && validOptions.size >= 2

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Poll,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Create poll",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Members can vote live in the group chat",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = question,
                onValueChange = { question = it.take(240) },
                label = { Text("Question") },
                placeholder = { Text("Where should we meet?") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("poll_question_input")
            )

            Text(
                text = "Options",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            options.forEachIndexed { index, value ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { options[index] = it.take(80) },
                        placeholder = { Text("Option ${index + 1}") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("poll_option_input_$index")
                    )
                    if (options.size > 2) {
                        IconButton(
                            onClick = { options.removeAt(index) },
                            modifier = Modifier.testTag("poll_remove_option_$index")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove option",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (options.size < 8) {
                TextButton(
                    onClick = { options.add("") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("poll_add_option_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add option")
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Allow multiple answers",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Members can pick more than one option",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = allowMultiple,
                        onCheckedChange = { allowMultiple = it },
                        modifier = Modifier.testTag("poll_multi_switch")
                    )
                }
            }

            Button(
                onClick = {
                    onCreatePoll(question.trim(), validOptions, allowMultiple)
                },
                enabled = canSend,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("poll_send_button")
            ) {
                Text("Send poll")
            }
        }
    }
}

@Composable
fun PollMessageBubble(
    message: ChatMessage,
    currentUserId: String,
    accentColor: Color,
    textColor: Color,
    metaColor: Color,
    isOutgoing: Boolean,
    onVoteOption: (Int) -> Unit
) {
    val myVotes = remember(message.pollVotes, currentUserId) {
        message.pollVotesForUser(currentUserId)
    }
    val totalVoters = remember(message.pollVotes) { message.totalPollVoters() }
    val question = message.pollQuestion.ifBlank { message.displayText.ifBlank { "Poll" } }

    Column(
        modifier = Modifier
            .widthIn(min = 220.dp, max = 280.dp)
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Poll,
                contentDescription = null,
                tint = if (isOutgoing) textColor.copy(alpha = 0.9f) else accentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = if (message.pollAllowMultiple) "POLL • SELECT ONE OR MORE" else "POLL • SELECT ONE",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.SemiBold,
                color = metaColor
            )
        }

        Text(
            text = question,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = textColor
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            message.pollOptions.forEachIndexed { index, optionLabel ->
                val votes = message.pollOptionVoteCount(index)
                val fractionTarget = if (totalVoters > 0) {
                    (votes.toFloat() / totalVoters.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val animatedFraction by animateFloatAsState(
                    targetValue = fractionTarget,
                    animationSpec = tween(durationMillis = 280),
                    label = "poll_bar_$index"
                )
                val selected = index in myVotes
                val barColor = if (isOutgoing) {
                    textColor.copy(alpha = if (selected) 0.28f else 0.14f)
                } else {
                    accentColor.copy(alpha = if (selected) 0.26f else 0.12f)
                }
                val borderColor = if (selected) {
                    if (isOutgoing) textColor.copy(alpha = 0.72f) else accentColor.copy(alpha = 0.75f)
                } else {
                    metaColor.copy(alpha = 0.28f)
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Transparent,
                    border = BorderStroke(if (selected) 1.4.dp else 1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onVoteOption(index) }
                        .testTag("poll_option_${message.id}_$index")
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                        ) {
                            if (animatedFraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(animatedFraction)
                                        .background(barColor)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) {
                                            if (isOutgoing) textColor else accentColor
                                        } else {
                                            Color.Transparent
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = if (isOutgoing) accentColor else Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Transparent,
                                        border = BorderStroke(1.5.dp, metaColor.copy(alpha = 0.7f)),
                                        modifier = Modifier.size(18.dp)
                                    ) {}
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = optionLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = textColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = votes.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) textColor else metaColor
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = if (totalVoters == 1) "1 vote" else "$totalVoters votes",
            style = MaterialTheme.typography.labelSmall,
            color = metaColor
        )
    }
}
