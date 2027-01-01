package com.example.security

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.Options
import com.example.data.model.ChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-memory image request for Coil that fetches AES-256-GCM ciphertext bytes
 * and decrypts them strictly in RAM with zero disk cache or temporary files.
 */
data class EncryptedMediaRequest(
    val url: String,
    val chatId: String,
    val messageId: String,
    val senderId: String,
    val descriptor: EncryptedMediaDescriptor
) {
    fun cacheKey(): String =
        "enc_media:$chatId:$messageId:${descriptor.sha256Base64.ifBlank { url.hashCode().toString() }}"

    override fun toString(): String =
        "EncryptedMediaRequest(chatId=$chatId, messageId=$messageId, descriptor=REDACTED)"

    companion object {
        fun fromMessage(msg: ChatMessage): EncryptedMediaRequest? {
            val desc = msg.encryptedMediaDescriptor ?: return null
            if (msg.mediaUrl.isBlank() || msg.chatId.isBlank() || msg.id.isBlank() || msg.senderId.isBlank()) {
                return null
            }
            return EncryptedMediaRequest(
                url = msg.mediaUrl,
                chatId = msg.chatId,
                messageId = msg.id,
                senderId = msg.senderId,
                descriptor = desc
            )
        }
    }
}

/**
 * Provides a dedicated Coil [ImageLoader] configured with:
 * - Zero disk cache (`diskCache(null)` + `CachePolicy.DISABLED`)
 * - In-memory cache only (clearable on logout / message eviction)
 * - Custom [Fetcher] that decrypts `PCEM1` AES-256-GCM blobs in memory
 */
object EncryptedMediaLoader {
    const val MAX_CIPHERTEXT_DOWNLOAD_BYTES = 12 * 1024 * 1024 // 12 MB safety cap

    @Volatile
    private var sharedImageLoader: ImageLoader? = null

    fun getImageLoader(context: Context): ImageLoader {
        sharedImageLoader?.let { return it }
        return synchronized(this) {
            sharedImageLoader ?: ImageLoader.Builder(context.applicationContext)
                .diskCache(null)
                .diskCachePolicy(CachePolicy.DISABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .memoryCache {
                    MemoryCache.Builder(context.applicationContext)
                        .maxSizePercent(0.15)
                        .build()
                }
                .components {
                    add(EncryptedMediaKeyer())
                    add(EncryptedMediaFetcher.Factory())
                }
                .build()
                .also { sharedImageLoader = it }
        }
    }

    /**
     * Clears all decrypted bitmaps held in the in-memory Coil cache.
     * Call on sign-out, account switch, or key rotation.
     */
    fun clearMemoryCache() {
        sharedImageLoader?.memoryCache?.clear()
    }

    /**
     * Evicts any cached decrypted entries matching [messageId] from RAM.
     */
    fun evictMessage(messageId: String) {
        if (messageId.isBlank()) return
        val cache = sharedImageLoader?.memoryCache ?: return
        val matching = cache.keys.filter { it.key.contains(":$messageId:") }
        matching.forEach { cache.remove(it) }
    }

    /**
     * Downloads ciphertext strictly into memory over HTTPS and decrypts with AES-256-GCM.
     * Returns null on network error, invalid URL scheme, tampering, or wrong key/AAD.
     */
    suspend fun downloadAndDecryptBytes(
        request: EncryptedMediaRequest,
        downloader: suspend (String) -> ByteArray? = ::downloadCiphertextBytes
    ): ByteArray? = withContext(Dispatchers.IO) {
        if (!request.url.startsWith("https://", ignoreCase = true)) return@withContext null
        val ciphertext = downloader(request.url) ?: return@withContext null
        EncryptedMediaCrypto.decryptBytes(
            ciphertextPayload = ciphertext,
            descriptor = request.descriptor,
            chatId = request.chatId,
            messageId = request.messageId,
            senderId = request.senderId
        )
    }

    /**
     * Decrypts an encrypted Storage photo into an in-memory [Bitmap] (for explicit Save-to-Gallery
     * or secure message forwarding re-encryption). Never writes plaintext to cache or temp files.
     */
    suspend fun loadDecryptedBitmap(request: EncryptedMediaRequest): Bitmap? =
        withContext(Dispatchers.IO) {
            val plain = downloadAndDecryptBytes(request) ?: return@withContext null
            try {
                BitmapFactory.decodeByteArray(plain, 0, plain.size)
            } catch (_: Exception) {
                null
            } finally {
                plain.fill(0)
            }
        }

    internal suspend fun downloadCiphertextBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://", ignoreCase = true)) return@withContext null
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                useCaches = false
            }
            if (conn.responseCode !in 200..299) return@withContext null
            if (!conn.url.protocol.equals("https", ignoreCase = true)) return@withContext null
            val declaredLength = conn.contentLengthLong
            if (declaredLength > MAX_CIPHERTEXT_DOWNLOAD_BYTES) return@withContext null
            conn.inputStream.use { input ->
                val baos = ByteArrayOutputStream(minOf(maxOf(declaredLength.toInt(), 8192), 262_144))
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > MAX_CIPHERTEXT_DOWNLOAD_BYTES) return@withContext null
                    baos.write(buf, 0, read)
                }
                baos.toByteArray()
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private class EncryptedMediaKeyer : Keyer<EncryptedMediaRequest> {
        override fun key(data: EncryptedMediaRequest, options: Options): String = data.cacheKey()
    }

    private class EncryptedMediaFetcher(
        private val request: EncryptedMediaRequest,
        private val options: Options
    ) : Fetcher {
        override suspend fun fetch(): FetchResult {
            val plainBytes = downloadAndDecryptBytes(request)
                ?: throw IOException("Unable to decrypt encrypted chat media")
            val buffer = Buffer().write(plainBytes)
            plainBytes.fill(0)
            return SourceResult(
                source = ImageSource(source = buffer, context = options.context),
                mimeType = request.descriptor.mimeType,
                dataSource = DataSource.NETWORK
            )
        }

        class Factory : Fetcher.Factory<EncryptedMediaRequest> {
            override fun create(
                data: EncryptedMediaRequest,
                options: Options,
                imageLoader: ImageLoader
            ): Fetcher = EncryptedMediaFetcher(data, options)
        }
    }
}
