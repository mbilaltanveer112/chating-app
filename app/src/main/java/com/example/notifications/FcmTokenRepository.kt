package com.example.notifications

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.example.data.model.MessageType
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Abstraction for dispatching server-triggered FCM push notifications after a message is persisted.
 */
interface PushNotificationDispatcher {
    suspend fun notifyMessageSent(
        chatId: String,
        messageId: String,
        preview: String,
        messageType: MessageType,
        isEncrypted: Boolean,
        sentAtEpochMs: Long = System.currentTimeMillis(),
        isViewOnce: Boolean = false
    )

    suspend fun notifyCallEvent(
        callId: String,
        chatId: String,
        calleeId: String,
        eventType: String,
        isVideo: Boolean
    ) = Unit
}

object NoOpPushNotificationDispatcher : PushNotificationDispatcher {
    override suspend fun notifyMessageSent(
        chatId: String,
        messageId: String,
        preview: String,
        messageType: MessageType,
        isEncrypted: Boolean,
        sentAtEpochMs: Long,
        isViewOnce: Boolean
    ) = Unit
}

/**
 * Manages FCM device token registration/rotation/removal across both Firestore (`users/{uid}/fcm_tokens/{deviceId}`)
 * and the Node.js push backend (`POST/DELETE /notifications/register-token`), and triggers authenticated
 * server-side push delivery (`POST /notifications/send-message`) whenever a chat message is sent.
 */
class FcmTokenRepository(
    context: Context,
    private val baseUrl: String = BuildConfig.AUTH_BACKEND_BASE_URL,
    private val httpClient: OkHttpClient = defaultHttpClient()
) : PushNotificationDispatcher {

    private val appContext = context.applicationContext
    private val normalizedBaseUrl: String = baseUrl.trim().trimEnd('/')

    private fun firestoreDb(): FirebaseFirestore =
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))

    private suspend fun currentFirebaseIdToken(): String? {
        val user = Firebase.auth.currentUser ?: return null
        return try {
            user.getIdToken(false).await().token
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Unable to fetch Firebase ID token for push API", e)
            null
        }
    }

    /**
     * Fetches the current device's FCM registration token and persists it to Firestore and the Node.js backend.
     */
    @Suppress("DEPRECATION")
    suspend fun syncCurrentDeviceToken(deviceId: String): Result<String> = runCatching {
        val cleanDeviceId = sanitizeDeviceId(deviceId)
        val token = FirebaseMessaging.getInstance().token.await().trim()
        require(token.length >= 20) { "Received invalid FCM token." }
        saveTokenForCurrentUser(token = token, deviceId = cleanDeviceId).getOrThrow()
        token
    }.onFailure { e ->
        if (e is CancellationException) throw e
        Log.w(TAG, "syncCurrentDeviceToken failed", e)
    }

    /**
     * Saves a known or freshly rotated FCM token for the currently authenticated user.
     */
    suspend fun saveTokenForCurrentUser(token: String, deviceId: String): Result<Unit> = runCatching {
        val user = Firebase.auth.currentUser ?: return@runCatching
        val cleanToken = token.trim()
        val cleanDeviceId = sanitizeDeviceId(deviceId)
        if (cleanToken.length < 20 || cleanToken.length > 4096) return@runCatching

        // 1. Persist per-device token in Firestore (supports Google, Phone, and MongoDB auth users)
        val tokenDocRef = firestoreDb()
            .collection("users")
            .document(user.uid)
            .collection("fcm_tokens")
            .document(cleanDeviceId)

        val existing = runCatching { tokenDocRef.get().await() }.getOrNull()
        if (existing != null && existing.exists()) {
            tokenDocRef.update(
                mapOf(
                    "token" to cleanToken,
                    "platform" to "android",
                    "appVersion" to BuildConfig.VERSION_NAME.take(32),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            tokenDocRef.set(
                mapOf(
                    "userId" to user.uid,
                    "deviceId" to cleanDeviceId,
                    "token" to cleanToken,
                    "platform" to "android",
                    "appVersion" to BuildConfig.VERSION_NAME.take(32),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        // 2. Sync to Node.js backend (if configured)
        if (normalizedBaseUrl.isNotBlank()) {
            val idToken = currentFirebaseIdToken() ?: return@runCatching
            val payload = JSONObject()
                .put("deviceId", cleanDeviceId)
                .put("token", cleanToken)
                .put("platform", "android")
                .put("appVersion", BuildConfig.VERSION_NAME.take(32))
            executeAuthenticatedJsonRequest(
                method = "POST",
                path = "/notifications/register-token",
                idToken = idToken,
                jsonBody = payload.toString()
            )
        }
    }.onFailure { e ->
        if (e is CancellationException) throw e
        Log.w(TAG, "saveTokenForCurrentUser failed", e)
    }

    /**
     * Removes this device's FCM token from Firestore and the Node.js backend (called on sign-out or alert opt-out).
     */
    suspend fun unregisterCurrentDeviceToken(deviceId: String): Result<Unit> = runCatching {
        val user = Firebase.auth.currentUser ?: return@runCatching
        val cleanDeviceId = sanitizeDeviceId(deviceId)

        runCatching {
            firestoreDb()
                .collection("users")
                .document(user.uid)
                .collection("fcm_tokens")
                .document(cleanDeviceId)
                .delete()
                .await()
        }

        if (normalizedBaseUrl.isNotBlank()) {
            val idToken = currentFirebaseIdToken() ?: return@runCatching
            val payload = JSONObject().put("deviceId", cleanDeviceId)
            executeAuthenticatedJsonRequest(
                method = "DELETE",
                path = "/notifications/register-token",
                idToken = idToken,
                jsonBody = payload.toString()
            )
        }
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        Log.w(TAG, "unregisterCurrentDeviceToken failed", e)
    }

    override suspend fun notifyMessageSent(
        chatId: String,
        messageId: String,
        preview: String,
        messageType: MessageType,
        isEncrypted: Boolean,
        sentAtEpochMs: Long,
        isViewOnce: Boolean
    ) {
        if (normalizedBaseUrl.isBlank()) return
        if (chatId.isBlank() || messageId.isBlank()) return
        try {
            val idToken = currentFirebaseIdToken() ?: return
            val safePreview = when {
                isViewOnce && messageType == MessageType.VOICE -> "Voice Message • View Once"
                isViewOnce -> "Photo • View Once"
                isEncrypted -> ""
                else -> preview.trim().take(220)
            }
            val payload = JSONObject()
                .put("chatId", chatId)
                .put("messageId", messageId)
                .put("preview", safePreview)
                .put("messageType", messageType.wireValue)
                .put("isEncrypted", isEncrypted || isViewOnce)
                .put("sentAtEpochMs", sentAtEpochMs)
                .put("viewOnce", isViewOnce)

            executeAuthenticatedJsonRequest(
                method = "POST",
                path = "/notifications/send-message",
                idToken = idToken,
                jsonBody = payload.toString()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Background push dispatch request failed for message $messageId", e)
        }
    }

    override suspend fun notifyCallEvent(
        callId: String,
        chatId: String,
        calleeId: String,
        eventType: String,
        isVideo: Boolean
    ) {
        if (normalizedBaseUrl.isBlank()) return
        if (callId.isBlank() || calleeId.isBlank() || eventType.isBlank()) return
        try {
            val idToken = currentFirebaseIdToken() ?: return
            val payload = JSONObject()
                .put("callId", callId)
                .put("chatId", chatId)
                .put("calleeId", calleeId)
                .put("eventType", eventType)
                .put("isVideo", isVideo)

            executeAuthenticatedJsonRequest(
                method = "POST",
                path = "/notifications/send-call",
                idToken = idToken,
                jsonBody = payload.toString()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Background call push request failed for $callId ($eventType)", e)
        }
    }

    private suspend fun executeAuthenticatedJsonRequest(
        method: String,
        path: String,
        idToken: String,
        jsonBody: String
    ) = withContext(Dispatchers.IO) {
        val body = jsonBody.toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url("$normalizedBaseUrl$path")
            .header("Authorization", "Bearer $idToken")
            .header("Accept", "application/json")
            .method(method, body)
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.w(TAG, "Push API $method $path returned HTTP ${response.code}")
            }
        }
    }

    private fun sanitizeDeviceId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(64)
        return cleaned.ifBlank { "primary" }
    }

    companion object {
        private const val TAG = "FcmTokenRepository"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }
}
