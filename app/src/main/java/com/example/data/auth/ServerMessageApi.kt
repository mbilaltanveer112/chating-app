package com.example.data.auth

import com.squareup.moshi.Json
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

data class ServerEncryptionStatusDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "mode") val mode: String = "server_managed_v1",
    @field:Json(name = "configured") val configured: Boolean = false,
    @field:Json(name = "isEndToEndEncrypted") val isEndToEndEncrypted: Boolean = false,
    @field:Json(name = "disclosure") val disclosure: String = ""
)

data class SendServerEncryptedMessageRequestDto(
    @field:Json(name = "chatId") val chatId: String,
    @field:Json(name = "messageId") val messageId: String,
    @field:Json(name = "senderName") val senderName: String,
    @field:Json(name = "type") val type: String,
    @field:Json(name = "text") val text: String = "",
    @field:Json(name = "mediaData") val mediaData: String? = null,
    @field:Json(name = "mediaUrl") val mediaUrl: String? = null,
    @field:Json(name = "mediaStoragePath") val mediaStoragePath: String? = null,
    @field:Json(name = "mediaFileName") val mediaFileName: String? = null,
    @field:Json(name = "mediaMimeType") val mediaMimeType: String? = null,
    @field:Json(name = "mediaSizeBytes") val mediaSizeBytes: Long? = null,
    @field:Json(name = "durationMs") val durationMs: Long? = null,
    @field:Json(name = "waveform") val waveform: List<Int>? = null,
    @field:Json(name = "replyToMessageId") val replyToMessageId: String? = null,
    @field:Json(name = "replyToSenderName") val replyToSenderName: String? = null,
    @field:Json(name = "replyToPreview") val replyToPreview: String? = null,
    @field:Json(name = "forwardedFrom") val forwardedFrom: String? = null,
    @field:Json(name = "expiresAtEpochMs") val expiresAtEpochMs: Long = 0L,
    @field:Json(name = "systemEventType") val systemEventType: String? = null
)

data class SendServerEncryptedMessageResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "messageId") val messageId: String = "",
    @field:Json(name = "chatId") val chatId: String = "",
    @field:Json(name = "encryptionMode") val encryptionMode: String = "server_managed_v1",
    @field:Json(name = "serverKeyId") val serverKeyId: String = ""
)

data class DecryptBatchRequestDto(
    @field:Json(name = "chatId") val chatId: String,
    @field:Json(name = "messageIds") val messageIds: List<String>,
    @field:Json(name = "includeMedia") val includeMedia: Boolean = true
)

data class DecryptedBatchItemDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "encryptionMode") val encryptionMode: String = "",
    @field:Json(name = "text") val text: String = "",
    @field:Json(name = "replyToPreview") val replyToPreview: String = "",
    @field:Json(name = "mediaData") val mediaData: String? = null,
    @field:Json(name = "hasEncryptedMedia") val hasEncryptedMedia: Boolean = false,
    @field:Json(name = "error") val error: String? = null
)

data class DecryptBatchResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "chatId") val chatId: String = "",
    @field:Json(name = "items") val items: Map<String, DecryptedBatchItemDto> = emptyMap()
)

data class ServerMediaResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "chatId") val chatId: String = "",
    @field:Json(name = "messageId") val messageId: String = "",
    @field:Json(name = "mediaData") val mediaData: String = "",
    @field:Json(name = "mediaUrl") val mediaUrl: String = "",
    @field:Json(name = "mediaMimeType") val mediaMimeType: String = "",
    @field:Json(name = "mediaFileName") val mediaFileName: String = "",
    @field:Json(name = "durationMs") val durationMs: Long = 0L
)

data class RecordConsentRequestDto(
    @field:Json(name = "disclosureAccepted") val disclosureAccepted: Boolean = false,
    @field:Json(name = "migrationConsentStatus") val migrationConsentStatus: String = ""
)

data class RecordConsentResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "policyVersion") val policyVersion: String = "server_managed_v1",
    @field:Json(name = "disclosureAccepted") val disclosureAccepted: Boolean = false,
    @field:Json(name = "migrationConsentStatus") val migrationConsentStatus: String = "pending",
    @field:Json(name = "recordedAtEpochMs") val recordedAtEpochMs: Long = 0L
)

interface ServerMessageApi {
    @GET("messages/encryption-status")
    suspend fun getEncryptionStatus(): ServerEncryptionStatusDto

    @POST("messages/send-encrypted")
    suspend fun sendEncryptedMessage(
        @Header("Authorization") bearerToken: String,
        @Body body: SendServerEncryptedMessageRequestDto
    ): SendServerEncryptedMessageResponseDto

    @POST("messages/decrypt-batch")
    suspend fun decryptBatch(
        @Header("Authorization") bearerToken: String,
        @Body body: DecryptBatchRequestDto
    ): DecryptBatchResponseDto

    @GET("messages/{chatId}/{messageId}/media")
    suspend fun getDecryptedMedia(
        @Header("Authorization") bearerToken: String,
        @Path("chatId") chatId: String,
        @Path("messageId") messageId: String
    ): ServerMediaResponseDto

    @POST("messages/consent")
    suspend fun recordPrivacyConsent(
        @Header("Authorization") bearerToken: String,
        @Body body: RecordConsentRequestDto
    ): RecordConsentResponseDto
}
