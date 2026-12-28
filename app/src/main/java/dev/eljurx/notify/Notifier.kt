package dev.eljurx.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import dev.eljurx.ui.AppDestination

internal enum class NotificationCategory(val id: String, val title: String, val destination: AppDestination) {
    MARKS("eljur_marks", "Оценки", AppDestination.MARKS),
    HOMEWORK("eljur_homework", "Домашние задания", AppDestination.HOMEWORK),
    SCHEDULE("eljur_schedule", "Расписание", AppDestination.SCHEDULE),
    MESSAGES("eljur_messages", "Сообщения", AppDestination.MESSAGES),
}

internal object Notifier {
    private const val LEGACY_CHANNEL = "eljur_sync"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val legacy = manager.getNotificationChannel(LEGACY_CHANNEL)
        val channels = NotificationCategory.entries.map { category ->
            NotificationChannel(
                category.id, category.title, legacy?.importance ?: NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                if (legacy != null) {
                    setSound(legacy.sound, legacy.audioAttributes)
                    enableVibration(legacy.shouldVibrate())
                    enableLights(legacy.shouldShowLights())
                    lockscreenVisibility = legacy.lockscreenVisibility
                }
            }
        }
        manager.createNotificationChannels(channels)
    }

    fun notify(context: Context, category: NotificationCategory, id: Int, title: String, text: String) {
        val intent = PendingIntent.getActivity(
            context, id, category.destination.intent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, category.id)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(intent)
            .build()
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.areNotificationsEnabled()) {
            try {
                manager.notify(category.id, id, notification)
            } catch (_: SecurityException) {
                // Permission was revoked after checking it.
            }
        }
    }
}
