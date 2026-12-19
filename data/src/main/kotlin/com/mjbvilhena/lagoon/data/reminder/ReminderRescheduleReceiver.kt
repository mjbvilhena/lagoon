package com.mjbvilhena.lagoon.data.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

interface ReminderRescheduleHost {
    fun onReminderReschedule()
}

/**
 * Not exported. System broadcasts re-register inexact reminder alarms.
 * [Intent.ACTION_TIME_CHANGED] is also registered at runtime because that
 * action is not delivered to a manifest receiver.
 */
class ReminderRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val action = intent.action ?: return
        if (action !in ACTIONS) {
            return
        }
        val host = context.applicationContext as? ReminderRescheduleHost ?: return
        host.onReminderReschedule()
    }

    companion object {
        val ACTIONS =
            setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
            )
    }
}
