package com.example.notifications

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.ChatExtrasStore
import com.example.data.local.MessageReminderEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val userId = intent.getStringExtra(ReminderNotificationScheduler.EXTRA_USER_ID).orEmpty()
        val messageId = intent.getStringExtra(ReminderNotificationScheduler.EXTRA_MESSAGE_ID).orEmpty()
        val chatId = intent.getStringExtra(ReminderNotificationScheduler.EXTRA_CHAT_ID).orEmpty()
        val chatTitle = intent.getStringExtra(ReminderNotificationScheduler.EXTRA_CHAT_TITLE)
            .orEmpty()
            .ifBlank { "PulseChat reminder" }
        val previewText = intent.getStringExtra(ReminderNotificationScheduler.EXTRA_PREVIEW_TEXT)
            .orEmpty()
            .ifBlank { "Open PulseChat to check this message." }

        if (messageId.isBlank()) return
        val notificationId = ReminderNotificationScheduler.notificationIdFor(messageId)
        val notificationManager = context.getSystemService(NotificationManager::class.java)

        when (action) {
            ReminderNotificationScheduler.ACTION_SHOW_REMINDER -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) return
                }
                ReminderNotificationScheduler.ensureChannel(context)

                val openAppIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("chatId", chatId)
                }
                val openPending = PendingIntent.getActivity(
                    context,
                    notificationId,
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val snoozeIntent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                    this.action = ReminderNotificationScheduler.ACTION_SNOOZE_REMINDER
                    putExtra(ReminderNotificationScheduler.EXTRA_USER_ID, userId)
                    putExtra(ReminderNotificationScheduler.EXTRA_MESSAGE_ID, messageId)
                    putExtra(ReminderNotificationScheduler.EXTRA_CHAT_ID, chatId)
                    putExtra(ReminderNotificationScheduler.EXTRA_CHAT_TITLE, chatTitle)
                    putExtra(ReminderNotificationScheduler.EXTRA_PREVIEW_TEXT, previewText)
                }
                val snoozePending = PendingIntent.getBroadcast(
                    context,
                    notificationId + 1,
                    snoozeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val doneIntent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                    this.action = ReminderNotificationScheduler.ACTION_DONE_REMINDER
                    putExtra(ReminderNotificationScheduler.EXTRA_USER_ID, userId)
                    putExtra(ReminderNotificationScheduler.EXTRA_MESSAGE_ID, messageId)
                }
                val donePending = PendingIntent.getBroadcast(
                    context,
                    notificationId + 2,
                    doneIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val notification = NotificationCompat.Builder(context, ReminderNotificationScheduler.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle("Reminder • $chatTitle")
                    .setContentText(previewText)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(previewText))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(openPending)
                    .addAction(0, "Snooze 15m", snoozePending)
                    .addAction(0, "Done", donePending)
                    .build()

                notificationManager?.notify(notificationId, notification)
            }

            ReminderNotificationScheduler.ACTION_SNOOZE_REMINDER -> {
                notificationManager?.cancel(notificationId)
                val nextAt = System.currentTimeMillis() + ReminderNotificationScheduler.SNOOZE_DURATION_MS
                val entry = MessageReminderEntry(
                    messageId = messageId,
                    chatId = chatId,
                    chatTitle = chatTitle,
                    previewText = previewText,
                    remindAtEpochMs = nextAt
                )
                ReminderNotificationScheduler.scheduleReminder(context, userId, entry)
                if (userId.isNotBlank()) {
                    val pendingResult = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            ChatExtrasStore(context.applicationContext).setMessageReminder(userId, entry)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }

            ReminderNotificationScheduler.ACTION_DONE_REMINDER -> {
                notificationManager?.cancel(notificationId)
                ReminderNotificationScheduler.cancelReminder(context, messageId)
                if (userId.isNotBlank()) {
                    val pendingResult = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            ChatExtrasStore(context.applicationContext).clearMessageReminder(userId, messageId)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }
        }
    }
}
