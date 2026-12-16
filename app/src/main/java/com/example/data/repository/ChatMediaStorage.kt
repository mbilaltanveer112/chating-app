package com.example.data.repository

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Metadata returned after successfully uploading a chat image to Firebase Cloud Storage.
 */
data class UploadedChatMedia(
    val downloadUrl: String,
    val storagePath: String,
    val sizeBytes: Long,
    val mimeType: String
)

/**
 * Abstraction for uploading and cleaning up chat media blobs in Cloud Storage,
 * allowing deterministic unit testing without live network calls.
 */
interface ChatMediaStorage {
    suspend fun uploadChatImage(
        chatId: String,
        messageId: String,
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg",
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedChatMedia>

    suspend fun deleteMediaByPath(storagePath: String): Result<Unit>
}

/**
 * Firebase Cloud Storage implementation storing chat images under
 * `chat_media/{chatId}/{messageId}.jpg` and returning HTTPS download URLs
 * suitable for Firestore message documents and Coil rendering.
 */
class FirebaseChatStorageRepository(
    private val storageProvider: () -> FirebaseStorage = { Firebase.storage },
    private val authProvider: () -> FirebaseAuth = { Firebase.auth }
) : ChatMediaStorage {

    override suspend fun uploadChatImage(
        chatId: String,
        messageId: String,
        imageBytes: ByteArray,
        mimeType: String,
        onProgress: (Float) -> Unit
    ): Result<UploadedChatMedia> = runCatching {
        val uid = authProvider().currentUser?.uid
            ?: throw IllegalStateException("Please sign in before sending images.")
        require(chatId.isNotBlank()) { "Chat ID cannot be blank" }
        require(messageId.isNotBlank()) { "Message ID cannot be blank" }
        require(imageBytes.isNotEmpty()) { "Selected image is empty" }
        require(imageBytes.size <= MAX_UPLOAD_BYTES) {
            "Image exceeds the maximum upload size of ${MAX_UPLOAD_BYTES / (1024 * 1024)} MB"
        }

        val extension = when {
            mimeType.equals("image/png", ignoreCase = true) -> "png"
            mimeType.equals("image/webp", ignoreCase = true) -> "webp"
            else -> "jpg"
        }
        val cleanChatId = sanitizePathSegment(chatId)
        val cleanMessageId = sanitizePathSegment(messageId)
        val storagePath = "chat_media/$cleanChatId/$cleanMessageId.$extension"
        val ref = storageProvider().reference.child(storagePath)

        val metadata = StorageMetadata.Builder()
            .setContentType(mimeType.ifBlank { "image/jpeg" })
            .setCustomMetadata("chatId", cleanChatId)
            .setCustomMetadata("messageId", cleanMessageId)
            .setCustomMetadata("senderId", uid)
            .build()

        onProgress(0.05f)
        val uploadTask = ref.putBytes(imageBytes, metadata)
        uploadTask.addOnProgressListener { snapshot ->
            val total = snapshot.totalByteCount
            if (total > 0L) {
                val fraction = (snapshot.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0.05f, 0.95f)
                onProgress(fraction)
            }
        }
        uploadTask.await()
        val downloadUrl = ref.downloadUrl.await().toString()
        onProgress(1f)

        UploadedChatMedia(
            downloadUrl = downloadUrl,
            storagePath = storagePath,
            sizeBytes = imageBytes.size.toLong(),
            mimeType = mimeType.ifBlank { "image/jpeg" }
        )
    }.onFailure { e ->
        if (e is CancellationException) throw e
    }

    override suspend fun deleteMediaByPath(storagePath: String): Result<Unit> = runCatching {
        if (storagePath.isBlank()) return@runCatching Unit
        storageProvider().reference.child(storagePath).delete().await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
    }

    private fun sanitizePathSegment(segment: String): String =
        segment.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(128)

    companion object {
        const val MAX_UPLOAD_BYTES = 10 * 1024 * 1024 // 10 MB
    }
}
