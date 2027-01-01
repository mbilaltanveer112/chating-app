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

    fun isConfigured(): Boolean = false

    /**
     * Server-managed encryption is disabled in favor of strict client-side E2EE
     * (ECDH P-256 + HKDF-SHA256 + AES-256-GCM). Always returns false so new messages
     * never silently switch away from device-side encryption.
     */
    fun isServerEncryptionReady(): Boolean = false

    suspend fun refreshEncryptionStatus(): Boolean = false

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
        @Suppress("UNUSED_PARAMETER") request: SendServerEncryptedMessageRequestDto
    ): Result<String> = Result.failure(
        ServerEncryptionUnavailableException(
            "Server-managed encryption is disabled. PulseChat enforces strict client-side end-to-end encryption."
        )
    )

    suspend fun decryptBatch(
        @Suppress("UNUSED_PARAMETER") chatId: String,
        @Suppress("UNUSED_PARAMETER") messageIds: List<String>,
        @Suppress("UNUSED_PARAMETER") includeMedia: Boolean = true
    ): Result<Map<String, DecryptedBatchItemDto>> = Result.failure(
        ServerEncryptionUnavailableException(
            "Server-managed decryption is disabled. Private messages use client-side end-to-end encryption."
        )
    )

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
        const val MODE_E2EE_V1 = "e2ee_x3dh_aes256gcm_v1"
        const val MODE_SERVER_MANAGED_V1 = "server_managed_v1"
        const val MODE_LEGACY_E2EE_V1 = "legacy_e2ee_v1"
        const val MODE_UNRECOVERABLE_LEGACY = "unrecoverable_legacy_e2ee"
        const val HONEST_DISCLOSURE =
            "PulseChat uses strict client-side end-to-end encryption (ECDH P-256 + HKDF-SHA256 + AES-256-GCM). " +
                "Private messages and media are encrypted on your device before upload, and neither the server nor administrators can decrypt them."

        fun needsServerDecryption(msg: ChatMessage): Boolean =
            !msg.deleted &&
                msg.encryptionMode == MODE_SERVER_MANAGED_V1 &&
                msg.serverWrappedDek.isNotBlank() &&
                msg.text.isBlank()
    }
}
