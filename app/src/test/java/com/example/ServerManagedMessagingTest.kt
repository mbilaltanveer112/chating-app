package com.example

import com.example.data.model.ChatMessage
import com.example.data.model.PrivacySettings
import com.example.data.model.SERVER_MANAGED_ADMIN_NOTICE
import com.example.data.model.E2EE_ADMIN_CONTENT_NOTICE
import com.example.data.repository.ServerMessageRepository
import com.example.security.MessageSecurityBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerManagedMessagingTest {

    @Test
    fun chatMessageHelpersDetectServerManagedAndUnrecoverableLegacyModes() {
        val serverMsg = ChatMessage(
            id = "m1",
            chatId = "c1",
            senderId = "u1",
            encryptionMode = ServerMessageRepository.MODE_SERVER_MANAGED_V1,
            serverKeyId = "k1",
            serverWrappedDek = "iv.tag.ct",
            serverEncryptedPayload = "iv.tag.payload"
        )
        assertTrue(serverMsg.isServerManagedEncrypted)
        assertFalse(serverMsg.isUnrecoverableLegacy)
        assertTrue(ServerMessageRepository.needsServerDecryption(serverMsg))

        val unrecoverableMsg = ChatMessage(
            id = "m2",
            chatId = "c1",
            senderId = "u1",
            encryptionMode = ServerMessageRepository.MODE_UNRECOVERABLE_LEGACY,
            isEncrypted = true
        )
        assertFalse(unrecoverableMsg.isServerManagedEncrypted)
        assertTrue(unrecoverableMsg.isUnrecoverableLegacy)
        assertFalse(ServerMessageRepository.needsServerDecryption(unrecoverableMsg))
    }

    @Test
    fun messageSecurityBridgeCachesServerDecryptedTextAndHonorsUnrecoverableLegacy() {
        val bridge = MessageSecurityBridge()
        val serverMsg = ChatMessage(
            id = "m10",
            chatId = "chat1",
            senderId = "alice",
            isEncrypted = true,
            encryptionMode = ServerMessageRepository.MODE_SERVER_MANAGED_V1,
            serverKeyId = "k1",
            serverWrappedDek = "a.b.c",
            serverEncryptedPayload = "d.e.f"
        )
        assertFalse(bridge.hasCachedServerMessage(serverMsg))

        val before = bridge.decryptMessagesForDisplay(
            messages = listOf(serverMsg),
            currentUid = "bob",
            localMaterial = null,
            keyBundles = emptyMap()
        ).first()
        assertEquals("Decrypting message...", before.decryptionError)

        bridge.cacheServerDecryptedMessage(
            message = serverMsg,
            text = "Readable server-managed message",
            replyToPreview = "Quoted reply"
        )
        assertTrue(bridge.hasCachedServerMessage(serverMsg))

        val after = bridge.decryptMessagesForDisplay(
            messages = listOf(serverMsg),
            currentUid = "bob",
            localMaterial = null,
            keyBundles = emptyMap()
        ).first()
        assertEquals("Readable server-managed message", after.text)
        assertEquals("Quoted reply", after.replyToPreview)
        assertEquals("", after.decryptionError)

        val unrec = ChatMessage(
            id = "m11",
            chatId = "chat1",
            senderId = "alice",
            isEncrypted = true,
            encryptionMode = ServerMessageRepository.MODE_UNRECOVERABLE_LEGACY
        )
        val unrecDisplay = bridge.decryptMessagesForDisplay(
            messages = listOf(unrec),
            currentUid = "bob",
            localMaterial = null,
            keyBundles = emptyMap()
        ).first()
        assertEquals("", unrecDisplay.text)
        assertEquals("Cannot decrypt: original encryption key is unavailable.", unrecDisplay.decryptionError)
    }

    @Test
    fun privacySettingsAndAdminNoticesEnforceStrictClientSideE2ee() {
        val defaults = PrivacySettings()
        assertTrue(defaults.e2eeEnabled)
        assertEquals("declined", defaults.migrationConsentStatus)
        assertEquals(ServerMessageRepository.MODE_E2EE_V1, defaults.encryptionPolicyVersion)

        assertTrue(SERVER_MANAGED_ADMIN_NOTICE.contains("zero-knowledge"))
        assertTrue(SERVER_MANAGED_ADMIN_NOTICE.contains("cannot decrypt"))
        assertTrue(E2EE_ADMIN_CONTENT_NOTICE.contains("end-to-end encrypted"))
        assertTrue(E2EE_ADMIN_CONTENT_NOTICE.contains("cannot decrypt"))
        assertTrue(ServerMessageRepository.HONEST_DISCLOSURE.contains("strict client-side end-to-end encryption"))
        assertTrue(ServerMessageRepository.HONEST_DISCLOSURE.contains("neither the server nor administrators can decrypt"))
    }
}
