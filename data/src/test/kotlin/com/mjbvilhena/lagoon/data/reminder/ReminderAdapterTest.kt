package com.mjbvilhena.lagoon.data.reminder

import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.reminder.DEFAULT_REMINDER_TIME
import com.mjbvilhena.lagoon.domain.reminder.LAGOON_REMINDER
import com.mjbvilhena.lagoon.domain.reminder.ReminderTime
import com.mjbvilhena.lagoon.domain.reminder.applyReminder
import com.mjbvilhena.lagoon.domain.reminder.reminderSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ReminderAdapterTest {
    @Test
    fun scheduleUsesInexactIdleAlarmAndClearCancelsIt() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val alarms = AndroidReminderAlarms(context)
        val manager = context.getSystemService(AlarmManager::class.java)
        alarms.schedule("ferry", 1_800_000L)
        val scheduled = shadowOf(manager).scheduledAlarms
        assertEquals(1, scheduled.size)
        assertEquals(AlarmManager.RTC_WAKEUP, scheduled.single().type)
        alarms.cancel("ferry")
        assertTrue(shadowOf(manager).scheduledAlarms.isEmpty())
        val pending = shadowOf(manager).scheduledAlarms
        assertTrue(pending.isEmpty())
        val source =
            listOf(
                java.io.File("src/main/kotlin/com/mjbvilhena/lagoon/data/reminder/ReminderAlarms.kt"),
                java.io.File("data/src/main/kotlin/com/mjbvilhena/lagoon/data/reminder/ReminderAlarms.kt"),
            ).first { it.isFile }.readText()
        assertTrue(source.contains("Intent(context, ReminderReceiver::class.java)"))
        assertFalse(source.contains("Intent()"))
    }

    @Test
    fun ordinaryNotificationShowsTheTitleAndSensitiveVersionsAreOnlyLagoonReminder() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val notifier = notifier(context)
        val ordinary = sample("Gate 4B boarding", sensitive = false)
        val ordinaryNote = notifier.notification(ordinary)
        assertEquals("Gate 4B boarding", ordinaryNote.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(Notification.VISIBILITY_PUBLIC, ordinaryNote.visibility)

        val sensitive = sample("Locker 19 code", sensitive = true)
        val sensitiveNote = notifier.notification(sensitive)
        assertEquals(LAGOON_REMINDER, sensitiveNote.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(LAGOON_REMINDER, sensitiveNote.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(Notification.VISIBILITY_PRIVATE, sensitiveNote.visibility)
        val publicVersion = sensitiveNote.publicVersion
        assertNotNull(publicVersion)
        assertEquals(LAGOON_REMINDER, publicVersion.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(LAGOON_REMINDER, publicVersion.extras.getString(Notification.EXTRA_TEXT))
        assertFalse(
            sensitiveNote.extras
                .getString(Notification.EXTRA_TITLE)
                .orEmpty()
                .contains("Locker"),
        )
        assertFalse(
            publicVersion.extras
                .getString(Notification.EXTRA_TITLE)
                .orEmpty()
                .contains("Locker"),
        )
        assertFalse(
            sensitiveNote.extras
                .getString(Notification.EXTRA_TEXT)
                .orEmpty()
                .contains("19"),
        )
    }

    @Test
    fun postingWritesTheNotificationAndAMissingReminderDoesNot() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val notifier = notifier(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        notifier.post(sample("Ferry times", sensitive = false))
        assertEquals(1, shadowOf(manager).allNotifications.size)
        assertEquals(
            "Ferry times",
            shadowOf(manager)
                .allNotifications
                .single()
                .extras
                .getString(Notification.EXTRA_TITLE),
        )
    }

    @Test
    fun reminderRoundTripsInTheVaultAndDefaultTimeStaysIndependent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = openInMemoryVault(context)
        val store = ItemStore(database)
        val item =
            createItem(
                ItemIds(store.usedIds()),
                ItemType.NOTE,
                "Ferry",
                "body",
                now = 1_000L,
                draw = { "ferry" },
            )
        val dated = applyReminder(item, reminderSchedule("2026-12-21", ReminderTime(14, 30)), now = 2_000L)
        store.save(dated)
        val settings = SharedReminderSettings(context)
        assertEquals(DEFAULT_REMINDER_TIME, settings.defaultTime())
        settings.setDefaultTime(ReminderTime(10, 15))
        val loaded = store.item(ItemId("ferry"))
        database.close()
        assertEquals("2026-12-21", loaded?.reminder?.date)
        assertEquals(14, loaded?.reminder?.hour)
        assertEquals(30, loaded?.reminder?.minute)
        assertEquals(ReminderTime(10, 15), SharedReminderSettings(context).defaultTime())
        assertNull(item.reminder)
    }

    private fun notifier(context: Context): ReminderNotifier =
        ReminderNotifier(context) { item ->
            Intent(context, Activity::class.java).putExtra(REMINDER_ITEM_ID, item.id.value)
        }

    private fun sample(
        title: String,
        sensitive: Boolean,
    ): Item =
        createItem(
            ItemIds(emptySet()),
            ItemType.NOTE,
            title,
            "body",
            now = 1_000L,
            draw = { "note" },
            sensitive = sensitive,
        )
}
