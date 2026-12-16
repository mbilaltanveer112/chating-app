package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class StatusType(val wireValue: String) {
    TEXT("text"),
    IMAGE("image");

    companion object {
        fun fromWire(value: String?): StatusType =
            entries.firstOrNull { it.wireValue == value } ?: TEXT
    }
}

@Keep
@IgnoreExtraProperties
data class StatusUpdate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val userAvatarData: String = "",
    val userPhotoUrl: String = "",
    val type: String = StatusType.TEXT.wireValue,
    val text: String = "",
    val backgroundColorHex: String = "#075E54",
    val mediaData: String = "",
    val mediaUrl: String = "",
    val viewedByUids: List<String> = emptyList(),
    val expiresAtEpochMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val statusType: StatusType
        get() = StatusType.fromWire(type)

    val createdEpochMs: Long
        get() = createdAt?.toDate()?.time ?: 0L

    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtEpochMs > 0L && expiresAtEpochMs <= nowMs

    fun isViewedBy(uid: String): Boolean =
        uid.isNotBlank() && viewedByUids.contains(uid)
}

data class UserStatusGroup(
    val userId: String,
    val userName: String,
    val avatarData: String,
    val photoUrl: String,
    val statuses: List<StatusUpdate>,
    val hasUnviewed: Boolean,
    val latestTimestampMs: Long
) {
    val firstUnviewedIndex: Int
        get() = statuses.indexOfFirst { !it.isViewedBy(viewerUidPlaceholder) }.coerceAtLeast(0)

    fun firstUnviewedIndexFor(viewerUid: String): Int =
        statuses.indexOfFirst { !it.isViewedBy(viewerUid) }.coerceAtLeast(0)

    private companion object {
        const val viewerUidPlaceholder = ""
    }
}

data class StatusFeedPartition(
    val myStatuses: List<StatusUpdate> = emptyList(),
    val recentUpdates: List<UserStatusGroup> = emptyList(),
    val viewedUpdates: List<UserStatusGroup> = emptyList()
)

fun groupStatusesForFeed(
    allStatuses: List<StatusUpdate>,
    currentUserId: String,
    blockedUserIds: Set<String> = emptySet(),
    usersMap: Map<String, PublicProfile> = emptyMap(),
    nowMs: Long = System.currentTimeMillis()
): StatusFeedPartition {
    val active = allStatuses
        .filter { !it.isExpired(nowMs) }
        .filter { it.userId == currentUserId || !blockedUserIds.contains(it.userId) }

    val mine = active
        .filter { it.userId == currentUserId }
        .sortedBy { it.createdEpochMs }

    val othersByUser = active
        .filter { it.userId != currentUserId }
        .groupBy { it.userId }
        .map { (uid, items) ->
            val ordered = items.sortedBy { it.createdEpochMs }
            val latest = ordered.last()
            val profile = usersMap[uid]
            val resolvedName = profile?.displayName?.takeIf { it.isNotBlank() }
                ?: latest.userName.ifBlank { "Contact" }
            val resolvedAvatar = profile?.avatarData?.takeIf { it.isNotBlank() }
                ?: latest.userAvatarData
            val resolvedPhotoUrl = profile?.photoUrl?.takeIf { it.isNotBlank() }
                ?: latest.userPhotoUrl
            val hasUnviewed = ordered.any { !it.isViewedBy(currentUserId) }
            UserStatusGroup(
                userId = uid,
                userName = resolvedName,
                avatarData = resolvedAvatar,
                photoUrl = resolvedPhotoUrl,
                statuses = ordered,
                hasUnviewed = hasUnviewed,
                latestTimestampMs = latest.createdEpochMs
            )
        }

    val recent = othersByUser
        .filter { it.hasUnviewed }
        .sortedByDescending { it.latestTimestampMs }

    val viewed = othersByUser
        .filter { !it.hasUnviewed }
        .sortedByDescending { it.latestTimestampMs }

    return StatusFeedPartition(
        myStatuses = mine,
        recentUpdates = recent,
        viewedUpdates = viewed
    )
}

fun formatStatusTimestamp(
    epochMs: Long,
    nowMs: Long = System.currentTimeMillis(),
    locale: Locale = Locale.getDefault()
): String {
    if (epochMs <= 0L) return "Just now"
    val diffMs = (nowMs - epochMs).coerceAtLeast(0L)
    if (diffMs < 60_000L) return "Just now"

    val targetCal = Calendar.getInstance(locale).apply { timeInMillis = epochMs }
    val nowCal = Calendar.getInstance(locale).apply { timeInMillis = nowMs }
    val timeFormat = SimpleDateFormat("h:mm a", locale)
    val timeText = timeFormat.format(Date(epochMs))

    val sameYear = targetCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
    val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - targetCal.get(Calendar.DAY_OF_YEAR)

    return when {
        sameYear && dayDiff == 0 -> "Today, $timeText"
        sameYear && dayDiff == 1 -> "Yesterday, $timeText"
        else -> SimpleDateFormat("MMM d, h:mm a", locale).format(Date(epochMs))
    }
}
