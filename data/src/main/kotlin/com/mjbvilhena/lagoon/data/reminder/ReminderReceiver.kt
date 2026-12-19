package com.mjbvilhena.lagoon.data.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

interface ReminderHost {
    fun onReminderAlarm(itemId: String)
}

/** Not exported. AlarmManager delivers the item id that was scheduled. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val itemId = intent.getStringExtra(REMINDER_ITEM_ID) ?: return
        val host = context.applicationContext as? ReminderHost ?: return
        host.onReminderAlarm(itemId)
    }
}
