package com.example.notifications

import android.content.Context
import android.content.SharedPreferences
import java.util.LinkedHashSet

/**
 * Tracks active foreground/chat visibility, locally cached notification preferences,
 * and a bounded deduplication set of recently notified message IDs so background FCM pushes
 * and foreground Firestore listeners never generate duplicate notifications.
 */
object PushNotificationStateStore {

    private const val PREFS_NAME = "pulsechat_push_state"
    private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
    private const val KEY_SHOW_MESSAGE_PREVIEWS = "show_message_previews"
    private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
    private const val KEY_APP_LOCK_TIMEOUT = "app_lock_timeout"
    private const val KEY_LOCKED_CHAT_IDS = "locked_chat_ids"
    private const val KEY_NOTIFIED_MESSAGE_IDS = "notified_message_ids_csv"
    private const val KEY_NOTIFIED_CALL_KEYS = "notified_call_keys_csv"
    private const val MAX_DEDUP_IDS = 120

    @Volatile
    private var appInForeground: Boolean = false

    @Volatile
    private var activeChatId: String? = null

    private val dedupLock = Any()

    fun setAppForeground(inForeground: Boolean) {
        appInForeground = inForeground
    }

    fun isAppInForeground(): Boolean = appInForeground

    fun setActiveChatId(chatId: String?) {
        activeChatId = chatId?.takeIf { it.isNotBlank() }
    }

    fun getActiveChatId(): String? = activeChatId

    /**
     * Suppress banner notifications when the user is actively viewing this exact chat in foreground.
     */
    fun shouldSuppressBanner(chatId: String): Boolean =
        appInForeground && chatId.isNotBlank() && activeChatId == chatId

    fun setNotificationsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply()
    }

    fun isNotificationsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NOTIFICATIONS_ENABLED, true)

    fun setShowMessagePreviews(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_MESSAGE_PREVIEWS, enabled).apply()
    }

    fun shouldShowMessagePreviews(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_MESSAGE_PREVIEWS, false)

    fun saveAppLockConfig(context: Context, config: com.example.security.AppLockConfig) {
        prefs(context).edit()
            .putBoolean(KEY_APP_LOCK_ENABLED, config.enabled)
            .putString(KEY_APP_LOCK_TIMEOUT, config.timeout.wireValue)
            .putBoolean(KEY_SHOW_MESSAGE_PREVIEWS, config.showNotificationPreviews)
            .apply()
    }

    fun loadAppLockConfig(context: Context): com.example.security.AppLockConfig {
        val sp = prefs(context)
        return com.example.security.AppLockConfig(
            enabled = sp.getBoolean(KEY_APP_LOCK_ENABLED, false),
            timeout = com.example.security.AppLockTimeout.fromWire(sp.getString(KEY_APP_LOCK_TIMEOUT, null)),
            showNotificationPreviews = sp.getBoolean(KEY_SHOW_MESSAGE_PREVIEWS, false)
        )
    }

    fun setLockedChatIds(context: Context, lockedChatIds: Set<String>) {
        prefs(context).edit().putStringSet(KEY_LOCKED_CHAT_IDS, lockedChatIds.toSet()).apply()
    }

    fun isChatLocked(context: Context, chatId: String): Boolean {
        if (chatId.isBlank()) return false
        return prefs(context).getStringSet(KEY_LOCKED_CHAT_IDS, emptySet())?.contains(chatId) == true
    }

    /**
     * Atomically marks [dedupKey] as notified.
     * Returns `true` if this is the first time seeing [dedupKey] (caller should display alert),
     * or `false` if already notified (caller should skip to avoid duplicate notifications).
     */
    fun tryMarkMessageNotified(context: Context, dedupKey: String): Boolean =
        tryMarkKeyInCsv(context, KEY_NOTIFIED_MESSAGE_IDS, dedupKey)

    fun recordChatNotifiedAt(context: Context, chatId: String, timestampMs: Long) {
        if (chatId.isBlank() || timestampMs <= 0L) return
        prefs(context).edit()
            .putLong("last_chat_notif_ts_$chatId", timestampMs)
            .apply()
    }

    fun wasChatRecentlyNotified(
        context: Context,
        chatId: String,
        messageTimestampMs: Long,
        skewWindowMs: Long = 15_000L
    ): Boolean {
        if (chatId.isBlank() || messageTimestampMs <= 0L) return false
        val last = prefs(context).getLong("last_chat_notif_ts_$chatId", 0L)
        if (last <= 0L) return false
        return kotlin.math.abs(messageTimestampMs - last) <= skewWindowMs
    }

    /**
     * Atomically marks a call event (e.g., incoming / missed) so FCM and Firestore listeners
     * never produce duplicate call alerts.
     */
    fun tryMarkCallNotified(context: Context, callId: String, eventType: String): Boolean {
        val cleanCallId = callId.trim()
        val cleanEvent = eventType.trim().lowercase()
        if (cleanCallId.isEmpty()) return true
        return tryMarkKeyInCsv(context, KEY_NOTIFIED_CALL_KEYS, "call:$cleanEvent:$cleanCallId")
    }

    private fun tryMarkKeyInCsv(context: Context, prefKey: String, dedupKey: String): Boolean {
        val cleanKey = dedupKey.trim()
        if (cleanKey.isEmpty()) return true
        synchronized(dedupLock) {
            val sp = prefs(context)
            val raw = sp.getString(prefKey, "").orEmpty()
            val ordered = LinkedHashSet<String>()
            if (raw.isNotBlank()) {
                raw.split(',').forEach { token ->
                    if (token.isNotBlank()) ordered.add(token)
                }
            }
            if (!ordered.add(cleanKey)) {
                return false
            }
            while (ordered.size > MAX_DEDUP_IDS) {
                val oldest = ordered.iterator().next()
                ordered.remove(oldest)
            }
            sp.edit().putString(prefKey, ordered.joinToString(",")).apply()
            return true
        }
    }

    fun clearForTests(context: Context) {
        synchronized(dedupLock) {
            appInForeground = false
            activeChatId = null
            prefs(context).edit().clear().apply()
        }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
