package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ChatExtrasStore
import com.example.data.local.STATUS_AUDIENCE_CONTACTS
import com.example.data.local.STATUS_AUDIENCE_EVERYONE
import com.example.data.local.STATUS_AUDIENCE_EXCEPT
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.PublicProfile
import com.example.data.model.StatusUpdate
import com.example.ui.components.ChatHeaderStatusMode
import com.example.ui.components.StatusAudienceMode
import com.example.ui.components.computeAudioWaveHeights
import com.example.ui.components.computeUniqueStatusViewerUids
import com.example.ui.components.filterContactsForStatusPrivacy
import com.example.ui.components.isStatusVisibleToAudience
import com.example.ui.components.resolveChatHeaderStatusMode
import com.example.ui.components.shouldUseSplitChatLayout
import com.example.ui.screens.CallHistoryFilter
import com.example.ui.screens.filterCallHistory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PolishAndAdaptiveTest {

    @Test
    fun filterCallHistory_supportsVoiceVideoMissedAndSearch() {
        val me = "u_me"
        val alice = PublicProfile(userId = "u_alice", displayName = "Alice Vance", handle = "alice_v")
        val bob = PublicProfile(userId = "u_bob", displayName = "Bob Stone", handle = "bobby")
        val users = mapOf(alice.userId to alice, bob.userId to bob)

        val missedVoice = CallSession(
            id = "c1",
            callerId = "u_alice",
            callerName = "Alice Vance",
            calleeId = me,
            calleeName = "Me",
            callType = CallType.VOICE.wireValue,
            status = CallStatus.MISSED.wireValue
        )
        val outgoingVideo = CallSession(
            id = "c2",
            callerId = me,
            callerName = "Me",
            calleeId = "u_bob",
            calleeName = "Bob Stone",
            callType = CallType.VIDEO.wireValue,
            status = CallStatus.ENDED.wireValue
        )
        val incomingVoice = CallSession(
            id = "c3",
            callerId = "u_bob",
            callerName = "Bob Stone",
            calleeId = me,
            calleeName = "Me",
            callType = CallType.VOICE.wireValue,
            status = CallStatus.ENDED.wireValue
        )
        val all = listOf(missedVoice, outgoingVideo, incomingVoice)

        assertEquals(3, filterCallHistory(all, CallHistoryFilter.ALL, "", me, users).size)
        assertEquals(listOf("c1"), filterCallHistory(all, CallHistoryFilter.MISSED, "", me, users).map { it.id })
        assertEquals(listOf("c1", "c3"), filterCallHistory(all, CallHistoryFilter.VOICE, "", me, users).map { it.id })
        assertEquals(listOf("c2"), filterCallHistory(all, CallHistoryFilter.VIDEO, "", me, users).map { it.id })
        assertEquals(listOf("c3"), filterCallHistory(all, CallHistoryFilter.INCOMING, "", me, users).map { it.id })
        assertEquals(listOf("c2"), filterCallHistory(all, CallHistoryFilter.OUTGOING, "", me, users).map { it.id })
        assertEquals(listOf("c1"), filterCallHistory(all, CallHistoryFilter.ALL, "alice_v", me, users).map { it.id })
        assertEquals(listOf("c2"), filterCallHistory(all, CallHistoryFilter.VIDEO, "bob", me, users).map { it.id })
    }

    @Test
    fun statusAudienceVisibility_enforcesEveryoneContactsAndExcluded() {
        val author = "u_author"
        val contact = "u_contact"
        val hidden = "u_hidden"
        val stranger = "u_stranger"
        val contacts = setOf(contact, hidden)
        val hiddenSet = setOf(hidden)

        // Author always sees own status
        assertTrue(isStatusVisibleToAudience(StatusAudienceMode.CONTACTS, author, author, emptySet(), setOf(author)))
        assertTrue(isStatusVisibleToAudience(StatusAudienceMode.EXCEPT_SELECTED, author, author, emptySet(), setOf(author)))

        // Everyone
        assertTrue(isStatusVisibleToAudience(StatusAudienceMode.EVERYONE, stranger, author, contacts, hiddenSet))

        // Contacts only
        assertTrue(isStatusVisibleToAudience(StatusAudienceMode.CONTACTS, contact, author, contacts, hiddenSet))
        assertFalse(isStatusVisibleToAudience(StatusAudienceMode.CONTACTS, stranger, author, contacts, hiddenSet))

        // Contacts except selected
        assertTrue(isStatusVisibleToAudience(StatusAudienceMode.EXCEPT_SELECTED, contact, author, contacts, hiddenSet))
        assertFalse(isStatusVisibleToAudience(StatusAudienceMode.EXCEPT_SELECTED, hidden, author, contacts, hiddenSet))
    }

    @Test
    fun shouldUseSplitChatLayout_activatesOnlyOnExpandedChatsWithoutOverlays() {
        assertFalse(shouldUseSplitChatLayout(412f, isChatsTabSelected = true, hasOverlayOpen = false))
        assertFalse(shouldUseSplitChatLayout(720f, isChatsTabSelected = true, hasOverlayOpen = false))
        assertTrue(shouldUseSplitChatLayout(840f, isChatsTabSelected = true, hasOverlayOpen = false))
        assertTrue(shouldUseSplitChatLayout(1280f, isChatsTabSelected = true, hasOverlayOpen = false))
        assertFalse(shouldUseSplitChatLayout(1280f, isChatsTabSelected = false, hasOverlayOpen = false))
        assertFalse(shouldUseSplitChatLayout(1280f, isChatsTabSelected = true, hasOverlayOpen = true))
    }

    @Test
    fun chatExtrasStore_persistsReadReceiptsAndStatusPrivacyLocally() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = ChatExtrasStore(ctx)
        val uid = "test_privacy_user_${System.nanoTime()}"

        val initial = store.observe(uid).first()
        assertTrue(initial.readReceiptsEnabled)
        assertEquals(STATUS_AUDIENCE_EVERYONE, initial.statusAudienceMode)
        assertTrue(initial.statusHiddenUserIds.isEmpty())

        store.setReadReceiptsEnabled(uid, false)
        store.setStatusPrivacy(uid, STATUS_AUDIENCE_EXCEPT, setOf("u_1", "u_2", ""))
        val updated = store.observe(uid).first()
        assertFalse(updated.readReceiptsEnabled)
        assertEquals(STATUS_AUDIENCE_EXCEPT, updated.statusAudienceMode)
        assertEquals(setOf("u_1", "u_2"), updated.statusHiddenUserIds)

        store.setStatusPrivacy(uid, STATUS_AUDIENCE_CONTACTS, emptySet())
        val updatedContacts = store.observe(uid).first()
        assertEquals(STATUS_AUDIENCE_CONTACTS, updatedContacts.statusAudienceMode)
        assertTrue(updatedContacts.statusHiddenUserIds.isEmpty())
    }

    @Test
    fun headerWaveAndPriority_reactsToRecordingPausedAndTyping() {
        assertEquals(
            ChatHeaderStatusMode.RECORDING,
            resolveChatHeaderStatusMode(isRecording = true, isRecordingPaused = false, isPreviewReady = false, othersTyping = true)
        )
        assertEquals(
            ChatHeaderStatusMode.RECORDING_PAUSED,
            resolveChatHeaderStatusMode(isRecording = true, isRecordingPaused = true, isPreviewReady = false, othersTyping = true)
        )
        assertEquals(
            ChatHeaderStatusMode.TYPING,
            resolveChatHeaderStatusMode(isRecording = false, isRecordingPaused = false, isPreviewReady = false, othersTyping = true)
        )
        assertEquals(
            ChatHeaderStatusMode.PRESENCE,
            resolveChatHeaderStatusMode(isRecording = false, isRecordingPaused = false, isPreviewReady = true, othersTyping = false)
        )

        val activeBars = computeAudioWaveHeights(barCount = 5, phaseRadians = 1.57f, isActive = true)
        val pausedBars = computeAudioWaveHeights(barCount = 5, phaseRadians = 1.57f, isActive = false)
        assertEquals(5, activeBars.size)
        assertTrue(activeBars.any { it > pausedBars.max() })
        assertTrue(pausedBars.all { it in 0.1f..0.4f })
    }

    @Test
    fun computeUniqueStatusViewerUids_deduplicatesAndExcludesSelfAndBlanks() {
        val me = "u_me"
        val s1 = StatusUpdate(id = "s1", userId = me, viewedByUids = listOf("u_alice", "", me, "u_bob", "u_alice"))
        val s2 = StatusUpdate(id = "s2", userId = me, viewedByUids = listOf("u_bob", "u_carol", " "))

        assertEquals(listOf("u_alice", "u_bob"), computeUniqueStatusViewerUids(listOf(s1), me))
        assertEquals(listOf("u_alice", "u_bob", "u_carol"), computeUniqueStatusViewerUids(listOf(s1, s2), me))
    }

    @Test
    fun filterContactsForStatusPrivacy_matchesNameAndHandle() {
        val alice = PublicProfile(userId = "u1", displayName = "Alice Vance", handle = "@alice_v")
        val bob = PublicProfile(userId = "u2", displayName = "Bob Stone", handle = "bobby")
        val contacts = listOf(alice, bob)

        assertEquals(contacts, filterContactsForStatusPrivacy(contacts, ""))
        assertEquals(contacts, filterContactsForStatusPrivacy(contacts, "   "))
        assertEquals(listOf(alice), filterContactsForStatusPrivacy(contacts, "vance"))
        assertEquals(listOf(alice), filterContactsForStatusPrivacy(contacts, "@alice_v"))
        assertEquals(listOf(bob), filterContactsForStatusPrivacy(contacts, "bobby"))
        assertTrue(filterContactsForStatusPrivacy(contacts, "zzz").isEmpty())
    }
}
