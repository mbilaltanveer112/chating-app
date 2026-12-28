package com.example.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.PublicProfile
import com.example.ui.viewmodel.UiState
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class DeleteMessageOptionsUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun outgoingMessage_deleteShowsBothOptionsInOrderAndRoutesSeparately() {
        val room = ChatRoom(
            id = "dm_del_ui",
            type = "direct",
            title = "Alice",
            memberUids = listOf("me", "alice"),
            memberNames = mapOf("me" to "Me", "alice" to "Alice")
        )
        val outMsg = ChatMessage(
            id = "m_out",
            chatId = room.id,
            senderId = "me",
            senderName = "Me",
            memberUids = room.memberUids,
            type = "text",
            text = "Hello there",
            createdAt = Timestamp(Date(1_000_000L))
        )
        val everyoneCalls = mutableListOf<String>()
        val forMeCalls = mutableListOf<String>()

        composeTestRule.setContent {
            MaterialTheme {
                ChatDetailScreen(
                    chatId = room.id,
                    currentUserId = "me",
                    chat = room,
                    allChats = listOf(room),
                    messagesState = UiState.Success(listOf(outMsg)),
                    usersMap = mapOf("alice" to PublicProfile(userId = "alice", displayName = "Alice")),
                    replyingTo = null,
                    forwardingMessage = null,
                    e2eeEnabled = false,
                    onBack = {},
                    onSendText = { _, _ -> },
                    onSendMedia = { _, _, _, _, _, _, _, _, _ -> },
                    onSendBitmap = { _, _, _, _ -> },
                    onComposerTextChanged = { _, _ -> },
                    onStopTyping = {},
                    onMarkMessagesRead = { _, _, _ -> },
                    onSetReply = {},
                    onSetForward = {},
                    onConfirmForward = {},
                    onToggleReaction = { _, _, _ -> },
                    onDeleteMessage = { _, msgId -> everyoneCalls += msgId },
                    onDeleteMessageForMe = { _, msgId -> forMeCalls += msgId },
                    onTogglePin = {},
                    onToggleArchive = {},
                    onDeleteChat = {},
                    onNotify = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // 1. Long-press outgoing message and tap Delete -> dialog MUST open with both options
        composeTestRule.onNodeWithTag("message_bubble_m_out").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Delete").performClick()
        composeTestRule.waitForIdle()

        // Neither deletion callback should have fired yet
        assertTrue(everyoneCalls.isEmpty())
        assertTrue(forMeCalls.isEmpty())

        composeTestRule.onNodeWithTag("delete_message_options_dialog").assertIsDisplayed()
        val everyoneNode = composeTestRule.onNodeWithTag("delete_for_everyone_button").assertIsDisplayed()
        val forMeNode = composeTestRule.onNodeWithTag("delete_for_me_button").assertIsDisplayed()

        // First option: Delete for Everyone, Second option: Delete for Me
        assertTrue(
            "Delete for Everyone must appear above Delete for Me",
            everyoneNode.getUnclippedBoundsInRoot().top < forMeNode.getUnclippedBoundsInRoot().top
        )

        // 2. Choose Delete for Me -> routes only to onDeleteMessageForMe
        forMeNode.performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("m_out"), forMeCalls)
        assertTrue(everyoneCalls.isEmpty())

        // 3. Re-open and choose Delete for Everyone -> routes only to onDeleteMessage
        composeTestRule.onNodeWithTag("message_bubble_m_out").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Delete").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("delete_for_everyone_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("m_out"), everyoneCalls)
        assertEquals(listOf("m_out"), forMeCalls)
    }

    @Test
    fun incomingMessage_deleteShowsOnlyDeleteForMe() {
        val room = ChatRoom(
            id = "dm_del_in",
            type = "direct",
            title = "Alice",
            memberUids = listOf("me", "alice"),
            memberNames = mapOf("me" to "Me", "alice" to "Alice")
        )
        val inMsg = ChatMessage(
            id = "m_in",
            chatId = room.id,
            senderId = "alice",
            senderName = "Alice",
            memberUids = room.memberUids,
            type = "text",
            text = "From Alice",
            createdAt = Timestamp(Date(1_000_000L))
        )
        val everyoneCalls = mutableListOf<String>()
        val forMeCalls = mutableListOf<String>()

        composeTestRule.setContent {
            MaterialTheme {
                ChatDetailScreen(
                    chatId = room.id,
                    currentUserId = "me",
                    chat = room,
                    allChats = listOf(room),
                    messagesState = UiState.Success(listOf(inMsg)),
                    usersMap = mapOf("alice" to PublicProfile(userId = "alice", displayName = "Alice")),
                    replyingTo = null,
                    forwardingMessage = null,
                    e2eeEnabled = false,
                    onBack = {},
                    onSendText = { _, _ -> },
                    onSendMedia = { _, _, _, _, _, _, _, _, _ -> },
                    onSendBitmap = { _, _, _, _ -> },
                    onComposerTextChanged = { _, _ -> },
                    onStopTyping = {},
                    onMarkMessagesRead = { _, _, _ -> },
                    onSetReply = {},
                    onSetForward = {},
                    onConfirmForward = {},
                    onToggleReaction = { _, _, _ -> },
                    onDeleteMessage = { _, msgId -> everyoneCalls += msgId },
                    onDeleteMessageForMe = { _, msgId -> forMeCalls += msgId },
                    onTogglePin = {},
                    onToggleArchive = {},
                    onDeleteChat = {},
                    onNotify = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("message_bubble_m_in").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Delete").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("delete_for_everyone_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("delete_for_me_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertTrue(everyoneCalls.isEmpty())
        assertEquals(listOf("m_in"), forMeCalls)
    }
}
