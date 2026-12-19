package com.mjbvilhena.lagoon.data.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.reminder.LAGOON_REMINDER
import com.mjbvilhena.lagoon.domain.reminder.notificationBody
import com.mjbvilhena.lagoon.domain.reminder.notificationTitle

class ReminderNotifier(
    private val context: Context,
    private val tapIntent: (Item) -> Intent,
) {
    fun post(item: Item) {
        ensureChannel()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.notify(item.id.value.hashCode(), notification(item))
    }

    fun cancel(itemId: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(itemId.hashCode())
    }

    fun notification(item: Item): Notification {
        val tap =
            PendingIntent.getActivity(
                context,
                item.id.value.hashCode(),
                tapIntent(item),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val title = notificationTitle(item)
        val body = notificationBody(item)
        val builder =
            Notification
                .Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(tap)
                .setAutoCancel(true)
        if (item.sensitive) {
            val publicVersion =
                Notification
                    .Builder(context, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle(LAGOON_REMINDER)
                    .setContentText(LAGOON_REMINDER)
                    .build()
            builder
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
        } else {
            builder.setVisibility(Notification.VISIBILITY_PUBLIC)
        }
        return builder.build()
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel =
            NotificationChannel(
                CHANNEL,
                "Reminders",
                NotificationManager.IMPORTANCE_DEFAULT,
            )
        channel.lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL = "reminders"
    }
}
