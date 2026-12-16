package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MessageType
import com.example.data.model.PublicProfile
import com.example.ui.viewmodel.UiState
import com.example.util.MediaUtils
import com.google.firebase.Timestamp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class ImageMessageUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun chatDetailScreen_rendersFirebaseStorageImageMessage_andUploadProgressOverlay() {
        val room = ChatRoom(
            id = "dm_me_alice",
            type = "direct",
            title = "Alice",
            memberUids = listOf("me", "alice"),
            memberNames = mapOf("me" to "Me", "alice" to "Alice")
        )
        val previewThumb = MediaUtils.encodeBitmapToBase64(
            Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        )
        val uploadingMsg = ChatMessage(
            id = "img_uploading",
            chatId = room.id,
            senderId = "me",
            senderName = "Me",
            memberUids = listOf("me", "alice"),
            type = MessageType.IMAGE.wireValue,
            text = "Uploading from gallery",
            mediaData = previewThumb,
            createdAt = null
        )
        val storageUrlMsg = ChatMessage(
            id = "img_remote",
            chatId = room.id,
            senderId = "alice",
            senderName = "Alice",
            memberUids = listOf("me", "alice"),
            type = MessageType.IMAGE.wireValue,
            text = "Mountain photo",
            mediaUrl = "https://firebasestorage.googleapis.com/v0/b/demo/o/chat_media%2Fdm_me_alice%2Fimg_remote.jpg?alt=media",
            mediaStoragePath = "chat_media/dm_me_alice/img_remote.jpg",
            createdAt = Timestamp.now()
        )
        var progressMap by mutableStateOf(mapOf("img_uploading" to 0.6f))

        composeTestRule.setContent {
            MaterialTheme {
                ChatDetailScreen(
                    chatId = room.id,
                    currentUserId = "me",
                    chat = room,
                    allChats = listOf(room),
                    messagesState = UiState.Success(listOf(storageUrlMsg, uploadingMsg)),
                    usersMap = mapOf("alice" to PublicProfile(userId = "alice", displayName = "Alice")),
                    replyingTo = null,
                    forwardingMessage = null,
                    e2eeEnabled = false,
                    uploadProgress = progressMap,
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
                    onDeleteMessage = { _, _ -> },
                    onTogglePin = {},
                    onToggleArchive = {},
                    onDeleteChat = {},
                    onOpenAiStudioWithBitmap = { _, _ -> },
                    onNotify = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Remote Firebase Storage URL image message renders with its caption
        composeTestRule.onNodeWithTag("image_message_content_img_remote", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Mountain photo").assertIsDisplayed()

        // Uploading gallery image shows live progress overlay
        composeTestRule.onNodeWithTag("image_message_content_img_uploading", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("image_upload_progress_img_uploading", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Uploading 60%").assertIsDisplayed()

        // Clearing progress removes the upload overlay
        progressMap = emptyMap()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("image_upload_progress_img_uploading", useUnmergedTree = true).assertDoesNotExist()
    }
}
