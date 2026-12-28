package com.example.data.repository

import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MessageType
import kotlinx.coroutines.flow.Flow

/**
 * Abstraction for real-time Firestore conversation and message persistence,
 * enabling clean constructor injection and deterministic unit testing for [com.example.ui.viewmodel.ChatViewModel].
 */
interface ChatMessageDataSource {
    fun observeChat(chatId: String): Flow<ChatRoom?>

    fun observeMessages(chatId: String, userId: String): Flow<List<ChatMessage>>

    fun observeRecentMessages(
        chatId: String,
        userId: String,
        limitCount: Int = DEFAULT_PAGE_SIZE
    ): Flow<List<ChatMessage>> = observeMessages(chatId, userId)

    suspend fun loadOlderMessages(
        chatId: String,
        userId: String,
        beforeTimestampMillis: Long,
        limitCount: Int = DEFAULT_PAGE_SIZE
    ): Result<List<ChatMessage>> = Result.success(emptyList())

    suspend fun sendMessage(
        chatId: String,
        memberUids: List<String>,
        senderName: String,
        type: MessageType,
        text: String = "",
        mediaData: String? = null,
        mediaUrl: String? = null,
        mediaStoragePath: String? = null,
        mediaFileName: String? = null,
        mediaMimeType: String? = null,
        mediaSizeBytes: Long? = null,
        durationMs: Long? = null,
        waveform: List<Int>? = null,
        replyTo: ChatMessage? = null,
        forwardedFrom: String? = null,
        messageIdOverride: String? = null,
        isEncrypted: Boolean = false,
        encryptionVersion: Int = 0,
        encryptedPayload: String? = null,
        encryptedMediaData: String? = null,
        wrappedKeys: Map<String, Map<String, String>>? = null,
        expiresAtEpochMs: Long = 0L,
        systemEventType: String? = null,
        screenshotActorId: String? = null,
        chatPreviewOverride: String? = null,
        viewOnce: Boolean = false
    ): Result<String>

    /**
     * Atomically marks a View Once message as opened/listened by the current signed-in recipient.
     * Returns Result.success(true) if newly consumed by this call, Result.success(false) if it
     * was already consumed/unavailable, or Result.failure(...) on network/auth/permission errors.
     */
    suspend fun consumeViewOnceMessage(
        chatId: String,
        messageId: String
    ): Result<Boolean> = Result.failure(UnsupportedOperationException("View once unavailable"))

    suspend fun markChatAsDelivered(chatId: String): Result<Unit>

    suspend fun markChatAsRead(chatId: String): Result<Unit>

    suspend fun markMessagesDelivered(chatId: String, messageIds: List<String>): Result<Unit>

    suspend fun markMessagesRead(
        chatId: String,
        messageIds: List<String>,
        alsoRecordDeliveredTimestampIds: Set<String> = emptySet()
    ): Result<Unit>

    suspend fun setTyping(chatId: String, isTyping: Boolean): Result<Unit>

    suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit>

    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit>

    suspend fun deleteMessageForMe(chatId: String, messageId: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Delete for me unavailable"))

    suspend fun editMessage(
        chatId: String,
        messageId: String,
        newText: String,
        encryptedPayload: String? = null,
        wrappedKeys: Map<String, Map<String, String>>? = null
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Editing unavailable"))

    suspend fun purgeExpiredMessages(chatId: String, expiredMessageIds: List<String>): Result<Unit>

    suspend fun updateDisappearingTimer(
        chatId: String,
        memberUids: List<String>,
        actorName: String,
        durationSeconds: Long
    ): Result<Unit>

    suspend fun sendPoll(
        chatId: String,
        memberUids: List<String>,
        senderName: String,
        question: String,
        options: List<String>,
        allowMultiple: Boolean = false
    ): Result<String> = Result.failure(UnsupportedOperationException("Polls unavailable"))

    suspend fun votePoll(
        chatId: String,
        messageId: String,
        selectedIndices: Set<Int>
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Polls unavailable"))

    companion object {
        const val DEFAULT_PAGE_SIZE = 30
    }
}
