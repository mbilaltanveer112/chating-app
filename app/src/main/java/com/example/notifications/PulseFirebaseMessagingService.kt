package com.example.notifications

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.PowerManager
import android.util.Log
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.security.DeviceSecurityStore
import com.example.util.NotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL

data class IncomingPushPayload(
    val type: String,
    val chatId: String,
    val messageId: String,
    val senderId: String,
    val senderName: String,
    val chatTitle: String,
    val isGroup: Boolean,
    val senderPhotoUrl: String,
    val preview: String,
    val isLockedChat: Boolean,
    val sentAtEpochMs: Long,
    val isEncrypted: Boolean = false,
    val callId: String = "",
    val isVideo: Boolean = false,
    val callerName: String = "",
    val callerPhotoUrl: String = ""
) {
    val displayTitle: String
        get() = when {
            isLockedChat -> "Locked Chat"
            isGroup && chatTitle.isNotBlank() && senderName.isNotBlank() && chatTitle != senderName ->
                "$senderName • $chatTitle"
            senderName.isNotBlank() -> senderName
            chatTitle.isNotBlank() -> chatTitle
            else -> "New Message"
        }

    val displayPreview: String
        get() = when {
            isLockedChat -> "New private message"
            isEncrypted -> "New encrypted message"
            else -> preview.ifBlank { "Sent you a message" }
        }
}

/**
 * Handles Firebase Cloud Messaging token refreshes and incoming push notifications across
 * foreground, background, terminated, and locked-screen states.
 */
class PulseFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank()) return
        val appCtx = applicationContext
        serviceScope.launch {
            try {
                if (Firebase.auth.currentUser == null) return@launch
                val deviceId = DeviceSecurityStore(appCtx).getOrCreateDeviceId()
                FcmTokenRepository(appCtx).saveTokenForCurrentUser(
                    token = token,
                    deviceId = deviceId
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to sync refreshed FCM token", e)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val payload = parseRemotePayload(
            data = message.data,
            fallbackTitle = message.notification?.title,
            fallbackBody = message.notification?.body
        ) ?: return

        val needsWake = payload.type == TYPE_INCOMING_CALL || payload.type == TYPE_MISSED_CALL
        val wakeLock = if (needsWake) acquireBriefWakeLock(applicationContext) else null
        try {
            val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
            handleIncomingPush(
                context = applicationContext,
                payload = payload,
                currentUserId = currentUid,
                avatarFetcher = { url -> downloadAvatarWithTimeout(url) }
            )
        } finally {
            runCatching {
                if (wakeLock?.isHeld == true) {
                    wakeLock.release()
                }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun acquireBriefWakeLock(context: Context): PowerManager.WakeLock? {
        return runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return null
            pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "pulsechat:incoming_call_push"
            ).apply {
                setReferenceCounted(false)
                acquire(CALL_WAKE_LOCK_TIMEOUT_MS)
            }
        }.getOrNull()
    }

    private fun downloadAvatarWithTimeout(url: String): Bitmap? {
        if (!isSafePublicHttpsUrl(url)) return null
        return runBlocking(Dispatchers.IO) {
            withTimeoutOrNull(AVATAR_FETCH_TIMEOUT_MS) {
                runCatching {
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 2000
                        readTimeout = 2000
                        instanceFollowRedirects = false
                        doInput = true
                    }
                    try {
                        if (conn.responseCode in 200..299) {
                            conn.inputStream.use { stream ->
                                val bytes = stream.readNBytes(MAX_AVATAR_BYTES)
                                if (bytes.isEmpty()) null
                                else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            }
                        } else {
                            null
                        }
                    } finally {
                        conn.disconnect()
                    }
                }.getOrNull()
            }
        }
    }

    companion object {
        private const val TAG = "PulseFcmService"
        private const val AVATAR_FETCH_TIMEOUT_MS = 2500L
        private const val MAX_AVATAR_BYTES = 512 * 1024
        private const val CALL_WAKE_LOCK_TIMEOUT_MS = 10_000L

        const val TYPE_CHAT_MESSAGE = "chat_message"
        const val TYPE_INCOMING_CALL = "incoming_call"
        const val TYPE_MISSED_CALL = "missed_call"
        const val TYPE_CALL_CANCELLED = "call_cancelled"
        const val TYPE_CALL_ENDED = "call_ended"

        internal fun isSafePublicHttpsUrl(raw: String): Boolean {
            if (!raw.startsWith("https://", ignoreCase = true) || raw.length > 500) return false
            val host = runCatching { URL(raw).host.lowercase() }.getOrNull().orEmpty()
            if (host.isBlank()) return false
            if (
                host == "localhost" ||
                host == "::1" ||
                host.startsWith("127.") ||
                host.startsWith("10.") ||
                host.startsWith("169.254.") ||
                host.startsWith("192.168.") ||
                Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(host)
            ) {
                return false
            }
            return true
        }

        internal fun parseRemotePayload(
            data: Map<String, String>,
            fallbackTitle: String? = null,
            fallbackBody: String? = null
        ): IncomingPushPayload? {
            val type = data["type"]?.trim().orEmpty().ifBlank { TYPE_CHAT_MESSAGE }
            val chatId = data["chatId"]?.trim().orEmpty()
            val callId = data["callId"]?.trim().orEmpty()
            val isCallType = type == TYPE_INCOMING_CALL ||
                type == TYPE_MISSED_CALL ||
                type == TYPE_CALL_CANCELLED ||
                type == TYPE_CALL_ENDED

            if (!isCallType && chatId.isBlank()) return null
            if (isCallType && callId.isBlank()) return null

            val messageId = data["messageId"]?.trim().orEmpty()
            val senderId = data["senderId"]?.trim().orEmpty()
                .ifBlank { data["callerId"]?.trim().orEmpty() }
            val senderName = data["senderName"]?.trim().orEmpty()
                .ifBlank { data["callerName"]?.trim().orEmpty() }
                .ifBlank { data["title"]?.trim().orEmpty() }
                .ifBlank { fallbackTitle?.trim().orEmpty() }
            val chatTitle = data["chatTitle"]?.trim().orEmpty()
            val isGroup = data["isGroup"].equals("true", ignoreCase = true)
            val senderPhotoUrl = data["senderPhotoUrl"]?.trim().orEmpty()
                .ifBlank { data["callerPhotoUrl"]?.trim().orEmpty() }
            val preview = data["preview"]?.trim().orEmpty()
                .ifBlank { fallbackBody?.trim().orEmpty() }
            val isLockedChat = data["isLockedChat"].equals("true", ignoreCase = true)
            val isEncrypted = data["isEncrypted"].equals("true", ignoreCase = true) ||
                preview.startsWith("Encrypted", ignoreCase = true) ||
                preview.equals("New encrypted message", ignoreCase = true)
            val isVideo = data["isVideo"].equals("true", ignoreCase = true) ||
                data["callType"].equals("video", ignoreCase = true)
            val callerName = data["callerName"]?.trim().orEmpty().ifBlank { senderName }
            val callerPhotoUrl = data["callerPhotoUrl"]?.trim().orEmpty().ifBlank { senderPhotoUrl }
            val sentAtEpochMs = data["sentAtEpochMs"]?.toLongOrNull()?.takeIf { it > 0L }
                ?: System.currentTimeMillis()

            return IncomingPushPayload(
                type = type,
                chatId = chatId,
                messageId = messageId,
                senderId = senderId,
                senderName = senderName,
                chatTitle = chatTitle,
                isGroup = isGroup,
                senderPhotoUrl = senderPhotoUrl,
                preview = preview,
                isLockedChat = isLockedChat,
                sentAtEpochMs = sentAtEpochMs,
                isEncrypted = isEncrypted,
                callId = callId,
                isVideo = isVideo,
                callerName = callerName,
                callerPhotoUrl = callerPhotoUrl
            )
        }

        /**
         * Core push-handling logic extracted for deterministic JVM & Robolectric verification.
         * Returns `true` if a notification was dispatched to the Android notification manager.
         */
        internal fun handleIncomingPush(
            context: Context,
            payload: IncomingPushPayload,
            currentUserId: String?,
            avatarFetcher: (String) -> Bitmap? = { null }
        ): Boolean {
            when (payload.type) {
                TYPE_CALL_CANCELLED, TYPE_CALL_ENDED -> {
                    if (payload.callId.isNotBlank()) {
                        NotificationHelper.cancelCallNotifications(context, payload.callId)
                    }
                    return false
                }
                TYPE_INCOMING_CALL -> {
                    if (!PushNotificationStateStore.isNotificationsEnabled(context)) return false
                    if (!currentUserId.isNullOrBlank() && payload.senderId == currentUserId) return false
                    if (payload.callId.isBlank()) return false
                    if (!PushNotificationStateStore.tryMarkCallNotified(context, payload.callId, "incoming")) {
                        return false
                    }
                    val call = CallSession(
                        id = payload.callId,
                        chatId = payload.chatId,
                        callerId = payload.senderId,
                        callerName = payload.callerName.ifBlank { "PulseChat User" },
                        callerPhotoUrl = payload.callerPhotoUrl,
                        calleeId = currentUserId.orEmpty(),
                        callType = if (payload.isVideo) CallType.VIDEO.wireValue else CallType.VOICE.wireValue,
                        status = CallStatus.RINGING.wireValue
                    )
                    NotificationHelper.showIncomingCallNotification(context, call)
                    return true
                }
                TYPE_MISSED_CALL -> {
                    if (payload.callId.isNotBlank()) {
                        NotificationHelper.cancelCallNotifications(context, payload.callId)
                    }
                    if (!PushNotificationStateStore.isNotificationsEnabled(context)) return false
                    if (!currentUserId.isNullOrBlank() && payload.senderId == currentUserId) return false
                    if (payload.callId.isBlank()) return false
                    if (!PushNotificationStateStore.tryMarkCallNotified(context, payload.callId, "missed")) {
                        return false
                    }
                    val call = CallSession(
                        id = payload.callId,
                        chatId = payload.chatId,
                        callerId = payload.senderId,
                        callerName = payload.callerName.ifBlank { "Contact" },
                        calleeId = currentUserId.orEmpty(),
                        callType = if (payload.isVideo) CallType.VIDEO.wireValue else CallType.VOICE.wireValue,
                        status = CallStatus.MISSED.wireValue
                    )
                    NotificationHelper.showMissedCallNotification(context, call)
                    return true
                }
                TYPE_CHAT_MESSAGE -> {
                    if (!PushNotificationStateStore.isNotificationsEnabled(context)) return false
                    if (!currentUserId.isNullOrBlank() && payload.senderId == currentUserId) return false
                    if (PushNotificationStateStore.shouldSuppressBanner(payload.chatId)) return false

                    val dedupKey = if (payload.messageId.isNotBlank()) {
                        "msg:${payload.chatId}:${payload.messageId}"
                    } else {
                        "ts:${payload.chatId}:${payload.sentAtEpochMs}"
                    }
                    if (!PushNotificationStateStore.tryMarkMessageNotified(context, dedupKey)) {
                        return false
                    }

                    val effectiveLocked = payload.isLockedChat ||
                        PushNotificationStateStore.isChatLocked(context, payload.chatId)
                    val showPreviews = PushNotificationStateStore.shouldShowMessagePreviews(context)

                    val avatarBitmap = if (!effectiveLocked && isSafePublicHttpsUrl(payload.senderPhotoUrl)) {
                        avatarFetcher(payload.senderPhotoUrl)
                    } else {
                        null
                    }

                    NotificationHelper.showIncomingMessageNotification(
                        context = context,
                        chatId = payload.chatId,
                        senderName = if (effectiveLocked) "Locked Chat" else payload.displayTitle,
                        preview = if (effectiveLocked) "New private message" else payload.preview,
                        isLockedChat = effectiveLocked,
                        isEncrypted = payload.isEncrypted,
                        showPreviews = showPreviews,
                        messageId = payload.messageId,
                        senderAvatarBitmap = avatarBitmap,
                        sentAtEpochMs = payload.sentAtEpochMs
                    )
                    PushNotificationStateStore.recordChatNotifiedAt(
                        context = context,
                        chatId = payload.chatId,
                        timestampMs = payload.sentAtEpochMs
                    )
                    return true
                }
                else -> return false
            }
        }
    }
}
