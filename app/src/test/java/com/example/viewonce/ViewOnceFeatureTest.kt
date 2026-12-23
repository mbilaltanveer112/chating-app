package com.example.viewonce

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ChatExtrasStore
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MessageType
import com.example.data.model.PrivacySettings
import com.example.data.model.UserKeyBundle
import com.example.data.repository.ChatMediaStorage
import com.example.data.repository.ChatMessageDataSource
import com.example.data.repository.UploadedChatMedia
import com.example.notifications.PushNotificationDispatcher
import com.example.security.E2eeCryptoManager
import com.example.security.LocalE2eeKeyMaterial
import com.example.security.MessageSecurityBridge
import com.example.ui.viewmodel.ChatViewModel
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ViewOnceFeatureTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun directRoom(id: String = "chat_direct"): ChatRoom = ChatRoom(
        id = id,
        type = "direct",
        title = "Alice",
        memberUids = listOf("user_sender", "user_receiver"),
        memberNames = mapOf("user_sender" to "Sender", "user_receiver" to "Alice")
    )

    private fun groupRoom(id: String = "chat_group"): ChatRoom = ChatRoom(
        id = id,
        type = "group",
        title = "Squad",
        memberUids = listOf("user_sender", "user_bob", "user_carol"),
        memberNames = mapOf("user_sender" to "Sender", "user_bob" to "Bob", "user_carol" to "Carol")
    )

    private fun createViewModel(
        db: InMemoryViewOnceDataSource,
        userId: String,
        chatId: String,
        privacy: PrivacySettings = PrivacySettings(e2eeEnabled = false),
        localMaterial: LocalE2eeKeyMaterial? = null,
        bundles: Map<String, UserKeyBundle> = emptyMap(),
        storage: FakeMediaStorage = FakeMediaStorage(),
        push: RecordingPushDispatcher = RecordingPushDispatcher(),
        bridge: MessageSecurityBridge = MessageSecurityBridge()
    ): ChatViewModel = ChatViewModel(
        dataSource = db,
        currentUserId = userId,
        initialChatId = chatId,
        privacySettingsFlow = MutableStateFlow(privacy),
        localE2eeMaterialFlow = MutableStateFlow(localMaterial),
        keyBundlesFlow = MutableStateFlow(bundles),
        mediaStorage = storage,
        pushDispatcher = push,
        messageSecurityBridge = bridge,
        mediaWorkDispatcher = testDispatcher,
        senderDisplayNameProvider = { userId }
    )

    @Test
    fun photoViewOnce_opensOnlyOnce_andWipesMediaAfterConsumption() = runTest(testDispatcher) {
        val db = InMemoryViewOnceDataSource()
        val storage = FakeMediaStorage()
        val push = RecordingPushDispatcher()
        val room = directRoom()
        db.putChat(room)

        val senderVm = createViewModel(db, "user_sender", room.id, storage = storage, push = push)
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        senderVm.sendBitmap(room, bmp, "secret caption", isAiImage = false, viewOnce = true)
        advanceUntilIdle()

        // Must never upload View Once photo to Firebase Storage / public URL
        assertEquals(0, storage.uploadCount)
        assertEquals(1, db.messages.size)
        val stored = db.messages.values.first()
        assertTrue(stored.viewOnce)
        assertEquals("", stored.mediaUrl)
        assertEquals("", stored.mediaStoragePath)
        assertEquals("", stored.text)
        assertTrue(stored.mediaData.isNotBlank())
        assertEquals("Photo • View Once", push.lastPreview)
        assertTrue(push.lastIsViewOnce)

        // Sender cannot open their own View Once photo
        assertFalse(stored.canOpenViewOnce("user_sender"))
        assertEquals("Photo • View Once", stored.viewOnceUnopenedLabel())

        // Receiver can open exactly once
        assertTrue(stored.canOpenViewOnce("user_receiver"))
        val receiverVm = createViewModel(db, "user_receiver", room.id)
        db.activeUid = "user_receiver"
        var firstAttempt: Result<Boolean>? = null
        receiverVm.consumeViewOnceMessage(room.id, stored.id) { firstAttempt = it }
        advanceUntilIdle()
        assertEquals(Result.success(true), firstAttempt)

        val afterOpen = db.messages[stored.id]!!
        assertTrue(afterOpen.viewOnceExpired)
        assertTrue(afterOpen.hasRecipientConsumedViewOnce("user_receiver"))
        assertEquals("", afterOpen.mediaData)
        assertEquals("", afterOpen.encryptedMediaData)
        assertEquals("", afterOpen.encryptedPayload)
        assertEquals("Opened", afterOpen.viewOnceOpenedLabel())
        assertFalse(afterOpen.canOpenViewOnce("user_receiver"))

        // Reopen is permanently blocked
        var secondAttempt: Result<Boolean>? = null
        receiverVm.consumeViewOnceMessage(room.id, stored.id) { secondAttempt = it }
        advanceUntilIdle()
        assertEquals(Result.success(false), secondAttempt)
    }

    @Test
    fun voiceViewOnce_playsOnlyOnce_blocksReopenAndRedactsPreview() = runTest(testDispatcher) {
        val db = InMemoryViewOnceDataSource()
        val push = RecordingPushDispatcher()
        val room = directRoom()
        db.putChat(room)

        val senderVm = createViewModel(db, "user_sender", room.id, push = push)
        senderVm.sendMediaMessage(
            chat = room,
            type = MessageType.VOICE,
            caption = "whisper",
            mediaData = "AAAA_FAKE_AUDIO",
            mediaFileName = "voice_once.m4a",
            mediaMimeType = "audio/mp4",
            mediaSizeBytes = 123L,
            durationMs = 4500L,
            waveform = listOf(10, 40, 80, 30),
            viewOnce = true
        )
        advanceUntilIdle()

        val stored = db.messages.values.first()
        assertTrue(stored.isViewOnceVoice)
        assertEquals("Voice Message • View Once", stored.viewOnceUnopenedLabel())
        assertEquals("Voice Message • View Once", push.lastPreview)
        assertEquals("", stored.text)
        assertTrue(push.lastIsViewOnce)

        val receiverVm = createViewModel(db, "user_receiver", room.id)
        db.activeUid = "user_receiver"
        var firstPlay: Result<Boolean>? = null
        receiverVm.consumeViewOnceMessage(room.id, stored.id) { firstPlay = it }
        advanceUntilIdle()
        assertEquals(Result.success(true), firstPlay)

        val afterListen = db.messages[stored.id]!!
        assertTrue(afterListen.isViewOnceConsumedFor("user_receiver"))
        assertTrue(afterListen.viewOnceExpired)
        assertEquals("Listened", afterListen.viewOnceOpenedLabel())
        assertEquals("", afterListen.mediaData)
        assertFalse(afterListen.canOpenViewOnce("user_receiver"))

        // Second attempt blocked
        var replayAttempt: Result<Boolean>? = null
        receiverVm.consumeViewOnceMessage(room.id, stored.id) { replayAttempt = it }
        advanceUntilIdle()
        assertEquals(Result.success(false), replayAttempt)
    }

    @Test
    fun groupChat_eachRecipientConsumesIndependently_wipesOnlyAfterAllConsume() = runTest(testDispatcher) {
        val db = InMemoryViewOnceDataSource()
        val room = groupRoom()
        db.putChat(room)

        val senderVm = createViewModel(db, "user_sender", room.id)
        val bmp = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        senderVm.sendBitmap(room, bmp, "", isAiImage = false, viewOnce = true)
        advanceUntilIdle()

        val msg = db.messages.values.first()
        assertTrue(msg.canOpenViewOnce("user_bob"))
        assertTrue(msg.canOpenViewOnce("user_carol"))

        // Bob opens first
        db.activeUid = "user_bob"
        val bobRes = db.consumeViewOnceMessage(room.id, msg.id)
        assertEquals(Result.success(true), bobRes)

        val afterBob = db.messages[msg.id]!!
        assertFalse(afterBob.viewOnceExpired)
        assertTrue(afterBob.mediaData.isNotBlank()) // Still available for Carol!
        assertFalse(afterBob.canOpenViewOnce("user_bob"))
        assertTrue(afterBob.canOpenViewOnce("user_carol"))
        assertEquals("Opened (1/2)", afterBob.viewOnceStatusLabelForSender())

        // Bob cannot reopen
        assertEquals(Result.success(false), db.consumeViewOnceMessage(room.id, msg.id))

        // Carol opens next — now ALL recipients have consumed so media payload must be wiped
        db.activeUid = "user_carol"
        val carolRes = db.consumeViewOnceMessage(room.id, msg.id)
        assertEquals(Result.success(true), carolRes)

        val afterAll = db.messages[msg.id]!!
        assertTrue(afterAll.viewOnceExpired)
        assertEquals("", afterAll.mediaData)
        assertEquals("Opened", afterAll.viewOnceStatusLabelForSender())
        assertFalse(afterAll.canOpenViewOnce("user_carol"))
    }

    @Test
    fun consumedState_survivesRestartAndRelogin_viaFirestoreAndDataStore() = runTest(testDispatcher) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = ChatExtrasStore(context)
        val db = InMemoryViewOnceDataSource()
        val room = directRoom()
        db.putChat(room)

        val msg = ChatMessage(
            id = "msg_vo_persist",
            chatId = room.id,
            senderId = "user_sender",
            memberUids = room.memberUids,
            type = MessageType.VOICE.wireValue,
            mediaData = "AAAA",
            viewOnce = true
        )
        db.messages[msg.id] = msg

        db.activeUid = "user_receiver"
        assertEquals(Result.success(true), db.consumeViewOnceMessage(room.id, msg.id))
        store.markViewOnceConsumed("user_receiver", msg.id)

        // Simulate app restart with a brand new ViewModel instance + fresh DataStore observation
        val restartedVm = createViewModel(db, "user_receiver", room.id)
        val extrasAfterRestart = store.observe("user_receiver").first()
        assertTrue(extrasAfterRestart.consumedViewOnceMessageIds.contains(msg.id))
        assertTrue(db.messages[msg.id]!!.isViewOnceConsumedFor("user_receiver", extrasAfterRestart.consumedViewOnceMessageIds))

        var retryOpen: Result<Boolean>? = null
        restartedVm.consumeViewOnceMessage(room.id, msg.id) { retryOpen = it }
        advanceUntilIdle()
        assertEquals(Result.success(false), retryOpen)
    }

    @Test
    fun networkFailure_doesNotMarkViewOnceAsConsumed() = runTest(testDispatcher) {
        val db = InMemoryViewOnceDataSource()
        val room = directRoom()
        db.putChat(room)

        val msg = ChatMessage(
            id = "msg_vo_offline",
            chatId = room.id,
            senderId = "user_sender",
            memberUids = room.memberUids,
            type = MessageType.IMAGE.wireValue,
            mediaData = "BASE64_PHOTO",
            viewOnce = true
        )
        db.messages[msg.id] = msg
        db.activeUid = "user_receiver"
        db.nextConsumeError = IOException("Network unavailable")

        val vm = createViewModel(db, "user_receiver", room.id)
        var failedResult: Result<Boolean>? = null
        vm.consumeViewOnceMessage(room.id, msg.id) { failedResult = it }
        advanceUntilIdle()

        assertNotNull(failedResult)
        assertTrue(failedResult!!.isFailure)

        val stillUnopened = db.messages[msg.id]!!
        assertFalse(stillUnopened.viewOnceExpired)
        assertFalse(stillUnopened.hasRecipientConsumedViewOnce("user_receiver"))
        assertEquals("BASE64_PHOTO", stillUnopened.mediaData)
        assertTrue(stillUnopened.canOpenViewOnce("user_receiver"))
    }

    @Test
    fun normalPhotoAndVoice_remainUnchanged() = runTest(testDispatcher) {
        val db = InMemoryViewOnceDataSource()
        val storage = FakeMediaStorage()
        val room = directRoom()
        db.putChat(room)

        val vm = createViewModel(db, "user_sender", room.id, storage = storage)
        val bmp = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        vm.sendBitmap(room, bmp, "Normal sunset", isAiImage = false, viewOnce = false)
        vm.sendMediaMessage(
            chat = room,
            type = MessageType.VOICE,
            caption = "Voice note",
            mediaData = "NORMAL_AUDIO",
            mediaFileName = "voice_note.m4a",
            mediaMimeType = "audio/mp4",
            durationMs = 3000L,
            viewOnce = false
        )
        advanceUntilIdle()

        assertEquals(1, storage.uploadCount)
        val normalPhoto = db.messages.values.first { it.messageType == MessageType.IMAGE }
        val normalVoice = db.messages.values.first { it.messageType == MessageType.VOICE }
        assertFalse(normalPhoto.viewOnce)
        assertEquals("Normal sunset", normalPhoto.text)
        assertTrue(normalPhoto.mediaUrl.isNotBlank())
        assertFalse(normalVoice.viewOnce)
        assertEquals("NORMAL_AUDIO", normalVoice.mediaData)
    }

    @Test
    fun e2eeEncryption_andForwardBlocking_andCacheEviction_workForViewOnce() = runTest(testDispatcher) {
        val senderMat = E2eeCryptoManager.generateLocalKeyMaterial("user_sender", keyVersion = 1)
        val receiverMat = E2eeCryptoManager.generateLocalKeyMaterial("user_receiver", keyVersion = 1)
        val bundles = mapOf(
            "user_sender" to senderMat.toPublicKeyBundle(),
            "user_receiver" to receiverMat.toPublicKeyBundle()
        )
        val db = InMemoryViewOnceDataSource()
        val bridge = MessageSecurityBridge()
        val room = directRoom()
        db.putChat(room)

        val senderVm = createViewModel(
            db = db,
            userId = "user_sender",
            chatId = room.id,
            privacy = PrivacySettings(e2eeEnabled = true),
            localMaterial = senderMat,
            bundles = bundles,
            bridge = bridge
        )
        senderVm.sendMediaMessage(
            chat = room,
            type = MessageType.VOICE,
            caption = "Secret voice",
            mediaData = "SECRET_E2EE_AUDIO",
            mediaFileName = "voice_once.m4a",
            mediaMimeType = "audio/mp4",
            durationMs = 2000L,
            viewOnce = true
        )
        advanceUntilIdle()

        val encryptedMsg = db.messages.values.first()
        assertTrue(encryptedMsg.isEncrypted)
        assertTrue(encryptedMsg.viewOnce)
        assertEquals("", encryptedMsg.mediaData) // Ciphertext only at rest!
        assertTrue(encryptedMsg.encryptedMediaData.isNotBlank())
        assertEquals("", encryptedMsg.mediaUrl)

        // Receiver decrypts properly via existing E2EE bridge
        val decryptedList = bridge.decryptMessagesForDisplay(
            messages = listOf(encryptedMsg),
            currentUid = "user_receiver",
            localMaterial = receiverMat,
            keyBundles = bundles
        )
        assertEquals("SECRET_E2EE_AUDIO", decryptedList.first().mediaData)
        assertEquals("", decryptedList.first().decryptionError)

        // Forwarding a View Once message is strictly blocked
        senderVm.setForwardingMessage(encryptedMsg)
        senderVm.forwardMessageTo(groupRoom())
        advanceUntilIdle()
        assertEquals(1, db.messages.size) // Still only the original message

        // Evicting cache clears plaintext RAM copy once consumed/expired
        bridge.evictMessage(encryptedMsg.id)
        val expired = encryptedMsg.copy(
            viewOnceExpired = true,
            encryptedMediaData = "",
            encryptedPayload = "",
            wrappedKeys = emptyMap()
        )
        val afterEvict = bridge.decryptMessagesForDisplay(
            messages = listOf(expired),
            currentUid = "user_receiver",
            localMaterial = receiverMat,
            keyBundles = bundles
        )
        assertEquals("", afterEvict.first().mediaData)
        assertNull(afterEvict.first().mediaUrl.takeIf { it.isNotBlank() })
    }

    private class RecordingPushDispatcher : PushNotificationDispatcher {
        var lastPreview: String = ""
        var lastIsViewOnce: Boolean = false

        override suspend fun notifyMessageSent(
            chatId: String,
            messageId: String,
            preview: String,
            messageType: MessageType,
            isEncrypted: Boolean,
            sentAtEpochMs: Long,
            isViewOnce: Boolean
        ) {
            lastPreview = preview
            lastIsViewOnce = isViewOnce
        }
    }

    private class FakeMediaStorage : ChatMediaStorage {
        var uploadCount = 0

        override suspend fun uploadChatImage(
            chatId: String,
            messageId: String,
            imageBytes: ByteArray,
            mimeType: String,
            onProgress: (Float) -> Unit
        ): Result<UploadedChatMedia> {
            uploadCount += 1
            onProgress(1f)
            return Result.success(
                UploadedChatMedia(
                    downloadUrl = "https://storage.example/$chatId/$messageId.jpg",
                    storagePath = "chat_media/$chatId/$messageId.jpg",
                    sizeBytes = imageBytes.size.toLong(),
                    mimeType = mimeType
                )
            )
        }

        override suspend fun deleteMediaByPath(storagePath: String): Result<Unit> = Result.success(Unit)
    }

    private class InMemoryViewOnceDataSource : ChatMessageDataSource {
        var activeUid: String = "user_sender"
        var nextConsumeError: Throwable? = null
        private val chats = mutableMapOf<String, MutableStateFlow<ChatRoom?>>()
        val messages = linkedMapOf<String, ChatMessage>()
        private val messagesFlow = MutableStateFlow<List<ChatMessage>>(emptyList())

        fun putChat(room: ChatRoom) {
            chats[room.id] = MutableStateFlow(room)
        }

        override fun observeChat(chatId: String): Flow<ChatRoom?> =
            chats[chatId] ?: MutableStateFlow(null)

        override fun observeMessages(chatId: String, userId: String): Flow<List<ChatMessage>> =
            messagesFlow.map { list -> list.filter { it.chatId == chatId } }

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
            val id = messageIdOverride ?: "msg_${messages.size + 1}"
            val msg = ChatMessage(
                id = id,
                chatId = chatId,
                senderId = activeUid,
                senderName = senderName,
                memberUids = memberUids,
                type = type.wireValue,
                text = text,
                mediaData = mediaData.orEmpty(),
                mediaUrl = mediaUrl.orEmpty(),
                mediaStoragePath = mediaStoragePath.orEmpty(),
                mediaFileName = mediaFileName.orEmpty(),
                mediaMimeType = mediaMimeType.orEmpty(),
                mediaSizeBytes = mediaSizeBytes ?: 0L,
                durationMs = durationMs ?: 0L,
                waveform = waveform.orEmpty(),
                isEncrypted = isEncrypted,
                encryptionVersion = encryptionVersion,
                encryptedPayload = encryptedPayload.orEmpty(),
                encryptedMediaData = encryptedMediaData.orEmpty(),
                wrappedKeys = wrappedKeys.orEmpty(),
                expiresAtEpochMs = expiresAtEpochMs,
                viewOnce = viewOnce,
                createdAt = Timestamp.now()
            )
            messages[id] = msg
            messagesFlow.value = messages.values.toList()
            return Result.success(id)
        }

        override suspend fun consumeViewOnceMessage(chatId: String, messageId: String): Result<Boolean> {
            nextConsumeError?.let { err ->
                nextConsumeError = null
                return Result.failure(err)
            }
            val msg = messages[messageId] ?: return Result.success(false)
            if (!msg.viewOnce || msg.deleted || msg.viewOnceExpired) return Result.success(false)
            if (msg.senderId == activeUid || !msg.memberUids.contains(activeUid)) return Result.success(false)
            if (msg.viewOnceOpenedByUids.contains(activeUid)) return Result.success(false)

            val nextOpened = (msg.viewOnceOpenedByUids + activeUid).distinct()
            val expectedRecipients = msg.expectedViewOnceRecipientUids()
            val allConsumed = expectedRecipients.isNotEmpty() && expectedRecipients.all { nextOpened.contains(it) }
            val updated = if (allConsumed) {
                msg.copy(
                    viewOnceOpenedByUids = nextOpened,
                    viewOnceOpenedTimestamps = msg.viewOnceOpenedTimestamps + (activeUid to Timestamp.now()),
                    viewOnceExpired = true,
                    mediaData = "",
                    mediaUrl = "",
                    mediaStoragePath = "",
                    encryptedPayload = "",
                    encryptedMediaData = "",
                    wrappedKeys = emptyMap()
                )
            } else {
                msg.copy(
                    viewOnceOpenedByUids = nextOpened,
                    viewOnceOpenedTimestamps = msg.viewOnceOpenedTimestamps + (activeUid to Timestamp.now())
                )
            }
            messages[messageId] = updated
            messagesFlow.value = messages.values.toList()
            return Result.success(true)
        }

        override suspend fun markChatAsDelivered(chatId: String): Result<Unit> = Result.success(Unit)
        override suspend fun markChatAsRead(chatId: String): Result<Unit> = Result.success(Unit)
        override suspend fun markMessagesDelivered(chatId: String, messageIds: List<String>): Result<Unit> = Result.success(Unit)
        override suspend fun markMessagesRead(chatId: String, messageIds: List<String>, alsoRecordDeliveredTimestampIds: Set<String>): Result<Unit> = Result.success(Unit)
        override suspend fun setTyping(chatId: String, isTyping: Boolean): Result<Unit> = Result.success(Unit)
        override suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> = Result.success(Unit)
        override suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> = Result.success(Unit)
        override suspend fun purgeExpiredMessages(chatId: String, expiredMessageIds: List<String>): Result<Unit> = Result.success(Unit)
        override suspend fun updateDisappearingTimer(chatId: String, memberUids: List<String>, actorName: String, durationSeconds: Long): Result<Unit> = Result.success(Unit)
    }
}
