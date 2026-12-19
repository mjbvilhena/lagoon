package com.mjbvilhena.lagoon.data.reminder

import android.content.Context
import com.mjbvilhena.lagoon.domain.reminder.DEFAULT_REMINDER_TIME
import com.mjbvilhena.lagoon.domain.reminder.ReminderSettings
import com.mjbvilhena.lagoon.domain.reminder.ReminderTime

/** Phone preference for the Settings default time. Item reminders stay in the vault. */
class SharedReminderSettings(
    context: Context,
) : ReminderSettings {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override fun defaultTime(): ReminderTime {
        val hour = prefs.getInt(HOUR, DEFAULT_REMINDER_TIME.hour)
        val minute = prefs.getInt(MINUTE, DEFAULT_REMINDER_TIME.minute)
        return ReminderTime(hour, minute)
    }

    override fun setDefaultTime(time: ReminderTime) {
        prefs
            .edit()
            .putInt(HOUR, time.hour)
            .putInt(MINUTE, time.minute)
            .apply()
    }

    override fun permissionAsked(): Boolean = prefs.getBoolean(ASKED, false)

    override fun markPermissionAsked() {
        prefs.edit().putBoolean(ASKED, true).apply()
    }

    private companion object {
        const val PREFS = "lagoon-reminders"
        const val HOUR = "defaultHour"
        const val MINUTE = "defaultMinute"
        const val ASKED = "permissionAsked"
    }
}

class MemoryReminderSettings : ReminderSettings {
    private var time = DEFAULT_REMINDER_TIME
    private var asked = false

    override fun defaultTime(): ReminderTime = time

    override fun setDefaultTime(time: ReminderTime) {
        this.time = time
    }

    override fun permissionAsked(): Boolean = asked

    override fun markPermissionAsked() {
        asked = true
    }
}
