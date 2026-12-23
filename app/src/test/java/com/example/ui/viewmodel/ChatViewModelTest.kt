package com.example.ui.viewmodel

import android.graphics.Bitmap
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MessageType
import com.example.data.model.PrivacySettings
import com.example.data.model.ReadReceiptStatus
import com.example.data.repository.ChatMediaStorage
import com.example.data.repository.ChatMessageDataSource
import com.example.data.repository.UploadedChatMedia
import com.example.notifications.PushNotificationDispatcher
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class ChatViewModelTest {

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

    private fun sampleRoom(chatId: String = "chat_1"): ChatRoom = ChatRoom(
        id = chatId,
        type = "DIRECT",
        memberUids = listOf("user_a", "user_b"),
        memberNames = mapOf("user_a" to "Alice", "user_b" to "Bob"),
        lastMessageSenderId = "user_b",
        lastMessageAt = Timestamp(Date(1_700_000_000_000L))
    )

    private fun sampleMessage(
        id: String,
        chatId: String = "chat_1",
        senderId: String = "user_b",
        text: String = "Hello",
        deliveredBy: List<String> = listOf(senderId),
        readBy: List<String> = listOf(senderId),
        expiresAtEpochMs: Long = 0L,
        createdAt: Timestamp? = Timestamp(Date(1_700_000_000_000L))
    ): ChatMessage = ChatMessage(
        id = id,
        chatId = chatId,
        senderId = senderId,
        senderName = if (senderId == "user_a") "Alice" else "Bob",
        memberUids = listOf("user_a", "user_b"),
        type = MessageType.TEXT.wireValue,
        text = text,
        deliveredByUids = deliveredBy,
        readByUids = readBy,
        expiresAtEpochMs = expiresAtEpochMs,
        createdAt = createdAt
    )

    @Test
    fun `real-time Firestore stream emits updates to messagesState and activeChat`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        val room = sampleRoom("chat_1")
        fake.emitChat("chat_1", room)
        fake.emitMessages("chat_1", listOf(sampleMessage("m1", text = "First")))

        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            senderDisplayNameProvider = { "Alice" },
            mediaWorkDispatcher = testDispatcher
        )

        val chatJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.activeChat.collect {}
        }
        val msgJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.messagesState.collect {}
        }
        advanceUntilIdle()

        assertEquals("chat_1", vm.activeChat.value?.id)
        val initial = vm.messagesState.value as UiState.Success
        assertEquals(listOf("First"), initial.data.map { it.text })

        // Real-time incoming Firestore update
        fake.emitMessages(
            "chat_1",
            listOf(
                sampleMessage("m1", text = "First"),
                sampleMessage("m2", text = "Second live message")
            )
        )
        advanceUntilIdle()

        val updated = vm.messagesState.value as UiState.Success
        assertEquals(listOf("First", "Second live message"), updated.data.map { it.text })
        assertTrue(fake.markedChatReadIds.contains("chat_1"))

        chatJob.cancel()
        msgJob.cancel()
    }

    @Test
    fun `sendTextMessage inserts optimistic SENDING message and deduplicates when Firestore persists`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        val sendGate = CompletableDeferred<Result<String>>()
        fake.pendingSendGate = sendGate
        val room = sampleRoom("chat_1")
        fake.emitChat("chat_1", room)
        fake.emitMessages("chat_1", emptyList())

        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            senderDisplayNameProvider = { "Alice" },
            mediaWorkDispatcher = testDispatcher
        )

        val events = mutableListOf<ChatEvent>()
        val msgJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.messagesState.collect {}
        }
        val eventJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.events.collect { events.add(it) }
        }
        advanceUntilIdle()

        vm.sendTextMessage(room, "Optimistic hello")
        runCurrent()

        // While Firestore write is in-flight, optimistic message is immediately visible with SENDING status
        val optimisticList = (vm.messagesState.value as UiState.Success).data
        assertEquals(1, optimisticList.size)
        val pendingMsg = optimisticList.first()
        assertEquals("Optimistic hello", pendingMsg.text)
        assertNull(pendingMsg.createdAt)
        assertEquals(ReadReceiptStatus.SENDING, pendingMsg.readStatusForSender("user_a"))
        assertTrue(vm.isSending.value)

        // Complete Firestore write and emit persisted document with same ID and server timestamp
        sendGate.complete(Result.success(pendingMsg.id))
        fake.emitMessages(
            "chat_1",
            listOf(
                pendingMsg.copy(createdAt = Timestamp(Date(1_700_000_005_000L)))
            )
        )
        advanceUntilIdle()

        val persistedList = (vm.messagesState.value as UiState.Success).data
        assertEquals(1, persistedList.size)
        assertNotNull(persistedList.first().createdAt)
        assertEquals(ReadReceiptStatus.SENT, persistedList.first().readStatusForSender("user_a"))
        assertFalse(vm.isSending.value)
        assertTrue(events.any { it is ChatEvent.MessageSent && it.messageId == pendingMsg.id })

        msgJob.cancel()
        eventJob.cancel()
    }

    @Test
    fun `failed Firestore send rolls back optimistic message and emits error event`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        fake.sendResult = Result.failure(
            FirebaseFirestoreException("Permission denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        )
        val room = sampleRoom("chat_1")
        fake.emitChat("chat_1", room)
        fake.emitMessages("chat_1", emptyList())

        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            senderDisplayNameProvider = { "Alice" },
            mediaWorkDispatcher = testDispatcher
        )

        val events = mutableListOf<ChatEvent>()
        val msgJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.messagesState.collect {}
        }
        val eventJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.events.collect { events.add(it) }
        }
        advanceUntilIdle()

        vm.sendTextMessage(room, "Will fail")
        advanceUntilIdle()

        val finalMessages = (vm.messagesState.value as UiState.Success).data
        assertTrue(finalMessages.isEmpty())
        assertNotNull(vm.errorMessage.value)
        assertTrue(events.any { it is ChatEvent.Error })

        vm.clearError()
        assertNull(vm.errorMessage.value)

        msgJob.cancel()
        eventJob.cancel()
    }

    @Test
    fun `two-tier error unwrapping converts CancellationException wrapping FirebaseFirestoreException into UiState Error`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        val fsException = FirebaseFirestoreException(
            "Missing or insufficient permissions",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        fake.messagesErrorByChat["chat_err"] = CancellationException("Listener closed", fsException)

        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_err",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            mediaWorkDispatcher = testDispatcher
        )

        val msgJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.messagesState.collect {}
        }
        advanceUntilIdle()

        val state = vm.messagesState.value
        assertTrue(state is UiState.Error)
        assertTrue((state as UiState.Error).message.contains("Missing or insufficient permissions"))

        msgJob.cancel()
    }

    @Test
    fun `selectChat switches Firestore stream and clears reply state`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        fake.emitChat("chat_1", sampleRoom("chat_1"))
        fake.emitChat("chat_2", sampleRoom("chat_2"))
        fake.emitMessages("chat_1", listOf(sampleMessage("m1", chatId = "chat_1", text = "Chat One")))
        fake.emitMessages("chat_2", listOf(sampleMessage("m2", chatId = "chat_2", text = "Chat Two")))

        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            mediaWorkDispatcher = testDispatcher
        )

        val msgJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.messagesState.collect {}
        }
        advanceUntilIdle()

        vm.setReplyingTo(sampleMessage("m1"))
        assertNotNull(vm.replyingTo.value)
        assertEquals(listOf("Chat One"), (vm.messagesState.value as UiState.Success).data.map { it.text })

        vm.selectChat("chat_2")
        advanceUntilIdle()

        assertEquals("chat_2", vm.chatId.value)
        assertNull(vm.replyingTo.value)
        assertEquals(listOf("Chat Two"), (vm.messagesState.value as UiState.Success).data.map { it.text })
        assertTrue(fake.markedChatReadIds.contains("chat_2"))

        msgJob.cancel()
    }

    @Test
    fun `delivery and read receipts skip own messages and deduplicate concurrent calls`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        val room = sampleRoom("chat_1")
        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            mediaWorkDispatcher = testDispatcher
        )
        advanceUntilIdle()

        val messages = listOf(
            sampleMessage("own_1", senderId = "user_a"),
            sampleMessage("peer_unread", senderId = "user_b", deliveredBy = listOf("user_b"), readBy = listOf("user_b")),
            sampleMessage("peer_read", senderId = "user_b", deliveredBy = listOf("user_b", "user_a"), readBy = listOf("user_b", "user_a"))
        )

        vm.markVisibleMessagesDelivered("chat_1", messages, room)
        vm.markVisibleMessagesDelivered("chat_1", messages, room) // duplicate should be skipped
        advanceUntilIdle()

        assertEquals(listOf(listOf("peer_unread")), fake.deliveredMessageBatches)

        vm.markVisibleMessagesRead("chat_1", messages, room)
        vm.markVisibleMessagesRead("chat_1", messages, room) // duplicate should be skipped
        advanceUntilIdle()

        assertEquals(listOf(listOf("peer_unread")), fake.readMessageBatches)
    }

    @Test
    fun `typing indicator throttles heartbeats and auto-stops after idle timeout`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        var now = 10_000L
        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            clockMillis = { now },
            typingIdleTimeoutMs = 1_000L,
            typingHeartbeatIntervalMs = 2_000L
        )
        advanceUntilIdle()

        vm.onComposerTextChanged("chat_1", "H")
        runCurrent()
        // Rapid typing within heartbeat interval should not trigger another Firestore write
        now += 500L
        vm.onComposerTextChanged("chat_1", "He")
        runCurrent()

        assertEquals(listOf("chat_1" to true), fake.typingEvents)

        // Advance past idle timeout so typing automatically clears
        advanceTimeBy(1_100L)
        runCurrent()

        assertEquals(listOf("chat_1" to true, "chat_1" to false), fake.typingEvents)
    }

    @Test
    fun `expired messages are filtered from state and purged in Firestore`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        val now = 2_000_000L
        fake.emitMessages(
            "chat_1",
            listOf(
                sampleMessage("expired_1", text = "Old", expiresAtEpochMs = now - 1_000L),
                sampleMessage("live_1", text = "Active", expiresAtEpochMs = now + 60_000L)
            )
        )

        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            clockMillis = { now },
            mediaWorkDispatcher = testDispatcher
        )

        val msgJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.messagesState.collect {}
        }
        advanceUntilIdle()

        val visible = (vm.messagesState.value as UiState.Success).data
        assertEquals(listOf("live_1"), visible.map { it.id })
        assertEquals(listOf("chat_1" to listOf("expired_1")), fake.purgedBatches)

        msgJob.cancel()
    }

    @Test
    fun `reactions and soft-delete delegate to Firestore data source`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false))
        )
        val msg = sampleMessage("m1")

        vm.toggleReaction("chat_1", msg, "🔥")
        vm.deleteMessage("chat_1", "m1")
        advanceUntilIdle()

        assertEquals(listOf(Triple("chat_1", "m1", "🔥")), fake.reactionToggles)
        assertEquals(listOf("chat_1" to "m1"), fake.deletedMessages)
    }

    @Test
    fun `typingState syncs from Firestore room updates and auto-expires stale typing timestamps`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        var now = 1_700_000_000_000L
        val baseRoom = sampleRoom("chat_1")
        fake.emitChat("chat_1", baseRoom)

        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            clockMillis = { now },
            typingExpiryCheckIntervalMs = 1_000L
        )

        val typingJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.typingState.collect {}
        }
        advanceUntilIdle()

        assertFalse(vm.typingState.value.isOtherTyping)

        // Other participant starts writing in Firestore
        fake.emitChat(
            "chat_1",
            baseRoom.copy(
                typingUids = listOf("user_b"),
                typingTimestamps = mapOf("user_b" to Timestamp(Date(now)))
            )
        )
        runCurrent()

        assertTrue(vm.typingState.value.isOtherTyping)
        assertEquals(listOf("user_b"), vm.typingState.value.activeTyperUids)
        assertEquals("Bob is typing", vm.typingState.value.summaryLabel)

        // Simulate peer disconnecting without clearing typing -> TTL expires automatically
        now += ChatRoom.TYPING_TTL_MS + 1_000L
        advanceTimeBy(1_000L)
        runCurrent()

        assertFalse(vm.typingState.value.isOtherTyping)
        assertTrue(vm.typingState.value.activeTyperUids.isEmpty())

        typingJob.cancel()
    }

    @Test
    fun `typingState excludes blocked users and suppresses outgoing Firestore typing writes when peer is blocked`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        val now = 1_700_000_000_000L
        val blockedFlow = MutableStateFlow(setOf("user_b"))
        val room = sampleRoom("chat_1").copy(
            typingUids = listOf("user_b"),
            typingTimestamps = mapOf("user_b" to Timestamp(Date(now)))
        )
        fake.emitChat("chat_1", room)

        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            blockedUserIdsFlow = blockedFlow,
            clockMillis = { now }
        )

        val chatJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.activeChat.collect {}
        }
        val typingJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.typingState.collect {}
        }
        advanceUntilIdle()

        // Blocked remote peer must not appear in typingState
        assertFalse(vm.typingState.value.isOtherTyping)

        // Typing locally to a blocked peer must not emit Firestore setTyping(true)
        vm.onComposerTextChanged("chat_1", "Hello")
        advanceUntilIdle()
        assertTrue(fake.typingEvents.isEmpty())

        // Unblocking restores live remote typing visibility
        blockedFlow.value = emptySet()
        runCurrent()
        assertTrue(vm.typingState.value.isOtherTyping)
        assertEquals("Bob is typing", vm.typingState.value.summaryLabel)

        chatJob.cancel()
        typingJob.cancel()
    }

    @Test
    fun `sendBitmap uploads image to Firebase Storage and persists download URL in Firestore`() = runTest(testDispatcher) {
        val fakeDb = FakeChatMessageDataSource()
        val fakeStorage = FakeChatMediaStorage()
        val uploadGate = CompletableDeferred<Result<UploadedChatMedia>>()
        fakeStorage.pendingUploadGate = uploadGate
        val room = sampleRoom("chat_1")
        fakeDb.emitChat("chat_1", room)
        fakeDb.emitMessages("chat_1", emptyList())

        val vm = ChatViewModel(
            dataSource = fakeDb,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            mediaStorage = fakeStorage,
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            senderDisplayNameProvider = { "Alice" },
            mediaWorkDispatcher = testDispatcher
        )

        val msgJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.messagesState.collect {}
        }
        advanceUntilIdle()

        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        vm.sendBitmap(room, bitmap, "Sunset view", isAiImage = false)
        runCurrent()

        // While uploading to Firebase Storage, optimistic preview & uploadProgress are exposed
        val optimistic = (vm.messagesState.value as UiState.Success).data
        assertEquals(1, optimistic.size)
        val pendingId = optimistic.first().id
        assertEquals("Sunset view", optimistic.first().text)
        assertTrue(vm.uploadProgress.value.containsKey(pendingId))

        val expectedUrl = "https://firebasestorage.googleapis.com/v0/b/test/o/chat_media%2Fchat_1%2F$pendingId.jpg?alt=media"
        val expectedPath = "chat_media/chat_1/$pendingId.jpg"
        uploadGate.complete(
            Result.success(
                UploadedChatMedia(
                    downloadUrl = expectedUrl,
                    storagePath = expectedPath,
                    sizeBytes = 4096L,
                    mimeType = "image/jpeg"
                )
            )
        )
        advanceUntilIdle()

        // Upload progress cleared and Firestore received the Storage download URL (not Base64)
        assertFalse(vm.uploadProgress.value.containsKey(pendingId))
        val sentRecord = fakeDb.sentMessages.last()
        assertEquals(expectedUrl, sentRecord.mediaUrl)
        assertEquals(expectedPath, sentRecord.mediaStoragePath)
        assertNull(sentRecord.mediaData)
        assertEquals(MessageType.IMAGE, sentRecord.type)

        // Emit persisted Firestore doc and verify cleanup on deleteMessage
        fakeDb.emitMessages(
            "chat_1",
            listOf(
                sampleMessage(
                    id = pendingId,
                    senderId = "user_a",
                    text = "Sunset view"
                ).copy(
                    type = MessageType.IMAGE.wireValue,
                    mediaUrl = expectedUrl,
                    mediaStoragePath = expectedPath
                )
            )
        )
        advanceUntilIdle()

        vm.deleteMessage("chat_1", pendingId)
        advanceUntilIdle()
        assertEquals(listOf(expectedPath), fakeStorage.deletedPaths)

        msgJob.cancel()
    }

    @Test
    fun `sendBitmap rolls back optimistic message and emits error when Firebase Storage upload fails`() = runTest(testDispatcher) {
        val fakeDb = FakeChatMessageDataSource()
        val fakeStorage = FakeChatMediaStorage().apply {
            uploadResult = Result.failure(IllegalStateException("Storage network unavailable"))
        }
        val room = sampleRoom("chat_1")
        fakeDb.emitChat("chat_1", room)
        fakeDb.emitMessages("chat_1", emptyList())

        val vm = ChatViewModel(
            dataSource = fakeDb,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            mediaStorage = fakeStorage,
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            mediaWorkDispatcher = testDispatcher
        )

        val events = mutableListOf<ChatEvent>()
        val msgJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.messagesState.collect {}
        }
        val eventJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.events.collect { events.add(it) }
        }
        advanceUntilIdle()

        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        vm.sendBitmap(room, bitmap, "Should fail", isAiImage = false)
        advanceUntilIdle()

        assertTrue((vm.messagesState.value as UiState.Success).data.isEmpty())
        assertTrue(vm.uploadProgress.value.isEmpty())
        assertTrue(fakeDb.sentMessages.isEmpty())
        assertTrue(events.any { it is ChatEvent.Error && it.message.contains("Storage network unavailable") })

        msgJob.cancel()
        eventJob.cancel()
    }

    @Test
    fun `sendTextMessage triggers server push dispatcher only when Firestore persistence succeeds`() = runTest(testDispatcher) {
        val fakeDb = FakeChatMessageDataSource()
        val room = sampleRoom("chat_1")
        fakeDb.emitChat("chat_1", room)
        fakeDb.emitMessages("chat_1", emptyList())

        val dispatchedPushes = mutableListOf<Triple<String, String, String>>()
        val fakePush = object : PushNotificationDispatcher {
            override suspend fun notifyMessageSent(
                chatId: String,
                messageId: String,
                preview: String,
                messageType: MessageType,
                isEncrypted: Boolean,
                sentAtEpochMs: Long,
                isViewOnce: Boolean
            ) {
                dispatchedPushes.add(Triple(chatId, messageId, preview))
            }
        }

        val vm = ChatViewModel(
            dataSource = fakeDb,
            currentUserId = "user_a",
            initialChatId = "chat_1",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            pushDispatcher = fakePush,
            mediaWorkDispatcher = testDispatcher
        )

        val msgJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.messagesState.collect {}
        }
        advanceUntilIdle()

        vm.sendTextMessage(room, "Hello while backgrounded!")
        advanceUntilIdle()
        assertEquals(1, dispatchedPushes.size)
        assertEquals("chat_1", dispatchedPushes.first().first)
        assertEquals("Hello while backgrounded!", dispatchedPushes.first().third)

        // Failed Firestore send must NOT dispatch a push notification
        fakeDb.sendResult = Result.failure(IllegalStateException("Network offline"))
        vm.sendTextMessage(room, "Unsent message")
        advanceUntilIdle()
        assertEquals(1, dispatchedPushes.size)

        msgJob.cancel()
    }

    @Test
    fun `loadOlderMessages prepends deduplicated older page and disables hasMore on short page`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        val room = sampleRoom("chat_paged")
        val baseTs = 1_700_000_000_000L
        val recentPage = (31..60).map { idx ->
            sampleMessage(
                id = "m_$idx",
                chatId = "chat_paged",
                text = "Msg $idx",
                createdAt = Timestamp(Date(baseTs + idx * 1_000L))
            )
        }
        val olderPage = (21..31).map { idx ->
            // Intentionally include m_31 to verify deduplication by message ID
            sampleMessage(
                id = "m_$idx",
                chatId = "chat_paged",
                text = "Msg $idx",
                createdAt = Timestamp(Date(baseTs + idx * 1_000L))
            )
        }
        fake.emitChat("chat_paged", room)
        fake.emitMessages("chat_paged", recentPage)
        fake.olderPageResults["chat_paged"] = Result.success(olderPage)

        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_paged",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            mediaWorkDispatcher = testDispatcher
        )

        val msgJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.messagesState.collect {}
        }
        advanceUntilIdle()

        assertEquals(30, (vm.messagesState.value as UiState.Success).data.size)
        assertTrue(vm.hasMoreMessages.value)

        vm.loadOlderMessages()
        advanceUntilIdle()

        val combined = (vm.messagesState.value as UiState.Success).data
        assertEquals(40, combined.size)
        assertEquals("m_21", combined.first().id)
        assertEquals("m_60", combined.last().id)
        assertEquals(combined.size, combined.map { it.id }.toSet().size)
        assertFalse(vm.hasMoreMessages.value)
        assertFalse(vm.isLoadingOlder.value)
        assertEquals(1, fake.olderLoadCalls.size)
        assertEquals(baseTs + 31_000L, fake.olderLoadCalls.first().second)

        // Calling again after exhaustion must not trigger another Firestore query
        vm.loadOlderMessages()
        advanceUntilIdle()
        assertEquals(1, fake.olderLoadCalls.size)

        msgJob.cancel()
    }

    @Test
    fun `loadOlderMessages applies exponential backoff after failure`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        var now = 100_000L
        val baseTs = 1_700_000_000_000L
        val recentPage = (1..30).map { idx ->
            sampleMessage(
                id = "m_$idx",
                chatId = "chat_backoff",
                text = "Msg $idx",
                createdAt = Timestamp(Date(baseTs + idx * 1_000L))
            )
        }
        fake.emitMessages("chat_backoff", recentPage)
        fake.olderPageResults["chat_backoff"] = Result.failure(IllegalStateException("Offline"))

        val vm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_backoff",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            clockMillis = { now },
            mediaWorkDispatcher = testDispatcher
        )

        val msgJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.messagesState.collect {}
        }
        advanceUntilIdle()

        vm.loadOlderMessages()
        advanceUntilIdle()
        assertEquals(1, fake.olderLoadCalls.size)

        // Immediate retry within initial 3s backoff (1500 * 2) should be skipped
        now += 1_000L
        vm.loadOlderMessages()
        advanceUntilIdle()
        assertEquals(1, fake.olderLoadCalls.size)

        // After backoff expires, retry is allowed
        now += 2_500L
        vm.loadOlderMessages()
        advanceUntilIdle()
        assertEquals(2, fake.olderLoadCalls.size)

        msgJob.cancel()
    }

    @Test
    fun `reopening chat shows cached messages immediately before remote sync and preserves cache on error`() = runTest(testDispatcher) {
        val fake = FakeChatMessageDataSource()
        fake.emitMessages("chat_cached", listOf(sampleMessage("m1", chatId = "chat_cached", text = "Cached hello")))

        val firstVm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_cached",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            mediaWorkDispatcher = testDispatcher
        )
        val firstJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            firstVm.messagesState.collect {}
        }
        advanceUntilIdle()
        assertEquals(listOf("Cached hello"), (firstVm.messagesState.value as UiState.Success).data.map { it.text })
        firstJob.cancel()

        // Simulate transient error when reopening the same chat in a new ViewModel
        fake.messagesErrorByChat["chat_cached"] = FirebaseFirestoreException(
            "Unavailable",
            FirebaseFirestoreException.Code.UNAVAILABLE
        )
        val reopenedVm = ChatViewModel(
            dataSource = fake,
            currentUserId = "user_a",
            initialChatId = "chat_cached",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            mediaWorkDispatcher = testDispatcher
        )

        // Initial state is immediately UiState.Success from shared cache
        val initial = reopenedVm.messagesState.value
        assertTrue(initial is UiState.Success)
        assertEquals(listOf("Cached hello"), (initial as UiState.Success).data.map { it.text })

        val secondJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            reopenedVm.messagesState.collect {}
        }
        advanceUntilIdle()

        // Transient Firestore failure keeps cached messages visible instead of UiState.Error
        val afterError = reopenedVm.messagesState.value
        assertTrue(afterError is UiState.Success)
        assertEquals(listOf("Cached hello"), (afterError as UiState.Success).data.map { it.text })
        assertFalse(reopenedVm.isSyncing.value)

        secondJob.cancel()
    }

    @Test
    fun sendSticker_builtInAndCustomWebp_reuseMessageTypeImageAndMediaStorage() = runTest(testDispatcher) {
        val fakeDs = FakeChatMessageDataSource()
        val fakeStorage = FakeChatMediaStorage()
        val vm = ChatViewModel(
            dataSource = fakeDs,
            currentUserId = "user_a",
            initialChatId = "chat_sticker",
            privacySettingsFlow = MutableStateFlow(PrivacySettings(e2eeEnabled = false)),
            senderDisplayNameProvider = { "Alice" },
            mediaStorage = fakeStorage,
            mediaWorkDispatcher = testDispatcher
        )
        val room = sampleRoom("chat_sticker")
        fakeDs.emitChat(room.id, room)
        fakeDs.emitMessages(room.id, emptyList())
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.messagesState.collect {}
        }
        advanceUntilIdle()

        // 1. Built-in Romantic & Gifts sticker sends immediately with sticker_ filename
        val builtIn = com.example.data.model.EmojiStickerCatalog.findBuiltInStickerByKey("romantic_kiss")!!
        vm.sendSticker(room, builtIn)
        advanceUntilIdle()

        val firstSent = fakeDs.sentMessages.firstOrNull()
        assertNotNull(firstSent)
        assertEquals(MessageType.IMAGE, firstSent?.type)
        assertEquals("Sweet Kiss", firstSent?.text)
        assertEquals("sticker_romantic_kiss.png", firstSent?.mediaFileName)

        // 2. Custom WebP sticker uploads bytes via ChatMediaStorage preserving mimeType
        val tmpWebp = java.io.File.createTempFile("custom_stk_", ".webp")
        try {
            tmpWebp.writeBytes(byteArrayOf(0x52, 0x49, 0x46, 0x46, 0x00, 0x00, 0x00, 0x00))
            val customSticker = com.example.data.model.StickerItem(
                id = "custom_test123",
                packId = "custom_my_stickers",
                label = "My WebP Sticker",
                localFilePath = tmpWebp.absolutePath,
                mimeType = "image/webp",
                isAnimated = true,
                isCustom = true
            )
            vm.sendSticker(room, customSticker)
            advanceUntilIdle()

            val secondSent = fakeDs.sentMessages.getOrNull(1)
            assertNotNull(secondSent)
            assertEquals(MessageType.IMAGE, secondSent?.type)
            assertEquals("sticker_custom_test123.webp", secondSent?.mediaFileName)
            assertEquals("image/webp", secondSent?.mediaMimeType)
            assertTrue(secondSent?.mediaUrl?.contains("firebasestorage.googleapis.com") == true)
        } finally {
            tmpWebp.delete()
        }

        collectJob.cancel()
    }

    private data class SentMessageRecord(
        val chatId: String,
        val messageId: String,
        val type: MessageType,
        val text: String,
        val mediaData: String?,
        val mediaUrl: String?,
        val mediaStoragePath: String?,
        val mediaFileName: String? = null,
        val mediaMimeType: String? = null,
        val chatPreviewOverride: String? = null
    )

    private class FakeChatMediaStorage : ChatMediaStorage {
        var pendingUploadGate: CompletableDeferred<Result<UploadedChatMedia>>? = null
        var uploadResult: Result<UploadedChatMedia>? = null
        val deletedPaths = mutableListOf<String>()

        override suspend fun uploadChatImage(
            chatId: String,
            messageId: String,
            imageBytes: ByteArray,
            mimeType: String,
            onProgress: (Float) -> Unit
        ): Result<UploadedChatMedia> {
            onProgress(0.5f)
            pendingUploadGate?.let { return it.await() }
            uploadResult?.let { return it }
            val path = "chat_media/$chatId/$messageId.jpg"
            onProgress(1f)
            return Result.success(
                UploadedChatMedia(
                    downloadUrl = "https://firebasestorage.googleapis.com/v0/b/test/o/$path?alt=media",
                    storagePath = path,
                    sizeBytes = imageBytes.size.toLong(),
                    mimeType = mimeType
                )
            )
        }

        override suspend fun deleteMediaByPath(storagePath: String): Result<Unit> {
            deletedPaths.add(storagePath)
            return Result.success(Unit)
        }
    }

    private class FakeChatMessageDataSource : ChatMessageDataSource {
        private val chatFlows = mutableMapOf<String, MutableStateFlow<ChatRoom?>>()
        private val messageFlows = mutableMapOf<String, MutableStateFlow<List<ChatMessage>>>()
        val messagesErrorByChat = mutableMapOf<String, Throwable>()
        val sentMessages = mutableListOf<SentMessageRecord>()

        var pendingSendGate: CompletableDeferred<Result<String>>? = null
        var sendResult: Result<String>? = null

        val markedChatDeliveredIds = mutableListOf<String>()
        val markedChatReadIds = mutableListOf<String>()
        val deliveredMessageBatches = mutableListOf<List<String>>()
        val readMessageBatches = mutableListOf<List<String>>()
        val typingEvents = mutableListOf<Pair<String, Boolean>>()
        val reactionToggles = mutableListOf<Triple<String, String, String>>()
        val deletedMessages = mutableListOf<Pair<String, String>>()
        val purgedBatches = mutableListOf<Pair<String, List<String>>>()
        val olderPageResults = mutableMapOf<String, Result<List<ChatMessage>>>()
        val olderLoadCalls = mutableListOf<Triple<String, Long, Int>>()

        fun emitChat(chatId: String, room: ChatRoom?) {
            chatFlows.getOrPut(chatId) { MutableStateFlow(null) }.value = room
        }

        fun emitMessages(chatId: String, messages: List<ChatMessage>) {
            messageFlows.getOrPut(chatId) { MutableStateFlow(emptyList()) }.value = messages
        }

        override fun observeChat(chatId: String): Flow<ChatRoom?> =
            chatFlows.getOrPut(chatId) { MutableStateFlow(null) }

        override fun observeMessages(chatId: String, userId: String): Flow<List<ChatMessage>> {
            val err = messagesErrorByChat[chatId]
            if (err != null) {
                return flow { throw err }
            }
            return messageFlows.getOrPut(chatId) { MutableStateFlow(emptyList()) }
        }

        override suspend fun loadOlderMessages(
            chatId: String,
            userId: String,
            beforeTimestampMillis: Long,
            limitCount: Int
        ): Result<List<ChatMessage>> {
            olderLoadCalls.add(Triple(chatId, beforeTimestampMillis, limitCount))
            return olderPageResults[chatId] ?: Result.success(emptyList())
        }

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
        ): Result<String> {
            val resolvedId = messageIdOverride ?: "msg_generated"
            sentMessages.add(
                SentMessageRecord(
                    chatId = chatId,
                    messageId = resolvedId,
                    type = type,
                    text = text,
                    mediaData = mediaData,
                    mediaUrl = mediaUrl,
                    mediaStoragePath = mediaStoragePath,
                    mediaFileName = mediaFileName,
                    mediaMimeType = mediaMimeType,
                    chatPreviewOverride = chatPreviewOverride
                )
            )
            val gate = pendingSendGate
            if (gate != null) {
                return gate.await()
            }
            sendResult?.let { return it }
            return Result.success(resolvedId)
        }

        override suspend fun markChatAsDelivered(chatId: String): Result<Unit> {
            markedChatDeliveredIds.add(chatId)
            return Result.success(Unit)
        }

        override suspend fun markChatAsRead(chatId: String): Result<Unit> {
            markedChatReadIds.add(chatId)
            return Result.success(Unit)
        }

        override suspend fun markMessagesDelivered(chatId: String, messageIds: List<String>): Result<Unit> {
            deliveredMessageBatches.add(messageIds)
            return Result.success(Unit)
        }

        override suspend fun markMessagesRead(
            chatId: String,
            messageIds: List<String>,
            alsoRecordDeliveredTimestampIds: Set<String>
        ): Result<Unit> {
            readMessageBatches.add(messageIds)
            return Result.success(Unit)
        }

        override suspend fun setTyping(chatId: String, isTyping: Boolean): Result<Unit> {
            typingEvents.add(chatId to isTyping)
            return Result.success(Unit)
        }

        override suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> {
            reactionToggles.add(Triple(chatId, message.id, emoji))
            return Result.success(Unit)
        }

        override suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> {
            deletedMessages.add(chatId to messageId)
            return Result.success(Unit)
        }

        override suspend fun purgeExpiredMessages(chatId: String, expiredMessageIds: List<String>): Result<Unit> {
            purgedBatches.add(chatId to expiredMessageIds)
            return Result.success(Unit)
        }

        override suspend fun updateDisappearingTimer(
            chatId: String,
            memberUids: List<String>,
            actorName: String,
            durationSeconds: Long
        ): Result<Unit> = Result.success(Unit)
    }
}
