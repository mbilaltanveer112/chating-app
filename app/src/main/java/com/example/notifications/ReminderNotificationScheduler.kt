package com.example.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.MessageReminderEntry

object ReminderNotificationScheduler {

    const val CHANNEL_ID = "pulsechat_reminders"
    const val ACTION_SHOW_REMINDER = "com.example.pulsechat.ACTION_SHOW_REMINDER"
    const val ACTION_SNOOZE_REMINDER = "com.example.pulsechat.ACTION_SNOOZE_REMINDER"
    const val ACTION_DONE_REMINDER = "com.example.pulsechat.ACTION_DONE_REMINDER"

    const val EXTRA_USER_ID = "extra_user_id"
    const val EXTRA_MESSAGE_ID = "extra_message_id"
    const val EXTRA_CHAT_ID = "extra_chat_id"
    const val EXTRA_CHAT_TITLE = "extra_chat_title"
    const val EXTRA_PREVIEW_TEXT = "extra_preview_text"

    const val SNOOZE_DURATION_MS = 15L * 60L * 1000L

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Message Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts for reminders you set on messages"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun scheduleReminder(context: Context, userId: String, entry: MessageReminderEntry) {
        if (userId.isBlank() || entry.messageId.isBlank()) return
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = maxOf(entry.remindAtEpochMs, System.currentTimeMillis() + 5_000L)
        val pending = buildShowPendingIntent(
            context = context,
            userId = userId,
            entry = entry
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pending
            )
        }
    }

    fun cancelReminder(context: Context, messageId: String) {
        if (messageId.isBlank()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_SHOW_REMINDER
        }
        val pending = PendingIntent.getBroadcast(
            context,
            notificationIdFor(messageId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        notificationManager?.cancel(notificationIdFor(messageId))
    }

    fun notificationIdFor(messageId: String): Int =
        (messageId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1000)

    private fun buildShowPendingIntent(
        context: Context,
        userId: String,
        entry: MessageReminderEntry
    ): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ACTION_SHOW_REMINDER
            putExtra(EXTRA_USER_ID, userId)
            putExtra(EXTRA_MESSAGE_ID, entry.messageId)
            putExtra(EXTRA_CHAT_ID, entry.chatId)
            putExtra(EXTRA_CHAT_TITLE, entry.chatTitle)
            putExtra(EXTRA_PREVIEW_TEXT, entry.previewText)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationIdFor(entry.messageId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
