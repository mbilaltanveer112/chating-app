package com.example.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.ScheduledMessageEntry

object ScheduledMessageScheduler {

    const val CHANNEL_ID = "pulsechat_scheduled"
    const val ACTION_SHOW_DUE = "com.example.pulsechat.ACTION_SCHEDULED_MSG_DUE"
    const val ACTION_CANCEL_SCHEDULED = "com.example.pulsechat.ACTION_SCHEDULED_MSG_CANCEL"

    const val EXTRA_USER_ID = "extra_user_id"
    const val EXTRA_SCHEDULED_ID = "extra_scheduled_id"
    const val EXTRA_CHAT_ID = "extra_chat_id"
    const val EXTRA_CHAT_TITLE = "extra_chat_title"
    const val EXTRA_TEXT = "extra_text"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Scheduled Messages",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts when a scheduled message is ready to send"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun schedule(context: Context, userId: String, entry: ScheduledMessageEntry) {
        if (userId.isBlank() || entry.id.isBlank()) return
        ensureChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = maxOf(entry.scheduledAtEpochMs, System.currentTimeMillis() + 5_000L)
        val intent = Intent(context, ScheduledMessageReceiver::class.java).apply {
            action = ACTION_SHOW_DUE
            putExtra(EXTRA_USER_ID, userId)
            putExtra(EXTRA_SCHEDULED_ID, entry.id)
            putExtra(EXTRA_CHAT_ID, entry.chatId)
            putExtra(EXTRA_CHAT_TITLE, entry.chatTitle)
            putExtra(EXTRA_TEXT, entry.text.take(240))
        }
        val pending = PendingIntent.getBroadcast(
            context,
            notificationIdFor(entry.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    fun cancel(context: Context, scheduledId: String) {
        if (scheduledId.isBlank()) return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ScheduledMessageReceiver::class.java).apply {
            action = ACTION_SHOW_DUE
        }
        val pending = PendingIntent.getBroadcast(
            context,
            notificationIdFor(scheduledId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
        context.getSystemService(NotificationManager::class.java)
            ?.cancel(notificationIdFor(scheduledId))
    }

    fun notificationIdFor(scheduledId: String): Int =
        ((scheduledId.hashCode() and 0x3FFFFFFF) + 50_000)
}
