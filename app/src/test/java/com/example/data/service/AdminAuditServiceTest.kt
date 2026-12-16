package com.example.data.service

import com.example.data.model.AdminRole
import com.example.data.model.ReportStatus
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class AdminAuditServiceTest {

    @Test
    fun buildAdminLogPayload_includesRequiredAuditFields() {
        val fakeTimestamp = Timestamp(Date(1_760_000_000_000L))
        val payload = AdminAuditService.buildAdminLogPayload(
            adminUid = "admin_uid_123",
            actionType = AdminActionType.USER_SUSPENDED.wireValue,
            targetDocumentId = "user_uid_456",
            targetCollection = "user_moderation",
            adminName = "Super Moderator",
            adminRole = AdminRole.MODERATOR.wireValue,
            details = "Suspended for spam",
            timestampValue = fakeTimestamp
        )

        assertEquals("admin_uid_123", payload["adminUid"])
        assertEquals("USER_SUSPENDED", payload["actionType"])
        assertEquals(fakeTimestamp, payload["timestamp"])
        assertEquals("user_uid_456", payload["targetDocumentId"])
        assertEquals("user_moderation", payload["targetCollection"])
        assertEquals("Super Moderator", payload["adminName"])
        assertEquals("moderator", payload["adminRole"])
        assertEquals("Suspended for spam", payload["details"])
    }

    @Test
    fun actionTypeMappers_mapModerationAndReportResolutionsAccurately() {
        assertEquals(AdminActionType.USER_SUSPENDED, AdminAuditService.actionTypeForUserStatus("suspended"))
        assertEquals(AdminActionType.USER_FLAGGED, AdminAuditService.actionTypeForUserStatus("FLAGGED"))
        assertEquals(AdminActionType.USER_REACTIVATED, AdminAuditService.actionTypeForUserStatus("active"))

        assertEquals(AdminActionType.REPORT_RESOLVED, AdminAuditService.actionTypeForReportStatus(ReportStatus.RESOLVED))
        assertEquals(AdminActionType.REPORT_DISMISSED, AdminAuditService.actionTypeForReportStatus(ReportStatus.DISMISSED))
        assertEquals(AdminActionType.REPORT_UNDER_REVIEW, AdminAuditService.actionTypeForReportStatus(ReportStatus.UNDER_REVIEW))
        assertEquals(AdminActionType.REPORT_REJECTED, AdminAuditService.actionTypeForReportStatus(ReportStatus.REJECTED))
    }

    @Test
    fun buildAdminLogPayload_omitsBlankOptionalFieldsAndTruncatesLongStrings() {
        val longDetails = "x".repeat(600)
        val payload = AdminAuditService.buildAdminLogPayload(
            adminUid = "admin_1",
            actionType = "  report_resolved  ",
            targetDocumentId = "rep_999",
            targetCollection = "",
            adminName = "",
            adminRole = "admin",
            details = longDetails,
            timestampValue = "SERVER_TS"
        )

        assertEquals("REPORT_RESOLVED", payload["actionType"])
        assertFalse(payload.containsKey("targetCollection"))
        assertFalse(payload.containsKey("adminName"))
        assertEquals(500, (payload["details"] as String).length)
        assertTrue((payload["targetDocumentId"] as String) == "rep_999")
    }

    @Test
    fun adminLogEntry_convertsToAdminActivityLogCleanly() {
        val ts = Timestamp(Date(1_760_000_000_000L))
        val entry = AdminLogEntry(
            id = "log_abc123",
            adminUid = "adm_1",
            actionType = "REPORT_RESOLVED",
            timestamp = ts,
            targetDocumentId = "rep_42",
            targetCollection = "reports",
            adminName = "Amina Admin",
            adminRole = "admin",
            details = "Resolved phishing report"
        )

        val mapped = entry.toActivityLog()
        assertEquals("log_abc123", mapped.id)
        assertEquals("adm_1", mapped.adminUid)
        assertEquals("Amina Admin", mapped.adminName)
        assertEquals("admin", mapped.adminRole)
        assertEquals("REPORT_RESOLVED", mapped.action)
        assertEquals("reports", mapped.targetType)
        assertEquals("rep_42", mapped.targetId)
        assertEquals("Resolved phishing report", mapped.details)
        assertEquals(ts, mapped.createdAt)
    }
}
