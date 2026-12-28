package com.example.data.auth

import com.squareup.moshi.Json
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class AdminBootstrapStatusDto(
    @field:Json(name = "hasSuperAdmin") val hasSuperAdmin: Boolean = false,
    @field:Json(name = "envConfigured") val envConfigured: Boolean = false,
    @field:Json(name = "canClaimFirstRun") val canClaimFirstRun: Boolean = false
)

data class AdminLoginRequestDto(
    @field:Json(name = "username") val username: String,
    @field:Json(name = "password") val password: String
)

data class AdminAuthResponseDto(
    @field:Json(name = "customToken") val customToken: String? = null,
    @field:Json(name = "uid") val uid: String = "",
    @field:Json(name = "username") val username: String = "",
    @field:Json(name = "displayName") val displayName: String = "",
    @field:Json(name = "role") val role: String = "admin",
    @field:Json(name = "message") val message: String = ""
)

data class DailyMessagePointDto(
    @field:Json(name = "dateLabel") val dateLabel: String = "",
    @field:Json(name = "count") val count: Long = 0L
)

data class AdminOverviewResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "totalAuthUsers") val totalAuthUsers: Int = 0,
    @field:Json(name = "disabledUsersCount") val disabledUsersCount: Int = 0,
    @field:Json(name = "totalMessages") val totalMessages: Long = 0L,
    @field:Json(name = "messagesIndexReady") val messagesIndexReady: Boolean = true,
    @field:Json(name = "indexError") val indexError: String = "",
    @field:Json(name = "dailyMessages") val dailyMessages: List<DailyMessagePointDto> = emptyList(),
    @field:Json(name = "generatedAtEpochMs") val generatedAtEpochMs: Long = 0L
)

data class AdminUserStatusRequestDto(
    @field:Json(name = "status") val status: String,
    @field:Json(name = "reason") val reason: String = ""
)

data class AdminUserStatusResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "userId") val userId: String = "",
    @field:Json(name = "status") val status: String = "active",
    @field:Json(name = "reason") val reason: String = ""
)

data class AdminDeleteGroupResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "chatId") val chatId: String = "",
    @field:Json(name = "deleted") val deleted: Boolean = false
)

data class AdminBroadcastRequestDto(
    @field:Json(name = "announcementId") val announcementId: String? = null,
    @field:Json(name = "title") val title: String,
    @field:Json(name = "body") val body: String,
    @field:Json(name = "targetAudience") val targetAudience: String,
    @field:Json(name = "targetGroupId") val targetGroupId: String = "",
    @field:Json(name = "targetUserIds") val targetUserIds: List<String> = emptyList(),
    @field:Json(name = "scheduledAtEpochMs") val scheduledAtEpochMs: Long = 0L
)

data class AdminBroadcastResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "announcementId") val announcementId: String = "",
    @field:Json(name = "status") val status: String = "sent",
    @field:Json(name = "deliveryPending") val deliveryPending: Boolean = false,
    @field:Json(name = "deliveryNote") val deliveryNote: String = "",
    @field:Json(name = "sentCount") val sentCount: Int = 0,
    @field:Json(name = "failedCount") val failedCount: Int = 0,
    @field:Json(name = "recipientCount") val recipientCount: Int = 0
)

data class AdminAccountDto(
    @field:Json(name = "uid") val uid: String = "",
    @field:Json(name = "username") val username: String = "",
    @field:Json(name = "displayName") val displayName: String = "",
    @field:Json(name = "email") val email: String = "",
    @field:Json(name = "role") val role: String = "moderator",
    @field:Json(name = "status") val status: String = "active",
    @field:Json(name = "lastLoginAtEpochMs") val lastLoginAtEpochMs: Long = 0L,
    @field:Json(name = "createdAtEpochMs") val createdAtEpochMs: Long = 0L
)

data class AdminRolesListResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "admins") val admins: List<AdminAccountDto> = emptyList()
)

data class AdminCreateRoleRequestDto(
    @field:Json(name = "username") val username: String,
    @field:Json(name = "displayName") val displayName: String,
    @field:Json(name = "role") val role: String,
    @field:Json(name = "password") val password: String
)

data class AdminUpdateRoleRequestDto(
    @field:Json(name = "role") val role: String? = null,
    @field:Json(name = "status") val status: String? = null
)

data class AdminSingleRoleResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "admin") val admin: AdminAccountDto? = null
)

data class AdminRevokeRoleResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "revokedUid") val revokedUid: String = ""
)

data class AdminWhitelistEntryDto(
    @field:Json(name = "entryId") val entryId: String = "",
    @field:Json(name = "email") val email: String = "",
    @field:Json(name = "uid") val uid: String = "",
    @field:Json(name = "displayName") val displayName: String = "",
    @field:Json(name = "role") val role: String = "moderator",
    @field:Json(name = "active") val active: Boolean = true,
    @field:Json(name = "notes") val notes: String = "",
    @field:Json(name = "addedByUid") val addedByUid: String = "",
    @field:Json(name = "createdAtEpochMs") val createdAtEpochMs: Long = 0L,
    @field:Json(name = "updatedAtEpochMs") val updatedAtEpochMs: Long = 0L
)

data class AdminWhitelistListResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "entries") val entries: List<AdminWhitelistEntryDto> = emptyList()
)

data class AdminWhitelistSingleResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "entry") val entry: AdminWhitelistEntryDto? = null
)

data class AdminCreateWhitelistRequestDto(
    @field:Json(name = "email") val email: String = "",
    @field:Json(name = "uid") val uid: String = "",
    @field:Json(name = "displayName") val displayName: String = "",
    @field:Json(name = "role") val role: String = "moderator",
    @field:Json(name = "active") val active: Boolean = true,
    @field:Json(name = "notes") val notes: String = ""
)

data class AdminUpdateWhitelistRequestDto(
    @field:Json(name = "role") val role: String? = null,
    @field:Json(name = "active") val active: Boolean? = null,
    @field:Json(name = "displayName") val displayName: String? = null,
    @field:Json(name = "notes") val notes: String? = null
)

data class AdminDeleteWhitelistResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "deletedEntryId") val deletedEntryId: String = ""
)

data class AdminBlockedUserEntryDto(
    @field:Json(name = "id") val id: String = "",
    @field:Json(name = "blockerUid") val blockerUid: String = "",
    @field:Json(name = "blockerUsername") val blockerUsername: String = "",
    @field:Json(name = "blockerDisplayName") val blockerDisplayName: String = "",
    @field:Json(name = "blockedUid") val blockedUid: String = "",
    @field:Json(name = "blockedUsername") val blockedUsername: String = "",
    @field:Json(name = "blockedDisplayName") val blockedDisplayName: String = "",
    @field:Json(name = "reason") val reason: String = "",
    @field:Json(name = "blockedAtEpochMs") val blockedAtEpochMs: Long = 0L,
    @field:Json(name = "updatedAtEpochMs") val updatedAtEpochMs: Long = 0L,
    @field:Json(name = "status") val status: String = "active"
)

data class AdminBlockHistoryEntryDto(
    @field:Json(name = "id") val id: String = "",
    @field:Json(name = "blockerUid") val blockerUid: String = "",
    @field:Json(name = "blockerUsername") val blockerUsername: String = "",
    @field:Json(name = "blockerDisplayName") val blockerDisplayName: String = "",
    @field:Json(name = "targetUid") val targetUid: String = "",
    @field:Json(name = "targetUsername") val targetUsername: String = "",
    @field:Json(name = "targetDisplayName") val targetDisplayName: String = "",
    @field:Json(name = "action") val action: String = "blocked",
    @field:Json(name = "reason") val reason: String = "",
    @field:Json(name = "createdAtEpochMs") val createdAtEpochMs: Long = 0L
)

data class AdminUserBlockStatDto(
    @field:Json(name = "uid") val uid: String = "",
    @field:Json(name = "username") val username: String = "",
    @field:Json(name = "displayName") val displayName: String = "",
    @field:Json(name = "activeBlocksCount") val activeBlocksCount: Int = 0,
    @field:Json(name = "activeTimesBlocked") val activeTimesBlocked: Int = 0,
    @field:Json(name = "totalBlockedByUser") val totalBlockedByUser: Int = 0,
    @field:Json(name = "totalTimesBlocked") val totalTimesBlocked: Int = 0,
    @field:Json(name = "totalUnblocksIssued") val totalUnblocksIssued: Int = 0
)

data class AdminBlockedUsersSummaryDto(
    @field:Json(name = "totalActiveBlocks") val totalActiveBlocks: Int = 0,
    @field:Json(name = "totalHistoryEvents") val totalHistoryEvents: Int = 0,
    @field:Json(name = "totalUnblockedEvents") val totalUnblockedEvents: Int = 0,
    @field:Json(name = "uniqueBlockers") val uniqueBlockers: Int = 0,
    @field:Json(name = "uniqueBlockedUsers") val uniqueBlockedUsers: Int = 0
)

data class AdminBlockedUsersPaginationDto(
    @field:Json(name = "page") val page: Int = 1,
    @field:Json(name = "pageSize") val pageSize: Int = 50,
    @field:Json(name = "totalActiveBlocks") val totalActiveBlocks: Int = 0,
    @field:Json(name = "totalHistoryEvents") val totalHistoryEvents: Int = 0,
    @field:Json(name = "totalStats") val totalStats: Int = 0,
    @field:Json(name = "hasMoreActive") val hasMoreActive: Boolean = false,
    @field:Json(name = "hasMoreHistory") val hasMoreHistory: Boolean = false,
    @field:Json(name = "hasMoreStats") val hasMoreStats: Boolean = false,
    @field:Json(name = "scannedUsers") val scannedUsers: Int = 0,
    @field:Json(name = "truncated") val truncated: Boolean = false
)

data class AdminBlockedUsersResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "activeBlocks") val activeBlocks: List<AdminBlockedUserEntryDto> = emptyList(),
    @field:Json(name = "historyEvents") val historyEvents: List<AdminBlockHistoryEntryDto> = emptyList(),
    @field:Json(name = "userBlockStats") val userBlockStats: List<AdminUserBlockStatDto> = emptyList(),
    @field:Json(name = "pagination") val pagination: AdminBlockedUsersPaginationDto = AdminBlockedUsersPaginationDto(),
    @field:Json(name = "summary") val summary: AdminBlockedUsersSummaryDto = AdminBlockedUsersSummaryDto(),
    @field:Json(name = "generatedAtEpochMs") val generatedAtEpochMs: Long = 0L
)

data class AdminReviewBlockRequestDto(
    @field:Json(name = "blockerUid") val blockerUid: String,
    @field:Json(name = "targetUid") val targetUid: String,
    @field:Json(name = "reviewNotes") val reviewNotes: String,
    @field:Json(name = "flagForSecurity") val flagForSecurity: Boolean = false
)

data class AdminReviewBlockResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "reviewed") val reviewed: Boolean = false,
    @field:Json(name = "auditTargetId") val auditTargetId: String = "",
    @field:Json(name = "modifiedUserBlocks") val modifiedUserBlocks: Boolean = false,
    @field:Json(name = "flaggedForSecurity") val flaggedForSecurity: Boolean = false
)

data class AdminChatParticipantDto(
    @field:Json(name = "uid") val uid: String = "",
    @field:Json(name = "username") val username: String = "",
    @field:Json(name = "displayName") val displayName: String = ""
)

data class AdminChatSummaryResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "chatId") val chatId: String = "",
    @field:Json(name = "type") val type: String = "direct",
    @field:Json(name = "title") val title: String = "",
    @field:Json(name = "participantCount") val participantCount: Int = 0,
    @field:Json(name = "participants") val participants: List<AdminChatParticipantDto> = emptyList(),
    @field:Json(name = "messageCount") val messageCount: Long = 0L,
    @field:Json(name = "createdAtEpochMs") val createdAtEpochMs: Long = 0L,
    @field:Json(name = "lastActivityEpochMs") val lastActivityEpochMs: Long = 0L,
    @field:Json(name = "encryptionStatus") val encryptionStatus: String = "end_to_end_encrypted",
    @field:Json(name = "contentNotice") val contentNotice: String = ""
)

data class AdminChatListItemDto(
    @field:Json(name = "chatId") val chatId: String = "",
    @field:Json(name = "type") val type: String = "direct",
    @field:Json(name = "title") val title: String = "",
    @field:Json(name = "participantCount") val participantCount: Int = 0,
    @field:Json(name = "participants") val participants: List<AdminChatParticipantDto> = emptyList(),
    @field:Json(name = "messageCount") val messageCount: Long = 0L,
    @field:Json(name = "lastMessageType") val lastMessageType: String = "text",
    @field:Json(name = "lastActivityEpochMs") val lastActivityEpochMs: Long = 0L,
    @field:Json(name = "createdAtEpochMs") val createdAtEpochMs: Long = 0L,
    @field:Json(name = "encryptionStatus") val encryptionStatus: String = "end_to_end_encrypted"
)

data class AdminChatsListResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "chats") val chats: List<AdminChatListItemDto> = emptyList(),
    @field:Json(name = "totalMatched") val totalMatched: Int = 0,
    @field:Json(name = "scannedCount") val scannedCount: Int = 0,
    @field:Json(name = "hasMore") val hasMore: Boolean = false,
    @field:Json(name = "nextCursor") val nextCursor: String? = null,
    @field:Json(name = "encryptionStatus") val encryptionStatus: String = "end_to_end_encrypted",
    @field:Json(name = "contentNotice") val contentNotice: String = ""
)

data class AdminInspectedMessageDto(
    @field:Json(name = "messageId") val messageId: String = "",
    @field:Json(name = "senderId") val senderId: String = "",
    @field:Json(name = "senderName") val senderName: String = "",
    @field:Json(name = "senderUsername") val senderUsername: String = "",
    @field:Json(name = "type") val type: String = "text",
    @field:Json(name = "text") val text: String = "",
    @field:Json(name = "replyToSenderName") val replyToSenderName: String = "",
    @field:Json(name = "replyToPreview") val replyToPreview: String = "",
    @field:Json(name = "createdAtEpochMs") val createdAtEpochMs: Long = 0L,
    @field:Json(name = "deleted") val deleted: Boolean = false,
    @field:Json(name = "encryptionMode") val encryptionMode: String = "server_managed_v1",
    @field:Json(name = "decryptionStatus") val decryptionStatus: String = "decrypted",
    @field:Json(name = "migratedFromLegacy") val migratedFromLegacy: Boolean = false,
    @field:Json(name = "hasMedia") val hasMedia: Boolean = false,
    @field:Json(name = "mediaUrl") val mediaUrl: String = "",
    @field:Json(name = "mediaFileName") val mediaFileName: String = "",
    @field:Json(name = "mediaMimeType") val mediaMimeType: String = "",
    @field:Json(name = "mediaSizeBytes") val mediaSizeBytes: Long = 0L,
    @field:Json(name = "durationMs") val durationMs: Long = 0L
)

data class AdminChatMessagesResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "chatId") val chatId: String = "",
    @field:Json(name = "type") val type: String = "direct",
    @field:Json(name = "title") val title: String = "",
    @field:Json(name = "participants") val participants: List<AdminChatParticipantDto> = emptyList(),
    @field:Json(name = "totalMessageCount") val totalMessageCount: Long = 0L,
    @field:Json(name = "returnedCount") val returnedCount: Int = 0,
    @field:Json(name = "hasMore") val hasMore: Boolean = false,
    @field:Json(name = "nextCursor") val nextCursor: String? = null,
    @field:Json(name = "encryptionPolicy") val encryptionPolicy: String = "server_managed_encryption",
    @field:Json(name = "messages") val messages: List<AdminInspectedMessageDto> = emptyList()
)

data class AdminInspectedMediaResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "chatId") val chatId: String = "",
    @field:Json(name = "messageId") val messageId: String = "",
    @field:Json(name = "type") val type: String = "media",
    @field:Json(name = "mediaData") val mediaData: String = "",
    @field:Json(name = "mediaUrl") val mediaUrl: String = "",
    @field:Json(name = "mediaFileName") val mediaFileName: String = "",
    @field:Json(name = "mediaMimeType") val mediaMimeType: String = "",
    @field:Json(name = "durationMs") val durationMs: Long = 0L
)

data class AdminMigrateChatRequestDto(
    @field:Json(name = "dryRun") val dryRun: Boolean = true,
    @field:Json(name = "reason") val reason: String = ""
)

data class AdminMigrateChatResponseDto(
    @field:Json(name = "ok") val ok: Boolean = false,
    @field:Json(name = "chatId") val chatId: String = "",
    @field:Json(name = "dryRun") val dryRun: Boolean = true,
    @field:Json(name = "allParticipantsConsented") val allParticipantsConsented: Boolean = false,
    @field:Json(name = "consentSummary") val consentSummary: Map<String, String> = emptyMap(),
    @field:Json(name = "keyBackupOwnersFound") val keyBackupOwnersFound: Int = 0,
    @field:Json(name = "totalScanned") val totalScanned: Int = 0,
    @field:Json(name = "alreadyServerManagedCount") val alreadyServerManagedCount: Int = 0,
    @field:Json(name = "plaintextCount") val plaintextCount: Int = 0,
    @field:Json(name = "recoverableCount") val recoverableCount: Int = 0,
    @field:Json(name = "migratedCount") val migratedCount: Int = 0,
    @field:Json(name = "unrecoverableCount") val unrecoverableCount: Int = 0
)

interface AdminAuthApi {
    @GET("admin/bootstrap-status")
    suspend fun getBootstrapStatus(): AdminBootstrapStatusDto

    @POST("admin/login")
    suspend fun login(@Body body: AdminLoginRequestDto): AdminAuthResponseDto

    @GET("admin/overview")
    suspend fun getOverview(@Header("Authorization") bearerToken: String): AdminOverviewResponseDto

    @POST("admin/users/{uid}/status")
    suspend fun updateUserStatus(
        @Header("Authorization") bearerToken: String,
        @Path("uid") uid: String,
        @Body body: AdminUserStatusRequestDto
    ): AdminUserStatusResponseDto

    @DELETE("admin/groups/{chatId}")
    suspend fun deleteGroup(
        @Header("Authorization") bearerToken: String,
        @Path("chatId") chatId: String,
        @Query("reason") reason: String = "Removed by moderation"
    ): AdminDeleteGroupResponseDto

    @POST("admin/notifications/broadcast")
    suspend fun broadcastNotification(
        @Header("Authorization") bearerToken: String,
        @Body body: AdminBroadcastRequestDto
    ): AdminBroadcastResponseDto

    @GET("admin/roles")
    suspend fun listAdminRoles(@Header("Authorization") bearerToken: String): AdminRolesListResponseDto

    @POST("admin/roles")
    suspend fun createAdminRole(
        @Header("Authorization") bearerToken: String,
        @Body body: AdminCreateRoleRequestDto
    ): AdminSingleRoleResponseDto

    @PATCH("admin/roles/{uid}")
    suspend fun updateAdminRole(
        @Header("Authorization") bearerToken: String,
        @Path("uid") uid: String,
        @Body body: AdminUpdateRoleRequestDto
    ): AdminSingleRoleResponseDto

    @DELETE("admin/roles/{uid}")
    suspend fun revokeAdminRole(
        @Header("Authorization") bearerToken: String,
        @Path("uid") uid: String
    ): AdminRevokeRoleResponseDto

    @GET("admin/whitelist")
    suspend fun listAdminWhitelist(@Header("Authorization") bearerToken: String): AdminWhitelistListResponseDto

    @POST("admin/whitelist")
    suspend fun createWhitelistEntry(
        @Header("Authorization") bearerToken: String,
        @Body body: AdminCreateWhitelistRequestDto
    ): AdminWhitelistSingleResponseDto

    @PATCH("admin/whitelist/{entryId}")
    suspend fun updateWhitelistEntry(
        @Header("Authorization") bearerToken: String,
        @Path("entryId") entryId: String,
        @Body body: AdminUpdateWhitelistRequestDto
    ): AdminWhitelistSingleResponseDto

    @DELETE("admin/whitelist/{entryId}")
    suspend fun deleteWhitelistEntry(
        @Header("Authorization") bearerToken: String,
        @Path("entryId") entryId: String
    ): AdminDeleteWhitelistResponseDto

    @GET("admin/blocked-users")
    suspend fun getBlockedUsers(
        @Header("Authorization") bearerToken: String,
        @Query("search") search: String = "",
        @Query("status") status: String = "all",
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 50
    ): AdminBlockedUsersResponseDto

    @POST("admin/blocked-users/review")
    suspend fun reviewBlockActivity(
        @Header("Authorization") bearerToken: String,
        @Body body: AdminReviewBlockRequestDto
    ): AdminReviewBlockResponseDto

    @GET("admin/chats/{chatId}/summary")
    suspend fun getChatSummary(
        @Header("Authorization") bearerToken: String,
        @Path("chatId") chatId: String
    ): AdminChatSummaryResponseDto

    @GET("admin/chats")
    suspend fun listSuperAdminChats(
        @Header("Authorization") bearerToken: String,
        @Query("search") search: String = "",
        @Query("type") type: String = "all",
        @Query("limit") limit: Int = 40,
        @Query("cursor") cursor: String? = null
    ): AdminChatsListResponseDto

    @GET("admin/chats/{chatId}/messages")
    suspend fun getSuperAdminChatMessages(
        @Header("Authorization") bearerToken: String,
        @Path("chatId") chatId: String,
        @Query("reason") reason: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 30
    ): AdminChatMessagesResponseDto

    @GET("admin/chats/{chatId}/messages/{messageId}/media")
    suspend fun getSuperAdminMessageMedia(
        @Header("Authorization") bearerToken: String,
        @Path("chatId") chatId: String,
        @Path("messageId") messageId: String,
        @Query("reason") reason: String
    ): AdminInspectedMediaResponseDto

    @POST("admin/chats/{chatId}/migrate")
    suspend fun migrateLegacyChat(
        @Header("Authorization") bearerToken: String,
        @Path("chatId") chatId: String,
        @Body body: AdminMigrateChatRequestDto
    ): AdminMigrateChatResponseDto
}
