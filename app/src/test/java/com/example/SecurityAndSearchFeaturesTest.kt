package com.example.ui.components

import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MessageType
import com.example.ui.screens.ChatSearchMatcher
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndSearchFeaturesTest {

    @Test
    fun `qr payload parser accepts valid user and group links`() {
        val user = PulseQrPayloadParser.parse("pulsechat://user/Alex.Dev")
        assertEquals(PulseQrTarget.UserProfile("alex.dev"), user)

        val mention = PulseQrPayloadParser.parse("@Sam_01")
        assertEquals(PulseQrTarget.UserProfile("sam_01"), mention)

        val group = PulseQrPayloadParser.parse("pulsechat://group/ABCD1234")
        assertEquals(PulseQrTarget.GroupInvite("ABCD1234"), group)

        val bareCode = PulseQrPayloadParser.parse("TEAM2026")
        assertEquals(PulseQrTarget.GroupInvite("TEAM2026"), bareCode)
    }

    @Test
    fun `qr payload parser rejects malicious and malformed inputs`() {
        assertTrue(PulseQrPayloadParser.parse("") is PulseQrTarget.Invalid)
        assertTrue(PulseQrPayloadParser.parse("javascript:alert(1)") is PulseQrTarget.Invalid)
        assertTrue(PulseQrPayloadParser.parse("https://evil.example/group/123456") is PulseQrTarget.Invalid)
        assertTrue(PulseQrPayloadParser.parse("pulsechat://user/../admin") is PulseQrTarget.Invalid)
        assertTrue(PulseQrPayloadParser.parse("pulsechat://group/bad?param=1") is PulseQrTarget.Invalid)
        assertTrue(PulseQrPayloadParser.parse("pulsechat://user/" + "a".repeat(250)) is PulseQrTarget.Invalid)
        assertTrue(PulseQrPayloadParser.parse("pulsechat://group/ab\ncd") is PulseQrTarget.Invalid)
    }

    @Test
    fun `active session formatter marks current device first and sorts by recency`() {
        val now = 1_700_000_000_000L
        val sessions = mapOf(
            "dev_older" to Timestamp(Date(now - 600_000L)),
            "dev_recent" to Timestamp(Date(now - 30_000L)),
            "dev_current" to Timestamp(Date(now - 120_000L))
        )

        val list = ActiveSessionFormatter.buildSessionList(
            rawSessions = sessions,
            currentDeviceId = "dev_current",
            nowMs = now
        )

        assertEquals(3, list.size)
        assertEquals("dev_current", list[0].deviceKey)
        assertTrue(list[0].isCurrentDevice)
        assertTrue(list[0].isRecentlyActive)
        assertEquals("dev_recent", list[1].deviceKey)
        assertTrue(list[1].isRecentlyActive)
        assertEquals("dev_older", list[2].deviceKey)
        assertFalse(list[2].isRecentlyActive)
    }

    @Test
    fun `active session formatter includes current device when absent from map`() {
        val list = ActiveSessionFormatter.buildSessionList(
            rawSessions = emptyMap(),
            currentDeviceId = "my_phone_01",
            nowMs = 1_700_000_000_000L
        )
        assertEquals(1, list.size)
        assertTrue(list.first().isCurrentDevice)
        assertEquals("This Android device", list.first().displayLabel)
    }

    @Test
    fun `global message search skips locked chats deleted view once and decryption errors`() {
        val now = Timestamp(Date(1_700_000_000_000L))
        val openRoom = ChatRoom(id = "c1", type = "direct", title = "Alice", memberUids = listOf("me", "alice"))
        val lockedRoom = ChatRoom(id = "c2", type = "direct", title = "Secret", memberUids = listOf("me", "bob"))

        val messages = mapOf(
            "c1" to listOf(
                ChatMessage(id = "m1", chatId = "c1", senderId = "alice", senderName = "Alice", text = "Project launch meeting", createdAt = now),
                ChatMessage(id = "m2", chatId = "c1", senderId = "alice", senderName = "Alice", text = "Project launch deleted", deleted = true, createdAt = now),
                ChatMessage(id = "m3", chatId = "c1", senderId = "alice", senderName = "Alice", text = "Project launch secret", viewOnce = true, createdAt = now),
                ChatMessage(id = "m4", chatId = "c1", senderId = "alice", senderName = "Alice", text = "Project launch broken", decryptionError = "Key missing", createdAt = now)
            ),
            "c2" to listOf(
                ChatMessage(id = "m5", chatId = "c2", senderId = "bob", senderName = "Bob", text = "Project launch hidden", createdAt = now)
            )
        )

        val matches = ChatSearchMatcher.searchMessagesAcrossChats(
            messagesByChat = messages,
            chats = listOf(openRoom, lockedRoom),
            currentUserId = "me",
            query = "project launch",
            lockedChatIds = setOf("c2")
        )

        assertEquals(1, matches.size)
        assertEquals("m1", matches.first().messageId)
        assertEquals("c1", matches.first().chatId)
    }

    @Test
    fun `shared media filter separates docs voice notes and starred safely`() {
        val messages = listOf(
            ChatMessage(id = "d1", type = MessageType.DOCUMENT.wireValue, mediaFileName = "Budget_2026.pdf", senderName = "Alice"),
            ChatMessage(id = "v1", type = MessageType.VOICE.wireValue, durationMs = 65_000L, senderName = "Bob"),
            ChatMessage(id = "v2", type = MessageType.VOICE.wireValue, durationMs = 5_000L, viewOnce = true, senderName = "Bob"),
            ChatMessage(id = "t1", type = MessageType.TEXT.wireValue, text = "Important note", senderName = "Alice")
        )

        assertEquals(1, SharedMediaFilterHelper.filterDocuments(messages, "budget").size)
        assertEquals(0, SharedMediaFilterHelper.filterDocuments(messages, "invoice").size)

        val voice = SharedMediaFilterHelper.filterVoiceNotes(messages)
        assertEquals(1, voice.size)
        assertEquals("v1", voice.first().id)
        assertEquals("1:05", SharedMediaFilterHelper.formatDuration(65_000L))

        val starred = SharedMediaFilterHelper.filterStarred(messages, setOf("t1", "v2"))
        assertEquals(1, starred.size)
        assertEquals("t1", starred.first().id)
    }

    @Test
    fun `chat header status mode prioritizes active recording over paused and typing`() {
        assertEquals(
            ChatHeaderStatusMode.RECORDING,
            resolveChatHeaderStatusMode(
                isRecording = true,
                isRecordingPaused = false,
                isPreviewReady = false,
                othersTyping = true
            )
        )
        assertEquals(
            ChatHeaderStatusMode.RECORDING_PAUSED,
            resolveChatHeaderStatusMode(
                isRecording = true,
                isRecordingPaused = true,
                isPreviewReady = false,
                othersTyping = true
            )
        )
        assertEquals(
            ChatHeaderStatusMode.TYPING,
            resolveChatHeaderStatusMode(
                isRecording = true,
                isRecordingPaused = false,
                isPreviewReady = true,
                othersTyping = true
            )
        )
        assertEquals(
            ChatHeaderStatusMode.PRESENCE,
            resolveChatHeaderStatusMode(
                isRecording = false,
                isRecordingPaused = false,
                isPreviewReady = false,
                othersTyping = false
            )
        )
    }

    @Test
    fun `audio wave heights stay bounded and vary across active phase`() {
        val paused = computeAudioWaveHeights(barCount = 5, phaseRadians = 0.4f, isActive = false)
        assertEquals(5, paused.size)
        assertTrue(paused.all { it in 0.22f..0.36f })

        val frameA = computeAudioWaveHeights(barCount = 5, phaseRadians = 0f, isActive = true)
        val frameB = computeAudioWaveHeights(barCount = 5, phaseRadians = 1.6f, isActive = true)
        assertEquals(5, frameA.size)
        assertTrue(frameA.all { it in 0.22f..1.0f })
        assertTrue(frameA != frameB)
    }
}
