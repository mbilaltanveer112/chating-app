package com.example.security

import com.example.data.model.ChatMessage
import com.example.data.model.UserKeyBundle
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory decrypted message cache and batch-decryption helper for ChatMessage streams.
 * Prevents repeated ECDH/AES-GCM work on UI recompositions without persisting plaintext on disk.
 */
class MessageSecurityBridge {

    private val decryptedCache = ConcurrentHashMap<String, DecryptedMessageContent>()

    fun decryptMessagesForDisplay(
        messages: List<ChatMessage>,
        currentUid: String,
        localMaterial: LocalE2eeKeyMaterial?,
        keyBundles: Map<String, UserKeyBundle>,
        materialsByFingerprint: Map<String, LocalE2eeKeyMaterial> = emptyMap()
    ): List<ChatMessage> {
        if (messages.isEmpty()) return messages
        val allMaterials = buildMap {
            putAll(materialsByFingerprint)
            if (localMaterial != null) {
                put(localMaterial.keyFingerprint, localMaterial)
            }
        }
        return messages.map { msg ->
            if (msg.deleted) {
                return@map msg.copy(decryptionError = "")
            }
            if (msg.viewOnce && msg.viewOnceExpired) {
                evictMessage(msg.id)
                return@map msg.copy(
                    text = "",
                    mediaData = "",
                    mediaUrl = "",
                    encryptedMediaDescriptor = null,
                    decryptionError = ""
                )
            }
            if (msg.isUnrecoverableLegacy) {
                return@map msg.copy(
                    isEncrypted = true,
                    text = "",
                    decryptionError = "Cannot decrypt: original encryption key is unavailable."
                )
            }
            if (msg.isServerManagedEncrypted) {
                val serverCacheKey = "srv|${msg.id}|${msg.serverKeyId}|${msg.serverEncryptedPayload.hashCode()}"
                val cachedServer = decryptedCache[serverCacheKey]
                if (cachedServer != null) {
                    return@map msg.copy(
                        isEncrypted = true,
                        text = cachedServer.text,
                        mediaData = cachedServer.mediaData.ifBlank { msg.mediaData },
                        replyToPreview = cachedServer.replyToPreview.ifBlank { msg.replyToPreview },
                        decryptionError = ""
                    )
                }
                val sessionFallback = sentInSessionCache[msg.id]
                if (sessionFallback != null) {
                    return@map msg.copy(
                        isEncrypted = true,
                        text = sessionFallback.text,
                        mediaData = sessionFallback.mediaData.ifBlank { msg.mediaData },
                        replyToPreview = sessionFallback.replyToPreview.ifBlank { msg.replyToPreview },
                        decryptionError = ""
                    )
                }
                return@map msg.copy(
                    isEncrypted = true,
                    text = "",
                    decryptionError = "Decrypting message..."
                )
            }
            val effectivelyEncrypted = msg.isEncrypted ||
                (msg.encryptedPayload.isNotBlank() && msg.wrappedKeys.isNotEmpty())
            if (!effectivelyEncrypted) {
                return@map msg.copy(decryptionError = "")
            }

            val wrappedEntry = msg.wrappedKeys[currentUid]
            val targetRkf = wrappedEntry?.get("rkf").orEmpty()
            val cacheKey = "${msg.id}|${msg.updatedAt?.seconds ?: 0L}|${msg.encryptedPayload.hashCode()}|$currentUid|$targetRkf"
            val cached = decryptedCache[cacheKey]
            if (cached != null) {
                return@map msg.copy(
                    isEncrypted = true,
                    text = cached.text,
                    mediaData = cached.mediaData.ifBlank { msg.mediaData },
                    replyToPreview = cached.replyToPreview.ifBlank { msg.replyToPreview },
                    encryptedMediaDescriptor = cached.storageMediaDescriptor,
                    decryptionError = ""
                )
            }

            if (allMaterials.isEmpty()) {
                return@map msg.copy(
                    isEncrypted = true,
                    text = "",
                    decryptionError = "Initializing legacy encryption keys..."
                )
            }

            val senderBundle = keyBundles[msg.senderId]
            val candidateMaterials = buildList {
                if (targetRkf.isNotBlank()) {
                    allMaterials[targetRkf]?.let { add(it) }
                }
                if (localMaterial != null && allMaterials[targetRkf] != localMaterial) {
                    add(localMaterial)
                }
                allMaterials.values.forEach { mat ->
                    if (!contains(mat)) add(mat)
                }
            }

            var decrypted: DecryptedMessageContent? = null
            for (candidate in candidateMaterials) {
                decrypted = E2eeCryptoManager.decryptForCurrentUser(
                    chatId = msg.chatId,
                    messageId = msg.id,
                    senderId = msg.senderId,
                    currentMaterial = candidate,
                    senderBundle = senderBundle,
                    encryptedPayload = msg.encryptedPayload,
                    encryptedMediaData = msg.encryptedMediaData,
                    wrappedKeys = msg.wrappedKeys
                )
                if (decrypted != null) break
            }

            if (decrypted != null) {
                if (decryptedCache.size > MAX_CACHE_ENTRIES) {
                    decryptedCache.clear()
                }
                decryptedCache[cacheKey] = decrypted
                msg.copy(
                    isEncrypted = true,
                    text = decrypted.text,
                    mediaData = decrypted.mediaData.ifBlank { msg.mediaData },
                    replyToPreview = decrypted.replyToPreview.ifBlank { msg.replyToPreview },
                    encryptedMediaDescriptor = decrypted.storageMediaDescriptor,
                    decryptionError = ""
                )
            } else {
                val sessionFallback = sentInSessionCache[msg.id]
                if (sessionFallback != null) {
                    msg.copy(
                        isEncrypted = true,
                        text = sessionFallback.text,
                        mediaData = sessionFallback.mediaData.ifBlank { msg.mediaData },
                        replyToPreview = sessionFallback.replyToPreview.ifBlank { msg.replyToPreview },
                        encryptedMediaDescriptor = sessionFallback.storageMediaDescriptor,
                        decryptionError = ""
                    )
                } else {
                    msg.copy(
                        isEncrypted = true,
                        text = "",
                        encryptedMediaDescriptor = null,
                        decryptionError = "Encrypted on another device or previous session."
                    )
                }
            }
        }
    }

    private val sentInSessionCache = ConcurrentHashMap<String, DecryptedMessageContent>()

    fun cacheSentMessage(
        messageId: String,
        text: String,
        mediaData: String = "",
        replyToPreview: String = "",
        storageMediaDescriptor: EncryptedMediaDescriptor? = null
    ) {
        if (messageId.isBlank()) return
        if (sentInSessionCache.size > MAX_CACHE_ENTRIES) {
            sentInSessionCache.clear()
        }
        sentInSessionCache[messageId] = DecryptedMessageContent(
            text = text,
            mediaData = mediaData,
            replyToPreview = replyToPreview,
            storageMediaDescriptor = storageMediaDescriptor
        )
    }

    fun cacheServerDecryptedMessage(
        message: ChatMessage,
        text: String,
        mediaData: String = "",
        replyToPreview: String = ""
    ) {
        if (message.id.isBlank()) return
        if (decryptedCache.size > MAX_CACHE_ENTRIES) {
            decryptedCache.clear()
        }
        val serverCacheKey = "srv|${message.id}|${message.serverKeyId}|${message.serverEncryptedPayload.hashCode()}"
        decryptedCache[serverCacheKey] = DecryptedMessageContent(
            text = text,
            mediaData = mediaData,
            replyToPreview = replyToPreview
        )
    }

    fun hasCachedServerMessage(message: ChatMessage): Boolean {
        val serverCacheKey = "srv|${message.id}|${message.serverKeyId}|${message.serverEncryptedPayload.hashCode()}"
        return decryptedCache.containsKey(serverCacheKey) || sentInSessionCache.containsKey(message.id)
    }

    fun evictMessage(messageId: String) {
        if (messageId.isBlank()) return
        sentInSessionCache.remove(messageId)
        val keysToRemove = decryptedCache.keys.filter { key ->
            key.startsWith("$messageId|") || key.startsWith("srv|$messageId|")
        }
        keysToRemove.forEach { decryptedCache.remove(it) }
        EncryptedMediaLoader.evictMessage(messageId)
    }

    fun clearCache() {
        decryptedCache.clear()
        sentInSessionCache.clear()
        EncryptedMediaLoader.clearMemoryCache()
    }

    private companion object {
        const val MAX_CACHE_ENTRIES = 600
    }
}
