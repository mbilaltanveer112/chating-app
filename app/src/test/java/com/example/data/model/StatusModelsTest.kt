package com.example.data.model

import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Date
import java.util.Locale

class StatusModelsTest {

    @Test
    fun groupStatusesForFeed_partitionsMyRecentViewedAndFiltersExpiredOrBlocked() {
        val nowMs = 1_735_000_000_000L
        val futureExpiry = nowMs + 12 * 3600_000L
        val pastExpiry = nowMs - 60_000L

        val statuses = listOf(
            StatusUpdate(
                id = "st_me",
                userId = "uid_me",
                userName = "Me",
                text = "My active update",
                expiresAtEpochMs = futureExpiry,
                createdAt = Timestamp(Date(nowMs - 300_000L))
            ),
            StatusUpdate(
                id = "st_ali_1",
                userId = "uid_ali",
                userName = "Ali",
                text = "Coffee time",
                viewedByUids = emptyList(),
                expiresAtEpochMs = futureExpiry,
                createdAt = Timestamp(Date(nowMs - 120_000L))
            ),
            StatusUpdate(
                id = "st_sara_1",
                userId = "uid_sara",
                userName = "Sara",
                text = "Morning walk",
                viewedByUids = listOf("uid_me"),
                expiresAtEpochMs = futureExpiry,
                createdAt = Timestamp(Date(nowMs - 600_000L))
            ),
            StatusUpdate(
                id = "st_expired",
                userId = "uid_old",
                userName = "Old",
                text = "Expired status",
                expiresAtEpochMs = pastExpiry,
                createdAt = Timestamp(Date(nowMs - 25 * 3600_000L))
            ),
            StatusUpdate(
                id = "st_blocked",
                userId = "uid_blocked",
                userName = "Blocked",
                text = "Should not show",
                expiresAtEpochMs = futureExpiry,
                createdAt = Timestamp(Date(nowMs - 90_000L))
            )
        )

        val partition = groupStatusesForFeed(
            allStatuses = statuses,
            currentUserId = "uid_me",
            blockedUserIds = setOf("uid_blocked"),
            nowMs = nowMs
        )

        assertEquals(1, partition.myStatuses.size)
        assertEquals("st_me", partition.myStatuses.first().id)

        assertEquals(1, partition.recentUpdates.size)
        assertEquals("uid_ali", partition.recentUpdates.first().userId)
        assertTrue(partition.recentUpdates.first().hasUnviewed)

        assertEquals(1, partition.viewedUpdates.size)
        assertEquals("uid_sara", partition.viewedUpdates.first().userId)
        assertFalse(partition.viewedUpdates.first().hasUnviewed)
    }

    @Test
    fun formatStatusTimestamp_formatsJustNowTodayAndYesterday() {
        val cal = Calendar.getInstance(Locale.US).apply {
            set(2026, Calendar.NOVEMBER, 23, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis

        assertEquals("Just now", formatStatusTimestamp(nowMs - 15_000L, nowMs, Locale.US))

        val todayMorning = (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 30)
        }.timeInMillis
        assertEquals("Today, 10:30 AM", formatStatusTimestamp(todayMorning, nowMs, Locale.US))

        val yesterdayMorning = (cal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -1)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 15)
        }.timeInMillis
        assertEquals("Yesterday, 9:15 AM", formatStatusTimestamp(yesterdayMorning, nowMs, Locale.US))
    }
}
