package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.StatusType
import com.example.data.model.StatusUpdate
import com.example.util.MediaUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class StatusRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing status updates.")

    fun observeActiveStatuses(currentUserId: String): Flow<List<StatusUpdate>> {
        if (currentUserId.isBlank() || auth.currentUser == null) return flowOf(emptyList())
        return db.collection(COLLECTION_STATUSES)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(120)
            .snapshots()
            .map { snapshot ->
                val nowMs = System.currentTimeMillis()
                snapshot.documents.mapNotNull { doc -> doc.toStatusUpdate() }
                    .filter { !it.isExpired(nowMs) }
            }
    }

    suspend fun postTextStatus(
        userName: String,
        userAvatarData: String,
        userPhotoUrl: String,
        text: String,
        backgroundColorHex: String
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val cleanText = text.trim().take(500)
        require(cleanText.isNotBlank()) { "Please write something for your status." }
        val safeName = userName.trim().ifBlank { "Pulse User" }.take(50)
        val safeColor = backgroundColorHex.trim().take(16).ifBlank { "#075E54" }
        val statusId = "st_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val expiresAt = System.currentTimeMillis() + STATUS_TTL_MS

        val payload = buildMap<String, Any> {
            put("userId", uid)
            put("userName", safeName)
            if (userAvatarData.isNotBlank() && userAvatarData.length <= 300_000) {
                put("userAvatarData", userAvatarData)
            }
            if (userPhotoUrl.isNotBlank() && userPhotoUrl.length <= 500) {
                put("userPhotoUrl", userPhotoUrl)
            }
            put("type", StatusType.TEXT.wireValue)
            put("text", cleanText)
            put("backgroundColorHex", safeColor)
            put("viewedByUids", emptyList<String>())
            put("expiresAtEpochMs", expiresAt)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }

        try {
            db.collection(COLLECTION_STATUSES).document(statusId).set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$COLLECTION_STATUSES/$statusId")
            throw e
        }
        statusId
    }

    suspend fun postImageStatus(
        userName: String,
        userAvatarData: String,
        userPhotoUrl: String,
        bitmap: Bitmap,
        caption: String = ""
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val safeName = userName.trim().ifBlank { "Pulse User" }.take(50)
        val safeCaption = caption.trim().take(500)
        val encodedImage = MediaUtils.encodeBitmapToBase64(
            bitmap = bitmap,
            maxDimension = 900,
            quality = 72
        )
        require(encodedImage.isNotBlank() && encodedImage.length <= 450_000) {
            "Selected image is too large to upload as a status."
        }

        val statusId = "st_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val expiresAt = System.currentTimeMillis() + STATUS_TTL_MS

        val payload = buildMap<String, Any> {
            put("userId", uid)
            put("userName", safeName)
            if (userAvatarData.isNotBlank() && userAvatarData.length <= 300_000) {
                put("userAvatarData", userAvatarData)
            }
            if (userPhotoUrl.isNotBlank() && userPhotoUrl.length <= 500) {
                put("userPhotoUrl", userPhotoUrl)
            }
            put("type", StatusType.IMAGE.wireValue)
            put("text", safeCaption)
            put("backgroundColorHex", "#000000")
            put("mediaData", encodedImage)
            put("viewedByUids", emptyList<String>())
            put("expiresAtEpochMs", expiresAt)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
        }

        try {
            db.collection(COLLECTION_STATUSES).document(statusId).set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$COLLECTION_STATUSES/$statusId")
            throw e
        }
        statusId
    }

    suspend fun markStatusViewed(statusId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        if (statusId.isBlank()) return@runCatching
        try {
            db.collection(COLLECTION_STATUSES)
                .document(statusId)
                .update(
                    mapOf(
                        "viewedByUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$COLLECTION_STATUSES/$statusId")
            throw e
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> = runCatching {
        requireUserId()
        if (statusId.isBlank()) return@runCatching
        try {
            db.collection(COLLECTION_STATUSES).document(statusId).delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "$COLLECTION_STATUSES/$statusId")
            throw e
        }
    }

    private fun DocumentSnapshot.toStatusUpdate(): StatusUpdate? {
        val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
        val viewedList = (data["viewedByUids"] as? List<*>)
            ?.mapNotNull { it as? String }
            .orEmpty()
        return StatusUpdate(
            id = id,
            userId = data["userId"] as? String ?: return null,
            userName = data["userName"] as? String ?: "Pulse User",
            userAvatarData = data["userAvatarData"] as? String ?: "",
            userPhotoUrl = data["userPhotoUrl"] as? String ?: "",
            type = data["type"] as? String ?: StatusType.TEXT.wireValue,
            text = data["text"] as? String ?: "",
            backgroundColorHex = data["backgroundColorHex"] as? String ?: "#075E54",
            mediaData = data["mediaData"] as? String ?: "",
            mediaUrl = data["mediaUrl"] as? String ?: "",
            viewedByUids = viewedList,
            expiresAtEpochMs = (data["expiresAtEpochMs"] as? Number)?.toLong() ?: 0L,
            createdAt = data["createdAt"] as? com.google.firebase.Timestamp,
            updatedAt = data["updatedAt"] as? com.google.firebase.Timestamp
        )
    }

    companion object {
        private const val COLLECTION_STATUSES = "statuses"
        private const val STATUS_TTL_MS = 24L * 60L * 60L * 1000L
    }
}
