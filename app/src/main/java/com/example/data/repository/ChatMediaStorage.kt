package com.example.data.repository

import com.example.security.EncryptedMediaCrypto
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Thrown when Firebase Cloud Storage returns 404 / bucket-not-found (-13010 / -13011),
 * signaling callers to fall back to inline compressed media storage in Firestore.
 */
class StorageBucketUnavailableException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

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
    fun isStorageAvailable(): Boolean = true

    suspend fun uploadChatImage(
        chatId: String,
        messageId: String,
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg",
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedChatMedia>

    suspend fun uploadChatImage(
        chatId: String,
        messageId: String,
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg",
        memberUids: List<String>,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedChatMedia> = uploadChatImage(
        chatId = chatId,
        messageId = messageId,
        imageBytes = imageBytes,
        mimeType = mimeType,
        memberUids = memberUids,
        isEncryptedCiphertext = false,
        onProgress = onProgress
    )

    suspend fun uploadChatImage(
        chatId: String,
        messageId: String,
        imageBytes: ByteArray,
        mimeType: String = "image/jpeg",
        memberUids: List<String>,
        isEncryptedCiphertext: Boolean,
        onProgress: (Float) -> Unit = {}
    ): Result<UploadedChatMedia> = uploadChatImage(
        chatId = chatId,
        messageId = messageId,
        imageBytes = imageBytes,
        mimeType = mimeType,
        onProgress = onProgress
    )

    suspend fun deleteMediaByPath(storagePath: String): Result<Unit>
}

/**
 * Firebase Cloud Storage implementation storing chat images under
 * `chat_media/{chatId}/{messageId}.jpg` and returning HTTPS download URLs
 * suitable for Firestore message documents and Coil rendering.
 *
 * Probes bucket existence via a lightweight REST check before starting an UploadTask
 * so unprovisioned buckets fall back silently to inline Base64 without logging
 * internal Firebase `E/StorageException` 404 errors.
 */
class FirebaseChatStorageRepository(
    private val storageProvider: () -> FirebaseStorage = { Firebase.storage },
    private val authProvider: () -> FirebaseAuth = { Firebase.auth }
) : ChatMediaStorage {

    override fun isStorageAvailable(): Boolean =
        System.currentTimeMillis() >= sharedBucketUnavailableUntilMs

    private suspend fun ensureBucketProvisioned(storage: FirebaseStorage): Boolean {
        val now = System.currentTimeMillis()
        if (now < sharedBucketUnavailableUntilMs) return false
        if (now < sharedBucketVerifiedUntilMs) return true

        val rawBucket = storage.reference.bucket.trim()
        if (rawBucket.isBlank()) {
            sharedBucketUnavailableUntilMs = now + BUCKET_RETRY_COOLDOWN_MS
            return false
        }

        val probeStatus = withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val encodedBucket = URLEncoder.encode(rawBucket, "UTF-8")
                val url = URL("https://firebasestorage.googleapis.com/v0/b/$encodedBucket/o?maxResults=1")
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 4_000
                    readTimeout = 4_000
                    instanceFollowRedirects = true
                }
                conn.responseCode
            } catch (_: Exception) {
                // Network hiccup: don't permanently assume bucket is missing; let upload try or fail naturally
                -1
            } finally {
                conn?.disconnect()
            }
        }

        return when (probeStatus) {
            404 -> {
                sharedBucketUnavailableUntilMs = System.currentTimeMillis() + BUCKET_RETRY_COOLDOWN_MS
                false
            }
            200, 401, 403 -> {
                sharedBucketVerifiedUntilMs = System.currentTimeMillis() + BUCKET_RETRY_COOLDOWN_MS
                true
            }
            else -> true
        }
    }

    override suspend fun uploadChatImage(
        chatId: String,
        messageId: String,
        imageBytes: ByteArray,
        mimeType: String,
        onProgress: (Float) -> Unit
    ): Result<UploadedChatMedia> = uploadChatImage(
        chatId = chatId,
        messageId = messageId,
        imageBytes = imageBytes,
        mimeType = mimeType,
        memberUids = emptyList(),
        onProgress = onProgress
    )

    override suspend fun uploadChatImage(
        chatId: String,
        messageId: String,
        imageBytes: ByteArray,
        mimeType: String,
        memberUids: List<String>,
        onProgress: (Float) -> Unit
    ): Result<UploadedChatMedia> = uploadChatImage(
        chatId = chatId,
        messageId = messageId,
        imageBytes = imageBytes,
        mimeType = mimeType,
        memberUids = memberUids,
        isEncryptedCiphertext = false,
        onProgress = onProgress
    )

    override suspend fun uploadChatImage(
        chatId: String,
        messageId: String,
        imageBytes: ByteArray,
        mimeType: String,
        memberUids: List<String>,
        isEncryptedCiphertext: Boolean,
        onProgress: (Float) -> Unit
    ): Result<UploadedChatMedia> = try {
        val uid = authProvider().currentUser?.uid
            ?: throw IllegalStateException("Please sign in before sending images.")
        require(chatId.isNotBlank()) { "Chat ID cannot be blank" }
        require(messageId.isNotBlank()) { "Message ID cannot be blank" }
        require(imageBytes.isNotEmpty()) { "Selected image is empty" }
        require(imageBytes.size <= MAX_UPLOAD_BYTES) {
            "Image exceeds the maximum upload size of ${MAX_UPLOAD_BYTES / (1024 * 1024)} MB"
        }
        // Hard invariant: never upload plaintext image bytes when ciphertext mode is required.
        if (isEncryptedCiphertext) {
            require(EncryptedMediaCrypto.isEncryptedMediaPayload(imageBytes)) {
                "Refusing to upload unencrypted media bytes in encrypted mode."
            }
            require(!EncryptedMediaCrypto.hasPlaintextImageHeader(imageBytes)) {
                "Refusing to upload plaintext image header in encrypted mode."
            }
        }

        val normalizedMime = when (mimeType.trim().lowercase()) {
            "image/png" -> "image/png"
            "image/webp" -> "image/webp"
            else -> "image/jpeg"
        }
        val extension = when (normalizedMime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }

        val storage = storageProvider()
        if (!ensureBucketProvisioned(storage)) {
            throw StorageBucketUnavailableException("Cloud Storage bucket is not provisioned.")
        }

        val cleanChatId = sanitizePathSegment(chatId)
        val cleanMessageId = sanitizePathSegment(messageId)
        val storagePath = "chat_media/$cleanChatId/$cleanMessageId.$extension"
        val ref = storage.reference.child(storagePath)

        val cleanMemberUids = (memberUids + uid)
            .map { it.trim() }
            .filter { it.isNotBlank() && it.matches(SAFE_UID_REGEX) }
            .distinct()
            .sorted()
            .take(20)
            .joinToString(",")

        val metadataBuilder = StorageMetadata.Builder()
            // Keeps compatibility with currently deployed storage.rules until application/octet-stream rule is deployed;
            // the uploaded bytes themselves are strictly PCEM1 AES-256-GCM ciphertext when isEncryptedCiphertext is true.
            .setContentType(normalizedMime)
            .setCustomMetadata("chatId", cleanChatId)
            .setCustomMetadata("messageId", cleanMessageId)
            .setCustomMetadata("senderId", uid)
            .setCustomMetadata("memberUids", cleanMemberUids)
        if (isEncryptedCiphertext) {
            metadataBuilder
                .setCustomMetadata("e2ee", "true")
                .setCustomMetadata("encAlg", "AES-256-GCM")
                .setCustomMetadata("encVer", EncryptedMediaCrypto.FORMAT_VERSION.toString())
                .setCustomMetadata("origMime", normalizedMime)
        }
        val metadata = metadataBuilder.build()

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
        sharedBucketUnavailableUntilMs = 0L
        sharedBucketVerifiedUntilMs = System.currentTimeMillis() + BUCKET_RETRY_COOLDOWN_MS
        onProgress(1f)

        Result.success(
            UploadedChatMedia(
                downloadUrl = downloadUrl,
                storagePath = storagePath,
                sizeBytes = imageBytes.size.toLong(),
                mimeType = mimeType.ifBlank { "image/jpeg" }
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: StorageException) {
        if (isBucketUnavailable(e)) {
            sharedBucketUnavailableUntilMs = System.currentTimeMillis() + BUCKET_RETRY_COOLDOWN_MS
            sharedBucketVerifiedUntilMs = 0L
            Result.failure(
                StorageBucketUnavailableException(
                    e.localizedMessage ?: "Cloud Storage bucket is not enabled.",
                    e
                )
            )
        } else {
            Result.failure(e)
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteMediaByPath(storagePath: String): Result<Unit> = try {
        if (storagePath.isBlank() || !isStorageAvailable()) {
            Result.success(Unit)
        } else {
            val storage = storageProvider()
            if (!ensureBucketProvisioned(storage)) {
                Result.success(Unit)
            } else {
                storage.reference.child(storagePath).delete().await()
                Result.success(Unit)
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: StorageException) {
        if (isBucketUnavailable(e)) {
            Result.success(Unit)
        } else {
            Result.failure(e)
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun isBucketUnavailable(e: StorageException): Boolean {
        val code = e.errorCode
        return code == StorageException.ERROR_OBJECT_NOT_FOUND ||
            code == StorageException.ERROR_BUCKET_NOT_FOUND ||
            e.httpResultCode == 404
    }

    private fun sanitizePathSegment(segment: String): String =
        segment.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(128)

    companion object {
        const val MAX_UPLOAD_BYTES = 10 * 1024 * 1024 // 10 MB
        private const val BUCKET_RETRY_COOLDOWN_MS = 30 * 60_000L
        private val SAFE_UID_REGEX = Regex("^[a-zA-Z0-9_-]{1,128}$")

        @Volatile
        private var sharedBucketUnavailableUntilMs: Long = 0L

        @Volatile
        private var sharedBucketVerifiedUntilMs: Long = 0L
    }
}
