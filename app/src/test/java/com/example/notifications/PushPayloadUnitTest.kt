package com.example.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PushPayloadUnitTest {

    @Test
    fun parseRemotePayload_parsesDirectMessageFieldsAndTimestamp() {
        val sentAtMs = 1_735_000_000_000L
        val payload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "type" to "chat_message",
                "chatId" to "dm_alice_bob",
                "messageId" to "msg_123",
                "senderId" to "uid_alice",
                "senderName" to "Alice",
                "chatTitle" to "Alice",
                "isGroup" to "false",
                "senderPhotoUrl" to "https://cdn.example.com/avatars/alice.png",
                "preview" to "Hello from background!",
                "isLockedChat" to "false",
                "sentAtEpochMs" to sentAtMs.toString()
            )
        )

        assertNotNull(payload)
        assertEquals("dm_alice_bob", payload!!.chatId)
        assertEquals("msg_123", payload.messageId)
        assertEquals("uid_alice", payload.senderId)
        assertEquals("Alice", payload.displayTitle)
        assertEquals("Hello from background!", payload.displayPreview)
        assertEquals(sentAtMs, payload.sentAtEpochMs)
    }

    @Test
    fun parseRemotePayload_formatsGroupTitleAndRedactsLockedChat() {
        val groupPayload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "chatId" to "grp_design",
                "senderName" to "Alice",
                "chatTitle" to "Design Team",
                "isGroup" to "true",
                "preview" to "Uploaded mockups"
            )
        )!!
        assertEquals("Alice • Design Team", groupPayload.displayTitle)
        assertEquals("Uploaded mockups", groupPayload.displayPreview)

        val lockedPayload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "chatId" to "dm_secret",
                "senderName" to "Alice",
                "preview" to "Top secret code",
                "isLockedChat" to "true"
            )
        )!!
        assertEquals("Locked Chat", lockedPayload.displayTitle)
        assertEquals("New private message", lockedPayload.displayPreview)
    }

    @Test
    fun parseRemotePayload_rejectsMissingChatId() {
        val payload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf("senderName" to "Alice", "preview" to "No chat id")
        )
        assertNull(payload)
    }

    @Test
    fun isSafePublicHttpsUrl_allowsPublicHttpsAndBlocksNonHttpsOrPrivateHosts() {
        assertTrue(PulseFirebaseMessagingService.isSafePublicHttpsUrl("https://lh3.googleusercontent.com/a/avatar.png"))
        assertTrue(PulseFirebaseMessagingService.isSafePublicHttpsUrl("https://firebasestorage.googleapis.com/v0/b/app/o/pic.jpg"))

        assertFalse(PulseFirebaseMessagingService.isSafePublicHttpsUrl("http://example.com/avatar.png"))
        assertFalse(PulseFirebaseMessagingService.isSafePublicHttpsUrl("https://localhost/avatar.png"))
        assertFalse(PulseFirebaseMessagingService.isSafePublicHttpsUrl("https://127.0.0.1/avatar.png"))
        assertFalse(PulseFirebaseMessagingService.isSafePublicHttpsUrl("https://10.0.0.5/avatar.png"))
        assertFalse(PulseFirebaseMessagingService.isSafePublicHttpsUrl("https://169.254.169.254/latest/meta-data"))
        assertFalse(PulseFirebaseMessagingService.isSafePublicHttpsUrl("https://192.168.1.10/avatar.png"))
        assertFalse(PulseFirebaseMessagingService.isSafePublicHttpsUrl("https://172.16.0.2/avatar.png"))
        assertFalse(PulseFirebaseMessagingService.isSafePublicHttpsUrl(""))
    }

    @Test
    fun foregroundStateSuppression_matchesActiveChatOnlyWhenInForeground() {
        PushNotificationStateStore.setAppForeground(false)
        PushNotificationStateStore.setActiveChatId("dm_alice_bob")
        assertFalse(PushNotificationStateStore.shouldSuppressBanner("dm_alice_bob"))

        PushNotificationStateStore.setAppForeground(true)
        assertTrue(PushNotificationStateStore.shouldSuppressBanner("dm_alice_bob"))
        assertFalse(PushNotificationStateStore.shouldSuppressBanner("dm_carol_bob"))

        PushNotificationStateStore.setActiveChatId(null)
        assertFalse(PushNotificationStateStore.shouldSuppressBanner("dm_alice_bob"))
    }
}
