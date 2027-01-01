package com.example.security

import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Per-message AES-256-GCM descriptor stored strictly INSIDE the X3DH-encrypted
 * Firestore `encryptedPayload` JSON (`"smedia"`). Never stored in plaintext in
 * Firestore, Storage metadata, logs, or persistent caches.
 */
data class EncryptedMediaDescriptor(
    val keyBase64: String,
    val ivBase64: String,
    val sha256Base64: String = "",
    val mimeType: String = "image/jpeg",
    val version: Int = EncryptedMediaCrypto.FORMAT_VERSION
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("k", keyBase64)
        put("iv", ivBase64)
        if (sha256Base64.isNotBlank()) put("sha256", sha256Base64)
        put("mime", mimeType.ifBlank { "image/jpeg" })
        put("v", version)
    }

    override fun toString(): String =
        "EncryptedMediaDescriptor(v=$version, mime=$mimeType, key=REDACTED, iv=REDACTED)"

    companion object {
        fun fromJson(obj: JSONObject?): EncryptedMediaDescriptor? {
            if (obj == null) return null
            val key = obj.optString("k", "").trim()
            val iv = obj.optString("iv", "").trim()
            if (key.isBlank() || iv.isBlank()) return null
            val version = obj.optInt("v", EncryptedMediaCrypto.FORMAT_VERSION)
            if (version != EncryptedMediaCrypto.FORMAT_VERSION) return null
            val sha = obj.optString("sha256", "").trim()
            val mime = obj.optString("mime", "image/jpeg").trim().ifBlank { "image/jpeg" }
            return EncryptedMediaDescriptor(
                keyBase64 = key,
                ivBase64 = iv,
                sha256Base64 = sha,
                mimeType = mime,
                version = version
            )
        }
    }
}

/**
 * Ciphertext-only payload ready for Firebase Cloud Storage upload paired with
 * its secret [descriptor] (which must be wrapped via X3DH `wrappedKeys`).
 */
data class EncryptedMediaBlob(
    val ciphertextPayload: ByteArray,
    val descriptor: EncryptedMediaDescriptor
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EncryptedMediaBlob) return false
        return ciphertextPayload.contentEquals(other.ciphertextPayload) && descriptor == other.descriptor
    }

    override fun hashCode(): Int {
        var result = ciphertextPayload.contentHashCode()
        result = 31 * result + descriptor.hashCode()
        return result
    }

    override fun toString(): String =
        "EncryptedMediaBlob(bytes=${ciphertextPayload.size}, descriptor=$descriptor)"
}

/**
 * Client-side AES-256-GCM encryption/decryption engine for Firebase Storage image
 * and custom sticker blobs.
 *
 * Wire format uploaded to Cloud Storage:
 *   [5 bytes magic: "PCEM1"] [12 bytes random GCM IV] [AES-256-GCM ciphertext + 16-byte tag]
 *
 * Associated Authenticated Data (AAD):
 *   "$chatId|$messageId|$senderId|storage_media_v1"
 *
 * Security invariants:
 * - Fresh random 256-bit AES key and unique 12-byte GCM nonce per media message.
 * - Constant-time validation of ciphertext SHA-256 digest and header IV.
 * - Raw symmetric key arrays are zeroed immediately after encrypt/decrypt.
 * - Never logs keys, IVs, or plaintext bytes.
 */
object EncryptedMediaCrypto {
    const val FORMAT_VERSION = 1
    const val KEY_BYTES = 32
    const val GCM_IV_BYTES = 12
    const val GCM_TAG_BITS = 128
    const val GCM_TAG_BYTES = GCM_TAG_BITS / 8

    private const val AES_GCM = "AES/GCM/NoPadding"
    private const val AAD_TAG = "storage_media_v1"
    private val MAGIC_BYTES = byteArrayOf(0x50, 0x43, 0x45, 0x4D, 0x31) // "PCEM1"
    private val MIN_PAYLOAD_BYTES = MAGIC_BYTES.size + GCM_IV_BYTES + GCM_TAG_BYTES
    private val JPEG_MAGIC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val RIFF_MAGIC = byteArrayOf(0x52, 0x49, 0x46, 0x46) // "RIFF"
    private val WEBP_MAGIC = byteArrayOf(0x57, 0x45, 0x42, 0x50) // "WEBP"

    private val secureRandom = SecureRandom()

    fun buildAad(chatId: String, messageId: String, senderId: String): ByteArray =
        "$chatId|$messageId|$senderId|$AAD_TAG".toByteArray(StandardCharsets.UTF_8)

    fun isEncryptedMediaPayload(bytes: ByteArray): Boolean {
        if (bytes.size < MIN_PAYLOAD_BYTES) return false
        for (i in MAGIC_BYTES.indices) {
            if (bytes[i] != MAGIC_BYTES[i]) return false
        }
        return true
    }

    /**
     * Returns true when [bytes] starts with a known plaintext JPEG, PNG, or WEBP magic header.
     */
    fun hasPlaintextImageHeader(bytes: ByteArray): Boolean {
        if (bytes.size >= JPEG_MAGIC.size &&
            bytes[0] == JPEG_MAGIC[0] && bytes[1] == JPEG_MAGIC[1] && bytes[2] == JPEG_MAGIC[2]
        ) return true
        if (bytes.size >= PNG_MAGIC.size && PNG_MAGIC.indices.all { bytes[it] == PNG_MAGIC[it] }) return true
        if (bytes.size >= 12 &&
            RIFF_MAGIC.indices.all { bytes[it] == RIFF_MAGIC[it] } &&
            WEBP_MAGIC.indices.all { bytes[it + 8] == WEBP_MAGIC[it] }
        ) return true
        return false
    }

    /**
     * Encrypts [plainBytes] locally with a fresh random 256-bit AES-256-GCM key and unique 12-byte nonce.
     * The caller MUST wrap [EncryptedMediaBlob.descriptor] inside the X3DH-encrypted message payload
     * and upload ONLY [EncryptedMediaBlob.ciphertextPayload] to Firebase Storage.
     */
    fun encryptBytes(
        plainBytes: ByteArray,
        chatId: String,
        messageId: String,
        senderId: String,
        mimeType: String = "image/jpeg"
    ): EncryptedMediaBlob {
        require(plainBytes.isNotEmpty()) { "Media bytes cannot be empty" }
        require(chatId.isNotBlank() && messageId.isNotBlank() && senderId.isNotBlank()) {
            "chatId, messageId, and senderId are required for AAD binding"
        }

        val keyBytes = ByteArray(KEY_BYTES).also { secureRandom.nextBytes(it) }
        val ivBytes = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        return try {
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, ivBytes))
            cipher.updateAAD(buildAad(chatId, messageId, senderId))
            val ciphertextAndTag = cipher.doFinal(plainBytes)

            val payload = ByteArray(MAGIC_BYTES.size + ivBytes.size + ciphertextAndTag.size)
            System.arraycopy(MAGIC_BYTES, 0, payload, 0, MAGIC_BYTES.size)
            System.arraycopy(ivBytes, 0, payload, MAGIC_BYTES.size, ivBytes.size)
            System.arraycopy(ciphertextAndTag, 0, payload, MAGIC_BYTES.size + ivBytes.size, ciphertextAndTag.size)

            val sha256B64 = encodeBase64(MessageDigest.getInstance("SHA-256").digest(payload))
            val normalizedMime = when (mimeType.trim().lowercase()) {
                "image/png" -> "image/png"
                "image/webp" -> "image/webp"
                else -> "image/jpeg"
            }
            EncryptedMediaBlob(
                ciphertextPayload = payload,
                descriptor = EncryptedMediaDescriptor(
                    keyBase64 = encodeBase64(keyBytes),
                    ivBase64 = encodeBase64(ivBytes),
                    sha256Base64 = sha256B64,
                    mimeType = normalizedMime,
                    version = FORMAT_VERSION
                )
            )
        } finally {
            keyBytes.fill(0)
        }
    }

    /**
     * Decrypts an encrypted `PCEM1` blob strictly in memory.
     * Returns null if header, SHA-256 digest, IV, key, GCM tag, or AAD fails verification.
     */
    fun decryptBytes(
        ciphertextPayload: ByteArray,
        descriptor: EncryptedMediaDescriptor,
        chatId: String,
        messageId: String,
        senderId: String
    ): ByteArray? {
        if (descriptor.version != FORMAT_VERSION) return null
        if (!isEncryptedMediaPayload(ciphertextPayload)) return null
        if (chatId.isBlank() || messageId.isBlank() || senderId.isBlank()) return null

        val keyBytes = runCatching { decodeBase64(descriptor.keyBase64) }.getOrNull() ?: return null
        val expectedIv = runCatching { decodeBase64(descriptor.ivBase64) }.getOrNull() ?: run {
            keyBytes.fill(0)
            return null
        }

        return try {
            if (keyBytes.size != KEY_BYTES || expectedIv.size != GCM_IV_BYTES) return null

            if (descriptor.sha256Base64.isNotBlank()) {
                val expectedSha = runCatching { decodeBase64(descriptor.sha256Base64) }.getOrNull()
                    ?: return null
                val actualSha = MessageDigest.getInstance("SHA-256").digest(ciphertextPayload)
                if (!MessageDigest.isEqual(expectedSha, actualSha)) return null
            }

            val headerIv = ciphertextPayload.copyOfRange(MAGIC_BYTES.size, MAGIC_BYTES.size + GCM_IV_BYTES)
            if (!MessageDigest.isEqual(headerIv, expectedIv)) return null

            val ctOffset = MAGIC_BYTES.size + GCM_IV_BYTES
            val ctLength = ciphertextPayload.size - ctOffset
            if (ctLength < GCM_TAG_BYTES) return null

            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, headerIv))
            cipher.updateAAD(buildAad(chatId, messageId, senderId))
            cipher.doFinal(ciphertextPayload, ctOffset, ctLength)
        } catch (_: Exception) {
            null
        } finally {
            keyBytes.fill(0)
        }
    }

    private fun encodeBase64(bytes: ByteArray): String =
        try {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        } catch (_: RuntimeException) {
            java.util.Base64.getEncoder().encodeToString(bytes)
        }

    private fun decodeBase64(b64: String): ByteArray =
        try {
            android.util.Base64.decode(b64, android.util.Base64.NO_WRAP)
        } catch (_: RuntimeException) {
            java.util.Base64.getDecoder().decode(b64)
        }
}
