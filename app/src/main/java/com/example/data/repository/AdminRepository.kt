package com.example.data.repository

import android.content.Context
import com.example.BuildConfig
import com.example.R
import com.example.data.auth.AdminAuthApi
import com.example.data.auth.AdminBootstrapStatusDto
import com.example.data.auth.AdminBroadcastRequestDto
import com.example.data.auth.AdminCreateRoleRequestDto
import com.example.data.auth.AdminCreateWhitelistRequestDto
import com.example.data.auth.AdminLoginRequestDto
import com.example.data.auth.AdminReviewBlockRequestDto
import com.example.data.auth.AdminUpdateRoleRequestDto
import com.example.data.auth.AdminUpdateWhitelistRequestDto
import com.example.data.auth.AdminUserStatusRequestDto
import com.example.data.auth.ApiErrorDto
import com.example.data.auth.MongoAuthRepository
import com.example.data.model.AdminAccountRecord
import com.example.data.model.AdminActivityLog
import com.example.data.model.AdminAnnouncement
import com.example.data.model.AdminAppSettings
import com.example.data.model.AdminBlockHistoryEntry
import com.example.data.model.AdminBlockedUserEntry
import com.example.data.model.AdminBlockedUsersPagination
import com.example.data.model.AdminBlockedUsersSnapshot
import com.example.data.model.AdminBlockedUsersSummary
import com.example.data.model.AdminChatListItem
import com.example.data.model.AdminChatMessagesPage
import com.example.data.model.AdminChatParticipantMeta
import com.example.data.model.AdminChatSummary
import com.example.data.model.AdminChatsPage
import com.example.data.model.AdminClaimsParser
import com.example.data.model.AdminInspectedMedia
import com.example.data.model.AdminMigrationReport
import com.example.data.model.AdminRole
import com.example.data.model.AdminWhitelistEntry
import com.example.data.model.AdminUserBlockStat
import com.example.data.model.CallSession
import com.example.data.model.ChatRoom
import com.example.data.model.DailyMessagePoint
import com.example.data.model.E2EE_ADMIN_CONTENT_NOTICE
import com.example.data.model.PublicProfile
import com.example.data.model.ReportStatus
import com.example.data.model.SecurityEventRecord
import com.example.data.model.ServerAdminOverview
import com.example.data.model.UserModerationRecord
import com.example.data.model.UserReport
import com.example.data.service.AdminActionType
import com.example.data.service.AdminAuditService
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

data class AdminSessionAuthResult(
    val uid: String,
    val username: String,
    val displayName: String,
    val role: AdminRole
)

sealed interface AdminBackendOverviewResult {
    data class Authorized(val overview: ServerAdminOverview) : AdminBackendOverviewResult
    data class Unauthorized(val message: String) : AdminBackendOverviewResult
    data class Unreachable(val message: String) : AdminBackendOverviewResult
}

class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val baseUrl: String = BuildConfig.AUTH_BACKEND_BASE_URL,
    private val apiOverride: AdminAuthApi? = null,
    private val auditService: AdminAuditService = AdminAuditService(db = db, auth = auth)
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth,
        baseUrl = BuildConfig.AUTH_BACKEND_BASE_URL
    )

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val errorAdapter by lazy {
        moshi.adapter(ApiErrorDto::class.java)
    }

    private val apiLazy: Result<AdminAuthApi> by lazy {
        apiOverride?.let { return@lazy Result.success(it) }
        val cleanUrl = MongoAuthRepository.normalizeBaseUrl(baseUrl)
            ?: return@lazy Result.failure(
                IllegalStateException(
                    "Admin server connection is not configured yet."
                )
            )
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(65, TimeUnit.SECONDS)
            .writeTimeout(65, TimeUnit.SECONDS)
            .callTimeout(75, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            level = HttpLoggingInterceptor.Level.BASIC
                        }
                    )
                }
            }
            .build()
        val retrofit = Retrofit.Builder()
            .baseUrl(cleanUrl)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
        Result.success(retrofit.create(AdminAuthApi::class.java))
    }

    fun isBackendConfigured(): Boolean = apiLazy.isSuccess

    private suspend fun requireBearer(forceRefresh: Boolean = false): String {
        val user = auth.currentUser
            ?: throw IllegalStateException("Admin session is not signed in.")
        val token = user.getIdToken(forceRefresh).await().token
            ?: throw IllegalStateException("Unable to verify admin ID token.")
        return "Bearer $token"
    }

    // --- Admin Portal Authentication ---

    suspend fun getBootstrapStatus(): Result<AdminBootstrapStatusDto> {
        val api = apiLazy.getOrElse { return Result.failure(it) }
        return try {
            Result.success(api.getBootstrapStatus())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapBackendError(e, "Unable to check admin portal status.")))
        }
    }

    suspend fun loginAdmin(username: String, password: String): Result<AdminSessionAuthResult> {
        val api = apiLazy.getOrElse { return Result.failure(it) }
        return try {
            val res = api.login(
                AdminLoginRequestDto(
                    username = username.trim().lowercase(Locale.US),
                    password = password
                )
            )
            val customToken = res.customToken?.takeIf { it.isNotBlank() }
                ?: return Result.failure(IllegalStateException("Missing custom token from server."))
            val authRes = auth.signInWithCustomToken(customToken).await()
            val uid = authRes.user?.uid ?: res.uid
            val role = AdminRole.fromWireOrNull(res.role)
                ?: return Result.failure(
                    IllegalStateException("Server returned an unrecognized admin role.")
                )
            Result.success(
                AdminSessionAuthResult(
                    uid = uid,
                    username = res.username,
                    displayName = res.displayName,
                    role = role
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapBackendError(e, "Invalid admin credentials.")))
        }
    }

    // --- Secure Admin Role Verification (Spark-plan compatible: no Cloud Functions) ---

    suspend fun verifyAuthenticatedAdminRole(forceRefreshToken: Boolean = true): AdminRole? {
        val user = auth.currentUser ?: return null
        val claims = runCatching {
            user.getIdToken(forceRefreshToken).await()?.claims.orEmpty()
        }.getOrElse { emptyMap() }

        // Fast-path: normal users without server-signed admin claims never call admin APIs.
        if (AdminClaimsParser.resolveRoleFromClaims(claims) == null) {
            return null
        }

        // Keep admin access disabled unless the Render backend confirms server-side authorization.
        val api = apiLazy.getOrNull() ?: return null
        val idToken = runCatching {
            user.getIdToken(false).await()?.token
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null

        val backendAuthorized = try {
            api.getOverview("Bearer $idToken")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (!backendAuthorized) {
            return null
        }

        val adminSnap = runCatching {
            db.collection("admins").document(user.uid).get().await()
        }.getOrNull()

        return AdminClaimsParser.resolveEffectiveAdminRole(
            claims = claims,
            adminDocExists = adminSnap?.exists() == true,
            adminDocActive = adminSnap?.getBoolean("active"),
            adminDocStatus = adminSnap?.getString("status"),
            adminDocRole = adminSnap?.getString("role")
        )
    }

    private fun observeAuthClaims(userId: String): Flow<Map<String, Any?>> = callbackFlow {
        suspend fun emitLatest() {
            val user = auth.currentUser
            if (user == null || user.uid != userId) {
                trySend(emptyMap())
                return
            }
            val claims = runCatching {
                user.getIdToken(false).await()?.claims.orEmpty()
            }.getOrElse { emptyMap() }
            trySend(claims)
        }

        val listener = FirebaseAuth.IdTokenListener {
            launch { emitLatest() }
        }
        auth.addIdTokenListener(listener)
        launch { emitLatest() }
        awaitClose { auth.removeIdTokenListener(listener) }
    }

    fun observeMyAdminRecord(userId: String): Flow<AdminAccountRecord?> = flow {
        if (!isBackendConfigured()) {
            emit(null)
            return@flow
        }
        val docFlow = db.collection("admins").document(userId)
            .snapshots()
            .map<DocumentSnapshot, AdminAccountRecord?> { snap ->
                if (!snap.exists()) null
                else snap.toObject(
                    AdminAccountRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val fsErr = unwrapFirestore(error)
                if (fsErr == null && error is CancellationException) throw error
                emit(null)
            }

        emitAll(
            combine(docFlow, observeAuthClaims(userId)) { docRecord, claims ->
                if (docRecord == null) return@combine null
                AdminClaimsParser.resolveEffectiveAdminRole(
                    claims = claims,
                    adminDocExists = true,
                    adminDocActive = docRecord.active,
                    adminDocStatus = docRecord.status,
                    adminDocRole = docRecord.role
                ) ?: return@combine null
                docRecord
            }
        )
    }

    fun observeAllProfiles(
        onLoaded: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): Flow<List<PublicProfile>> = flow {
        emitAll(
            db.collection("public_profiles")
                .snapshots()
                .map { snap ->
                    onLoaded?.invoke()
                    snap.toObjects(
                        PublicProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    onError?.invoke(mapFirestoreError(error, "Unable to sync user profiles."))
                    emit(emptyList())
                }
        )
    }

    fun observeAllUserModeration(
        onLoaded: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): Flow<Map<String, UserModerationRecord>> = flow {
        emitAll(
            db.collection("user_moderation")
                .snapshots()
                .map { snap ->
                    onLoaded?.invoke()
                    snap.toObjects(
                        UserModerationRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).associateBy { it.resolvedUid }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    onError?.invoke(mapFirestoreError(error, "Unable to sync moderation records."))
                    emit(emptyMap())
                }
        )
    }

    fun observeUserModerationForSelf(userId: String): Flow<UserModerationRecord?> = flow {
        emitAll(
            db.collection("user_moderation").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(
                        UserModerationRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(null)
                }
        )
    }

    fun observeAllChatMetadata(
        onLoaded: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): Flow<List<ChatRoom>> = flow {
        emitAll(
            db.collection("chats")
                .snapshots()
                .map { snap ->
                    onLoaded?.invoke()
                    snap.toObjects(
                        ChatRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastActivityEpochMs() }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    onError?.invoke(mapFirestoreError(error, "Unable to sync chat metadata."))
                    emit(emptyList())
                }
        )
    }

    fun observeAllCallMetadata(
        onLoaded: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): Flow<List<CallSession>> = flow {
        emitAll(
            db.collection("calls")
                .snapshots()
                .map { snap ->
                    onLoaded?.invoke()
                    snap.toObjects(
                        CallSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    onError?.invoke(mapFirestoreError(error, "Unable to sync call metadata."))
                    emit(emptyList())
                }
        )
    }

    fun observeAllReports(
        onLoaded: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): Flow<List<UserReport>> = flow {
        emitAll(
            db.collection("reports")
                .snapshots()
                .map { snap ->
                    onLoaded?.invoke()
                    snap.toObjects(
                        UserReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    onError?.invoke(mapFirestoreError(error, "Unable to sync moderation reports."))
                    emit(emptyList())
                }
        )
    }

    fun observeAdminSettings(
        onLoaded: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): Flow<AdminAppSettings> = flow {
        emitAll(
            db.collection("admin_settings").document("app_config")
                .snapshots()
                .map { snap ->
                    onLoaded?.invoke()
                    if (!snap.exists()) AdminAppSettings()
                    else snap.toObject(
                        AdminAppSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: AdminAppSettings()
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    onError?.invoke(mapFirestoreError(error, "Unable to sync app settings."))
                    emit(AdminAppSettings())
                }
        )
    }

    fun observeAnnouncements(
        onLoaded: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): Flow<List<AdminAnnouncement>> = flow {
        emitAll(
            db.collection("admin_notifications")
                .snapshots()
                .map { snap ->
                    onLoaded?.invoke()
                    snap.toObjects(
                        AdminAnnouncement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    onError?.invoke(mapFirestoreError(error, "Unable to sync announcements."))
                    emit(emptyList())
                }
        )
    }

    fun observeActivityLogs(
        onLoaded: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): Flow<List<AdminActivityLog>> = flow {
        val legacyFlow = db.collection("admin_activity_logs")
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    AdminActivityLog::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(emptyList())
            }

        emitAll(
            combine(
                auditService.observeAdminLogs(onLoaded = onLoaded, onError = onError),
                legacyFlow
            ) { primaryLogs, legacyLogs ->
                val merged = linkedMapOf<String, AdminActivityLog>()
                legacyLogs.forEach { entry ->
                    if (entry.id.isNotBlank()) merged[entry.id] = entry
                }
                primaryLogs.forEach { entry ->
                    val mapped = entry.toActivityLog()
                    if (mapped.id.isNotBlank()) merged[mapped.id] = mapped
                }
                merged.values.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
        )
    }

    fun observeSecurityEvents(
        onLoaded: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): Flow<List<SecurityEventRecord>> = flow {
        emitAll(
            db.collection("security_events")
                .snapshots()
                .map { snap ->
                    onLoaded?.invoke()
                    snap.toObjects(
                        SecurityEventRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    onError?.invoke(mapFirestoreError(error, "Unable to sync security events."))
                    emit(emptyList())
                }
        )
    }

    fun observeFirestoreAdmins(
        onLoaded: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): Flow<List<AdminAccountRecord>> = flow {
        emitAll(
            db.collection("admins")
                .snapshots()
                .map { snap ->
                    onLoaded?.invoke()
                    snap.toObjects(
                        AdminAccountRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    onError?.invoke(mapFirestoreError(error, "Unable to sync admin accounts."))
                    emit(emptyList())
                }
        )
    }

    // --- Server Overview Aggregates ---

    suspend fun verifyAndFetchOverview(forceRefreshToken: Boolean = true): AdminBackendOverviewResult {
        val api = apiLazy.getOrElse { err ->
            return AdminBackendOverviewResult.Unauthorized(
                err.message ?: "Admin backend URL is not configured."
            )
        }
        return try {
            val bearer = requireBearer(forceRefresh = forceRefreshToken)
            val dto = api.getOverview(bearer)
            AdminBackendOverviewResult.Authorized(
                ServerAdminOverview(
                    backendReachable = true,
                    backendMessage = if (dto.messagesIndexReady) {
                        "Live Firebase Admin metrics connected"
                    } else {
                        "Connected • Create messages.createdAt collectionGroup index for daily counts"
                    },
                    totalAuthUsers = dto.totalAuthUsers,
                    disabledUsersCount = dto.disabledUsersCount,
                    totalMessages = dto.totalMessages,
                    messagesIndexReady = dto.messagesIndexReady,
                    indexError = dto.indexError,
                    dailyMessages = dto.dailyMessages.map { DailyMessagePoint(it.dateLabel, it.count) },
                    generatedAtEpochMs = dto.generatedAtEpochMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            val msg = mapBackendError(e, "Admin authorization check failed.")
            if (e.code() == 401 || e.code() == 403) {
                AdminBackendOverviewResult.Unauthorized(msg)
            } else {
                AdminBackendOverviewResult.Unreachable(msg)
            }
        } catch (e: Exception) {
            AdminBackendOverviewResult.Unreachable(
                mapBackendError(e, "Backend overview offline")
            )
        }
    }

    suspend fun fetchServerOverview(): ServerAdminOverview =
        when (val res = verifyAndFetchOverview(forceRefreshToken = false)) {
            is AdminBackendOverviewResult.Authorized -> res.overview
            is AdminBackendOverviewResult.Unauthorized -> ServerAdminOverview(
                backendReachable = false,
                backendMessage = res.message
            )
            is AdminBackendOverviewResult.Unreachable -> ServerAdminOverview(
                backendReachable = false,
                backendMessage = res.message
            )
        }

    // --- Admin Actions & Mutations ---

    suspend fun setUserModerationStatus(
        targetUid: String,
        status: String,
        reason: String,
        actor: AdminAccountRecord
    ): Result<Unit> = runCatching {
        require(targetUid.isNotBlank() && targetUid != actor.resolvedUid) {
            "Cannot modify your own account status."
        }

        // If backend is configured, update Firebase Auth disabled state & revoke refresh tokens first
        val api = apiLazy.getOrNull()
        if (api != null) {
            val bearer = requireBearer()
            api.updateUserStatus(
                bearerToken = bearer,
                uid = targetUid,
                body = AdminUserStatusRequestDto(status = status, reason = reason)
            )
        } else {
            // Direct Firestore moderation sync (works even without Node backend)
            val ref = db.collection("user_moderation").document(targetUid)
            val snap = ref.get().await()
            val payload = hashMapOf<String, Any>(
                "userId" to targetUid,
                "status" to status,
                "reason" to reason.trim().take(300),
                "updatedByUid" to actor.resolvedUid,
                "updatedByName" to actor.displayName.ifBlank { "Admin" }.take(60),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) {
                ref.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            }
            val action = AdminAuditService.actionTypeForUserStatus(status).wireValue
            auditService.recordUserModeration(
                targetUserId = targetUid,
                status = status,
                reason = reason,
                actor = actor
            ).getOrThrow()
            recordSecurityEvent(
                actorUid = actor.resolvedUid,
                eventType = action,
                severity = if (status == "suspended") "warning" else "info",
                targetUid = targetUid,
                description = "${actor.displayName.ifBlank { "Admin" }} set $targetUid to $status: ${reason.ifBlank { "No reason provided" }}"
            )
        }
        Unit
    }.recoverCatching { err ->
        if (err is CancellationException) throw err
        throw Exception(mapBackendError(err, "Unable to update user status."))
    }

    suspend fun removeGroup(
        chatId: String,
        groupTitle: String,
        reason: String,
        actor: AdminAccountRecord
    ): Result<Unit> = runCatching {
        val api = apiLazy.getOrNull()
        if (api != null) {
            val bearer = requireBearer()
            api.deleteGroup(bearerToken = bearer, chatId = chatId, reason = reason)
        } else {
            db.collection("chats").document(chatId).delete().await()
            auditService.recordGroupDeletion(
                chatId = chatId,
                groupTitle = groupTitle,
                reason = reason,
                actor = actor
            ).getOrThrow()
        }
        Unit
    }.recoverCatching { err ->
        if (err is CancellationException) throw err
        throw Exception(mapBackendError(err, "Unable to delete group."))
    }

    suspend fun updateReportModeration(
        report: UserReport,
        nextStatus: ReportStatus,
        reviewNotes: String,
        internalNotes: String,
        assignedToUid: String,
        assignedToName: String,
        actionTaken: String,
        actor: AdminAccountRecord
    ): Result<Unit> = runCatching {
        val dateStamp = SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date())
        val entry = "[$dateStamp] ${actor.displayName.ifBlank { "Admin" }} (${actor.roleEnum.label}): ${nextStatus.label}" +
            (if (actionTaken.isNotBlank()) " • $actionTaken" else "")
        val updatedHistory = (report.actionHistory + entry).takeLast(30)

        db.collection("reports").document(report.id).update(
            mapOf(
                "status" to nextStatus.wireValue,
                "reviewNotes" to reviewNotes.trim().take(500),
                "internalNotes" to internalNotes.trim().take(1000),
                "reviewedBy" to actor.resolvedUid,
                "assignedToUid" to assignedToUid.trim().take(128),
                "assignedToName" to assignedToName.trim().take(60),
                "actionTaken" to actionTaken.trim().take(100),
                "actionHistory" to updatedHistory,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        auditService.recordReportResolution(
            reportId = report.id,
            status = nextStatus,
            details = actionTaken.ifBlank { reviewNotes.ifBlank { "Updated report status to ${nextStatus.label}" } },
            actor = actor
        ).getOrThrow()
        Unit
    }.recoverCatching { err ->
        if (err is CancellationException) throw err
        throw Exception(mapBackendError(err, "Unable to update report."))
    }

    suspend fun saveAppSettings(
        settings: AdminAppSettings,
        actor: AdminAccountRecord
    ): Result<Unit> = runCatching {
        db.collection("admin_settings").document("app_config").set(
            mapOf(
                "appName" to settings.appName.trim().ifBlank { "PulseChat" }.take(40),
                "tagline" to settings.tagline.trim().take(120),
                "maintenanceMode" to settings.maintenanceMode,
                "maintenanceMessage" to settings.maintenanceMessage.trim().take(300),
                "registrationEnabled" to settings.registrationEnabled,
                "maxGroupSize" to settings.maxGroupSize.coerceIn(3, 200),
                "defaultDisappearingSeconds" to settings.defaultDisappearingSeconds,
                "communityGuidelines" to settings.communityGuidelines.trim().take(4000),
                "privacyPolicy" to settings.privacyPolicy.trim().take(4000),
                "termsOfService" to settings.termsOfService.trim().take(4000),
                "updatedByUid" to actor.resolvedUid,
                "updatedByName" to actor.displayName.ifBlank { "Admin" }.take(60),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        recordActivityLog(
            actor = actor,
            action = "APP_SETTINGS_UPDATED",
            targetType = "settings",
            targetId = "app_config",
            details = "maintenance=${settings.maintenanceMode}, registration=${settings.registrationEnabled}"
        )
        Unit
    }.recoverCatching { err ->
        if (err is CancellationException) throw err
        throw Exception(mapBackendError(err, "Unable to save app settings."))
    }

    suspend fun createOrBroadcastAnnouncement(
        title: String,
        body: String,
        targetAudience: String,
        targetGroupId: String,
        targetUserIds: List<String>,
        scheduledAtEpochMs: Long,
        existingId: String? = null,
        actor: AdminAccountRecord
    ): Result<String> = runCatching {
        val announcementId = existingId?.takeIf { it.isNotBlank() }
            ?: "ann_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        val api = apiLazy.getOrNull()
        if (api != null) {
            val bearer = requireBearer()
            val res = api.broadcastNotification(
                bearerToken = bearer,
                body = AdminBroadcastRequestDto(
                    announcementId = announcementId,
                    title = title.trim(),
                    body = body.trim(),
                    targetAudience = targetAudience,
                    targetGroupId = targetGroupId,
                    targetUserIds = targetUserIds,
                    scheduledAtEpochMs = scheduledAtEpochMs
                )
            )
            if (res.status == "scheduled") {
                res.deliveryNote.ifBlank {
                    "Saved as pending scheduled announcement (automated scheduler not configured; manual dispatch required)."
                }
            } else {
                "Dispatched to ${res.sentCount} device(s) across ${res.recipientCount} recipient(s)."
            }
        } else {
            val isScheduled = scheduledAtEpochMs > System.currentTimeMillis() + 30_000L
            val deliveryNote =
                "Pending manual dispatch — automated scheduled sending is not configured yet."
            db.collection("admin_notifications").document(announcementId).set(
                mapOf(
                    "title" to title.trim().take(100),
                    "body" to body.trim().take(500),
                    "targetAudience" to targetAudience,
                    "targetGroupId" to targetGroupId,
                    "targetUserIds" to targetUserIds.take(100),
                    "status" to if (isScheduled) "scheduled" else "draft",
                    "deliveryPending" to isScheduled,
                    "deliveryNote" to if (isScheduled) deliveryNote else "",
                    "scheduledAtEpochMs" to scheduledAtEpochMs.coerceAtLeast(0L),
                    "sentCount" to 0,
                    "failedCount" to 0,
                    "recipientCount" to 0,
                    "createdByUid" to actor.resolvedUid,
                    "createdByName" to actor.displayName.ifBlank { "Admin" }.take(60),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            recordActivityLog(
                actor = actor,
                action = if (isScheduled) "NOTIFICATION_SCHEDULED" else "NOTIFICATION_DRAFT_SAVED",
                targetType = "notification",
                targetId = announcementId,
                details = "$title (Saved locally; manual dispatch required)"
            )
            if (isScheduled) {
                deliveryNote
            } else {
                "Announcement saved as draft (connect Node.js FCM backend for multicast push delivery)."
            }
        }
    }.recoverCatching { err ->
        if (err is CancellationException) throw err
        throw Exception(mapBackendError(err, "Unable to send announcement."))
    }

    suspend fun fetchAdminRolesFromBackend(): Result<List<AdminAccountRecord>> {
        val api = apiLazy.getOrElse { return Result.failure(it) }
        return try {
            val bearer = requireBearer()
            val res = api.listAdminRoles(bearer)
            Result.success(
                res.admins.map { dto ->
                    AdminAccountRecord(
                        id = dto.uid,
                        uid = dto.uid,
                        username = dto.username,
                        displayName = dto.displayName,
                        email = dto.email,
                        role = dto.role,
                        status = dto.status,
                        active = dto.status != "suspended",
                        lastLoginAtEpochMs = dto.lastLoginAtEpochMs,
                        createdAtEpochMs = dto.createdAtEpochMs
                    )
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapBackendError(e, "Unable to load admin roles from server.")))
        }
    }

    suspend fun createAdminAccount(
        username: String,
        displayName: String,
        role: AdminRole,
        password: String
    ): Result<AdminAccountRecord> {
        val api = apiLazy.getOrElse { return Result.failure(it) }
        return try {
            val bearer = requireBearer()
            val res = api.createAdminRole(
                bearerToken = bearer,
                body = AdminCreateRoleRequestDto(
                    username = username.trim().lowercase(Locale.US),
                    displayName = displayName.trim(),
                    role = role.wireValue,
                    password = password
                )
            )
            val dto = res.admin ?: return Result.failure(IllegalStateException("Missing created admin record."))
            Result.success(
                AdminAccountRecord(
                    id = dto.uid,
                    uid = dto.uid,
                    username = dto.username,
                    displayName = dto.displayName,
                    role = dto.role,
                    status = dto.status,
                    active = dto.status != "suspended",
                    createdAtEpochMs = dto.createdAtEpochMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapBackendError(e, "Unable to create admin role.")))
        }
    }

    suspend fun updateAdminRoleOrStatus(
        targetUid: String,
        role: AdminRole? = null,
        status: String? = null,
        actor: AdminAccountRecord
    ): Result<Unit> = runCatching {
        val api = apiLazy.getOrNull()
            ?: throw IllegalStateException("Admin backend server is required to modify administrator roles.")
        val bearer = requireBearer()
        api.updateAdminRole(
            bearerToken = bearer,
            uid = targetUid,
            body = AdminUpdateRoleRequestDto(role = role?.wireValue, status = status)
        )
        Unit
    }.recoverCatching { err ->
        if (err is CancellationException) throw err
        throw Exception(mapBackendError(err, "Unable to update admin role."))
    }

    suspend fun revokeAdminRole(
        targetUid: String,
        actor: AdminAccountRecord
    ): Result<Unit> = runCatching {
        require(targetUid != actor.resolvedUid) { "You cannot revoke your own Super Admin role." }
        val api = apiLazy.getOrNull()
            ?: throw IllegalStateException("Admin backend server is required to revoke administrator roles.")
        val bearer = requireBearer()
        api.revokeAdminRole(bearer, targetUid)
        Unit
    }.recoverCatching { err ->
        if (err is CancellationException) throw err
        throw Exception(mapBackendError(err, "Unable to revoke admin access."))
    }

    // --- Super Admin ONLY: Admin Whitelist Management ---

    suspend fun fetchAdminWhitelist(): Result<List<AdminWhitelistEntry>> {
        val api = apiLazy.getOrElse { return Result.failure(it) }
        return try {
            val bearer = requireBearer()
            val res = api.listAdminWhitelist(bearer)
            Result.success(
                res.entries.map { dto ->
                    AdminWhitelistEntry(
                        entryId = dto.entryId,
                        email = dto.email,
                        uid = dto.uid,
                        displayName = dto.displayName,
                        role = dto.role,
                        active = dto.active,
                        notes = dto.notes,
                        addedByUid = dto.addedByUid,
                        createdAtEpochMs = dto.createdAtEpochMs,
                        updatedAtEpochMs = dto.updatedAtEpochMs
                    )
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapBackendError(e, "Unable to load admin whitelist.")))
        }
    }

    suspend fun createWhitelistEntry(
        email: String,
        uid: String,
        displayName: String,
        role: AdminRole,
        active: Boolean,
        notes: String
    ): Result<AdminWhitelistEntry> {
        val api = apiLazy.getOrElse { return Result.failure(it) }
        return try {
            val bearer = requireBearer()
            val res = api.createWhitelistEntry(
                bearerToken = bearer,
                body = AdminCreateWhitelistRequestDto(
                    email = email.trim().lowercase(Locale.US),
                    uid = uid.trim(),
                    displayName = displayName.trim(),
                    role = role.wireValue,
                    active = active,
                    notes = notes.trim()
                )
            )
            val dto = res.entry ?: return Result.failure(IllegalStateException("Missing created whitelist entry."))
            Result.success(
                AdminWhitelistEntry(
                    entryId = dto.entryId,
                    email = dto.email,
                    uid = dto.uid,
                    displayName = dto.displayName,
                    role = dto.role,
                    active = dto.active,
                    notes = dto.notes,
                    addedByUid = dto.addedByUid,
                    createdAtEpochMs = dto.createdAtEpochMs,
                    updatedAtEpochMs = dto.updatedAtEpochMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapBackendError(e, "Unable to add whitelist entry.")))
        }
    }

    suspend fun updateWhitelistEntry(
        entryId: String,
        role: AdminRole? = null,
        active: Boolean? = null,
        displayName: String? = null,
        notes: String? = null
    ): Result<AdminWhitelistEntry> {
        val api = apiLazy.getOrElse { return Result.failure(it) }
        return try {
            val bearer = requireBearer()
            val res = api.updateWhitelistEntry(
                bearerToken = bearer,
                entryId = entryId,
                body = AdminUpdateWhitelistRequestDto(
                    role = role?.wireValue,
                    active = active,
                    displayName = displayName?.trim(),
                    notes = notes?.trim()
                )
            )
            val dto = res.entry ?: return Result.failure(IllegalStateException("Missing updated whitelist entry."))
            Result.success(
                AdminWhitelistEntry(
                    entryId = dto.entryId,
                    email = dto.email,
                    uid = dto.uid,
                    displayName = dto.displayName,
                    role = dto.role,
                    active = dto.active,
                    notes = dto.notes,
                    addedByUid = dto.addedByUid,
                    createdAtEpochMs = dto.createdAtEpochMs,
                    updatedAtEpochMs = dto.updatedAtEpochMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapBackendError(e, "Unable to update whitelist entry.")))
        }
    }

    suspend fun deleteWhitelistEntry(entryId: String): Result<Unit> {
        val api = apiLazy.getOrElse { return Result.failure(it) }
        return try {
            val bearer = requireBearer()
            api.deleteWhitelistEntry(bearer, entryId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapBackendError(e, "Unable to remove whitelist entry.")))
        }
    }

    // --- Blocked Users Oversight & Safe Chat Metadata Summary ---

    suspend fun fetchBlockedUsersSnapshot(
        search: String = "",
        status: String = "all",
        page: Int = 1,
        pageSize: Int = 50
    ): Result<AdminBlockedUsersSnapshot> {
        val api = apiLazy.getOrElse { return Result.failure(it) }
        return try {
            val bearer = requireBearer()
            val dto = api.getBlockedUsers(
                bearerToken = bearer,
                search = search.trim(),
                status = status.trim().lowercase(Locale.US).ifBlank { "all" },
                page = page.coerceAtLeast(1),
                pageSize = pageSize.coerceIn(1, 100)
            )
            Result.success(
                AdminBlockedUsersSnapshot(
                    activeBlocks = dto.activeBlocks.map { b ->
                        AdminBlockedUserEntry(
                            id = b.id,
                            blockerUid = b.blockerUid,
                            blockerUsername = b.blockerUsername,
                            blockerDisplayName = b.blockerDisplayName,
                            blockedUid = b.blockedUid,
                            blockedUsername = b.blockedUsername,
                            blockedDisplayName = b.blockedDisplayName,
                            reason = b.reason,
                            blockedAtEpochMs = b.blockedAtEpochMs,
                            updatedAtEpochMs = b.updatedAtEpochMs,
                            status = b.status
                        )
                    },
                    historyEvents = dto.historyEvents.map { h ->
                        AdminBlockHistoryEntry(
                            id = h.id,
                            blockerUid = h.blockerUid,
                            blockerUsername = h.blockerUsername,
                            blockerDisplayName = h.blockerDisplayName,
                            targetUid = h.targetUid,
                            targetUsername = h.targetUsername,
                            targetDisplayName = h.targetDisplayName,
                            action = h.action,
                            reason = h.reason,
                            createdAtEpochMs = h.createdAtEpochMs
                        )
                    },
                    userBlockStats = dto.userBlockStats.map { s ->
                        AdminUserBlockStat(
                            uid = s.uid,
                            username = s.username,
                            displayName = s.displayName,
                            activeBlocksCount = s.activeBlocksCount,
                            activeTimesBlocked = s.activeTimesBlocked,
                            totalBlockedByUser = s.totalBlockedByUser,
                            totalTimesBlocked = s.totalTimesBlocked,
                            totalUnblocksIssued = s.totalUnblocksIssued
                        )
                    },
                    pagination = AdminBlockedUsersPagination(
                        page = dto.pagination.page,
                        pageSize = dto.pagination.pageSize,
                        totalActiveBlocks = dto.pagination.totalActiveBlocks,
                        totalHistoryEvents = dto.pagination.totalHistoryEvents,
                        totalStats = dto.pagination.totalStats,
                        hasMoreActive = dto.pagination.hasMoreActive,
                        hasMoreHistory = dto.pagination.hasMoreHistory,
                        hasMoreStats = dto.pagination.hasMoreStats,
                        scannedUsers = dto.pagination.scannedUsers,
                        truncated = dto.pagination.truncated
                    ),
                    summary = AdminBlockedUsersSummary(
                        totalActiveBlocks = dto.summary.totalActiveBlocks,
                        totalHistoryEvents = dto.summary.totalHistoryEvents,
                        totalUnblockedEvents = dto.summary.totalUnblockedEvents,
                        uniqueBlockers = dto.summary.uniqueBlockers,
                        uniqueBlockedUsers = dto.summary.uniqueBlockedUsers
                    ),
                    generatedAtEpochMs = dto.generatedAtEpochMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(mapBackendError(e, "Unable to load blocked users data.")))
        }
    }

    suspend fun reviewBlockActivity(
        blockerUid: String,
        targetUid: String,
        reviewNotes: String,
        flagForSecurity: Boolean
    ): Result<Unit> = runCatching {
        val cleanNotes = reviewNotes.trim()
        require(cleanNotes.length >= 3) { "Please enter brief review notes (at least 3 characters)." }
        val api = apiLazy.getOrThrow()
        val bearer = requireBearer()
        api.reviewBlockActivity(
            bearerToken = bearer,
            body = AdminReviewBlockRequestDto(
                blockerUid = blockerUid,
                targetUid = targetUid,
                reviewNotes = cleanNotes,
                flagForSecurity = flagForSecurity
            )
        )
        Unit
    }.recoverCatching { err ->
        if (err is CancellationException) throw err
        throw Exception(mapBackendError(err, "Unable to record blocking activity review."))
    }

    suspend fun fetchChatSummary(chatRoom: ChatRoom): Result<AdminChatSummary> {
        val api = apiLazy.getOrElse {
            return Result.success(fallbackChatSummary(chatRoom))
        }
        return try {
            val bearer = requireBearer()
            val dto = api.getChatSummary(bearerToken = bearer, chatId = chatRoom.id)
            Result.success(
                AdminChatSummary(
                    chatId = dto.chatId.ifBlank { chatRoom.id },
                    type = dto.type.ifBlank { chatRoom.type },
                    title = dto.title.ifBlank { if (chatRoom.isGroup) chatRoom.title.ifBlank { "Untitled Group" } else "Direct Conversation" },
                    participantCount = dto.participantCount,
                    participants = dto.participants.map { AdminChatParticipantMeta(it.uid, it.displayName) },
                    messageCount = dto.messageCount,
                    createdAtEpochMs = dto.createdAtEpochMs,
                    lastActivityEpochMs = dto.lastActivityEpochMs,
                    encryptionStatus = dto.encryptionStatus.ifBlank { "end_to_end_encrypted" },
                    contentNotice = dto.contentNotice.ifBlank { E2EE_ADMIN_CONTENT_NOTICE }
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            if (e.code() == 401 || e.code() == 403) {
                Result.failure(Exception(mapBackendError(e, "Admin authorization required.")))
            } else {
                Result.success(fallbackChatSummary(chatRoom))
            }
        } catch (_: Exception) {
            // Fall back to safe in-memory metadata only (never exposes message content or ciphertext)
            Result.success(fallbackChatSummary(chatRoom))
        }
    }

    private fun fallbackChatSummary(chatRoom: ChatRoom): AdminChatSummary = AdminChatSummary(
        chatId = chatRoom.id,
        type = if (chatRoom.isGroup) "group" else "direct",
        title = if (chatRoom.isGroup) chatRoom.title.ifBlank { "Untitled Group" } else "Direct Conversation",
        participantCount = chatRoom.memberUids.size,
        participants = chatRoom.memberUids.map { uid ->
            AdminChatParticipantMeta(
                uid = uid,
                displayName = chatRoom.memberNames[uid]?.takeIf { it.isNotBlank() } ?: uid.take(12)
            )
        },
        messageCount = null,
        createdAtEpochMs = chatRoom.createdAt?.toDate()?.time ?: 0L,
        lastActivityEpochMs = chatRoom.lastActivityEpochMs(),
        encryptionStatus = "end_to_end_encrypted",
        contentNotice = E2EE_ADMIN_CONTENT_NOTICE
    )

    suspend fun fetchAdminChatsPage(
        search: String = "",
        typeFilter: String = "all",
        limit: Int = 40,
        cursor: String? = null
    ): Result<AdminChatsPage> {
        val service = apiLazy.getOrElse { return Result.failure(it) }
        return try {
            val bearer = requireBearer()
            val dto = service.listSuperAdminChats(
                bearerToken = bearer,
                search = search.trim(),
                type = typeFilter.trim(),
                limit = limit,
                cursor = cursor?.takeIf { it.isNotBlank() }
            )
            Result.success(
                AdminChatsPage(
                    chats = dto.chats.map { c ->
                        AdminChatListItem(
                            chatId = c.chatId,
                            type = c.type,
                            title = c.title,
                            participantCount = c.participantCount,
                            participants = c.participants.map {
                                AdminChatParticipantMeta(uid = it.uid, username = it.username, displayName = it.displayName)
                            },
                            messageCount = c.messageCount,
                            lastMessageType = c.lastMessageType,
                            lastActivityEpochMs = c.lastActivityEpochMs,
                            createdAtEpochMs = c.createdAtEpochMs,
                            encryptionStatus = c.encryptionStatus.ifBlank { "end_to_end_encrypted" }
                        )
                    },
                    totalMatched = dto.totalMatched,
                    scannedCount = dto.scannedCount,
                    hasMore = dto.hasMore,
                    nextCursor = dto.nextCursor
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapBackendError(e, "Unable to search conversation metadata.")))
        }
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun fetchSuperAdminChatMessages(
        chatId: String,
        reason: String,
        cursor: String? = null,
        limit: Int = 30
    ): Result<AdminChatMessagesPage> = Result.failure(
        UnsupportedOperationException(E2EE_ADMIN_CONTENT_NOTICE)
    )

    @Suppress("UNUSED_PARAMETER")
    suspend fun fetchSuperAdminMessageMedia(
        chatId: String,
        messageId: String,
        reason: String
    ): Result<AdminInspectedMedia> = Result.failure(
        UnsupportedOperationException("Private media attachments are end-to-end encrypted and cannot be decrypted by administrators.")
    )

    @Suppress("UNUSED_PARAMETER")
    suspend fun migrateLegacyChat(
        chatId: String,
        dryRun: Boolean,
        reason: String = ""
    ): Result<AdminMigrationReport> = Result.failure(
        UnsupportedOperationException("Administrators cannot migrate private user conversations to server-managed encryption.")
    )

    suspend fun logAdminSignOut(actor: AdminAccountRecord) {
        runCatching {
            auditService.recordAdminSignOut(actor)
        }
    }

    private suspend fun recordActivityLog(
        actor: AdminAccountRecord,
        action: String,
        targetType: String,
        targetId: String,
        details: String
    ) {
        val targetCollection = when (targetType.trim().lowercase(Locale.US)) {
            "settings" -> "admin_settings"
            "notification" -> "admin_notifications"
            "admin_role", "session" -> "admins"
            "report" -> "reports"
            "group" -> "chats"
            "user" -> "user_moderation"
            else -> targetType
        }
        auditService.recordAction(
            actionType = action,
            targetDocumentId = targetId,
            targetCollection = targetCollection,
            actor = actor,
            details = details
        ).getOrThrow()
    }

    private suspend fun recordSecurityEvent(
        actorUid: String,
        eventType: String,
        severity: String,
        targetUid: String,
        description: String
    ) {
        val eventId = "sec_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        db.collection("security_events").document(eventId).set(
            mapOf(
                "eventType" to eventType.take(64),
                "severity" to severity,
                "actorUid" to actorUid.take(128),
                "targetUid" to targetUid.take(128),
                "description" to description.take(500),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    private fun mapBackendError(error: Throwable, fallback: String): String {
        if (error is HttpException) {
            val code = error.code()
            val bodyStr = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
            if (!bodyStr.isNullOrBlank()) {
                val parsed = runCatching { errorAdapter.fromJson(bodyStr) }.getOrNull()
                val msg = parsed?.error?.takeIf { it.isNotBlank() }
                    ?: parsed?.message?.takeIf { it.isNotBlank() }
                if (!msg.isNullOrBlank()) return msg
            }
            return when (code) {
                502, 503, 504 ->
                    "Admin backend server is waking up or temporarily unavailable. Please try again in a few seconds."
                else -> "Server returned HTTP $code."
            }
        }
        if (error is java.net.SocketTimeoutException) {
            return "Admin backend server is taking longer than usual to wake up. Please try again shortly."
        }
        if (error is IOException) {
            return "Cannot reach Admin backend server. Check internet connection or AUTH_BACKEND_BASE_URL."
        }
        return error.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
    }

    private fun mapFirestoreError(error: Throwable, fallback: String): String {
        val fsErr = unwrapFirestore(error)
        return when (fsErr?.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "$fallback Permission denied — verify active admin claims and Firestore rules."
            FirebaseFirestoreException.Code.UNAVAILABLE ->
                "$fallback Firestore is temporarily unreachable."
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                "$fallback Please sign in again to refresh your admin session."
            else -> error.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
        }
    }

    private fun unwrapFirestore(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
