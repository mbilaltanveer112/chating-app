package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRoom
import com.example.data.model.MessageType
import com.example.data.model.PublicProfile
import com.example.data.model.UserPrivate
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import android.util.Log
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : ChatMessageDataSource {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- User Profile & Directory ---

    suspend fun doesUserProfileExist(userId: String): Boolean {
        return try {
            db.collection("users").document(userId).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$userId")
            false
        }
    }

    private fun sanitizeDeviceKey(deviceId: String): String =
        deviceId.trim()
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .ifBlank { "primary" }
            .take(64)

    suspend fun registerPhoneUserProfile(
        displayName: String,
        phoneNumber: String,
        bio: String = "Available on PulseChat",
        avatarData: String? = null,
        deviceId: String = "primary"
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val safeName = displayName.trim().ifBlank { "Pulse User" }.take(50)
        val safeBio = bio.trim().ifBlank { "Available on PulseChat" }.take(200)
        val safeHandle = safeName.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "user" }.take(32)
        val safePhone = phoneNumber.trim().take(24)
        val safeDeviceId = sanitizeDeviceKey(deviceId)

        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("public_profiles").document(uid)

        val existingPrivate = try {
            userRef.get().await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

        if (existingPrivate != null && existingPrivate.exists()) {
            val updates = mutableMapOf<String, Any>(
                "displayName" to safeName,
                "bio" to safeBio,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safePhone.isNotBlank()) updates["phoneNumber"] = safePhone
            if (!avatarData.isNullOrBlank()) updates["avatarData"] = avatarData
            userRef.update(updates).await()
        } else {
            val privatePayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "phoneNumber" to safePhone,
                "displayName" to safeName,
                "bio" to safeBio,
                "darkModeEnabled" to true,
                "notificationsEnabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!avatarData.isNullOrBlank()) {
                privatePayload["avatarData"] = avatarData
            }
            userRef.set(privatePayload).await()
        }

        val existingPublic = try {
            publicRef.get().await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

        if (existingPublic != null && existingPublic.exists()) {
            val existingOnlineVis = existingPublic.getString("onlineVisibility")
            val existingLastSeenVis = existingPublic.getString("lastSeenVisibility")
            val hideOnline = com.example.security.PrivacyVisibilityResolver.shouldHideOnlineFromPublicDoc(
                onlineVisibility = existingOnlineVis,
                lastSeenVisibility = existingLastSeenVis
            )
            val pubUpdates = mutableMapOf<String, Any>(
                "displayName" to safeName,
                "handle" to safeHandle,
                "bio" to safeBio,
                "isOnline" to !hideOnline,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!hideOnline) {
                pubUpdates["lastHeartbeatAt"] = FieldValue.serverTimestamp()
                pubUpdates["activeSessions.$safeDeviceId"] = FieldValue.serverTimestamp()
            }
            if (existingLastSeenVis != "nobody") {
                pubUpdates["lastSeen"] = FieldValue.serverTimestamp()
            }
            if (!avatarData.isNullOrBlank()) pubUpdates["avatarData"] = avatarData
            publicRef.update(pubUpdates).await()
        } else {
            val publicPayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "displayName" to safeName,
                "handle" to safeHandle,
                "bio" to safeBio,
                "isOnline" to true,
                "discoverable" to true,
                "lastSeen" to FieldValue.serverTimestamp(),
                "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                "activeSessions" to mapOf(safeDeviceId to FieldValue.serverTimestamp()),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!avatarData.isNullOrBlank()) {
                publicPayload["avatarData"] = avatarData
            }
            publicRef.set(publicPayload).await()
        }
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}")
    }

    suspend fun syncExistingPhoneUser(
        phoneNumber: String,
        deviceId: String = "primary"
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val safePhone = phoneNumber.trim().take(24)
        val safeDeviceId = sanitizeDeviceKey(deviceId)
        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("public_profiles").document(uid)

        val userUpdates = mutableMapOf<String, Any>(
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (safePhone.isNotBlank()) {
            userUpdates["phoneNumber"] = safePhone
        }
        userRef.update(userUpdates).await()

        val pubSnap = try {
            publicRef.get().await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (pubSnap != null && pubSnap.exists()) {
            val existingOnlineVis = pubSnap.getString("onlineVisibility")
            val existingLastSeenVis = pubSnap.getString("lastSeenVisibility")
            val hideOnline = com.example.security.PrivacyVisibilityResolver.shouldHideOnlineFromPublicDoc(
                onlineVisibility = existingOnlineVis,
                lastSeenVisibility = existingLastSeenVis
            )
            val updates = mutableMapOf<String, Any>(
                "isOnline" to !hideOnline,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!hideOnline) {
                updates["lastHeartbeatAt"] = FieldValue.serverTimestamp()
                updates["activeSessions.$safeDeviceId"] = FieldValue.serverTimestamp()
            }
            if (existingLastSeenVis != "nobody") {
                updates["lastSeen"] = FieldValue.serverTimestamp()
            }
            publicRef.update(updates).await()
        } else {
            val existingUser = userRef.get().await()
            val name = existingUser.getString("displayName")?.takeIf { it.isNotBlank() } ?: "Pulse User"
            val bio = existingUser.getString("bio").orEmpty().ifBlank { "Available on PulseChat" }
            val avatarData = existingUser.getString("avatarData").orEmpty()
            val handle = name.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "user" }.take(32)
            val publicPayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "displayName" to name,
                "handle" to handle,
                "bio" to bio,
                "isOnline" to true,
                "discoverable" to true,
                "lastSeen" to FieldValue.serverTimestamp(),
                "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                "activeSessions" to mapOf(safeDeviceId to FieldValue.serverTimestamp()),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarData.isNotBlank()) {
                publicPayload["avatarData"] = avatarData
            }
            publicRef.set(publicPayload).await()
        }
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}")
    }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String,
        photoUrl: String = "",
        phoneNumber: String = "",
        deviceId: String = "primary"
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val safeName = displayName.trim().ifBlank { "Pulse User" }.take(50)
        val safeHandle = safeName.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "user" }.take(32)
        val safePhone = phoneNumber.trim().take(24)
        val safeDeviceId = sanitizeDeviceKey(deviceId)

        val userRef = db.collection("users").document(uid)
        val publicRef = db.collection("public_profiles").document(uid)

        val existingPrivate = try {
            userRef.get().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

        if (existingPrivate != null && existingPrivate.exists()) {
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val existingEmail = existingPrivate.getString("email").orEmpty()
            val existingPhone = existingPrivate.getString("phoneNumber").orEmpty()
            if (email.isNotBlank() && existingEmail.isBlank()) updates["email"] = email.take(200)
            if (safePhone.isNotBlank() && existingPhone.isBlank()) updates["phoneNumber"] = safePhone
            userRef.update(updates).await()
        } else {
            val privatePayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "email" to email.take(200),
                "displayName" to safeName,
                "bio" to "Available on PulseChat",
                "darkModeEnabled" to true,
                "notificationsEnabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safePhone.isNotBlank()) {
                privatePayload["phoneNumber"] = safePhone
            }
            if (photoUrl.isNotBlank()) {
                privatePayload["photoUrl"] = photoUrl.take(500)
            }
            userRef.set(privatePayload).await()
        }

        val existingPublic = try {
            publicRef.get().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

        if (existingPublic != null && existingPublic.exists()) {
            val existingOnlineVis = existingPublic.getString("onlineVisibility")
            val existingLastSeenVis = existingPublic.getString("lastSeenVisibility")
            val hideOnline = com.example.security.PrivacyVisibilityResolver.shouldHideOnlineFromPublicDoc(
                onlineVisibility = existingOnlineVis,
                lastSeenVisibility = existingLastSeenVis
            )
            val updates = mutableMapOf<String, Any>(
                "isOnline" to !hideOnline,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!hideOnline) {
                updates["lastHeartbeatAt"] = FieldValue.serverTimestamp()
                updates["activeSessions.$safeDeviceId"] = FieldValue.serverTimestamp()
            }
            if (existingLastSeenVis != "nobody") {
                updates["lastSeen"] = FieldValue.serverTimestamp()
            }
            publicRef.update(updates).await()
        } else {
            val publicPayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "displayName" to safeName,
                "handle" to safeHandle,
                "bio" to "Available on PulseChat",
                "isOnline" to true,
                "discoverable" to true,
                "lastSeen" to FieldValue.serverTimestamp(),
                "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                "activeSessions" to mapOf(safeDeviceId to FieldValue.serverTimestamp()),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (photoUrl.isNotBlank()) {
                publicPayload["photoUrl"] = photoUrl.take(500)
            }
            publicRef.set(publicPayload).await()
        }
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}")
    }

    suspend fun updatePresence(
        isOnline: Boolean,
        onlineVisibility: String? = null,
        lastSeenVisibility: String? = null,
        deviceId: String = "primary"
    ): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: return@runCatching
        val safeDeviceId = sanitizeDeviceKey(deviceId)
        val publicRef = db.collection("public_profiles").document(uid)
        val snap = publicRef.get().await()
        if (snap.exists()) {
            val effectiveOnlineVis = onlineVisibility
                ?: snap.getString("onlineVisibility")
                ?: "everyone"
            val effectiveLastSeenVis = lastSeenVisibility
                ?: snap.getString("lastSeenVisibility")
                ?: "everyone"
            val hideOnline = com.example.security.PrivacyVisibilityResolver.shouldHideOnlineFromPublicDoc(
                onlineVisibility = effectiveOnlineVis,
                lastSeenVisibility = effectiveLastSeenVis
            )

            @Suppress("UNCHECKED_CAST")
            val rawSessions = (snap.get("activeSessions") as? Map<String, Any?>).orEmpty()
            val nowMs = System.currentTimeMillis()
            val timeoutMs = com.example.security.PrivacyVisibilityResolver.ONLINE_HEARTBEAT_TIMEOUT_MS
            val staleKeys = rawSessions.entries.mapNotNull { (key, value) ->
                val ts = (value as? Timestamp)?.toDate()?.time
                if (ts != null && (nowMs - ts) > timeoutMs) key else null
            }

            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (hideOnline) {
                updates["isOnline"] = false
                updates["activeSessions"] = emptyMap<String, Any>()
                if (!isOnline && effectiveLastSeenVis != "nobody") {
                    updates["lastSeen"] = FieldValue.serverTimestamp()
                }
            } else if (isOnline) {
                updates["isOnline"] = true
                updates["lastHeartbeatAt"] = FieldValue.serverTimestamp()
                updates["activeSessions.$safeDeviceId"] = FieldValue.serverTimestamp()
                staleKeys.filter { it != safeDeviceId }.forEach { staleKey ->
                    updates["activeSessions.$staleKey"] = FieldValue.delete()
                }
            } else {
                val otherActiveCount = rawSessions.entries.count { (key, value) ->
                    if (key == safeDeviceId) return@count false
                    val ts = (value as? Timestamp)?.toDate()?.time
                    ts == null || (nowMs - ts) <= timeoutMs
                }
                if (rawSessions.containsKey(safeDeviceId)) {
                    updates["activeSessions.$safeDeviceId"] = FieldValue.delete()
                }
                staleKeys.forEach { staleKey ->
                    updates["activeSessions.$staleKey"] = FieldValue.delete()
                }
                updates["isOnline"] = otherActiveCount > 0
                if (otherActiveCount == 0 && effectiveLastSeenVis != "nobody") {
                    updates["lastSeen"] = FieldValue.serverTimestamp()
                }
            }

            publicRef.update(updates).await()
        }
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "public_profiles/${auth.currentUser?.uid}")
    }

    suspend fun removeActiveSession(deviceKey: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        val safeKey = sanitizeDeviceKey(deviceKey)
        db.collection("public_profiles").document(uid).update(
            mapOf(
                "activeSessions.$safeKey" to FieldValue.delete(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "public_profiles/${auth.currentUser?.uid}")
    }

    suspend fun signOutOtherSessions(currentDeviceId: String): Result<Int> = runCatching {
        val uid = requireUserId()
        val currentKey = sanitizeDeviceKey(currentDeviceId)
        val publicRef = db.collection("public_profiles").document(uid)
        val snap = publicRef.get().await()
        @Suppress("UNCHECKED_CAST")
        val rawSessions = (snap.get("activeSessions") as? Map<String, Any?>).orEmpty()
        val toRemove = rawSessions.keys.filter { it != currentKey }
        if (toRemove.isNotEmpty()) {
            val updates = mutableMapOf<String, Any>(
                "activeSessions.$currentKey" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            toRemove.forEach { key ->
                updates["activeSessions.$key"] = FieldValue.delete()
            }
            publicRef.update(updates).await()
        }
        toRemove.size
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "public_profiles/${auth.currentUser?.uid}")
    }

    suspend fun updateProfile(
        displayName: String,
        bio: String,
        avatarData: String? = null
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val cleanName = displayName.trim().ifBlank { "Pulse User" }.take(50)
        val cleanBio = bio.trim().take(200)
        val cleanHandle = cleanName.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "user" }.take(32)

        val userUpdates = mutableMapOf<String, Any>(
            "displayName" to cleanName,
            "bio" to cleanBio,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val publicUpdates = mutableMapOf<String, Any>(
            "displayName" to cleanName,
            "handle" to cleanHandle,
            "bio" to cleanBio,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (avatarData != null) {
            userUpdates["avatarData"] = avatarData
            publicUpdates["avatarData"] = avatarData
        }

        db.collection("users").document(uid).update(userUpdates).await()
        db.collection("public_profiles").document(uid).update(publicUpdates).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}")
    }

    suspend fun updatePreferences(
        darkModeEnabled: Boolean? = null,
        notificationsEnabled: Boolean? = null
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val updates = mutableMapOf<String, Any>(
            "updatedAt" to FieldValue.serverTimestamp()
        )
        darkModeEnabled?.let { updates["darkModeEnabled"] = it }
        notificationsEnabled?.let { updates["notificationsEnabled"] = it }
        db.collection("users").document(uid).update(updates).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}")
    }

    suspend fun updateChatTheme(chatId: String, themeSpec: String?): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(chatId.isNotBlank()) { "Chat ID cannot be blank" }
        val cleanSpec = themeSpec?.trim()?.take(120).orEmpty()
        val fieldValue: Any = if (cleanSpec.isEmpty()) {
            FieldValue.delete()
        } else {
            cleanSpec
        }
        db.collection("users").document(uid).update(
            mapOf(
                "chatThemes.$chatId" to fieldValue,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}")
    }

    fun observePrivateUser(userId: String): Flow<UserPrivate?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserPrivate::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = unwrapFirestore(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeDiscoverableUsers(): Flow<List<PublicProfile>> = flow {
        val uid = requireUserId()
        val path = "public_profiles"
        emitAll(
            db.collection(path)
                .whereEqualTo("discoverable", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PublicProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestore(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePublicProfile(userId: String): Flow<PublicProfile?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "public_profiles/$userId"
        emitAll(
            db.collection("public_profiles").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        PublicProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = unwrapFirestore(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    emit(null)
                }
        )
    }

    // --- Chats ---

    fun observeChats(userId: String): Flow<List<ChatRoom>> = flow {
        val path = "chats"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<ChatRoom> { it.isPinnedBy(userId) }
                            .thenByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    val firestoreError = unwrapFirestore(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeChat(chatId: String): Flow<ChatRoom?> = flow {
        val uid = requireUserId()
        val path = "chats/$chatId"
        emitAll(
            db.collection("chats").document(chatId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        ChatRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .distinctUntilChanged()
                .catch { error ->
                    val firestoreError = unwrapFirestore(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createOrGetDirectChat(
        currentUser: PublicProfile,
        otherUser: PublicProfile,
        defaultDisappearingSeconds: Long = 0L
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val isSelfChat = currentUser.userId == otherUser.userId
        val existingChats = db.collection("chats")
            .whereArrayContains("memberUids", uid)
            .get()
            .await()
            .toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

        val found = existingChats.firstOrNull { room ->
            if (isSelfChat) {
                room.type == "direct" && room.memberUids == listOf(uid)
            } else {
                room.type == "direct" &&
                    room.memberUids.size == 2 &&
                    room.memberUids.containsAll(listOf(uid, otherUser.userId))
            }
        }
        if (found != null) return@runCatching found.id

        val members = if (isSelfChat) listOf(uid) else listOf(uid, otherUser.userId).distinct()
        val memberNames = if (isSelfChat) {
            mapOf(uid to currentUser.displayName.ifBlank { "Me" })
        } else {
            mapOf(
                uid to currentUser.displayName.ifBlank { "Me" },
                otherUser.userId to otherUser.displayName.ifBlank { "User" }
            )
        }
        val chatId = "dm_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val title = if (isSelfChat) "Saved Notes" else otherUser.displayName.ifBlank { "Direct Chat" }
        val payload = mutableMapOf<String, Any>(
            "type" to "direct",
            "title" to title.take(80),
            "memberUids" to members,
            "memberNames" to memberNames,
            "createdBy" to uid,
            "lastMessageText" to "",
            "lastMessageType" to "text",
            "lastMessageSenderId" to "",
            "pinnedBy" to emptyList<String>(),
            "archivedBy" to emptyList<String>(),
            "typingUids" to emptyList<String>(),
            "typingTimestamps" to emptyMap<String, Any>(),
            "deliveredByUids" to listOf(uid),
            "readByUids" to listOf(uid),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (defaultDisappearingSeconds in setOf(86_400L, 604_800L, 2_592_000L)) {
            payload["disappearingDurationSeconds"] = defaultDisappearingSeconds
            payload["disappearingUpdatedBy"] = uid
            payload["disappearingUpdatedAt"] = FieldValue.serverTimestamp()
        }
        db.collection("chats").document(chatId).set(payload).await()
        chatId
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.CREATE, "chats")
    }

    suspend fun createGroupChat(
        title: String,
        currentUser: PublicProfile,
        selectedMembers: List<PublicProfile>
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val allProfiles = (listOf(currentUser) + selectedMembers).distinctBy { it.userId }.take(20)
        val memberUids = allProfiles.map { it.userId }
        val memberNames = allProfiles.associate { it.userId to it.displayName.ifBlank { "Member" } }
        val chatId = "grp_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val cleanTitle = title.trim().ifBlank { "New Group" }.take(80)

        val inviteCode = UUID.randomUUID().toString().replace("-", "").take(12)
        val payload = mapOf(
            "type" to "group",
            "title" to cleanTitle,
            "description" to "",
            "avatarData" to "",
            "inviteCode" to inviteCode,
            "memberUids" to memberUids,
            "memberNames" to memberNames,
            "adminUids" to listOf(uid),
            "createdBy" to uid,
            "lastMessageText" to "${currentUser.displayName} created group \"$cleanTitle\"",
            "lastMessageType" to "text",
            "lastMessageSenderId" to uid,
            "lastMessageAt" to FieldValue.serverTimestamp(),
            "pinnedBy" to emptyList<String>(),
            "archivedBy" to emptyList<String>(),
            "typingUids" to emptyList<String>(),
            "typingTimestamps" to emptyMap<String, Any>(),
            "deliveredByUids" to listOf(uid),
            "readByUids" to listOf(uid),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("chats").document(chatId).set(payload).await()
        chatId
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.CREATE, "chats")
    }

    suspend fun togglePinChat(chatId: String, currentlyPinned: Boolean): Result<Unit> = runCatching {
        val uid = requireUserId()
        val op = if (currentlyPinned) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
        db.collection("chats").document(chatId).update(
            mapOf(
                "pinnedBy" to op,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
    }

    suspend fun toggleArchiveChat(chatId: String, currentlyArchived: Boolean): Result<Unit> = runCatching {
        val uid = requireUserId()
        val op = if (currentlyArchived) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
        db.collection("chats").document(chatId).update(
            mapOf(
                "archivedBy" to op,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
    }

    suspend fun archiveChats(chatIds: List<String>, archive: Boolean = true): Result<Int> = runCatching {
        val uid = requireUserId()
        val uniqueIds = chatIds.filter { it.isNotBlank() }.distinct()
        if (uniqueIds.isEmpty()) return@runCatching 0
        val op = if (archive) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid)
        val chatsCol = db.collection("chats")
        uniqueIds.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { id ->
                batch.update(
                    chatsCol.document(id),
                    mapOf(
                        "archivedBy" to op,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
        uniqueIds.size
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats")
    }

    override suspend fun markChatAsDelivered(chatId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        db.collection("chats").document(chatId).update(
            mapOf(
                "deliveredByUids" to FieldValue.arrayUnion(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
    }

    override suspend fun markChatAsRead(chatId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        db.collection("chats").document(chatId).update(
            mapOf(
                "deliveredByUids" to FieldValue.arrayUnion(uid),
                "readByUids" to FieldValue.arrayUnion(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
    }

    override suspend fun setTyping(chatId: String, isTyping: Boolean): Result<Unit> = runCatching {
        val uid = requireUserId()
        val updates = if (isTyping) {
            mapOf(
                "typingUids" to FieldValue.arrayUnion(uid),
                "typingTimestamps.$uid" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        } else {
            mapOf(
                "typingUids" to FieldValue.arrayRemove(uid),
                "typingTimestamps.$uid" to FieldValue.delete(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
        db.collection("chats").document(chatId).update(updates).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
    }

    suspend fun deleteChat(chatId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        db.collection("chats").document(chatId).update(
            mapOf(
                "deletedAtBy.$uid" to FieldValue.serverTimestamp(),
                "pinnedBy" to FieldValue.arrayRemove(uid),
                "archivedBy" to FieldValue.arrayRemove(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
    }

    // --- Messages (Paginated: latest 30 first, older chunks on scroll up) ---

    override fun observeMessages(chatId: String, userId: String): Flow<List<ChatMessage>> =
        observeRecentMessages(
            chatId = chatId,
            userId = userId,
            limitCount = ChatMessageDataSource.DEFAULT_PAGE_SIZE
        )

    override fun observeRecentMessages(
        chatId: String,
        userId: String,
        limitCount: Int
    ): Flow<List<ChatMessage>> = flow {
        val safeLimit = limitCount.coerceIn(1, 200)
        val path = "chats/$chatId/messages"
        val collectionRef = db.collection("chats").document(chatId).collection("messages")

        val fallbackFlow: Flow<List<ChatMessage>> = collectionRef
            .whereArrayContains("memberUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ChatMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                    .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                    .takeLast(safeLimit)
            }
            .distinctUntilChanged()
            .catch { error ->
                val firestoreError = unwrapFirestore(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                }
                throw error
            }

        if (messagesCompositeIndexMissing) {
            emitAll(fallbackFlow)
            return@flow
        }

        val indexedFlow: Flow<List<ChatMessage>> = collectionRef
            .whereArrayContains("memberUids", userId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(safeLimit.toLong())
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ChatMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .distinctUntilChanged()
            .catch { error ->
                val firestoreError = unwrapFirestore(error)
                if (firestoreError == null && error is CancellationException) throw error
                if (firestoreError?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                    if (!messagesCompositeIndexMissing) {
                        messagesCompositeIndexMissing = true
                        Log.w(
                            TAG,
                            "Composite index missing for paginated messages query; deploy firestore.indexes.json for server-side pagination. Falling back to client-sorted slice."
                        )
                    }
                    emitAll(fallbackFlow)
                } else {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
            }

        emitAll(indexedFlow)
    }

    override suspend fun loadOlderMessages(
        chatId: String,
        userId: String,
        beforeTimestampMillis: Long,
        limitCount: Int
    ): Result<List<ChatMessage>> = runCatching {
        val safeLimit = limitCount.coerceIn(1, 100)
        val cutoff = Timestamp(Date(beforeTimestampMillis.coerceAtLeast(1L)))
        val collectionRef = db.collection("chats").document(chatId).collection("messages")

        if (!messagesCompositeIndexMissing) {
            try {
                return@runCatching collectionRef
                    .whereArrayContains("memberUids", userId)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .startAfter(cutoff)
                    .limit(safeLimit.toLong())
                    .get()
                    .await()
                    .toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    .sortedBy { it.createdAt ?: Timestamp(0, 0) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val fsErr = unwrapFirestore(e)
                if (fsErr?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                    messagesCompositeIndexMissing = true
                    Log.w(
                        TAG,
                        "Composite index missing for loadOlderMessages; deploy firestore.indexes.json for server-side pagination."
                    )
                } else {
                    throw e
                }
            }
        }

        collectionRef
            .whereArrayContains("memberUids", userId)
            .get()
            .await()
            .toObjects(
                ChatMessage::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            .filter { msg ->
                val ts = msg.createdAt?.toDate()?.time ?: Long.MAX_VALUE
                ts < beforeTimestampMillis
            }
            .sortedBy { it.createdAt ?: Timestamp(0, 0) }
            .takeLast(safeLimit)
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.LIST, "chats/$chatId/messages")
    }

    override suspend fun updateDisappearingTimer(
        chatId: String,
        memberUids: List<String>,
        actorName: String,
        durationSeconds: Long
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(durationSeconds in setOf(0L, 86_400L, 604_800L, 2_592_000L)) {
            "Invalid disappearing message duration"
        }
        db.collection("chats").document(chatId).update(
            mapOf(
                "disappearingDurationSeconds" to durationSeconds,
                "disappearingUpdatedBy" to uid,
                "disappearingUpdatedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        val label = when (durationSeconds) {
            86_400L -> "24 Hours"
            604_800L -> "7 Days"
            2_592_000L -> "30 Days"
            else -> "Off"
        }
        val notice = if (durationSeconds == 0L) {
            "${actorName.ifBlank { "Someone" }} turned off disappearing messages."
        } else {
            "${actorName.ifBlank { "Someone" }} set disappearing messages to $label."
        }
        sendMessage(
            chatId = chatId,
            memberUids = memberUids,
            senderName = actorName,
            type = MessageType.SYSTEM,
            text = notice,
            systemEventType = "disappearing_timer"
        ).getOrThrow()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
    }

    suspend fun sendScreenshotNotice(
        chatId: String,
        memberUids: List<String>,
        actorName: String,
        formattedDateTime: String
    ): Result<String> {
        val uid = requireUserId()
        val safeActor = actorName.trim().ifBlank { "Participant" }
        val text = "$safeActor took a screenshot."
        return sendMessage(
            chatId = chatId,
            memberUids = memberUids,
            senderName = safeActor,
            type = MessageType.SYSTEM,
            text = "$text • $formattedDateTime",
            systemEventType = "screenshot",
            screenshotActorId = uid
        )
    }

    override suspend fun purgeExpiredMessages(chatId: String, expiredMessageIds: List<String>): Result<Unit> = runCatching {
        requireUserId()
        val ids = expiredMessageIds.filter { it.isNotBlank() }.distinct()
        if (ids.isEmpty()) return@runCatching Unit
        val col = db.collection("chats").document(chatId).collection("messages")
        ids.chunked(200).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { msgId ->
                batch.delete(col.document(msgId))
            }
            batch.commit().await()
        }
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.DELETE, "chats/$chatId/messages")
    }

    override suspend fun sendMessage(
        chatId: String,
        memberUids: List<String>,
        senderName: String,
        type: MessageType,
        text: String,
        mediaData: String?,
        mediaUrl: String?,
        mediaStoragePath: String?,
        mediaFileName: String?,
        mediaMimeType: String?,
        mediaSizeBytes: Long?,
        durationMs: Long?,
        waveform: List<Int>?,
        replyTo: ChatMessage?,
        forwardedFrom: String?,
        messageIdOverride: String?,
        isEncrypted: Boolean,
        encryptionVersion: Int,
        encryptedPayload: String?,
        encryptedMediaData: String?,
        wrappedKeys: Map<String, Map<String, String>>?,
        expiresAtEpochMs: Long,
        systemEventType: String?,
        screenshotActorId: String?,
        chatPreviewOverride: String?,
        viewOnce: Boolean
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val isViewOnceMedia = viewOnce && (type == MessageType.IMAGE || type == MessageType.AI_IMAGE || type == MessageType.VOICE)
        if (isViewOnceMedia && (!mediaUrl.isNullOrBlank() || !mediaStoragePath.isNullOrBlank())) {
            throw IllegalArgumentException("View once media cannot be stored as a public URL.")
        }
        val messageId = messageIdOverride?.takeIf { it.isNotBlank() }
            ?: "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val msgRef = db.collection("chats").document(chatId).collection("messages").document(messageId)

        val payload = mutableMapOf<String, Any>(
            "chatId" to chatId,
            "senderId" to uid,
            "senderName" to senderName.trim().ifBlank { "User" }.take(50),
            "memberUids" to memberUids.distinct().take(20),
            "type" to type.wireValue,
            "text" to if (isViewOnceMedia) "" else text.take(4000),
            "deliveredByUids" to listOf(uid),
            "deliveredTimestamps" to mapOf(uid to FieldValue.serverTimestamp()),
            "readByUids" to listOf(uid),
            "deleted" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isViewOnceMedia) {
            payload["viewOnce"] = true
            payload["viewOnceOpenedByUids"] = emptyList<String>()
            payload["viewOnceOpenedTimestamps"] = emptyMap<String, Any>()
            payload["viewOnceExpired"] = false
        }
        mediaData?.takeIf { it.isNotBlank() && it.length <= 450000 }?.let {
            payload["mediaData"] = it
        }
        if (!isViewOnceMedia) {
            mediaUrl?.takeIf { it.isNotBlank() && it.length <= 2048 }?.let {
                payload["mediaUrl"] = it
            }
            mediaStoragePath?.takeIf { it.isNotBlank() && it.length <= 300 }?.let {
                payload["mediaStoragePath"] = it
            }
        }
        mediaFileName?.takeIf { it.isNotBlank() }?.let {
            payload["mediaFileName"] = it.take(200)
        }
        mediaMimeType?.takeIf { it.isNotBlank() }?.let {
            payload["mediaMimeType"] = it.take(100)
        }
        mediaSizeBytes?.takeIf { it >= 0 }?.let {
            payload["mediaSizeBytes"] = it
        }
        durationMs?.takeIf { it >= 0 }?.let {
            payload["durationMs"] = it
        }
        waveform?.takeIf { it.isNotEmpty() }?.let {
            payload["waveform"] = it.take(64)
        }
        if (replyTo != null && replyTo.id.isNotBlank()) {
            payload["replyToMessageId"] = replyTo.id.take(128)
            payload["replyToSenderName"] = replyTo.senderName.take(50)
            payload["replyToPreview"] = when {
                isEncrypted -> ""
                replyTo.viewOnce -> buildPreviewText(replyTo.messageType, "", "", true).take(200)
                else -> buildPreviewText(replyTo.messageType, replyTo.text, replyTo.mediaFileName, false).take(200)
            }
        }
        forwardedFrom?.takeIf { it.isNotBlank() }?.let {
            payload["forwardedFrom"] = it.take(50)
        }
        if (isEncrypted) {
            payload["isEncrypted"] = true
            payload["encryptionVersion"] = encryptionVersion.coerceIn(1, 10)
            encryptedPayload?.takeIf { it.isNotBlank() && it.length <= 16000 }?.let {
                payload["encryptedPayload"] = it
            }
            encryptedMediaData?.takeIf { it.isNotBlank() && it.length <= 650000 }?.let {
                payload["encryptedMediaData"] = it
            }
            if (!wrappedKeys.isNullOrEmpty()) {
                payload["wrappedKeys"] = wrappedKeys
            }
        }
        if (expiresAtEpochMs > 0L) {
            payload["expiresAtEpochMs"] = expiresAtEpochMs
        }
        systemEventType?.takeIf { it.isNotBlank() }?.let {
            payload["systemEventType"] = it.take(40)
        }
        screenshotActorId?.takeIf { it.isNotBlank() }?.let {
            payload["screenshotActorId"] = it.take(128)
        }

        msgRef.set(payload).await()

        val preview = (chatPreviewOverride ?: buildPreviewText(type, text, mediaFileName.orEmpty(), isViewOnceMedia)).take(300)
        db.collection("chats").document(chatId).update(
            mapOf(
                "lastMessageText" to preview,
                "lastMessageType" to type.wireValue,
                "lastMessageSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "deliveredByUids" to listOf(uid),
                "readByUids" to listOf(uid),
                "typingUids" to FieldValue.arrayRemove(uid),
                "typingTimestamps.$uid" to FieldValue.delete(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        messageId
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.CREATE, "chats/$chatId/messages")
    }

    override suspend fun markMessagesDelivered(chatId: String, messageIds: List<String>): Result<Unit> = runCatching {
        val uid = requireUserId()
        val uniqueIds = messageIds.filter { it.isNotBlank() }.distinct()
        if (uniqueIds.isEmpty()) return@runCatching Unit

        val messagesCol = db.collection("chats").document(chatId).collection("messages")
        uniqueIds.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { msgId ->
                batch.update(
                    messagesCol.document(msgId),
                    mapOf(
                        "deliveredByUids" to FieldValue.arrayUnion(uid),
                        "deliveredTimestamps.$uid" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages")
    }

    suspend fun markUndeliveredMessagesInChat(chatId: String, limit: Int = 50): Result<Int> = runCatching {
        val uid = requireUserId()
        markChatAsDelivered(chatId).getOrThrow()

        val snapshot = db.collection("chats").document(chatId).collection("messages")
            .whereArrayContains("memberUids", uid)
            .get()
            .await()

        val undeliveredIds = snapshot.toObjects(ChatMessage::class.java)
            .asSequence()
            .filter {
                it.id.isNotBlank() &&
                    it.senderId != uid &&
                    !it.deliveredByUids.contains(uid) &&
                    !it.readByUids.contains(uid)
            }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            .take(limit.coerceAtLeast(1))
            .map { it.id }
            .toList()

        if (undeliveredIds.isNotEmpty()) {
            markMessagesDelivered(chatId, undeliveredIds).getOrThrow()
        }
        undeliveredIds.size
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages")
    }

    suspend fun markMessageRead(chatId: String, messageId: String): Result<Unit> =
        markMessagesRead(chatId, listOf(messageId))

    override suspend fun markMessagesRead(
        chatId: String,
        messageIds: List<String>,
        alsoRecordDeliveredTimestampIds: Set<String>
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val uniqueIds = messageIds.filter { it.isNotBlank() }.distinct()
        if (uniqueIds.isEmpty()) return@runCatching Unit

        val messagesCol = db.collection("chats").document(chatId).collection("messages")
        uniqueIds.chunked(400).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { msgId ->
                val updates = mutableMapOf<String, Any>(
                    "deliveredByUids" to FieldValue.arrayUnion(uid),
                    "readByUids" to FieldValue.arrayUnion(uid),
                    "readTimestamps.$uid" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (alsoRecordDeliveredTimestampIds.contains(msgId)) {
                    updates["deliveredTimestamps.$uid"] = FieldValue.serverTimestamp()
                }
                batch.update(messagesCol.document(msgId), updates)
            }
            batch.commit().await()
        }
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages")
    }

    override suspend fun toggleReaction(
        chatId: String,
        message: ChatMessage,
        emoji: String
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val updated = message.reactions.toMutableMap()
        if (updated[uid] == emoji) {
            updated.remove(uid)
        } else {
            updated[uid] = emoji
        }
        db.collection("chats").document(chatId)
            .collection("messages").document(message.id)
            .update(
                mapOf(
                    "reactions" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/${message.id}")
    }

    override suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(chatId.isNotBlank() && messageId.isNotBlank()) { "Invalid message reference." }
        val msgRef = db.collection("chats").document(chatId)
            .collection("messages").document(messageId)
        db.runTransaction { tx ->
            val snap = tx.get(msgRef)
            if (!snap.exists()) throw IllegalStateException("Message no longer exists.")
            val senderId = snap.getString("senderId").orEmpty()
            if (senderId != uid) {
                throw SecurityException("Only the sender can delete this message for everyone.")
            }
            if (snap.getBoolean("deleted") == true) {
                throw IllegalStateException("Message was already deleted.")
            }
            val updates = mutableMapOf<String, Any>(
                "text" to "This message was deleted",
                "deleted" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val stringFieldsToClear = listOf(
                "mediaData",
                "mediaUrl",
                "mediaStoragePath",
                "mediaFileName",
                "mediaMimeType",
                "encryptedPayload",
                "encryptedMediaData",
                "serverEncryptedPayload",
                "serverEncryptedMedia",
                "serverWrappedDek"
            )
            stringFieldsToClear.forEach { field ->
                if (!snap.getString(field).isNullOrEmpty()) {
                    updates[field] = ""
                }
            }
            if ((snap.getLong("mediaSizeBytes") ?: 0L) != 0L) {
                updates["mediaSizeBytes"] = 0L
            }
            if ((snap.get("wrappedKeys") as? Map<*, *>)?.isNotEmpty() == true) {
                updates["wrappedKeys"] = emptyMap<String, Any>()
            }
            tx.update(msgRef, updates)
            Unit
        }.await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
    }

    override suspend fun deleteMessageForMe(chatId: String, messageId: String): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(chatId.isNotBlank() && messageId.isNotBlank()) { "Invalid message reference." }
        db.collection("chats").document(chatId)
            .collection("messages").document(messageId)
            .update(
                mapOf(
                    "deletedForUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
    }

    override suspend fun editMessage(
        chatId: String,
        messageId: String,
        newText: String,
        encryptedPayload: String?,
        wrappedKeys: Map<String, Map<String, String>>?
    ): Result<Unit> = runCatching {
        requireUserId()
        val updates = mutableMapOf<String, Any>(
            "text" to newText,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (encryptedPayload != null && wrappedKeys != null) {
            updates["encryptedPayload"] = encryptedPayload
            updates["wrappedKeys"] = wrappedKeys
        }
        db.collection("chats").document(chatId)
            .collection("messages").document(messageId)
            .update(updates)
            .await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
    }

    override suspend fun consumeViewOnceMessage(
        chatId: String,
        messageId: String
    ): Result<Boolean> = runCatching {
        val uid = requireUserId()
        val msgRef = db.collection("chats").document(chatId).collection("messages").document(messageId)
        db.runTransaction { tx ->
            val snap = tx.get(msgRef)
            if (!snap.exists()) return@runTransaction false
            val isViewOnce = snap.getBoolean("viewOnce") == true
            if (!isViewOnce) return@runTransaction false
            if (snap.getBoolean("deleted") == true) return@runTransaction false
            if (snap.getBoolean("viewOnceExpired") == true) return@runTransaction false
            val senderId = snap.getString("senderId").orEmpty()
            if (senderId == uid) return@runTransaction false
            @Suppress("UNCHECKED_CAST")
            val memberUids = (snap.get("memberUids") as? List<String>).orEmpty()
            if (!memberUids.contains(uid)) return@runTransaction false
            @Suppress("UNCHECKED_CAST")
            val alreadyOpened = (snap.get("viewOnceOpenedByUids") as? List<String>).orEmpty()
            if (alreadyOpened.contains(uid)) return@runTransaction false

            val nextOpened = (alreadyOpened + uid).distinct()
            val expectedRecipients = memberUids.filter { it.isNotBlank() && it != senderId }.distinct()
            val allConsumed = expectedRecipients.isNotEmpty() && expectedRecipients.all { nextOpened.contains(it) }

            val updates = mutableMapOf<String, Any>(
                "viewOnceOpenedByUids" to nextOpened,
                "viewOnceOpenedTimestamps.$uid" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (allConsumed) {
                updates["viewOnceExpired"] = true
                updates["mediaData"] = ""
                updates["mediaUrl"] = ""
                updates["mediaStoragePath"] = ""
                updates["encryptedPayload"] = ""
                updates["encryptedMediaData"] = ""
                updates["wrappedKeys"] = emptyMap<String, Any>()
                updates["serverEncryptedPayload"] = ""
                updates["serverEncryptedMedia"] = ""
                updates["serverWrappedDek"] = ""
            }
            tx.update(msgRef, updates)
            true
        }.await()
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
    }

    suspend fun forwardMessage(
        targetChat: ChatRoom,
        senderName: String,
        original: ChatMessage
    ): Result<String> {
        if (original.viewOnce) {
            return Result.failure(IllegalStateException("View once messages cannot be forwarded."))
        }
        return sendMessage(
            chatId = targetChat.id,
            memberUids = targetChat.memberUids,
            senderName = senderName,
            type = original.messageType,
            text = original.text,
            mediaData = original.mediaData.takeIf { it.isNotBlank() },
            mediaFileName = original.mediaFileName.takeIf { it.isNotBlank() },
            mediaMimeType = original.mediaMimeType.takeIf { it.isNotBlank() },
            mediaSizeBytes = original.mediaSizeBytes.takeIf { it > 0 },
            durationMs = original.durationMs.takeIf { it > 0 },
            waveform = original.waveform.takeIf { it.isNotEmpty() },
            forwardedFrom = original.senderName
        )
    }

    suspend fun updateGroupTitle(chatId: String, newTitle: String): Result<Unit> = runCatching {
        requireUserId()
        val clean = newTitle.trim().take(80)
        require(clean.isNotEmpty()) { "Group name cannot be empty" }
        db.collection("chats").document(chatId)
            .update(
                mapOf(
                    "title" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
    }

    suspend fun updateGroupDescription(chatId: String, description: String): Result<Unit> = runCatching {
        requireUserId()
        val clean = description.trim().take(300)
        db.collection("chats").document(chatId)
            .update(
                mapOf(
                    "description" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
    }

    suspend fun setGroupMemberAdmin(
        chatId: String,
        targetUid: String,
        promote: Boolean
    ): Result<Unit> = runCatching {
        requireUserId()
        require(targetUid.isNotBlank()) { "Member ID cannot be empty" }
        val op = if (promote) FieldValue.arrayUnion(targetUid) else FieldValue.arrayRemove(targetUid)
        db.collection("chats").document(chatId)
            .update(
                mapOf(
                    "adminUids" to op,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
    }

    suspend fun updateGroupMembers(
        chatId: String,
        memberUids: List<String>,
        memberNames: Map<String, String>,
        adminUids: List<String>? = null
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val uniqueMembers = (memberUids + uid).distinct().take(20)
        val filteredNames = memberNames.filterKeys { it in uniqueMembers }
        val updates = mutableMapOf<String, Any>(
            "memberUids" to uniqueMembers,
            "memberNames" to filteredNames,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (adminUids != null) {
            updates["adminUids"] = adminUids.filter { it in uniqueMembers }.distinct().take(20)
        }
        db.collection("chats").document(chatId)
            .update(updates)
            .await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
    }

    suspend fun updateGroupAvatar(chatId: String, avatarData: String): Result<Unit> = runCatching {
        requireUserId()
        require(avatarData.length <= 250_000) { "Group photo is too large" }
        db.collection("chats").document(chatId)
            .update(
                mapOf(
                    "avatarData" to avatarData,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
    }

    suspend fun ensureOrResetGroupInviteCode(
        chat: ChatRoom,
        forceReset: Boolean = false
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val oldCode = chat.inviteCode.trim()
        val code = if (!forceReset && oldCode.length >= 6) {
            oldCode
        } else {
            UUID.randomUUID().toString().replace("-", "").take(12)
        }
        val chatUpdates = mapOf(
            "inviteCode" to code,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (code != oldCode || forceReset) {
            db.collection("chats").document(chat.id).update(chatUpdates).await()
            if (oldCode.isNotBlank() && oldCode != code) {
                runCatching { db.collection("group_invites").document(oldCode).delete().await() }
            }
        }
        db.collection("group_invites").document(code).set(
            mapOf(
                "code" to code,
                "chatId" to chat.id,
                "title" to chat.title.ifBlank { "Group Chat" }.take(80),
                "description" to chat.description.take(300),
                "memberCount" to chat.memberUids.size.coerceIn(1, 20),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        code
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.WRITE, "group_invites")
    }

    suspend fun joinGroupByInviteCode(
        inviteCode: String,
        currentUser: PublicProfile
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val cleanCode = inviteCode.trim()
            .removePrefix("pulsechat://group/")
            .substringAfterLast("/")
            .trim()
        require(cleanCode.length >= 6) { "Enter a valid invite code" }
        val inviteSnap = db.collection("group_invites").document(cleanCode).get().await()
        require(inviteSnap.exists()) { "Invite link is invalid or expired" }
        val chatId = inviteSnap.getString("chatId").orEmpty()
        require(chatId.isNotBlank()) { "Invite link is missing group information" }

        val displayName = currentUser.displayName.ifBlank { currentUser.handle.ifBlank { "Member" } }
        val chatRef = db.collection("chats").document(chatId)
        db.runTransaction { tx ->
            val snap = tx.get(chatRef)
            if (!snap.exists()) throw IllegalStateException("This group no longer exists")
            val activeCode = snap.getString("inviteCode").orEmpty()
            if (activeCode != cleanCode) throw IllegalStateException("This invite link was reset")
            @Suppress("UNCHECKED_CAST")
            val existingMembers = (snap.get("memberUids") as? List<String>).orEmpty()
            if (existingMembers.contains(uid)) return@runTransaction
            if (existingMembers.size >= 20) throw IllegalStateException("This group is full (20 members max)")
            @Suppress("UNCHECKED_CAST")
            val existingNames = (snap.get("memberNames") as? Map<String, String>).orEmpty().toMutableMap()
            existingNames[uid] = displayName
            tx.update(
                chatRef,
                mapOf(
                    "memberUids" to (existingMembers + uid).distinct(),
                    "memberNames" to existingNames,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        chatId
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "group_invites")
    }

    suspend fun transferGroupOwnership(
        chat: ChatRoom,
        newOwnerUid: String
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(chat.isGroup && chat.createdBy == uid) { "Only the group owner can transfer ownership" }
        require(newOwnerUid != uid && newOwnerUid in chat.memberUids) { "Select a current group member" }
        val nextAdmins = (chat.adminUids + newOwnerUid).filter { it.isNotBlank() && it in chat.memberUids }.distinct().take(20)
        db.collection("chats").document(chat.id)
            .update(
                mapOf(
                    "createdBy" to newOwnerUid,
                    "adminUids" to nextAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/${chat.id}")
    }

    suspend fun leaveGroup(chat: ChatRoom): Result<Unit> = runCatching {
        val uid = requireUserId()
        require(chat.isGroup) { "You can only leave group chats" }
        require(chat.createdBy != uid) { "Transfer ownership to another member before leaving" }
        val nextMembers = chat.memberUids.filterNot { it == uid }
        val nextNames = chat.memberNames.filterKeys { it != uid }
        val nextAdmins = chat.adminUids.filterNot { it == uid }
        val updates = mutableMapOf<String, Any>(
            "memberUids" to nextMembers,
            "memberNames" to nextNames,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (chat.adminUids.contains(uid)) {
            updates["adminUids"] = nextAdmins
        }
        db.collection("chats").document(chat.id).update(updates).await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/${chat.id}")
    }

    override suspend fun sendPoll(
        chatId: String,
        memberUids: List<String>,
        senderName: String,
        question: String,
        options: List<String>,
        allowMultiple: Boolean
    ): Result<String> = runCatching {
        val uid = requireUserId()
        val cleanQuestion = question.trim().take(240)
        val cleanOptions = options.map { it.trim().take(80) }.filter { it.isNotEmpty() }.distinct().take(8)
        require(cleanQuestion.isNotEmpty()) { "Poll question cannot be empty" }
        require(cleanOptions.size >= 2) { "Add at least 2 poll options" }
        val messageId = "poll_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        val msgRef = db.collection("chats").document(chatId).collection("messages").document(messageId)
        val payload = mapOf(
            "chatId" to chatId,
            "senderId" to uid,
            "senderName" to senderName.trim().ifBlank { "Member" }.take(50),
            "memberUids" to memberUids.distinct().take(20),
            "type" to MessageType.POLL.wireValue,
            "text" to cleanQuestion,
            "pollQuestion" to cleanQuestion,
            "pollOptions" to cleanOptions,
            "pollVotes" to emptyMap<String, String>(),
            "pollAllowMultiple" to allowMultiple,
            "deliveredByUids" to listOf(uid),
            "deliveredTimestamps" to mapOf(uid to FieldValue.serverTimestamp()),
            "readByUids" to listOf(uid),
            "deleted" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        msgRef.set(payload).await()
        db.collection("chats").document(chatId).update(
            mapOf(
                "lastMessageText" to "Poll: $cleanQuestion".take(300),
                "lastMessageType" to MessageType.POLL.wireValue,
                "lastMessageSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "deliveredByUids" to listOf(uid),
                "readByUids" to listOf(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        messageId
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.CREATE, "chats/$chatId/messages")
    }

    override suspend fun votePoll(
        chatId: String,
        messageId: String,
        selectedIndices: Set<Int>
    ): Result<Unit> = runCatching {
        val uid = requireUserId()
        val encoded = selectedIndices.filter { it >= 0 }.sorted().joinToString(",")
        db.collection("chats").document(chatId)
            .collection("messages").document(messageId)
            .update(
                mapOf(
                    "pollVotes.$uid" to encoded,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        Unit
    }.onFailure { e ->
        if (e is CancellationException) throw e
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
    }

    private fun buildPreviewText(
        type: MessageType,
        text: String,
        fileName: String,
        isViewOnce: Boolean = false
    ): String {
        if (isViewOnce) {
            return when (type) {
                MessageType.VOICE -> "Voice Message • View Once"
                MessageType.IMAGE, MessageType.AI_IMAGE -> "Photo • View Once"
                else -> "View Once"
            }
        }
        return when (type) {
            MessageType.TEXT -> text.ifBlank { "Message" }
            MessageType.IMAGE -> when {
                fileName.startsWith("sticker_") -> if (text.isNotBlank()) "Sticker: $text" else "Sticker"
                text.isNotBlank() -> "Photo: $text"
                else -> "Photo"
            }
            MessageType.AI_IMAGE -> if (text.isNotBlank()) "AI Image: $text" else "AI Image"
            MessageType.VIDEO -> if (text.isNotBlank()) "Video: $text" else "Video"
            MessageType.VOICE -> "Voice note"
            MessageType.DOCUMENT -> if (fileName.isNotBlank()) "Document: $fileName" else "Document"
            MessageType.CALL -> text.ifBlank { "Call" }
            MessageType.SYSTEM -> text.ifBlank { "Security notice" }
            MessageType.POLL -> if (text.isNotBlank()) "Poll: $text" else "Poll"
        }
    }

    private fun unwrapFirestore(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    companion object {
        private const val TAG = "ChatRepository"
        @Volatile
        private var messagesCompositeIndexMissing = false
    }
}
