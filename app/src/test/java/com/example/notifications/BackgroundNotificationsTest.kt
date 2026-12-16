package com.example.notifications

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.example.util.NotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackgroundNotificationsTest {

    private lateinit var app: Application
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        PushNotificationStateStore.clearForTests(app)
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancelAll()
        NotificationHelper.ensureChannel(app)
        NotificationHelper.ensureCallChannels(app)
    }

    @Test
    fun channels_areConfiguredWithMessagesIncomingOngoingAndMissedCalls() {
        assertNotNull(notificationManager.getNotificationChannel(NotificationHelper.CHANNEL_ID))
        assertNotNull(notificationManager.getNotificationChannel(NotificationHelper.CHANNEL_INCOMING_CALLS))
        assertNotNull(notificationManager.getNotificationChannel(NotificationHelper.CHANNEL_ONGOING_CALLS))
        assertNotNull(notificationManager.getNotificationChannel(NotificationHelper.CHANNEL_MISSED_CALLS))

        val missed = notificationManager.getNotificationChannel(NotificationHelper.CHANNEL_MISSED_CALLS)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, missed.importance)
        assertTrue(missed.shouldVibrate())
    }

    @Test
    fun encryptedMessage_hidesDecryptedContentByDefault_andRedactsPublicVersion() {
        val payload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "type" to "chat_message",
                "chatId" to "chat_e2ee_1",
                "messageId" to "msg_1",
                "senderId" to "alice",
                "senderName" to "Alice",
                "preview" to "Super secret plaintext",
                "isEncrypted" to "true"
            )
        )!!

        val posted = PulseFirebaseMessagingService.handleIncomingPush(
            context = app,
            payload = payload,
            currentUserId = "bob"
        )
        assertTrue(posted)

        val active = Shadows.shadowOf(notificationManager).allNotifications
        assertEquals(1, active.size)
        val n = active.first()
        assertEquals("New encrypted message", n.extras.getString(Notification.EXTRA_TEXT))
        assertNotNull(n.publicVersion)
        assertEquals("PulseChat", n.publicVersion.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("New encrypted message", n.publicVersion.extras.getString(Notification.EXTRA_TEXT))

        // Duplicate push for the same messageId is skipped
        val duplicate = PulseFirebaseMessagingService.handleIncomingPush(
            context = app,
            payload = payload,
            currentUserId = "bob"
        )
        assertFalse(duplicate)
    }

    @Test
    fun messagePreviews_shownOnlyWhenExplicitlyEnabled() {
        PushNotificationStateStore.setShowMessagePreviews(app, true)
        val payload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "type" to "chat_message",
                "chatId" to "chat_2",
                "messageId" to "msg_2",
                "senderId" to "alice",
                "senderName" to "Alice",
                "preview" to "Hey are you free?",
                "isEncrypted" to "false"
            )
        )!!

        val posted = PulseFirebaseMessagingService.handleIncomingPush(
            context = app,
            payload = payload,
            currentUserId = "bob"
        )
        assertTrue(posted)

        val n = Shadows.shadowOf(notificationManager).allNotifications.first()
        assertEquals("Hey are you free?", n.extras.getString(Notification.EXTRA_TEXT))
        // Even when previews are enabled, lock-screen publicVersion remains redacted.
        assertNotNull(n.publicVersion)
        assertEquals("PulseChat", n.publicVersion.extras.getString(Notification.EXTRA_TITLE))
    }

    @Test
    fun incomingVoiceAndVideoCalls_postAndDeduplicate_andCancelRemovesNotification() {
        val voicePayload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "type" to "incoming_call",
                "callId" to "call_123",
                "chatId" to "chat_9",
                "callerId" to "alice",
                "callerName" to "Alice",
                "isVideo" to "false"
            )
        )!!

        assertTrue(
            PulseFirebaseMessagingService.handleIncomingPush(
                context = app,
                payload = voicePayload,
                currentUserId = "bob"
            )
        )
        assertEquals(1, Shadows.shadowOf(notificationManager).allNotifications.size)
        val callNotification = Shadows.shadowOf(notificationManager).allNotifications.first()
        assertEquals(NotificationHelper.CHANNEL_INCOMING_CALLS, callNotification.channelId)

        // Duplicate incoming call push must be suppressed
        assertFalse(
            PulseFirebaseMessagingService.handleIncomingPush(
                context = app,
                payload = voicePayload,
                currentUserId = "bob"
            )
        )

        // Remote cancellation clears ringing notification
        val cancelPayload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "type" to "call_cancelled",
                "callId" to "call_123"
            )
        )!!
        PulseFirebaseMessagingService.handleIncomingPush(
            context = app,
            payload = cancelPayload,
            currentUserId = "bob"
        )
        assertEquals(0, Shadows.shadowOf(notificationManager).allNotifications.size)
    }

    @Test
    fun missedVideoCall_usesMissedCallChannel_andDeduplicates() {
        val missedPayload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "type" to "missed_call",
                "callId" to "call_456",
                "chatId" to "chat_10",
                "callerId" to "charlie",
                "callerName" to "Charlie",
                "isVideo" to "true"
            )
        )!!

        assertTrue(
            PulseFirebaseMessagingService.handleIncomingPush(
                context = app,
                payload = missedPayload,
                currentUserId = "bob"
            )
        )
        val missed = Shadows.shadowOf(notificationManager).allNotifications.first()
        assertEquals(NotificationHelper.CHANNEL_MISSED_CALLS, missed.channelId)
        assertEquals("Missed video call", missed.extras.getString(Notification.EXTRA_TITLE))
        assertNotNull(missed.publicVersion)

        // Duplicate missed call alert is suppressed
        assertFalse(
            PulseFirebaseMessagingService.handleIncomingPush(
                context = app,
                payload = missedPayload,
                currentUserId = "bob"
            )
        )
    }
}
