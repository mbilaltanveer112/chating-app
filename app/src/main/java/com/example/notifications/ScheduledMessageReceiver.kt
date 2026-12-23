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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ScheduledMessageReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val userId = intent.getStringExtra(ScheduledMessageScheduler.EXTRA_USER_ID).orEmpty()
        val scheduledId = intent.getStringExtra(ScheduledMessageScheduler.EXTRA_SCHEDULED_ID).orEmpty()
        val chatId = intent.getStringExtra(ScheduledMessageScheduler.EXTRA_CHAT_ID).orEmpty()
        val chatTitle = intent.getStringExtra(ScheduledMessageScheduler.EXTRA_CHAT_TITLE)
            .orEmpty()
            .ifBlank { "Conversation" }
        val text = intent.getStringExtra(ScheduledMessageScheduler.EXTRA_TEXT)
            .orEmpty()
            .ifBlank { "Scheduled message ready to send." }

        if (scheduledId.isBlank()) return
        val notificationId = ScheduledMessageScheduler.notificationIdFor(scheduledId)
        val notificationManager = context.getSystemService(NotificationManager::class.java)

        when (action) {
            ScheduledMessageScheduler.ACTION_SHOW_DUE -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) return
                }
                ScheduledMessageScheduler.ensureChannel(context)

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

                val cancelIntent = Intent(context, ScheduledMessageReceiver::class.java).apply {
                    this.action = ScheduledMessageScheduler.ACTION_CANCEL_SCHEDULED
                    putExtra(ScheduledMessageScheduler.EXTRA_USER_ID, userId)
                    putExtra(ScheduledMessageScheduler.EXTRA_SCHEDULED_ID, scheduledId)
                }
                val cancelPending = PendingIntent.getBroadcast(
                    context,
                    notificationId + 1,
                    cancelIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val notification = NotificationCompat.Builder(context, ScheduledMessageScheduler.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle("Scheduled • $chatTitle")
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(openPending)
                    .addAction(0, "Open to send", openPending)
                    .addAction(0, "Cancel", cancelPending)
                    .build()

                notificationManager?.notify(notificationId, notification)
            }

            ScheduledMessageScheduler.ACTION_CANCEL_SCHEDULED -> {
                notificationManager?.cancel(notificationId)
                ScheduledMessageScheduler.cancel(context, scheduledId)
                if (userId.isNotBlank()) {
                    val pendingResult = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            ChatExtrasStore(context.applicationContext)
                                .deleteScheduledMessage(userId, scheduledId)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }
        }
    }
}
