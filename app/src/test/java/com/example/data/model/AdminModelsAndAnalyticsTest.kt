package com.example.data.model

import com.example.ui.auth.AuthValidators
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class AdminModelsAndAnalyticsTest {

    @Test
    fun adminSections_matchRequiredSidebarStructureOrder() {
        val expectedTitles = listOf(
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
        )
        assertEquals(expectedTitles, AdminSection.entries.map { it.title })
    }

    @Test
    fun adminRoles_enforceGranularCapabilities() {
        assertTrue(AdminRole.SUPER_ADMIN.canManageRoles)
        assertTrue(AdminRole.SUPER_ADMIN.canEditAppSettings)
        assertTrue(AdminRole.SUPER_ADMIN.canBroadcastNotifications)
        assertTrue(AdminRole.SUPER_ADMIN.canModerateReports)
        assertTrue(AdminRole.SUPER_ADMIN.canManageUsers)

        assertFalse(AdminRole.ADMIN.canManageRoles)
        assertTrue(AdminRole.ADMIN.canEditAppSettings)
        assertTrue(AdminRole.ADMIN.canBroadcastNotifications)
        assertTrue(AdminRole.ADMIN.canViewSecurityEvents)

        assertFalse(AdminRole.MODERATOR.canManageRoles)
        assertFalse(AdminRole.MODERATOR.canEditAppSettings)
        assertFalse(AdminRole.MODERATOR.canBroadcastNotifications)
        assertTrue(AdminRole.MODERATOR.canModerateReports)
        assertTrue(AdminRole.MODERATOR.canDeleteGroups)
        assertTrue(AdminRole.MODERATOR.canManageUsers)

        assertFalse(AdminRole.SUPPORT_AGENT.canManageRoles)
        assertFalse(AdminRole.SUPPORT_AGENT.canEditAppSettings)
        assertFalse(AdminRole.SUPPORT_AGENT.canModerateReports)
        assertFalse(AdminRole.SUPPORT_AGENT.canManageUsers)
        assertTrue(AdminRole.SUPPORT_AGENT.canTriageReports)
    }

    @Test
    fun validateAdminIdentifier_acceptsStandardAndAtHandlesAndRejectsBadInput() {
        val valid = AuthValidators.validateAdminIdentifier("  RizwaBilal@12  ")
        assertTrue(valid.valid)
        assertEquals("rizwabilal@12", valid.normalizedValue)

        assertFalse(AuthValidators.validateAdminIdentifier("ab").valid)
        assertFalse(AuthValidators.validateAdminIdentifier("bad handle!").valid)
    }

    @Test
    fun validateLoginIdentifier_normalizesUserAndAdminHandlesWithoutPrivileges() {
        val standard = AuthValidators.validateLoginIdentifier("  Alex_Dev.99 ")
        assertTrue(standard.valid)
        assertEquals("alex_dev.99", standard.normalizedValue)

        val hyphenOrAt = AuthValidators.validateLoginIdentifier("ops-lead@team")
        assertTrue(hyphenOrAt.valid)
        assertEquals("ops-lead@team", hyphenOrAt.normalizedValue)

        assertFalse(AuthValidators.validateLoginIdentifier("").valid)
        assertFalse(AuthValidators.validateLoginIdentifier("ab").valid)
        assertFalse(AuthValidators.validateLoginIdentifier("@@@").valid)
        assertFalse(AuthValidators.validateLoginIdentifier("bad user!").valid)
    }

    @Test
    fun adminClaimsParser_verifiesAllRolesAndRevocationsStrictly() {
        assertEquals(
            AdminRole.SUPER_ADMIN,
            AdminClaimsParser.resolveRoleFromClaims(mapOf("admin" to true, "adminRole" to "super_admin"))
        )
        assertEquals(
            AdminRole.ADMIN,
            AdminClaimsParser.resolveRoleFromClaims(mapOf("admin" to true))
        )
        assertEquals(
            AdminRole.MODERATOR,
            AdminClaimsParser.resolveRoleFromClaims(mapOf("admin" to true, "adminRole" to "moderator"))
        )
        assertEquals(
            AdminRole.SUPPORT_AGENT,
            AdminClaimsParser.resolveRoleFromClaims(mapOf("admin" to true, "adminRole" to "support_agent"))
        )
        // Bare adminRole without admin==true must fail closed
        assertEquals(
            null,
            AdminClaimsParser.resolveRoleFromClaims(mapOf("adminRole" to "moderator"))
        )
        assertEquals(
            null,
            AdminClaimsParser.resolveRoleFromClaims(mapOf("adminRole" to "support_agent"))
        )
        assertEquals(
            null,
            AdminClaimsParser.resolveRoleFromClaims(mapOf("admin" to false, "adminRole" to "super_admin"))
        )
        assertEquals(
            null,
            AdminClaimsParser.resolveRoleFromClaims(mapOf("username" to "admin"))
        )
        assertEquals(
            null,
            AdminClaimsParser.resolveRoleFromClaims(mapOf("adminRole" to "owner_spoof"))
        )

        // Effective resolution respects suspended or deactivated server-locked /admins/{uid} doc
        assertEquals(
            null,
            AdminClaimsParser.resolveEffectiveAdminRole(
                claims = mapOf("admin" to true, "adminRole" to "admin"),
                adminDocExists = true,
                adminDocActive = false,
                adminDocStatus = "active",
                adminDocRole = "admin"
            )
        )
        assertEquals(
            null,
            AdminClaimsParser.resolveEffectiveAdminRole(
                claims = mapOf("admin" to true, "adminRole" to "moderator"),
                adminDocExists = true,
                adminDocActive = true,
                adminDocStatus = "suspended",
                adminDocRole = "moderator"
            )
        )
        // Claim alone without active matching /admins/{uid} doc must fail closed
        assertEquals(
            null,
            AdminClaimsParser.resolveEffectiveAdminRole(
                claims = mapOf("admin" to true, "adminRole" to "super_admin"),
                adminDocExists = false,
                adminDocActive = null,
                adminDocStatus = null,
                adminDocRole = null
            )
        )
        // Role mismatch between claim and /admins/{uid} doc must fail closed
        assertEquals(
            null,
            AdminClaimsParser.resolveEffectiveAdminRole(
                claims = mapOf("admin" to true, "adminRole" to "super_admin"),
                adminDocExists = true,
                adminDocActive = true,
                adminDocStatus = "active",
                adminDocRole = "moderator"
            )
        )
        // Matching active claim + /admins/{uid} doc succeeds
        assertEquals(
            AdminRole.SUPER_ADMIN,
            AdminClaimsParser.resolveEffectiveAdminRole(
                claims = mapOf("admin" to true, "adminRole" to "super_admin"),
                adminDocExists = true,
                adminDocActive = true,
                adminDocStatus = "active",
                adminDocRole = "super_admin"
            )
        )
        // Client-side / Firestore /admins/{uid} document alone without server-signed custom claims must never grant access
        assertEquals(
            null,
            AdminClaimsParser.resolveEffectiveAdminRole(
                claims = mapOf("username" to "rizwabilal@12", "email" to "admin@example.com"),
                adminDocExists = true,
                adminDocActive = true,
                adminDocStatus = "active",
                adminDocRole = "super_admin"
            )
        )
    }

    @Test
    fun analyticsCalculator_computesAccurateRealTimeMetrics() {
        val nowMs = 1_760_000_000_000L
        val recentHeartbeat = Timestamp(Date(nowMs - 30_000L))
        val staleHeartbeat = Timestamp(Date(nowMs - 600_000L))
        val fiveDaysAgo = Timestamp(Date(nowMs - 5L * 86_400_000L))
        val twoDaysAgo = Timestamp(Date(nowMs - 2L * 86_400_000L))
        val fortyDaysAgo = Timestamp(Date(nowMs - 40L * 86_400_000L))

        val profiles = listOf(
            PublicProfile(
                userId = "u1",
                displayName = "Alice",
                isOnline = true,
                lastHeartbeatAt = recentHeartbeat,
                createdAt = twoDaysAgo
            ),
            PublicProfile(
                userId = "u2",
                displayName = "Bob",
                isOnline = true,
                lastHeartbeatAt = recentHeartbeat,
                createdAt = twoDaysAgo
            ),
            PublicProfile(
                userId = "u3",
                displayName = "Charlie",
                isOnline = true,
                lastHeartbeatAt = staleHeartbeat,
                lastSeen = staleHeartbeat,
                createdAt = fortyDaysAgo
            ),
            PublicProfile(
                userId = "u4",
                displayName = "Diana",
                isOnline = false,
                lastSeen = fiveDaysAgo,
                createdAt = fortyDaysAgo
            ),
            PublicProfile(
                userId = "u5",
                displayName = "Evan",
                isOnline = false,
                lastSeen = fortyDaysAgo,
                createdAt = fortyDaysAgo
            )
        )

        val moderationMap = mapOf(
            "u2" to UserModerationRecord(userId = "u2", status = "suspended", reason = "Abuse")
        )

        val chats = listOf(
            ChatRoom(id = "c1", type = "direct", memberUids = listOf("u1", "u2")),
            ChatRoom(id = "g1", type = "group", title = "Dev Team", memberUids = listOf("u1", "u3"), createdAt = twoDaysAgo)
        )

        val calls = listOf(
            CallSession(id = "call1", callType = "voice", status = "ended", durationSeconds = 45),
            CallSession(id = "call2", callType = "video", status = "missed"),
            CallSession(id = "call3", callType = "video", status = "rejected"),
            CallSession(id = "call4", callType = "voice", status = "failed")
        )

        val reports = listOf(
            UserReport(id = "r1", status = "pending", createdAt = recentHeartbeat),
            UserReport(id = "r2", status = "under_review", createdAt = twoDaysAgo),
            UserReport(id = "r3", status = "resolved", createdAt = twoDaysAgo),
            UserReport(id = "r4", status = "rejected", createdAt = twoDaysAgo)
        )

        val overview = ServerAdminOverview(
            backendReachable = true,
            totalAuthUsers = 5,
            totalMessages = 128L,
            dailyMessages = listOf(
                DailyMessagePoint("10/10", 40L),
                DailyMessagePoint("10/11", 88L)
            )
        )

        val snapshot = AdminAnalyticsCalculator.compute(
            profiles = profiles,
            moderationMap = moderationMap,
            chats = chats,
            calls = calls,
            reports = reports,
            serverOverview = overview,
            nowMs = nowMs
        )

        assertEquals(5, snapshot.totalUsers)
        assertEquals(1, snapshot.onlineUsers) // u2 excluded (suspended), u3 excluded (>2m stale heartbeat)
        assertEquals(4, snapshot.offlineUsers)
        assertEquals(1, snapshot.suspendedUsers)

        assertEquals(2, snapshot.totalChats)
        assertEquals(1, snapshot.totalDirectChats)
        assertEquals(1, snapshot.totalGroups)

        assertEquals(4, snapshot.totalCalls)
        assertEquals(2, snapshot.voiceCalls)
        assertEquals(2, snapshot.videoCalls)
        assertEquals(1, snapshot.completedCalls)
        assertEquals(1, snapshot.missedCalls)
        assertEquals(1, snapshot.rejectedCalls)
        assertEquals(1, snapshot.failedCalls)

        assertEquals(4, snapshot.totalReports)
        assertEquals(1, snapshot.pendingReports)
        assertEquals(1, snapshot.underReviewReports)
        assertEquals(1, snapshot.resolvedReports)
        assertEquals(1, snapshot.rejectedOrDismissedReports)

        assertEquals(128L, snapshot.totalMessages)
        assertEquals(3, snapshot.dau) // u1, u2, u3 active within 24h
        assertEquals(4, snapshot.mau) // u1, u2, u3, u4 active within 30d; u5 inactive (40d)
        assertEquals(2, snapshot.newRegistrations7d)
        assertEquals(80, snapshot.retentionPercent) // 4/5 = 80%
        assertEquals(7, snapshot.dailyUserActivity.size)
        assertEquals(6, snapshot.monthlyUserActivity.size)
        assertEquals(2, snapshot.dailyMessagesSeries.size)
        assertEquals(7, snapshot.dailyRegistrations7d.size)
        assertEquals(2f, snapshot.dailyRegistrations7d.sumOf { it.value.toDouble() }.toFloat())
        assertEquals(6, snapshot.monthlyRegistrations6m.size)
        assertEquals(7, snapshot.dailyActiveMessageThreads.size)
    }

    @Test
    fun fromWireOrNull_failsClosedOnUnknownOrBlankRoles() {
        assertNull(AdminRole.fromWireOrNull(null))
        assertNull(AdminRole.fromWireOrNull(""))
        assertNull(AdminRole.fromWireOrNull("owner"))
        assertNull(AdminRole.fromWireOrNull("root"))
        assertEquals(AdminRole.SUPER_ADMIN, AdminRole.fromWireOrNull("SUPER_ADMIN"))
        assertEquals(AdminRole.SUPPORT_AGENT, AdminRole.fromWireOrNull("support_agent"))
    }

    @Test
    fun adminAccountRecord_isAccountActive_respectsSuspendedStatus() {
        val activeRec = AdminAccountRecord(uid = "a1", role = "admin", status = "active", active = true)
        val suspendedViaStatus = AdminAccountRecord(uid = "a2", role = "admin", status = "suspended", active = true)
        val suspendedViaFlag = AdminAccountRecord(uid = "a3", role = "admin", status = "active", active = false)

        assertTrue(activeRec.isAccountActive)
        assertFalse(suspendedViaStatus.isAccountActive)
        assertFalse(suspendedViaFlag.isAccountActive)
    }
}
