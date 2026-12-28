package com.example.data.model

import com.example.data.service.AdminActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminBlockedUsersAndE2eeTest {

    @Test
    fun adminSidebarContainsAll13RequestedSectionsWithBlockedUsers() {
        val titles = AdminSection.entries.map { it.title }
        assertEquals(
            listOf(
                "Dashboard",
                "Users Management",
                "Blocked Users",
                "Messages & Chats",
                "Calls Management",
                "Groups Management",
                "Reports & Moderation",
                "Analytics",
                "Notifications",
                "Security & Privacy",
                "Admin Roles",
                "Activity Logs",
                "App Settings"
            ),
            titles
        )
    }

    @Test
    fun e2eeAdminNoticeEnforcesZeroKnowledgePolicy() {
        assertEquals(
            "Private messages are end-to-end encrypted. Administrators can inspect metadata only and cannot decrypt private message content.",
            E2EE_ADMIN_CONTENT_NOTICE
        )
        val summary = AdminChatSummary(chatId = "chat_123", messageCount = 14L)
        assertEquals(E2EE_ADMIN_CONTENT_NOTICE, summary.contentNotice)
        assertEquals("end_to_end_encrypted", summary.encryptionStatus)
        assertTrue(SERVER_MANAGED_ADMIN_NOTICE.contains("zero-knowledge end-to-end encryption"))
        assertTrue(SERVER_MANAGED_ADMIN_NOTICE.contains("cannot decrypt private messages"))
    }

    @Test
    fun normalUsersNeverReceiveAdminRoleFromClaims() {
        assertNull(AdminClaimsParser.resolveRoleFromClaims(emptyMap()))
        assertNull(AdminClaimsParser.resolveRoleFromClaims(mapOf("username" to "admin")))
        assertNull(AdminClaimsParser.resolveRoleFromClaims(mapOf("username" to "superadmin")))
        assertNull(AdminClaimsParser.resolveRoleFromClaims(mapOf("admin" to false, "adminRole" to "super_admin")))
        assertEquals(
            AdminRole.SUPER_ADMIN,
            AdminClaimsParser.resolveRoleFromClaims(mapOf("admin" to true, "adminRole" to "super_admin"))
        )
    }

    @Test
    fun blockHistoryAndAuditActionReflectUnblockedStatusAccurately() {
        val blockedEvent = AdminBlockHistoryEntry(
            id = "e1",
            blockerUid = "u1",
            targetUid = "u2",
            action = "blocked"
        )
        val unblockedEvent = AdminBlockHistoryEntry(
            id = "e2",
            blockerUid = "u1",
            targetUid = "u2",
            action = "unblocked"
        )
        assertFalse(blockedEvent.isUnblocked)
        assertTrue(unblockedEvent.isUnblocked)
        assertNotNull(AdminActionType.entries.firstOrNull { it.wireValue == "BLOCK_ACTIVITY_REVIEWED" })
    }

    @Test
    fun suspendedAdminDocRevokesEffectiveAccessEvenWithValidClaim() {
        val effective = AdminClaimsParser.resolveEffectiveAdminRole(
            claims = mapOf("admin" to true, "adminRole" to "super_admin"),
            adminDocExists = true,
            adminDocActive = true,
            adminDocStatus = "suspended",
            adminDocRole = "super_admin"
        )
        assertNull(effective)
    }
}
