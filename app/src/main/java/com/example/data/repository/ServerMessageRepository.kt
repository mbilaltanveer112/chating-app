package com.example.data.repository

import com.example.BuildConfig
import com.example.data.auth.ApiErrorDto
import com.example.data.auth.DecryptBatchRequestDto
import com.example.data.auth.DecryptedBatchItemDto
import com.example.data.auth.MongoAuthRepository
import com.example.data.auth.RecordConsentRequestDto
import com.example.data.auth.SendServerEncryptedMessageRequestDto
import com.example.data.auth.ServerMessageApi
import com.example.data.model.ChatMessage
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

class ServerEncryptionUnavailableException(message: String) : IllegalStateException(message)

/**
 * Client gateway for PulseChat's Server-Managed Encryption backend.
 * Zero encryption keys are stored on or transmitted to the Android client.
 * All traffic uses HTTPS/TLS with Firebase Bearer authentication.
 */
class ServerMessageRepository(
    private val auth: FirebaseAuth = Firebase.auth,
    private val baseUrl: String = BuildConfig.AUTH_BACKEND_BASE_URL,
    private val apiOverride: ServerMessageApi? = null
) {
    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val api: ServerMessageApi? by lazy {
        apiOverride ?: run {
            val normalized = MongoAuthRepository.normalizeBaseUrl(baseUrl)
            if (normalized.isNullOrBlank()) return@run null
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(25, TimeUnit.SECONDS)
                .build()
            Retrofit.Builder()
                .baseUrl(normalized)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(ServerMessageApi::class.java)
        }
    }

    fun isConfigured(): Boolean = api != null

    /**
     * Returns true when the backend URL is configured AND the backend encryption key
     * was not recently reported missing (HTTP 503 / 404 / configured=false).
     */
    fun isServerEncryptionReady(): Boolean =
        api != null && System.currentTimeMillis() >= sharedKeyUnavailableUntilEpochMs

    suspend fun refreshEncryptionStatus(): Boolean = withContext(Dispatchers.IO) {
        val service = api ?: return@withContext false
        try {
            val status = service.getEncryptionStatus()
            if (status.configured) {
                sharedKeyUnavailableUntilEpochMs = 0L
                true
            } else {
                sharedKeyUnavailableUntilEpochMs = System.currentTimeMillis() + KEY_RETRY_COOLDOWN_MS
                false
            }
        } catch (e: HttpException) {
            if (e.code() == 404 || e.code() == 503) {
                sharedKeyUnavailableUntilEpochMs = System.currentTimeMillis() + KEY_RETRY_COOLDOWN_MS
                false
            } else {
                isServerEncryptionReady()
            }
        } catch (_: Exception) {
            isServerEncryptionReady()
        }
    }

    private suspend fun requireBearer(): String {
        val user = auth.currentUser ?: throw IllegalStateException("Please sign in first.")
        val token = user.getIdToken(false).await().token
            ?: throw IllegalStateException("Authentication token unavailable.")
        return "Bearer $token"
    }

    private fun parseHttpError(e: HttpException): String {
        val raw = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
        val parsed = raw?.let { runCatching { moshi.adapter(ApiErrorDto::class.java).fromJson(it) }.getOrNull() }
        return parsed?.error ?: parsed?.message ?: "Server request failed (${e.code()})."
    }

    suspend fun sendEncryptedMessage(
        request: SendServerEncryptedMessageRequestDto
    ): Result<String> = withContext(Dispatchers.IO) {
        val service = api ?: return@withContext Result.failure(
            ServerEncryptionUnavailableException("Message encryption backend is not configured.")
        )
        try {
            val bearer = requireBearer()
            val response = service.sendEncryptedMessage(bearer, request)
            if (!response.ok || response.messageId.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Failed to store encrypted message."))
            }
            sharedKeyUnavailableUntilEpochMs = 0L
            Result.success(response.messageId)
        } catch (e: HttpException) {
            val msg = parseHttpError(e)
            val isServerEncryptionUnavailable = e.code() in listOf(404, 500, 502, 503, 504) ||
                msg.contains("not configured", ignoreCase = true) ||
                msg.contains("encryption key", ignoreCase = true) ||
                msg.contains("master key", ignoreCase = true) ||
                msg.contains("unavailable", ignoreCase = true) ||
                msg.contains("MESSAGE_ENCRYPTION_MASTER_KEY", ignoreCase = true)
            if (isServerEncryptionUnavailable) {
                sharedKeyUnavailableUntilEpochMs = System.currentTimeMillis() + KEY_RETRY_COOLDOWN_MS
                Result.failure(ServerEncryptionUnavailableException(msg))
            } else {
                Result.failure(IllegalStateException(msg))
            }
        } catch (e: IOException) {
            sharedKeyUnavailableUntilEpochMs = System.currentTimeMillis() + KEY_RETRY_COOLDOWN_MS
            Result.failure(
                ServerEncryptionUnavailableException("Cannot reach encryption server. Switching to device encryption.")
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun decryptBatch(
        chatId: String,
        messageIds: List<String>,
        includeMedia: Boolean = true
    ): Result<Map<String, DecryptedBatchItemDto>> = withContext(Dispatchers.IO) {
        if (messageIds.isEmpty()) return@withContext Result.success(emptyMap())
        val service = api ?: return@withContext Result.failure(
            IllegalStateException("Message encryption backend is not configured.")
        )
        try {
            val bearer = requireBearer()
            val out = linkedMapOf<String, DecryptedBatchItemDto>()
            for (chunk in messageIds.distinct().chunked(80)) {
                val res = service.decryptBatch(
                    bearer,
                    DecryptBatchRequestDto(
                        chatId = chatId,
                        messageIds = chunk,
                        includeMedia = includeMedia
                    )
                )
                out.putAll(res.items)
            }
            Result.success(out)
        } catch (e: HttpException) {
            Result.failure(IllegalStateException(parseHttpError(e)))
        } catch (e: IOException) {
            Result.failure(IllegalStateException("Cannot reach encryption server to decrypt messages."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordPrivacyConsent(
        disclosureAccepted: Boolean,
        migrationConsentStatus: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val service = api ?: return@withContext Result.failure(
            IllegalStateException("Backend service unavailable.")
        )
        try {
            val bearer = requireBearer()
            service.recordPrivacyConsent(
                bearer,
                RecordConsentRequestDto(
                    disclosureAccepted = disclosureAccepted,
                    migrationConsentStatus = migrationConsentStatus
                )
            )
            Result.success(Unit)
        } catch (e: HttpException) {
            Result.failure(IllegalStateException(parseHttpError(e)))
        } catch (e: IOException) {
            Result.failure(IllegalStateException("Unable to save consent. Check your connection."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val KEY_RETRY_COOLDOWN_MS = 120_000L

        @Volatile
        private var sharedKeyUnavailableUntilEpochMs: Long = 0L

        const val MODE_SERVER_MANAGED_V1 = "server_managed_v1"
        const val MODE_LEGACY_E2EE_V1 = "legacy_e2ee_v1"
        const val MODE_UNRECOVERABLE_LEGACY = "unrecoverable_legacy_e2ee"
        const val HONEST_DISCLOSURE =
            "PulseChat uses server-managed encryption (TLS in transit and AES-256-GCM at rest). " +
                "This is not end-to-end encryption — verified Super Admins can inspect message content for moderation and security."

        fun needsServerDecryption(msg: ChatMessage): Boolean =
            !msg.deleted &&
                msg.encryptionMode == MODE_SERVER_MANAGED_V1 &&
                msg.serverWrappedDek.isNotBlank() &&
                msg.text.isBlank()
    }
}
