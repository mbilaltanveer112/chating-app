package com.example.data.service

import android.content.Context
import com.example.R
import com.example.data.model.AdminAccountRecord
import com.example.data.model.AdminActivityLog
import com.example.data.model.AdminRole
import com.example.data.model.ReportStatus
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

enum class AdminActionType(val wireValue: String) {
    USER_SUSPENDED("USER_SUSPENDED"),
    USER_FLAGGED("USER_FLAGGED"),
    USER_REACTIVATED("USER_REACTIVATED"),
    REPORT_UNDER_REVIEW("REPORT_UNDER_REVIEW"),
    REPORT_RESOLVED("REPORT_RESOLVED"),
    REPORT_DISMISSED("REPORT_DISMISSED"),
    REPORT_REJECTED("REPORT_REJECTED"),
    REPORT_UPDATED("REPORT_UPDATED"),
    GROUP_DELETED("GROUP_DELETED"),
    APP_SETTINGS_UPDATED("APP_SETTINGS_UPDATED"),
    NOTIFICATION_CREATED("NOTIFICATION_CREATED"),
    NOTIFICATION_SCHEDULED("NOTIFICATION_SCHEDULED"),
    NOTIFICATION_DRAFT_SAVED("NOTIFICATION_DRAFT_SAVED"),
    ROLE_ASSIGNED("ROLE_ASSIGNED"),
    ROLE_UPDATED("ROLE_UPDATED"),
    ROLE_REVOKED("ROLE_REVOKED"),
    ADMIN_BOOTSTRAP("ADMIN_BOOTSTRAP"),
    ADMIN_LOGOUT("ADMIN_LOGOUT"),
    ADMIN_CLAIMS_GRANTED("ADMIN_CLAIMS_GRANTED"),
    ADMIN_CLAIMS_REVOKED("ADMIN_CLAIMS_REVOKED"),
    BLOCK_ACTIVITY_REVIEWED("BLOCK_ACTIVITY_REVIEWED");

    companion object {
        fun normalize(raw: String): String =
            raw.trim().uppercase(Locale.US).ifBlank { "ADMIN_ACTION" }.take(64)
    }
}

@IgnoreExtraProperties
data class AdminLogEntry(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val actionType: String = "",
    @ServerTimestamp val timestamp: Timestamp? = null,
    val targetDocumentId: String = "",
    val targetCollection: String = "",
    val adminName: String = "",
    val adminRole: String = AdminRole.ADMIN.wireValue,
    val details: String = ""
) {
    fun toActivityLog(): AdminActivityLog = AdminActivityLog(
        id = id,
        adminUid = adminUid,
        adminName = adminName.ifBlank { adminUid },
        adminRole = adminRole,
        action = actionType,
        targetType = targetCollection.ifBlank { "document" },
        targetId = targetDocumentId,
        details = details,
        createdAt = timestamp
    )
}

/**
 * Dedicated immutable audit-logging service recording admin actions (such as user
 * suspension, report resolution, group moderation, settings updates, and role changes)
 * into the `admin_logs` Firestore collection on PulseChat's named database.
 */
class AdminAuditService(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = Firebase.auth
    )

    suspend fun recordAction(
        actionType: AdminActionType,
        targetDocumentId: String,
        targetCollection: String = "",
        actor: AdminAccountRecord? = null,
        details: String = ""
    ): Result<String> = recordAction(
        actionType = actionType.wireValue,
        targetDocumentId = targetDocumentId,
        targetCollection = targetCollection,
        actor = actor,
        details = details
    )

    suspend fun recordAction(
        actionType: String,
        targetDocumentId: String,
        targetCollection: String = "",
        actor: AdminAccountRecord? = null,
        details: String = ""
    ): Result<String> = runCatching {
        val adminUid = auth.currentUser?.uid?.trim()?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Authenticated admin session is required to record audit logs.")
        val cleanTargetId = targetDocumentId.trim()
        require(cleanTargetId.isNotEmpty()) { "Target document ID must not be blank." }

        val cleanAction = AdminActionType.normalize(actionType)
        val cleanActorName = (actor?.displayName?.ifBlank { actor.username } ?: "Admin")
            .trim()
            .ifBlank { "Admin" }
            .take(60)
        val cleanRole = (actor?.roleEnum ?: AdminRole.ADMIN).wireValue
        val logId = generateLogId()
        val serverNow = FieldValue.serverTimestamp()

        val adminLogPayload = buildAdminLogPayload(
            adminUid = adminUid,
            actionType = cleanAction,
            targetDocumentId = cleanTargetId,
            targetCollection = targetCollection,
            adminName = cleanActorName,
            adminRole = cleanRole,
            details = details,
            timestampValue = serverNow
        )

        val activityMirrorPayload = buildActivityLogPayload(
            adminUid = adminUid,
            actionType = cleanAction,
            targetType = targetCollection.ifBlank { "document" },
            targetId = cleanTargetId,
            adminName = cleanActorName,
            adminRole = cleanRole,
            details = details,
            timestampValue = serverNow
        )

        val batch = db.batch()
        batch.set(db.collection(COLLECTION_ADMIN_LOGS).document(logId), adminLogPayload)
        batch.set(db.collection(COLLECTION_ACTIVITY_LOGS).document(logId), activityMirrorPayload)
        batch.commit().await()

        logId
    }.recoverCatching { err ->
        if (err is CancellationException) throw err
        throw err
    }

    suspend fun recordUserModeration(
        targetUserId: String,
        status: String,
        reason: String,
        actor: AdminAccountRecord
    ): Result<String> = recordAction(
        actionType = actionTypeForUserStatus(status),
        targetDocumentId = targetUserId,
        targetCollection = "user_moderation",
        actor = actor,
        details = reason.ifBlank { "Status changed to $status" }
    )

    suspend fun recordReportResolution(
        reportId: String,
        status: ReportStatus,
        details: String,
        actor: AdminAccountRecord
    ): Result<String> = recordAction(
        actionType = actionTypeForReportStatus(status),
        targetDocumentId = reportId,
        targetCollection = "reports",
        actor = actor,
        details = details.ifBlank { "Updated report status to ${status.label}" }
    )

    suspend fun recordGroupDeletion(
        chatId: String,
        groupTitle: String,
        reason: String,
        actor: AdminAccountRecord
    ): Result<String> = recordAction(
        actionType = AdminActionType.GROUP_DELETED,
        targetDocumentId = chatId,
        targetCollection = "chats",
        actor = actor,
        details = "${groupTitle.ifBlank { chatId }} — ${reason.ifBlank { "Removed by moderation" }}"
    )

    suspend fun recordSettingsUpdate(
        settingsDocId: String = "app_config",
        details: String,
        actor: AdminAccountRecord
    ): Result<String> = recordAction(
        actionType = AdminActionType.APP_SETTINGS_UPDATED,
        targetDocumentId = settingsDocId,
        targetCollection = "admin_settings",
        actor = actor,
        details = details
    )

    suspend fun recordNotificationAction(
        announcementId: String,
        scheduled: Boolean,
        details: String,
        actor: AdminAccountRecord
    ): Result<String> = recordAction(
        actionType = if (scheduled) {
            AdminActionType.NOTIFICATION_SCHEDULED
        } else {
            AdminActionType.NOTIFICATION_DRAFT_SAVED
        },
        targetDocumentId = announcementId,
        targetCollection = "admin_notifications",
        actor = actor,
        details = details
    )

    suspend fun recordRoleChange(
        actionType: AdminActionType,
        targetUid: String,
        details: String,
        actor: AdminAccountRecord
    ): Result<String> = recordAction(
        actionType = actionType,
        targetDocumentId = targetUid,
        targetCollection = "admins",
        actor = actor,
        details = details
    )

    suspend fun recordAdminSignOut(actor: AdminAccountRecord): Result<String> =
        recordAction(
            actionType = AdminActionType.ADMIN_LOGOUT,
            targetDocumentId = actor.resolvedUid,
            targetCollection = "admins",
            actor = actor,
            details = "Admin signed out"
        )

    fun observeAdminLogs(
        limit: Long = 250L,
        onLoaded: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): Flow<List<AdminLogEntry>> = flow {
        emitAll(
            db.collection(COLLECTION_ADMIN_LOGS)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(limit.coerceIn(1L, 500L))
                .snapshots()
                .map { snap ->
                    onLoaded?.invoke()
                    snap.toObjects(
                        AdminLogEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    onError?.invoke(error.localizedMessage ?: "Unable to sync admin activity logs.")
                    emit(emptyList())
                }
        )
    }

    companion object {
        const val COLLECTION_ADMIN_LOGS = "admin_logs"
        const val COLLECTION_ACTIVITY_LOGS = "admin_activity_logs"

        fun generateLogId(): String =
            "log_${UUID.randomUUID().toString().replace("-", "").take(18)}"

        fun actionTypeForUserStatus(status: String): AdminActionType =
            when (status.trim().lowercase(Locale.US)) {
                "suspended" -> AdminActionType.USER_SUSPENDED
                "flagged" -> AdminActionType.USER_FLAGGED
                else -> AdminActionType.USER_REACTIVATED
            }

        fun actionTypeForReportStatus(status: ReportStatus): AdminActionType =
            when (status) {
                ReportStatus.UNDER_REVIEW -> AdminActionType.REPORT_UNDER_REVIEW
                ReportStatus.RESOLVED -> AdminActionType.REPORT_RESOLVED
                ReportStatus.DISMISSED -> AdminActionType.REPORT_DISMISSED
                ReportStatus.REJECTED -> AdminActionType.REPORT_REJECTED
                ReportStatus.PENDING -> AdminActionType.REPORT_UPDATED
            }

        fun buildAdminLogPayload(
            adminUid: String,
            actionType: String,
            targetDocumentId: String,
            targetCollection: String = "",
            adminName: String = "",
            adminRole: String = AdminRole.ADMIN.wireValue,
            details: String = "",
            timestampValue: Any = FieldValue.serverTimestamp()
        ): Map<String, Any> {
            val map = linkedMapOf<String, Any>(
                "adminUid" to adminUid.trim().take(128),
                "actionType" to AdminActionType.normalize(actionType),
                "timestamp" to timestampValue,
                "targetDocumentId" to targetDocumentId.trim().take(128)
            )
            val cleanCollection = targetCollection.trim().take(64)
            if (cleanCollection.isNotEmpty()) map["targetCollection"] = cleanCollection
            val cleanAdminName = adminName.trim().take(60)
            if (cleanAdminName.isNotEmpty()) map["adminName"] = cleanAdminName
            val cleanRole = AdminRole.fromWire(adminRole).wireValue
            map["adminRole"] = cleanRole
            val cleanDetails = details.trim().take(500)
            if (cleanDetails.isNotEmpty()) map["details"] = cleanDetails
            return map
        }

        fun buildActivityLogPayload(
            adminUid: String,
            actionType: String,
            targetType: String,
            targetId: String,
            adminName: String,
            adminRole: String,
            details: String,
            timestampValue: Any = FieldValue.serverTimestamp()
        ): Map<String, Any> = mapOf(
            "adminUid" to adminUid.trim().take(128),
            "adminName" to adminName.trim().ifBlank { "Admin" }.take(60),
            "adminRole" to AdminRole.fromWire(adminRole).wireValue,
            "action" to AdminActionType.normalize(actionType),
            "targetType" to targetType.trim().ifBlank { "document" }.take(40),
            "targetId" to targetId.trim().take(128),
            "details" to details.trim().take(500),
            "createdAt" to timestampValue
        )
    }
}
