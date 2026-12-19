package com.mjbvilhena.lagoon.domain.reminder

import com.mjbvilhena.lagoon.domain.item.DEFAULT_SCHEDULE_HOUR
import com.mjbvilhena.lagoon.domain.item.DEFAULT_SCHEDULE_MINUTE
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.LocalSchedule
import com.mjbvilhena.lagoon.domain.item.UserFieldEdit
import com.mjbvilhena.lagoon.domain.item.applyUserEdit
import com.mjbvilhena.lagoon.domain.item.localScheduleInstant
import java.time.ZoneId

/** Story copy for a sensitive reminder. Both notification versions use this and nothing else. */
const val LAGOON_REMINDER = "Lagoon reminder"

data class ReminderTime(
    val hour: Int,
    val minute: Int,
) {
    init {
        require(hour in 0..23)
        require(minute in 0..59)
    }

    fun label(): String = "%02d:%02d".format(hour, minute)
}

val DEFAULT_REMINDER_TIME = ReminderTime(DEFAULT_SCHEDULE_HOUR, DEFAULT_SCHEDULE_MINUTE)

/** Ports the data layer implements. Domain code does not touch AlarmManager. */
interface ReminderAlarms {
    fun schedule(
        itemId: String,
        triggerAtMillis: Long,
    )

    fun cancel(itemId: String)
}

interface ReminderSettings {
    fun defaultTime(): ReminderTime

    fun setDefaultTime(time: ReminderTime)

    fun permissionAsked(): Boolean

    fun markPermissionAsked()
}

fun parseReminderTime(raw: String): ReminderTime? {
    val parts = raw.trim().split(':')
    if (parts.size != 2) {
        return null
    }
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) {
        return null
    }
    return ReminderTime(hour, minute)
}

/**
 * A missing picked time uses [defaultTime]. A picked time stays on the item
 * and does not change the Settings default.
 */
fun resolveReminderTime(
    picked: ReminderTime?,
    defaultTime: ReminderTime,
): ReminderTime = picked ?: defaultTime

fun reminderSchedule(
    date: String,
    time: ReminderTime,
): LocalSchedule = LocalSchedule(date, time.hour, time.minute)

fun reminderInstant(
    schedule: LocalSchedule,
    zone: ZoneId,
): Long = localScheduleInstant(schedule, zone)

fun reminderIsDue(
    schedule: LocalSchedule,
    zone: ZoneId,
    now: Long,
): Boolean = reminderInstant(schedule, zone) <= now

fun occurrenceKey(schedule: LocalSchedule): String =
    "reminder:${schedule.date}T${"%02d".format(schedule.hour)}:${"%02d".format(schedule.minute)}"

fun notificationTitle(item: Item): String = if (item.sensitive) LAGOON_REMINDER else item.title

fun notificationBody(item: Item): String = if (item.sensitive) LAGOON_REMINDER else item.title

fun applyReminder(
    item: Item,
    schedule: LocalSchedule,
    now: Long,
): Item =
    applyUserEdit(
        item,
        UserFieldEdit(
            title = item.title,
            body = item.body,
            notes = item.notes,
            tags = item.tags,
            reminder = schedule,
            expiry = null,
            attachments = item.attachments,
            sensitive = item.sensitive,
        ),
        now,
    )

fun clearReminder(
    item: Item,
    now: Long,
): Item =
    applyUserEdit(
        item,
        UserFieldEdit(
            title = item.title,
            body = item.body,
            notes = item.notes,
            tags = item.tags,
            reminder = null,
            expiry = item.expiry,
            attachments = item.attachments,
            sensitive = item.sensitive,
        ),
        now,
    )

fun shouldPostReminder(
    item: Item,
    pendingDelete: Boolean,
): Boolean {
    val reminder = item.reminder ?: return false
    if (item.inTrash || pendingDelete) {
        return false
    }
    return occurrenceKey(reminder) !in item.firedOccurrences
}
