package com.example

import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MessageType
import com.example.data.repository.ChatMessageDataSource
import com.example.security.E2eeCryptoManager
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChatDeletionBehaviorTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        ChatViewModel.clearAllCaches()
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        ChatViewModel.clearAllCaches()
        Dispatchers.resetMain()
    }

    private fun ts(epochMs: Long): Timestamp = Timestamp(Date(epochMs))

    @Test
    fun directChat_deletedByUserA_hidesOnlyForUserAAndIgnoresMetadataUpdates() {
        val room = ChatRoom(
            id = "dm_1",
            type = "direct",
            memberUids = listOf("user_a", "user_b"),
            memberNames = mapOf("user_a" to "Alice", "user_b" to "Bob"),
            lastMessageSenderId = "user_b",
            lastMessageAt = ts(1_000L),
            updatedAt = ts(5_000L), // User B opened/typed/pinned later
            deletedAtBy = mapOf("user_a" to ts(2_000L)),
            deliveredByUids = listOf("user_b"),
            readByUids = listOf("user_b")
        )

        assertTrue(room.isDeletedFor("user_a"))
        assertFalse(room.isDeletedFor("user_b"))
        assertFalse(room.isUnreadFor("user_a"))
        assertFalse(room.hasUndeliveredLatestMessageFor("user_a"))

        // Pre-deletion messages stay hidden for User A, visible for User B
        assertFalse(room.isMessageVisibleFor("user_a", ts(1_000L)))
        assertFalse(room.isMessageVisibleFor("user_a", ts(2_000L)))
        assertTrue(room.isMessageVisibleFor("user_b", ts(1_000L)))
        // Pending optimistic messages without server timestamp remain visible
        assertTrue(room.isMessageVisibleFor("user_a", null))
    }

    @Test
    fun directChat_newMessageFromUserB_reappearsForUserAWithOnlyNewMessages() {
        val roomAfterNewMessage = ChatRoom(
            id = "dm_1",
            type = "direct",
            memberUids = listOf("user_a", "user_b"),
            memberNames = mapOf("user_a" to "Alice", "user_b" to "Bob"),
            lastMessageSenderId = "user_b",
            lastMessageAt = ts(3_000L),
            deletedAtBy = mapOf("user_a" to ts(2_000L)),
            deliveredByUids = listOf("user_b"),
            readByUids = listOf("user_b")
        )

        assertFalse(roomAfterNewMessage.isDeletedFor("user_a"))
        assertFalse(roomAfterNewMessage.isDeletedFor("user_b"))
        assertTrue(roomAfterNewMessage.isUnreadFor("user_a"))
        assertTrue(roomAfterNewMessage.hasUndeliveredLatestMessageFor("user_a"))

        assertFalse(roomAfterNewMessage.isMessageVisibleFor("user_a", ts(1_500L)))
        assertTrue(roomAfterNewMessage.isMessageVisibleFor("user_a", ts(3_000L)))
        assertTrue(roomAfterNewMessage.isMessageVisibleFor("user_b", ts(1_500L)))
        assertTrue(roomAfterNewMessage.isMessageVisibleFor("user_b", ts(3_000L)))
    }

    @Test
    fun groupChat_memberDeletes_otherMembersAndMembershipUnaffected() {
        val group = ChatRoom(
            id = "grp_1",
            type = "group",
            title = "Weekend Crew",
            memberUids = listOf("alice", "bob", "charlie"),
            memberNames = mapOf("alice" to "Alice", "bob" to "Bob", "charlie" to "Charlie"),
            adminUids = listOf("alice"),
            createdBy = "alice",
            lastMessageSenderId = "alice",
            lastMessageAt = ts(1_000L),
            deletedAtBy = mapOf("bob" to ts(2_000L)),
            readByUids = listOf("alice")
        )

        assertTrue(group.isDeletedFor("bob"))
        assertFalse(group.isDeletedFor("alice"))
        assertFalse(group.isDeletedFor("charlie"))
        assertEquals(listOf("alice", "bob", "charlie"), group.memberUids)

        // Charlie posts a new message after Bob deleted
        val updatedGroup = group.copy(
            lastMessageSenderId = "charlie",
            lastMessageAt = ts(4_000L),
            readByUids = listOf("charlie")
        )
        assertFalse(updatedGroup.isDeletedFor("bob"))
        assertTrue(updatedGroup.isUnreadFor("bob"))
        assertFalse(updatedGroup.isMessageVisibleFor("bob", ts(1_000L)))
        assertTrue(updatedGroup.isMessageVisibleFor("bob", ts(4_000L)))
    }

    @Test
    fun emptyChat_deletedByUserA_staysHiddenUntilFirstMessage() {
        val emptyChat = ChatRoom(
            id = "dm_empty",
            type = "direct",
            memberUids = listOf("user_a", "user_b"),
            lastMessageAt = null,
            deletedAtBy = mapOf("user_a" to ts(2_000L))
        )
        assertTrue(emptyChat.isDeletedFor("user_a"))
        assertFalse(emptyChat.isDeletedFor("user_b"))
    }

    @Test
    fun chatViewModel_filtersPreDeletionMessagesOnlyForDeletingUserAndKeepsE2eeReadable() =
        runTest(testDispatcher) {
            val aliceKeys = E2eeCryptoManager.generateLocalKeyMaterial("user_a", keyVersion = 1)
            val bobKeys = E2eeCryptoManager.generateLocalKeyMaterial("user_b", keyVersion = 1)
            val bundles = mapOf(
                "user_a" to aliceKeys.toPublicKeyBundle(),
                "user_b" to bobKeys.toPublicKeyBundle()
            )

            val oldEnvelope = E2eeCryptoManager.encryptForRecipients(
                chatId = "dm_e2ee",
                messageId = "m_old",
                senderMaterial = bobKeys,
                plaintextText = "Old secret message",
                mediaData = "",
                recipientBundles = bundles.values.toList()
            )
            val newEnvelope = E2eeCryptoManager.encryptForRecipients(
                chatId = "dm_e2ee",
                messageId = "m_new",
                senderMaterial = bobKeys,
                plaintextText = "New secret message",
                mediaData = "",
                recipientBundles = bundles.values.toList()
            )

            val oldMsg = ChatMessage(
                id = "m_old",
                chatId = "dm_e2ee",
                senderId = "user_b",
                senderName = "Bob",
                memberUids = listOf("user_a", "user_b"),
                type = MessageType.TEXT.wireValue,
                isEncrypted = true,
                encryptionVersion = oldEnvelope.encryptionVersion,
                encryptedPayload = oldEnvelope.encryptedPayload,
                wrappedKeys = oldEnvelope.wrappedKeys,
                createdAt = ts(1_000L)
            )
            val newMsg = ChatMessage(
                id = "m_new",
                chatId = "dm_e2ee",
                senderId = "user_b",
                senderName = "Bob",
                memberUids = listOf("user_a", "user_b"),
                type = MessageType.TEXT.wireValue,
                isEncrypted = true,
                encryptionVersion = newEnvelope.encryptionVersion,
                encryptedPayload = newEnvelope.encryptedPayload,
                wrappedKeys = newEnvelope.wrappedKeys,
                createdAt = ts(3_000L)
            )

            val room = ChatRoom(
                id = "dm_e2ee",
                type = "direct",
                memberUids = listOf("user_a", "user_b"),
                lastMessageSenderId = "user_b",
                lastMessageAt = ts(3_000L),
                deletedAtBy = mapOf("user_a" to ts(2_000L))
            )

            val fakeSource = MinimalChatDataSource(room, listOf(oldMsg, newMsg))

            val aliceVm = ChatViewModel(
                dataSource = fakeSource,
                currentUserId = "user_a",
                initialChatId = "dm_e2ee",
                localE2eeMaterialFlow = MutableStateFlow(aliceKeys),
                e2eeMaterialsByFpFlow = MutableStateFlow(mapOf(aliceKeys.keyFingerprint to aliceKeys)),
                keyBundlesFlow = MutableStateFlow(bundles),
                mediaWorkDispatcher = testDispatcher
            )
            val bobVm = ChatViewModel(
                dataSource = fakeSource,
                currentUserId = "user_b",
                initialChatId = "dm_e2ee",
                localE2eeMaterialFlow = MutableStateFlow(bobKeys),
                e2eeMaterialsByFpFlow = MutableStateFlow(mapOf(bobKeys.keyFingerprint to bobKeys)),
                keyBundlesFlow = MutableStateFlow(bundles),
                mediaWorkDispatcher = testDispatcher
            )

            val aliceJob = launch { aliceVm.messagesState.collect {} }
            val bobJob = launch { bobVm.messagesState.collect {} }
            val aliceChatJob = launch { aliceVm.activeChat.collect {} }
            val bobChatJob = launch { bobVm.activeChat.collect {} }
            advanceUntilIdle()

            val aliceMsgs = (aliceVm.messagesState.value as UiState.Success).data
            val bobMsgs = (bobVm.messagesState.value as UiState.Success).data

            assertEquals(listOf("m_new"), aliceMsgs.map { it.id })
            assertEquals("New secret message", aliceMsgs.first().text)

            assertEquals(listOf("m_old", "m_new"), bobMsgs.map { it.id })
            assertEquals("Old secret message", bobMsgs[0].text)
            assertEquals("New secret message", bobMsgs[1].text)

            aliceJob.cancel()
            bobJob.cancel()
            aliceChatJob.cancel()
            bobChatJob.cancel()
        }

    private class MinimalChatDataSource(
        room: ChatRoom,
        messages: List<ChatMessage>
    ) : ChatMessageDataSource {
        private val roomFlow = MutableStateFlow<ChatRoom?>(room)
        private val messagesFlow = MutableStateFlow(messages)

        override fun observeChat(chatId: String): Flow<ChatRoom?> = roomFlow
        override fun observeMessages(chatId: String, userId: String): Flow<List<ChatMessage>> = messagesFlow
        override fun observeRecentMessages(chatId: String, userId: String, limitCount: Int): Flow<List<ChatMessage>> = messagesFlow
        override suspend fun loadOlderMessages(chatId: String, userId: String, beforeTimestampMillis: Long, limitCount: Int): Result<List<ChatMessage>> =
            Result.success(emptyList())
        override suspend fun sendMessage(
            chatId: String,
            memberUids: List<String>,
            senderName: String,
            type: MessageType,
            text: String,
            mediaData: String?,
            mediaUrl: String?,
            mediaStoragePath: String?,
            mediaFileName: String?,
            mediaMimeType: String?,
            mediaSizeBytes: Long?,
            durationMs: Long?,
            waveform: List<Int>?,
            replyTo: ChatMessage?,
            forwardedFrom: String?,
            messageIdOverride: String?,
            isEncrypted: Boolean,
            encryptionVersion: Int,
            encryptedPayload: String?,
            encryptedMediaData: String?,
            wrappedKeys: Map<String, Map<String, String>>?,
            expiresAtEpochMs: Long,
            systemEventType: String?,
            screenshotActorId: String?,
            chatPreviewOverride: String?,
            viewOnce: Boolean
        ): Result<String> = Result.success("msg_stub")
        override suspend fun markMessagesDelivered(chatId: String, messageIds: List<String>): Result<Unit> = Result.success(Unit)
        override suspend fun markMessagesRead(
            chatId: String,
            messageIds: List<String>,
            alsoRecordDeliveredTimestampIds: Set<String>
        ): Result<Unit> = Result.success(Unit)
        override suspend fun markChatAsDelivered(chatId: String): Result<Unit> = Result.success(Unit)
        override suspend fun markChatAsRead(chatId: String): Result<Unit> = Result.success(Unit)
        override suspend fun setTyping(chatId: String, isTyping: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> = Result.success(Unit)
        override suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> = Result.success(Unit)
        override suspend fun editMessage(chatId: String, messageId: String, newText: String, encryptedPayload: String?, wrappedKeys: Map<String, Map<String, String>>?): Result<Unit> = Result.success(Unit)
        override suspend fun purgeExpiredMessages(chatId: String, expiredMessageIds: List<String>): Result<Unit> = Result.success(Unit)
        override suspend fun updateDisappearingTimer(
            chatId: String,
            memberUids: List<String>,
            actorName: String,
            durationSeconds: Long
        ): Result<Unit> = Result.success(Unit)
        override suspend fun consumeViewOnceMessage(chatId: String, messageId: String): Result<Boolean> = Result.success(false)
        override suspend fun votePoll(chatId: String, messageId: String, selectedIndices: Set<Int>): Result<Unit> = Result.success(Unit)
    }
}
