package com.example.security

import com.example.data.model.ChatMessage
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class EncryptedMediaCryptoTest {

    private val sampleJpeg = byteArrayOf(
        0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
        0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01,
        0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88.toByte(),
        0xFF.toByte(), 0xD9.toByte()
    )

    private val samplePng = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        0x41, 0x42, 0x43, 0x44
    )

    private val sampleWebp = byteArrayOf(
        0x52, 0x49, 0x46, 0x46, 0x24, 0x00, 0x00, 0x00,
        0x57, 0x45, 0x42, 0x50, 0x56, 0x50, 0x38, 0x20,
        0x10, 0x20, 0x30, 0x40
    )

    @Test
    fun encryptDecrypt_roundTrip_jpegPngWebp_neverExposesPlaintextHeaders() {
        val cases = listOf(
            "image/jpeg" to sampleJpeg,
            "image/png" to samplePng,
            "image/webp" to sampleWebp
        )
        for ((mime, raw) in cases) {
            assertTrue("Sample $mime should have plaintext header", EncryptedMediaCrypto.hasPlaintextImageHeader(raw))

            val blob = EncryptedMediaCrypto.encryptBytes(
                plainBytes = raw,
                chatId = "chat_001",
                messageId = "msg_${mime.replace('/', '_')}",
                senderId = "alice_uid",
                mimeType = mime
            )

            assertTrue(EncryptedMediaCrypto.isEncryptedMediaPayload(blob.ciphertextPayload))
            assertFalse(EncryptedMediaCrypto.hasPlaintextImageHeader(blob.ciphertextPayload))
            assertEquals(mime, blob.descriptor.mimeType)
            assertEquals(EncryptedMediaCrypto.FORMAT_VERSION, blob.descriptor.version)
            assertTrue(blob.descriptor.sha256Base64.isNotBlank())

            val decrypted = EncryptedMediaCrypto.decryptBytes(
                ciphertextPayload = blob.ciphertextPayload,
                descriptor = blob.descriptor,
                chatId = "chat_001",
                messageId = "msg_${mime.replace('/', '_')}",
                senderId = "alice_uid"
            )
            assertNotNull(decrypted)
            assertArrayEquals(raw, decrypted)
        }
    }

    @Test
    fun encrypt_samePlaintext_generatesUniqueKeyAndIvEveryTime() {
        val blob1 = EncryptedMediaCrypto.encryptBytes(sampleJpeg, "chat_1", "msg_1", "alice")
        val blob2 = EncryptedMediaCrypto.encryptBytes(sampleJpeg, "chat_1", "msg_1", "alice")

        assertNotEquals(blob1.descriptor.keyBase64, blob2.descriptor.keyBase64)
        assertNotEquals(blob1.descriptor.ivBase64, blob2.descriptor.ivBase64)
        assertNotEquals(blob1.descriptor.sha256Base64, blob2.descriptor.sha256Base64)
        assertFalse(blob1.ciphertextPayload.contentEquals(blob2.ciphertextPayload))
    }

    @Test
    fun decrypt_wrongKey_returnsNull() {
        val blob1 = EncryptedMediaCrypto.encryptBytes(sampleJpeg, "chat_1", "msg_1", "alice")
        val blob2 = EncryptedMediaCrypto.encryptBytes(sampleJpeg, "chat_1", "msg_1", "alice")

        val wrongKeyDescriptor = blob1.descriptor.copy(keyBase64 = blob2.descriptor.keyBase64)
        assertNull(
            EncryptedMediaCrypto.decryptBytes(
                blob1.ciphertextPayload,
                wrongKeyDescriptor,
                "chat_1",
                "msg_1",
                "alice"
            )
        )
    }

    @Test
    fun decrypt_tamperedCiphertextIvTagOrSha256_returnsNull() {
        val blob = EncryptedMediaCrypto.encryptBytes(samplePng, "chat_t", "msg_t", "alice", "image/png")

        // Tamper ciphertext body byte
        val badBody = blob.ciphertextPayload.copyOf().also {
            it[it.size - 20] = (it[it.size - 20].toInt() xor 0x01).toByte()
        }
        assertNull(EncryptedMediaCrypto.decryptBytes(badBody, blob.descriptor, "chat_t", "msg_t", "alice"))

        // Tamper header IV byte
        val badIv = blob.ciphertextPayload.copyOf().also {
            it[6] = (it[6].toInt() xor 0xFF).toByte()
        }
        assertNull(EncryptedMediaCrypto.decryptBytes(badIv, blob.descriptor, "chat_t", "msg_t", "alice"))

        // Tamper GCM authentication tag byte
        val badTag = blob.ciphertextPayload.copyOf().also {
            it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0x40).toByte()
        }
        assertNull(EncryptedMediaCrypto.decryptBytes(badTag, blob.descriptor, "chat_t", "msg_t", "alice"))

        // Tamper descriptor SHA-256 digest
        val badSha = blob.descriptor.copy(sha256Base64 = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")
        assertNull(EncryptedMediaCrypto.decryptBytes(blob.ciphertextPayload, badSha, "chat_t", "msg_t", "alice"))

        // Tamper magic header
        val badMagic = blob.ciphertextPayload.copyOf().also { it[0] = 'X'.code.toByte() }
        assertFalse(EncryptedMediaCrypto.isEncryptedMediaPayload(badMagic))
        assertNull(EncryptedMediaCrypto.decryptBytes(badMagic, blob.descriptor, "chat_t", "msg_t", "alice"))

        // Reject plaintext image bytes directly
        assertNull(EncryptedMediaCrypto.decryptBytes(sampleJpeg, blob.descriptor, "chat_t", "msg_t", "alice"))
    }

    @Test
    fun decrypt_wrongAadContext_returnsNull() {
        val blob = EncryptedMediaCrypto.encryptBytes(sampleJpeg, "chat_A", "msg_100", "alice_uid")

        assertNull(EncryptedMediaCrypto.decryptBytes(blob.ciphertextPayload, blob.descriptor, "chat_B", "msg_100", "alice_uid"))
        assertNull(EncryptedMediaCrypto.decryptBytes(blob.ciphertextPayload, blob.descriptor, "chat_A", "msg_999", "alice_uid"))
        assertNull(EncryptedMediaCrypto.decryptBytes(blob.ciphertextPayload, blob.descriptor, "chat_A", "msg_100", "bob_uid"))
    }

    @Test
    fun x3dhWrapUnwrap_groupRecipients_allowsAuthorizedAndBlocksUnauthorized() {
        val alice = E2eeCryptoManager.generateLocalKeyMaterial("alice_uid", keyVersion = 1)
        val bob = E2eeCryptoManager.generateLocalKeyMaterial("bob_uid", keyVersion = 1)
        val carol = E2eeCryptoManager.generateLocalKeyMaterial("carol_uid", keyVersion = 1)
        val eve = E2eeCryptoManager.generateLocalKeyMaterial("eve_uid", keyVersion = 1)

        val aliceBundle = alice.toPublicKeyBundle()
        val bobBundle = bob.toPublicKeyBundle()
        val carolBundle = carol.toPublicKeyBundle()

        val mediaBlob = EncryptedMediaCrypto.encryptBytes(
            plainBytes = sampleWebp,
            chatId = "grp_team_01",
            messageId = "msg_sticker_1",
            senderId = "alice_uid",
            mimeType = "image/webp"
        )

        val envelope = E2eeCryptoManager.encryptForRecipients(
            chatId = "grp_team_01",
            messageId = "msg_sticker_1",
            senderMaterial = alice,
            plaintextText = "Sticker",
            mediaData = "",
            recipientBundles = listOf(aliceBundle, bobBundle, carolBundle),
            storageMediaDescriptor = mediaBlob.descriptor
        )

        // Plaintext media key must never appear in the serialized Firestore envelope payload
        assertFalse(envelope.encryptedPayload.contains(mediaBlob.descriptor.keyBase64))
        assertFalse(envelope.encryptedPayload.contains(mediaBlob.descriptor.ivBase64))

        for (member in listOf(alice, bob, carol)) {
            val decryptedEnvelope = E2eeCryptoManager.decryptForCurrentUser(
                chatId = "grp_team_01",
                messageId = "msg_sticker_1",
                senderId = "alice_uid",
                currentMaterial = member,
                senderBundle = aliceBundle,
                encryptedPayload = envelope.encryptedPayload,
                encryptedMediaData = envelope.encryptedMediaData,
                wrappedKeys = envelope.wrappedKeys
            )
            assertNotNull("Member ${member.userId} should decrypt envelope", decryptedEnvelope)
            val recoveredDescriptor = decryptedEnvelope?.storageMediaDescriptor
            assertNotNull(recoveredDescriptor)

            val plainBytes = EncryptedMediaCrypto.decryptBytes(
                ciphertextPayload = mediaBlob.ciphertextPayload,
                descriptor = recoveredDescriptor!!,
                chatId = "grp_team_01",
                messageId = "msg_sticker_1",
                senderId = "alice_uid"
            )
            assertArrayEquals(sampleWebp, plainBytes)
        }

        // Unauthorized Eve cannot unwrap descriptor
        val eveEnvelope = E2eeCryptoManager.decryptForCurrentUser(
            chatId = "grp_team_01",
            messageId = "msg_sticker_1",
            senderId = "alice_uid",
            currentMaterial = eve,
            senderBundle = aliceBundle,
            encryptedPayload = envelope.encryptedPayload,
            encryptedMediaData = envelope.encryptedMediaData,
            wrappedKeys = envelope.wrappedKeys
        )
        assertNull(eveEnvelope)
    }

    @Test
    fun forwardingReEncryption_usesFreshKeyIvAndTargetAad() {
        val original = EncryptedMediaCrypto.encryptBytes(sampleJpeg, "chat_src", "msg_src", "alice_uid")
        val decrypted = EncryptedMediaCrypto.decryptBytes(
            original.ciphertextPayload,
            original.descriptor,
            "chat_src",
            "msg_src",
            "alice_uid"
        )!!

        val forwarded = EncryptedMediaCrypto.encryptBytes(
            plainBytes = decrypted,
            chatId = "chat_dst",
            messageId = "msg_fwd",
            senderId = "bob_uid",
            mimeType = original.descriptor.mimeType
        )

        assertNotEquals(original.descriptor.keyBase64, forwarded.descriptor.keyBase64)
        assertNotEquals(original.descriptor.ivBase64, forwarded.descriptor.ivBase64)
        assertFalse(original.ciphertextPayload.contentEquals(forwarded.ciphertextPayload))

        // Old descriptor and old AAD must fail against forwarded ciphertext
        assertNull(
            EncryptedMediaCrypto.decryptBytes(
                forwarded.ciphertextPayload,
                original.descriptor,
                "chat_dst",
                "msg_fwd",
                "bob_uid"
            )
        )
        assertNull(
            EncryptedMediaCrypto.decryptBytes(
                forwarded.ciphertextPayload,
                forwarded.descriptor,
                "chat_src",
                "msg_src",
                "alice_uid"
            )
        )

        // New descriptor with target AAD succeeds
        assertArrayEquals(
            sampleJpeg,
            EncryptedMediaCrypto.decryptBytes(
                forwarded.ciphertextPayload,
                forwarded.descriptor,
                "chat_dst",
                "msg_fwd",
                "bob_uid"
            )
        )
    }

    @Test
    fun encryptedMediaLoader_downloadAndDecrypt_enforcesHttpsAndIntegrity() = runBlocking {
        val blob = EncryptedMediaCrypto.encryptBytes(sampleJpeg, "chat_dl", "msg_dl", "alice_uid")
        val httpsReq = EncryptedMediaRequest(
            url = "https://firebasestorage.googleapis.com/v0/b/test/o/encrypted.jpg?alt=media&token=secret",
            chatId = "chat_dl",
            messageId = "msg_dl",
            senderId = "alice_uid",
            descriptor = blob.descriptor
        )

        val ok = EncryptedMediaLoader.downloadAndDecryptBytes(httpsReq) { blob.ciphertextPayload }
        assertArrayEquals(sampleJpeg, ok)

        // Tampered download rejected
        val tampered = blob.ciphertextPayload.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 1).toByte() }
        assertNull(EncryptedMediaLoader.downloadAndDecryptBytes(httpsReq) { tampered })

        // Non-HTTPS URL rejected before downloader is even called
        var called = false
        val httpReq = httpsReq.copy(url = "http://insecure.example.com/file.jpg")
        val rejected = EncryptedMediaLoader.downloadAndDecryptBytes(httpReq) {
            called = true
            blob.ciphertextPayload
        }
        assertNull(rejected)
        assertFalse(called)
    }

    @Test
    fun messageSecurityBridge_propagatesDescriptor_andFailsClosedOnUnauthorizedOrExpired() {
        val alice = E2eeCryptoManager.generateLocalKeyMaterial("alice_uid", keyVersion = 1)
        val bob = E2eeCryptoManager.generateLocalKeyMaterial("bob_uid", keyVersion = 1)
        val eve = E2eeCryptoManager.generateLocalKeyMaterial("eve_uid", keyVersion = 1)
        val bundles = mapOf(
            "alice_uid" to alice.toPublicKeyBundle(),
            "bob_uid" to bob.toPublicKeyBundle()
        )
        val mediaBlob = EncryptedMediaCrypto.encryptBytes(sampleJpeg, "dm_ab", "msg_img_1", "alice_uid")
        val envelope = E2eeCryptoManager.encryptForRecipients(
            chatId = "dm_ab",
            messageId = "msg_img_1",
            senderMaterial = alice,
            plaintextText = "Photo caption",
            mediaData = "",
            recipientBundles = listOf(alice.toPublicKeyBundle(), bob.toPublicKeyBundle()),
            storageMediaDescriptor = mediaBlob.descriptor
        )

        val wireMsg = ChatMessage(
            id = "msg_img_1",
            chatId = "dm_ab",
            senderId = "alice_uid",
            type = "IMAGE",
            mediaUrl = "https://firebasestorage.googleapis.com/v0/b/app/o/cipher.jpg?alt=media",
            mediaStoragePath = "chat_media/dm_ab/msg_img_1.jpg",
            isEncrypted = true,
            encryptedPayload = envelope.encryptedPayload,
            wrappedKeys = envelope.wrappedKeys
        )

        val bridge = MessageSecurityBridge()
        val bobResult = bridge.decryptMessagesForDisplay(listOf(wireMsg), "bob_uid", bob, bundles).single()
        assertTrue(bobResult.isStorageEncryptedMedia)
        assertFalse(bobResult.isLockedEncryptedRemoteMedia)
        assertFalse(bobResult.isLegacyUnencryptedRemoteMedia)
        assertEquals(mediaBlob.descriptor, bobResult.encryptedMediaDescriptor)
        assertEquals("Photo caption", bobResult.text)

        val eveResult = bridge.decryptMessagesForDisplay(listOf(wireMsg), "eve_uid", eve, bundles).single()
        assertFalse(eveResult.isStorageEncryptedMedia)
        assertTrue(eveResult.isLockedEncryptedRemoteMedia)
        assertFalse(eveResult.isLegacyUnencryptedRemoteMedia)
        assertNull(eveResult.encryptedMediaDescriptor)

        val expiredViewOnce = wireMsg.copy(viewOnce = true, viewOnceExpired = true)
        val expiredResult = bridge.decryptMessagesForDisplay(listOf(expiredViewOnce), "bob_uid", bob, bundles).single()
        assertNull(expiredResult.encryptedMediaDescriptor)
        assertEquals("", expiredResult.mediaUrl)
    }

    @Test
    fun legacyClassification_andRedactedToString_andDescriptorJson() {
        val legacyMsg = ChatMessage(
            id = "legacy_1",
            chatId = "dm_ab",
            senderId = "alice_uid",
            type = "IMAGE",
            mediaUrl = "https://firebasestorage.googleapis.com/v0/b/app/o/old.jpg?alt=media",
            mediaStoragePath = "chat_media/dm_ab/old.jpg",
            isEncrypted = false
        )
        assertTrue(legacyMsg.isLegacyUnencryptedRemoteMedia)
        assertFalse(legacyMsg.isStorageEncryptedMedia)
        assertFalse(legacyMsg.isLockedEncryptedRemoteMedia)

        val blob = EncryptedMediaCrypto.encryptBytes(sampleJpeg, "dm_ab", "msg_r", "alice_uid")
        val req = EncryptedMediaRequest(
            url = "https://firebasestorage.googleapis.com/v0/b/app/o/c.jpg?token=SUPER_SECRET_TOKEN",
            chatId = "dm_ab",
            messageId = "msg_r",
            senderId = "alice_uid",
            descriptor = blob.descriptor
        )

        val descText = blob.descriptor.toString()
        val blobText = blob.toString()
        val reqText = req.toString()
        assertFalse(descText.contains(blob.descriptor.keyBase64))
        assertFalse(descText.contains(blob.descriptor.ivBase64))
        assertFalse(blobText.contains(blob.descriptor.keyBase64))
        assertFalse(reqText.contains(blob.descriptor.keyBase64))
        assertFalse(reqText.contains("SUPER_SECRET_TOKEN"))

        // JSON round-trip & invalid version rejection
        val json = blob.descriptor.toJson()
        assertEquals(blob.descriptor, EncryptedMediaDescriptor.fromJson(json))
        val futureVersionJson = JSONObject(json.toString()).put("v", 99)
        assertNull(EncryptedMediaDescriptor.fromJson(futureVersionJson))
    }
}
