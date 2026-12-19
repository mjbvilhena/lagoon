package com.mjbvilhena.lagoon.data.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.mjbvilhena.lagoon.domain.reminder.ReminderAlarms

const val REMINDER_ITEM_ID = "itemId"

/**
 * Inexact idle-capable alarms. Exact alarms stay out of this class.
 */
class AndroidReminderAlarms(
    private val context: Context,
) : ReminderAlarms {
    override fun schedule(
        itemId: String,
        triggerAtMillis: Long,
    ) {
        val manager = context.getSystemService(AlarmManager::class.java)
        manager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pending(itemId),
        )
    }

    override fun cancel(itemId: String) {
        val manager = context.getSystemService(AlarmManager::class.java)
        manager.cancel(pending(itemId))
    }

    private fun pending(itemId: String): PendingIntent {
        val intent =
            Intent(context, ReminderReceiver::class.java).apply {
                setPackage(context.packageName)
                putExtra(REMINDER_ITEM_ID, itemId)
            }
        return PendingIntent.getBroadcast(
            context,
            itemId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

object NoOpReminderAlarms : ReminderAlarms {
    override fun schedule(
        itemId: String,
        triggerAtMillis: Long,
    ) = Unit

    override fun cancel(itemId: String) = Unit
}
