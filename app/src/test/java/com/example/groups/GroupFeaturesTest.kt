package com.example.groups

import com.example.data.model.ChatMessage
import com.example.data.model.MessageType
import com.example.data.model.PublicProfile
import com.example.ui.components.applyMentionSelection
import com.example.ui.components.buildMentionCandidates
import com.example.ui.components.extractActiveMentionQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GroupFeaturesTest {

    @Test
    fun pollVoteHelpers_computeSingleAndMultiChoiceCountsAccurately() {
        val poll = ChatMessage(
            id = "poll_1",
            type = MessageType.POLL.wireValue,
            pollQuestion = "Snack?",
            pollOptions = listOf("Tacos", "Ramen", "Pizza"),
            pollVotes = mapOf(
                "u1" to "0",
                "u2" to "0,2",
                "u3" to "",
                "u4" to "2"
            ),
            pollAllowMultiple = true
        )

        assertEquals(setOf(0), poll.pollVotesForUser("u1"))
        assertEquals(setOf(0, 2), poll.pollVotesForUser("u2"))
        assertEquals(emptySet<Int>(), poll.pollVotesForUser("u3"))
        assertEquals(emptySet<Int>(), poll.pollVotesForUser("missing"))

        assertEquals(2, poll.pollOptionVoteCount(0))
        assertEquals(0, poll.pollOptionVoteCount(1))
        assertEquals(2, poll.pollOptionVoteCount(2))
        assertEquals(3, poll.totalPollVoters())
    }

    @Test
    fun mentionQuery_extractsOnlyValidTrailingAtTokens() {
        assertEquals("", extractActiveMentionQuery("@"))
        assertEquals("ali", extractActiveMentionQuery("Hey @ali"))
        assertEquals("bo", extractActiveMentionQuery("Ping @Alice and @bo"))
        assertNull(extractActiveMentionQuery("email@domain.com"))
        assertNull(extractActiveMentionQuery("Hey @Alice done"))
        assertNull(extractActiveMentionQuery("no mention here"))
    }

    @Test
    fun applyMentionSelection_replacesTrailingQueryCleanly() {
        assertEquals("@Alice ", applyMentionSelection("@al", "Alice"))
        assertEquals("Hey @Bob Smith ", applyMentionSelection("Hey @bo", "Bob Smith"))
        assertEquals("Hello @Alice ", applyMentionSelection("Hello @", "Alice"))
    }

    @Test
    fun buildMentionCandidates_excludesSelfAndSortsByDisplayName() {
        val candidates = buildMentionCandidates(
            memberUids = listOf("me", "u2", "u1", "u2"),
            memberNames = mapOf("u1" to "Zara", "u2" to "Bilal"),
            usersMap = mapOf(
                "u2" to PublicProfile(userId = "u2", displayName = "Bilal Ahmed")
            ),
            currentUserId = "me"
        )

        assertEquals(listOf("Bilal Ahmed", "Zara"), candidates.map { it.displayName })
    }
}
