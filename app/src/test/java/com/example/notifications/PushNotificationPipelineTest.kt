package com.example.notifications

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import androidx.core.app.NotificationCompat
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PushNotificationPipelineTest {

    private lateinit var app: Application
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        notificationManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        PushNotificationStateStore.clearForTests(app)
        notificationManager.cancelAll()
    }

    @Test
    fun notificationChannel_configuresHighImportanceSoundVibrationAndLockscreenVisibility() {
        NotificationHelper.ensureChannel(app)

        val channel = notificationManager.getNotificationChannel(NotificationHelper.CHANNEL_ID)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        assertTrue(channel.shouldVibrate())
        assertNotNull(channel.vibrationPattern)
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, channel.lockscreenVisibility)
    }

    @Test
    fun backgroundAndTerminatedPush_displaysMessagingNotificationWithSenderPreviewAvatarTimestampAndClickIntent() {
        // Simulate terminated/background state (app not in foreground)
        PushNotificationStateStore.setAppForeground(false)
        PushNotificationStateStore.setActiveChatId(null)
        PushNotificationStateStore.setShowMessagePreviews(app, true)

        val sentAtMs = 1_735_000_000_000L
        val payload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "type" to "chat_message",
                "chatId" to "dm_alice_bob",
                "messageId" to "msg_bg_01",
                "senderId" to "uid_alice",
                "senderName" to "Alice",
                "senderPhotoUrl" to "https://example.com/alice.jpg",
                "preview" to "Meeting starts in 5 minutes!",
                "isLockedChat" to "false",
                "sentAtEpochMs" to sentAtMs.toString()
            )
        )
        assertNotNull(payload)

        val fakeAvatar = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val shown = PulseFirebaseMessagingService.handleIncomingPush(
            context = app,
            payload = payload!!,
            currentUserId = "uid_bob",
            avatarFetcher = { fakeAvatar }
        )
        assertTrue(shown)

        val posted = shadowOf(notificationManager).allNotifications
        assertEquals(1, posted.size)
        val notif = posted.first()
        assertEquals(NotificationHelper.CHANNEL_ID, notif.channelId)
        assertEquals(sentAtMs, notif.`when`)
        assertEquals("Alice", notif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("Meeting starts in 5 minutes!", notif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertNotNull(notif.getLargeIcon())

        // Verify clicking the notification launches MainActivity directly to dm_alice_bob
        val clickIntent = shadowOf(notif.contentIntent).savedIntent
        assertEquals("dm_alice_bob", clickIntent.getStringExtra(NotificationHelper.EXTRA_CHAT_ID))
        assertEquals("msg_bg_01", clickIntent.getStringExtra(NotificationHelper.EXTRA_MESSAGE_ID))

        // Duplicate delivery of same messageId is suppressed
        val duplicateShown = PulseFirebaseMessagingService.handleIncomingPush(
            context = app,
            payload = payload,
            currentUserId = "uid_bob",
            avatarFetcher = { fakeAvatar }
        )
        assertFalse(duplicateShown)
        assertEquals(1, shadowOf(notificationManager).allNotifications.size)
    }

    @Test
    fun foregroundActiveChat_andSelfMessages_areSuppressed_whileOtherForegroundChatsNotify() {
        PushNotificationStateStore.setAppForeground(true)
        PushNotificationStateStore.setActiveChatId("dm_alice_bob")

        val activeChatPayload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "type" to "chat_message",
                "chatId" to "dm_alice_bob",
                "messageId" to "msg_fg_01",
                "senderId" to "uid_alice",
                "senderName" to "Alice",
                "preview" to "Currently viewing this chat"
            )
        )!!
        assertFalse(
            PulseFirebaseMessagingService.handleIncomingPush(app, activeChatPayload, "uid_bob")
        )

        val selfPayload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "type" to "chat_message",
                "chatId" to "dm_other",
                "messageId" to "msg_self_01",
                "senderId" to "uid_bob",
                "senderName" to "Bob",
                "preview" to "My own message from another device"
            )
        )!!
        assertFalse(
            PulseFirebaseMessagingService.handleIncomingPush(app, selfPayload, "uid_bob")
        )

        val otherChatPayload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "type" to "chat_message",
                "chatId" to "dm_carol_bob",
                "messageId" to "msg_fg_02",
                "senderId" to "uid_carol",
                "senderName" to "Carol",
                "preview" to "Ping from another conversation"
            )
        )!!
        assertTrue(
            PulseFirebaseMessagingService.handleIncomingPush(app, otherChatPayload, "uid_bob")
        )
        assertEquals(1, shadowOf(notificationManager).allNotifications.size)

        // Opening that chat clears its active notification
        NotificationHelper.cancelChatNotifications(app, "dm_carol_bob")
        assertEquals(0, shadowOf(notificationManager).allNotifications.size)
    }

    @Test
    fun lockedChatPush_redactsTitlePreviewAvatarAndMarksSecretVisibility() {
        PushNotificationStateStore.setAppForeground(false)
        PushNotificationStateStore.setLockedChatIds(app, setOf("dm_secret"))

        val payload = PulseFirebaseMessagingService.parseRemotePayload(
            data = mapOf(
                "type" to "chat_message",
                "chatId" to "dm_secret",
                "messageId" to "msg_locked_01",
                "senderId" to "uid_alice",
                "senderName" to "Alice",
                "senderPhotoUrl" to "https://example.com/alice.jpg",
                "preview" to "Sensitive content",
                "isLockedChat" to "false"
            )
        )!!

        var fetchedAvatar = false
        val shown = PulseFirebaseMessagingService.handleIncomingPush(
            context = app,
            payload = payload,
            currentUserId = "uid_bob",
            avatarFetcher = {
                fetchedAvatar = true
                Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            }
        )
        assertTrue(shown)
        assertFalse(fetchedAvatar)

        val notif = shadowOf(notificationManager).allNotifications.single()
        assertEquals("Locked Chat", notif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("New private message", notif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertEquals(NotificationCompat.VISIBILITY_SECRET, notif.visibility)
    }
}
