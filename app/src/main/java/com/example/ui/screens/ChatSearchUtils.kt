package com.example.ui.screens

import com.example.data.model.ChatRoom
import com.example.data.model.PublicProfile

enum class ChatListFilter {
    INBOX,
    UNREAD,
    MUTED,
    GROUPS,
    ARCHIVED
}

data class ChatSearchResults(
    val directChats: List<ChatRoom>,
    val groupChats: List<ChatRoom>,
    val contacts: List<PublicProfile>
) {
    val isEmpty: Boolean
        get() = directChats.isEmpty() && groupChats.isEmpty() && contacts.isEmpty()
}

object ChatSearchMatcher {

    fun filterChats(
        chats: List<ChatRoom>,
        currentUserId: String,
        query: String,
        filter: ChatListFilter,
        usersMap: Map<String, PublicProfile> = emptyMap(),
        lockedChatIds: Set<String> = emptySet(),
        mutedChatIds: Set<String> = emptySet()
    ): List<ChatRoom> {
        val q = query.trim().lowercase()
        return chats.filter { room ->
            if (lockedChatIds.contains(room.id)) return@filter false
            val filterMatch = when (filter) {
                ChatListFilter.INBOX -> !room.isArchivedBy(currentUserId)
                ChatListFilter.UNREAD -> !room.isArchivedBy(currentUserId) && room.isUnreadFor(currentUserId)
                ChatListFilter.MUTED -> !room.isArchivedBy(currentUserId) && mutedChatIds.contains(room.id)
                ChatListFilter.GROUPS -> !room.isArchivedBy(currentUserId) && room.isGroup
                ChatListFilter.ARCHIVED -> room.isArchivedBy(currentUserId)
            }
            if (!filterMatch) return@filter false
            if (q.isEmpty()) return@filter true

            matchesRoom(room, currentUserId, q, usersMap)
        }
    }

    fun searchAcrossChatsAndContacts(
        chats: List<ChatRoom>,
        contacts: List<PublicProfile>,
        currentUserId: String,
        query: String,
        filter: ChatListFilter,
        usersMap: Map<String, PublicProfile> = emptyMap(),
        lockedChatIds: Set<String> = emptySet(),
        mutedChatIds: Set<String> = emptySet(),
        blockedUserIds: Set<String> = emptySet()
    ): ChatSearchResults {
        val matchedChats = filterChats(
            chats = chats,
            currentUserId = currentUserId,
            query = query,
            filter = filter,
            usersMap = usersMap,
            lockedChatIds = lockedChatIds,
            mutedChatIds = mutedChatIds
        )
        val groupChats = matchedChats.filter { it.isGroup }
        val directChats = matchedChats.filter { !it.isGroup }

        val q = query.trim().lowercase()
        if (q.isEmpty() || filter == ChatListFilter.GROUPS || filter == ChatListFilter.ARCHIVED ||
            filter == ChatListFilter.UNREAD || filter == ChatListFilter.MUTED
        ) {
            return ChatSearchResults(
                directChats = directChats,
                groupChats = groupChats,
                contacts = emptyList()
            )
        }

        val existingDirectPartnerUids = directChats
            .mapNotNull { it.otherMemberUid(currentUserId) }
            .toSet()

        val matchedContacts = contacts.filter { profile ->
            profile.userId != currentUserId &&
                !blockedUserIds.contains(profile.userId) &&
                !existingDirectPartnerUids.contains(profile.userId) &&
                (profile.displayName.lowercase().contains(q) ||
                    profile.handle.lowercase().contains(q) ||
                    profile.bio.lowercase().contains(q))
        }

        return ChatSearchResults(
            directChats = directChats,
            groupChats = groupChats,
            contacts = matchedContacts
        )
    }

    private fun matchesRoom(
        room: ChatRoom,
        currentUserId: String,
        normalizedQuery: String,
        usersMap: Map<String, PublicProfile>
    ): Boolean {
        if (room.displayTitleFor(currentUserId).lowercase().contains(normalizedQuery)) return true
        if (room.title.lowercase().contains(normalizedQuery)) return true
        if (room.lastMessageText.lowercase().contains(normalizedQuery)) return true

        val memberNameMatch = room.memberNames.entries.any { (uid, name) ->
            uid != currentUserId && name.lowercase().contains(normalizedQuery)
        }
        if (memberNameMatch) return true

        return room.memberUids.any { uid ->
            if (uid == currentUserId) return@any false
            val profile = usersMap[uid] ?: return@any false
            profile.displayName.lowercase().contains(normalizedQuery) ||
                profile.handle.lowercase().contains(normalizedQuery)
        }
    }

    /**
     * Searches cached/decrypted messages across all unlocked chats.
     * Excludes deleted messages, View Once messages, and undecryptable entries to preserve privacy.
     */
    fun searchMessagesAcrossChats(
        messagesByChat: Map<String, List<com.example.data.model.ChatMessage>>,
        chats: List<ChatRoom>,
        currentUserId: String,
        query: String,
        lockedChatIds: Set<String> = emptySet(),
        maxResults: Int = 40
    ): List<GlobalMessageMatch> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        val roomsById = chats.associateBy { it.id }
        val matches = mutableListOf<GlobalMessageMatch>()

        messagesByChat.forEach { (chatId, messages) ->
            if (lockedChatIds.contains(chatId)) return@forEach
            val room = roomsById[chatId] ?: return@forEach
            val chatTitle = room.displayTitleFor(currentUserId)
            messages.forEach { msg ->
                if (msg.deleted || msg.viewOnce || msg.decryptionError.isNotBlank()) return@forEach
                val cleanText = msg.text.replace("\u2063", "").trim()
                val fileName = msg.mediaFileName.trim()
                val matchedText = when {
                    cleanText.lowercase().contains(q) -> cleanText
                    fileName.isNotEmpty() && fileName.lowercase().contains(q) -> "File: $fileName"
                    else -> null
                }
                if (matchedText != null) {
                    matches.add(
                        GlobalMessageMatch(
                            chatId = chatId,
                            chatTitle = chatTitle,
                            isGroup = room.isGroup,
                            messageId = msg.id,
                            senderName = if (msg.senderId == currentUserId) "You" else msg.senderName.ifBlank { chatTitle },
                            snippet = matchedText,
                            timestampMs = msg.createdAt?.toDate()?.time ?: 0L
                        )
                    )
                }
            }
        }

        return matches
            .sortedByDescending { it.timestampMs }
            .take(maxResults)
    }
}

data class GlobalMessageMatch(
    val chatId: String,
    val chatTitle: String,
    val isGroup: Boolean,
    val messageId: String,
    val senderName: String,
    val snippet: String,
    val timestampMs: Long
)

