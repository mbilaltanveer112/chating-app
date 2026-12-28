package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.chatExtrasDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pulsechat_chat_extras"
)

data class StarredMessageMeta(
    val messageId: String,
    val chatId: String,
    val chatTitle: String,
    val senderName: String,
    val previewText: String,
    val savedAtEpochMs: Long
)

data class MessageReminderEntry(
    val messageId: String,
    val chatId: String,
    val chatTitle: String,
    val previewText: String,
    val remindAtEpochMs: Long
)

data class ScheduledMessageEntry(
    val id: String,
    val chatId: String,
    val chatTitle: String,
    val text: String,
    val scheduledAtEpochMs: Long
)

data class ChatExtrasState(
    val starredMessageIds: Set<String> = emptySet(),
    val starredMetaByMessageId: Map<String, StarredMessageMeta> = emptyMap(),
    val pinnedMessageByChat: Map<String, String> = emptyMap(),
    val editedMessageIds: Set<String> = emptySet(),
    val mutedChatIds: Set<String> = emptySet(),
    val mutedStatusUserIds: Set<String> = emptySet(),
    val draftByChat: Map<String, String> = emptyMap(),
    val quickReplies: List<String> = DEFAULT_QUICK_REPLIES,
    val remindersByMessageId: Map<String, MessageReminderEntry> = emptyMap(),
    val scheduledMessagesById: Map<String, ScheduledMessageEntry> = emptyMap(),
    val chatTextSizePreset: String = "normal",
    val recoveryPromptDismissed: Boolean = false,
    val consumedViewOnceMessageIds: Set<String> = emptySet(),
    val readReceiptsEnabled: Boolean = true,
    val statusAudienceMode: String = STATUS_AUDIENCE_EVERYONE,
    val statusHiddenUserIds: Set<String> = emptySet(),
    val clearedAtMillisByChat: Map<String, Long> = emptyMap()
) {
    fun clearedAtFor(chatId: String): Long? =
        if (chatId.isBlank()) null else clearedAtMillisByChat[chatId]?.takeIf { it > 0L }

    fun isMessageVisible(chatId: String, messageCreatedAtMs: Long?): Boolean =
        !isMessageClearedLocally(clearedAtFor(chatId), messageCreatedAtMs)
}

fun isMessageClearedLocally(clearedAtMs: Long?, messageCreatedAtMs: Long?): Boolean {
    if (clearedAtMs == null || clearedAtMs <= 0L) return false
    if (messageCreatedAtMs == null) return false
    return messageCreatedAtMs <= clearedAtMs
}

const val STATUS_AUDIENCE_EVERYONE = "everyone"
const val STATUS_AUDIENCE_CONTACTS = "contacts"
const val STATUS_AUDIENCE_EXCEPT = "except"

val DEFAULT_QUICK_REPLIES: List<String> = listOf(
    "On my way!",
    "I'll reply soon.",
    "Can we talk later?",
    "Thanks!"
)

/**
 * Local DataStore persistence for per-user starred messages & global index metadata,
 * pinned messages per chat, local edited-message markers, muted chats, composer drafts,
 * saved quick reply snippets, local message reminders, chat text size preference,
 * and one-time Chat Recovery Code prompt state.
 */
class ChatExtrasStore(context: Context) {

    private val appContext = context.applicationContext

    fun observe(userId: String): Flow<ChatExtrasState> {
        val starredKey = stringSetPreferencesKey("starred_msgs_$userId")
        val starredMetaKey = stringPreferencesKey("starred_meta_$userId")
        val pinnedKey = stringPreferencesKey("pinned_msg_map_$userId")
        val editedKey = stringSetPreferencesKey("edited_msgs_$userId")
        val mutedKey = stringSetPreferencesKey("muted_chats_$userId")
        val mutedStatusKey = stringSetPreferencesKey("muted_status_users_$userId")
        val draftKey = stringPreferencesKey("draft_msg_map_$userId")
        val quickRepliesKey = stringPreferencesKey("quick_replies_$userId")
        val remindersKey = stringPreferencesKey("msg_reminders_$userId")
        val scheduledKey = stringPreferencesKey("scheduled_msgs_$userId")
        val textSizeKey = stringPreferencesKey("chat_text_size_$userId")
        val dismissedKey = booleanPreferencesKey("recovery_prompt_dismissed_$userId")
        val viewOnceConsumedKey = stringSetPreferencesKey("view_once_consumed_$userId")
        val readReceiptsKey = booleanPreferencesKey("read_receipts_enabled_$userId")
        val statusAudienceKey = stringPreferencesKey("status_audience_mode_$userId")
        val statusHiddenKey = stringSetPreferencesKey("status_hidden_users_$userId")
        val clearedAtKey = stringPreferencesKey("cleared_at_map_$userId")
        return appContext.chatExtrasDataStore.data.map { prefs ->
            val pinnedMap = parseStringMap(prefs[pinnedKey].orEmpty())
            val draftMap = parseStringMap(prefs[draftKey].orEmpty())
            val savedSize = prefs[textSizeKey].orEmpty().ifBlank { "normal" }
            val rawReplies = prefs[quickRepliesKey]
            val quickReplies = if (rawReplies == null) {
                DEFAULT_QUICK_REPLIES
            } else {
                parseStringList(rawReplies)
            }
            ChatExtrasState(
                starredMessageIds = prefs[starredKey].orEmpty(),
                starredMetaByMessageId = parseStarredMetaMap(prefs[starredMetaKey].orEmpty()),
                pinnedMessageByChat = pinnedMap,
                editedMessageIds = prefs[editedKey].orEmpty(),
                mutedChatIds = prefs[mutedKey].orEmpty(),
                mutedStatusUserIds = prefs[mutedStatusKey].orEmpty(),
                draftByChat = draftMap,
                quickReplies = quickReplies,
                remindersByMessageId = parseRemindersMap(prefs[remindersKey].orEmpty()),
                scheduledMessagesById = parseScheduledMap(prefs[scheduledKey].orEmpty()),
                chatTextSizePreset = savedSize,
                recoveryPromptDismissed = prefs[dismissedKey] ?: false,
                consumedViewOnceMessageIds = prefs[viewOnceConsumedKey].orEmpty(),
                readReceiptsEnabled = prefs[readReceiptsKey] ?: true,
                statusAudienceMode = normalizeStatusAudienceMode(prefs[statusAudienceKey]),
                statusHiddenUserIds = prefs[statusHiddenKey].orEmpty(),
                clearedAtMillisByChat = parseLongMap(prefs[clearedAtKey].orEmpty())
            )
        }
    }

    suspend fun toggleStar(
        userId: String,
        messageId: String,
        chatId: String = "",
        chatTitle: String = "",
        senderName: String = "",
        previewText: String = ""
    ): Boolean {
        if (userId.isBlank() || messageId.isBlank()) return false
        val starredKey = stringSetPreferencesKey("starred_msgs_$userId")
        val starredMetaKey = stringPreferencesKey("starred_meta_$userId")
        var nowStarred = false
        appContext.chatExtrasDataStore.edit { prefs ->
            val current = prefs[starredKey].orEmpty().toMutableSet()
            val metaMap = parseStarredMetaMap(prefs[starredMetaKey].orEmpty()).toMutableMap()
            if (current.contains(messageId)) {
                current.remove(messageId)
                metaMap.remove(messageId)
                nowStarred = false
            } else {
                current.add(messageId)
                if (chatId.isNotBlank()) {
                    metaMap[messageId] = StarredMessageMeta(
                        messageId = messageId,
                        chatId = chatId,
                        chatTitle = chatTitle.ifBlank { "Conversation" },
                        senderName = senderName.ifBlank { "Member" },
                        previewText = previewText.take(240),
                        savedAtEpochMs = System.currentTimeMillis()
                    )
                }
                nowStarred = true
            }
            prefs[starredKey] = current
            prefs[starredMetaKey] = encodeStarredMetaMap(metaMap)
        }
        return nowStarred
    }

    suspend fun removeStar(userId: String, messageId: String) {
        if (userId.isBlank() || messageId.isBlank()) return
        val starredKey = stringSetPreferencesKey("starred_msgs_$userId")
        val starredMetaKey = stringPreferencesKey("starred_meta_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            val current = prefs[starredKey].orEmpty().toMutableSet()
            current.remove(messageId)
            val metaMap = parseStarredMetaMap(prefs[starredMetaKey].orEmpty()).toMutableMap()
            metaMap.remove(messageId)
            prefs[starredKey] = current
            prefs[starredMetaKey] = encodeStarredMetaMap(metaMap)
        }
    }

    suspend fun setMessageReminder(
        userId: String,
        entry: MessageReminderEntry
    ) {
        if (userId.isBlank() || entry.messageId.isBlank()) return
        val remindersKey = stringPreferencesKey("msg_reminders_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            val map = parseRemindersMap(prefs[remindersKey].orEmpty()).toMutableMap()
            map[entry.messageId] = entry.copy(previewText = entry.previewText.take(240))
            prefs[remindersKey] = encodeRemindersMap(map)
        }
    }

    suspend fun clearMessageReminder(userId: String, messageId: String) {
        if (userId.isBlank() || messageId.isBlank()) return
        val remindersKey = stringPreferencesKey("msg_reminders_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            val map = parseRemindersMap(prefs[remindersKey].orEmpty()).toMutableMap()
            map.remove(messageId)
            prefs[remindersKey] = encodeRemindersMap(map)
        }
    }

    suspend fun upsertScheduledMessage(
        userId: String,
        entry: ScheduledMessageEntry
    ) {
        if (userId.isBlank() || entry.id.isBlank() || entry.text.isBlank()) return
        val scheduledKey = stringPreferencesKey("scheduled_msgs_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            val map = parseScheduledMap(prefs[scheduledKey].orEmpty()).toMutableMap()
            map[entry.id] = entry.copy(text = entry.text.trim().take(2000))
            prefs[scheduledKey] = encodeScheduledMap(map)
        }
    }

    suspend fun deleteScheduledMessage(userId: String, id: String) {
        if (userId.isBlank() || id.isBlank()) return
        val scheduledKey = stringPreferencesKey("scheduled_msgs_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            val map = parseScheduledMap(prefs[scheduledKey].orEmpty()).toMutableMap()
            map.remove(id)
            prefs[scheduledKey] = encodeScheduledMap(map)
        }
    }

    suspend fun toggleStatusMuted(userId: String, targetUserId: String): Boolean {
        if (userId.isBlank() || targetUserId.isBlank()) return false
        val mutedStatusKey = stringSetPreferencesKey("muted_status_users_$userId")
        var nowMuted = false
        appContext.chatExtrasDataStore.edit { prefs ->
            val current = prefs[mutedStatusKey].orEmpty().toMutableSet()
            if (current.contains(targetUserId)) {
                current.remove(targetUserId)
                nowMuted = false
            } else {
                current.add(targetUserId)
                nowMuted = true
            }
            prefs[mutedStatusKey] = current
        }
        return nowMuted
    }

    suspend fun addQuickReply(userId: String, text: String) {
        val clean = text.trim().take(160)
        if (userId.isBlank() || clean.isEmpty()) return
        val quickRepliesKey = stringPreferencesKey("quick_replies_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            val current = prefs[quickRepliesKey]?.let(::parseStringList) ?: DEFAULT_QUICK_REPLIES
            val next = (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) }).take(20)
            prefs[quickRepliesKey] = JSONArray(next).toString()
        }
    }

    suspend fun updateQuickReply(userId: String, oldText: String, newText: String) {
        val clean = newText.trim().take(160)
        if (userId.isBlank() || clean.isEmpty()) return
        val quickRepliesKey = stringPreferencesKey("quick_replies_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            val current = prefs[quickRepliesKey]?.let(::parseStringList) ?: DEFAULT_QUICK_REPLIES
            val replaced = current.mapNotNull { item ->
                when {
                    item == oldText -> clean
                    item.equals(clean, ignoreCase = true) -> null
                    else -> item
                }
            }
            val next = if (replaced.contains(clean)) replaced else listOf(clean) + replaced
            prefs[quickRepliesKey] = JSONArray(next.take(20)).toString()
        }
    }

    suspend fun removeQuickReply(userId: String, text: String) {
        if (userId.isBlank()) return
        val quickRepliesKey = stringPreferencesKey("quick_replies_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            val current = prefs[quickRepliesKey]?.let(::parseStringList) ?: DEFAULT_QUICK_REPLIES
            val next = current.filterNot { it == text }
            prefs[quickRepliesKey] = JSONArray(next).toString()
        }
    }

    suspend fun toggleChatMuted(userId: String, chatId: String): Boolean {
        if (userId.isBlank() || chatId.isBlank()) return false
        val mutedKey = stringSetPreferencesKey("muted_chats_$userId")
        var nowMuted = false
        appContext.chatExtrasDataStore.edit { prefs ->
            val current = prefs[mutedKey].orEmpty().toMutableSet()
            if (current.contains(chatId)) {
                current.remove(chatId)
                nowMuted = false
            } else {
                current.add(chatId)
                nowMuted = true
            }
            prefs[mutedKey] = current
        }
        return nowMuted
    }

    suspend fun saveDraft(userId: String, chatId: String, draftText: String) {
        if (userId.isBlank() || chatId.isBlank()) return
        val draftKey = stringPreferencesKey("draft_msg_map_$userId")
        val cleaned = draftText.take(2000)
        appContext.chatExtrasDataStore.edit { prefs ->
            val map = parseStringMap(prefs[draftKey].orEmpty()).toMutableMap()
            if (cleaned.isBlank()) {
                map.remove(chatId)
            } else {
                map[chatId] = cleaned
            }
            prefs[draftKey] = JSONObject(map as Map<*, *>).toString()
        }
    }

    suspend fun clearDraft(userId: String, chatId: String) {
        saveDraft(userId, chatId, "")
    }

    suspend fun togglePinnedMessage(userId: String, chatId: String, messageId: String): Boolean {
        if (userId.isBlank() || chatId.isBlank() || messageId.isBlank()) return false
        val pinnedKey = stringPreferencesKey("pinned_msg_map_$userId")
        var nowPinned = false
        appContext.chatExtrasDataStore.edit { prefs ->
            val map = parseStringMap(prefs[pinnedKey].orEmpty()).toMutableMap()
            if (map[chatId] == messageId) {
                map.remove(chatId)
                nowPinned = false
            } else {
                map[chatId] = messageId
                nowPinned = true
            }
            prefs[pinnedKey] = JSONObject(map as Map<*, *>).toString()
        }
        return nowPinned
    }

    suspend fun unpinMessage(userId: String, chatId: String) {
        if (userId.isBlank() || chatId.isBlank()) return
        val pinnedKey = stringPreferencesKey("pinned_msg_map_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            val map = parseStringMap(prefs[pinnedKey].orEmpty()).toMutableMap()
            map.remove(chatId)
            prefs[pinnedKey] = JSONObject(map as Map<*, *>).toString()
        }
    }

    suspend fun markMessageEdited(userId: String, messageId: String) {
        if (userId.isBlank() || messageId.isBlank()) return
        val editedKey = stringSetPreferencesKey("edited_msgs_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            val current = prefs[editedKey].orEmpty().toMutableSet()
            current.add(messageId)
            prefs[editedKey] = current
        }
    }

    suspend fun setChatTextSize(userId: String, presetKey: String) {
        if (userId.isBlank()) return
        val normalized = when (presetKey.lowercase()) {
            "small", "normal", "large" -> presetKey.lowercase()
            else -> "normal"
        }
        val textSizeKey = stringPreferencesKey("chat_text_size_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            prefs[textSizeKey] = normalized
        }
    }

    suspend fun dismissRecoveryPrompt(userId: String) {
        if (userId.isBlank()) return
        val dismissedKey = booleanPreferencesKey("recovery_prompt_dismissed_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            prefs[dismissedKey] = true
        }
    }

    suspend fun markViewOnceConsumed(userId: String, messageId: String) {
        if (userId.isBlank() || messageId.isBlank()) return
        val viewOnceConsumedKey = stringSetPreferencesKey("view_once_consumed_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            val current = prefs[viewOnceConsumedKey].orEmpty().toMutableSet()
            current.add(messageId)
            prefs[viewOnceConsumedKey] = current
        }
    }

    suspend fun setReadReceiptsEnabled(userId: String, enabled: Boolean) {
        if (userId.isBlank()) return
        val readReceiptsKey = booleanPreferencesKey("read_receipts_enabled_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            prefs[readReceiptsKey] = enabled
        }
    }

    suspend fun setStatusPrivacy(
        userId: String,
        audienceMode: String,
        hiddenUserIds: Set<String>
    ) {
        if (userId.isBlank()) return
        val statusAudienceKey = stringPreferencesKey("status_audience_mode_$userId")
        val statusHiddenKey = stringSetPreferencesKey("status_hidden_users_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            prefs[statusAudienceKey] = normalizeStatusAudienceMode(audienceMode)
            prefs[statusHiddenKey] = hiddenUserIds.filter { it.isNotBlank() }.toSet()
        }
    }

    suspend fun clearChatLocally(
        userId: String,
        chatId: String,
        clearedAtMs: Long = System.currentTimeMillis()
    ) {
        if (userId.isBlank() || chatId.isBlank() || clearedAtMs <= 0L) return
        val clearedAtKey = stringPreferencesKey("cleared_at_map_$userId")
        appContext.chatExtrasDataStore.edit { prefs ->
            val map = parseLongMap(prefs[clearedAtKey].orEmpty()).toMutableMap()
            val prev = map[chatId] ?: 0L
            map[chatId] = maxOf(prev, clearedAtMs)
            prefs[clearedAtKey] = encodeLongMap(map)
        }
    }

    private fun normalizeStatusAudienceMode(raw: String?): String = when (raw?.lowercase()) {
        STATUS_AUDIENCE_CONTACTS -> STATUS_AUDIENCE_CONTACTS
        STATUS_AUDIENCE_EXCEPT -> STATUS_AUDIENCE_EXCEPT
        else -> STATUS_AUDIENCE_EVERYONE
    }

    private fun parseStringMap(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { k ->
                    val v = obj.optString(k)
                    if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun parseLongMap(raw: String): Map<String, Long> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { k ->
                    val v = obj.optLong(k, 0L)
                    if (k.isNotBlank() && v > 0L) put(k, v)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeLongMap(map: Map<String, Long>): String {
        val root = JSONObject()
        map.forEach { (k, v) ->
            if (k.isNotBlank() && v > 0L) root.put(k, v)
        }
        return root.toString()
    }

    private fun parseStringList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i).trim()
                    if (value.isNotBlank()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseStarredMetaMap(raw: String): Map<String, StarredMessageMeta> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { id ->
                    val item = obj.optJSONObject(id) ?: return@forEach
                    val chatId = item.optString("chatId")
                    if (chatId.isBlank()) return@forEach
                    put(
                        id,
                        StarredMessageMeta(
                            messageId = id,
                            chatId = chatId,
                            chatTitle = item.optString("chatTitle").ifBlank { "Conversation" },
                            senderName = item.optString("senderName").ifBlank { "Member" },
                            previewText = item.optString("previewText"),
                            savedAtEpochMs = item.optLong("savedAtEpochMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeStarredMetaMap(map: Map<String, StarredMessageMeta>): String {
        val root = JSONObject()
        map.forEach { (id, meta) ->
            root.put(
                id,
                JSONObject()
                    .put("chatId", meta.chatId)
                    .put("chatTitle", meta.chatTitle)
                    .put("senderName", meta.senderName)
                    .put("previewText", meta.previewText)
                    .put("savedAtEpochMs", meta.savedAtEpochMs)
            )
        }
        return root.toString()
    }

    private fun parseRemindersMap(raw: String): Map<String, MessageReminderEntry> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { id ->
                    val item = obj.optJSONObject(id) ?: return@forEach
                    val chatId = item.optString("chatId")
                    val remindAt = item.optLong("remindAtEpochMs", 0L)
                    if (chatId.isBlank() || remindAt <= 0L) return@forEach
                    put(
                        id,
                        MessageReminderEntry(
                            messageId = id,
                            chatId = chatId,
                            chatTitle = item.optString("chatTitle").ifBlank { "Conversation" },
                            previewText = item.optString("previewText"),
                            remindAtEpochMs = remindAt
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeRemindersMap(map: Map<String, MessageReminderEntry>): String {
        val root = JSONObject()
        map.forEach { (id, entry) ->
            root.put(
                id,
                JSONObject()
                    .put("chatId", entry.chatId)
                    .put("chatTitle", entry.chatTitle)
                    .put("previewText", entry.previewText)
                    .put("remindAtEpochMs", entry.remindAtEpochMs)
            )
        }
        return root.toString()
    }

    private fun parseScheduledMap(raw: String): Map<String, ScheduledMessageEntry> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { id ->
                    val item = obj.optJSONObject(id) ?: return@forEach
                    val chatId = item.optString("chatId")
                    val text = item.optString("text")
                    val at = item.optLong("scheduledAtEpochMs", 0L)
                    if (chatId.isBlank() || text.isBlank() || at <= 0L) return@forEach
                    put(
                        id,
                        ScheduledMessageEntry(
                            id = id,
                            chatId = chatId,
                            chatTitle = item.optString("chatTitle").ifBlank { "Conversation" },
                            text = text,
                            scheduledAtEpochMs = at
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun encodeScheduledMap(map: Map<String, ScheduledMessageEntry>): String {
        val root = JSONObject()
        map.forEach { (id, entry) ->
            root.put(
                id,
                JSONObject()
                    .put("chatId", entry.chatId)
                    .put("chatTitle", entry.chatTitle)
                    .put("text", entry.text)
                    .put("scheduledAtEpochMs", entry.scheduledAtEpochMs)
            )
        }
        return root.toString()
    }
}
