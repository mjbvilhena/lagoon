package com.mjbvilhena.lagoon

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.data.reminder.AndroidReminderAlarms
import com.mjbvilhena.lagoon.data.reminder.MemoryReminderSettings
import com.mjbvilhena.lagoon.data.reminder.ReminderNotifier
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.reminder.LAGOON_REMINDER
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.ui.LauncherActivity
import com.mjbvilhena.lagoon.ui.SettingsActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = ReadyVaultApplication::class)
class ReminderScreenTest {
    @Test
    fun settingAReminderWithoutATimeUsesTheDefaultAndAsksOnApi33() {
        val date = futureReminderDate()
        val home = savedNote("Ferry times to the island")
        click(home, "Ferry times to the island")
        click(home, "Edit")
        field(home, "Reminder date").setText(date)
        field(home, "Reminder time").setText("")
        click(home, "Save")

        val app = app()
        val item = app.vault.home().single()
        assertEquals(date, item.reminder?.date)
        assertEquals(9, item.reminder?.hour)
        assertEquals(0, item.reminder?.minute)
        assertEquals(9, app.vault.reminderDefault().hour)
        val requested = shadowOf(home).lastRequestedPermission
        assertNotNull(requested)
        assertTrue(requested.requestedPermissions.contains(Manifest.permission.POST_NOTIFICATIONS))
        val alarms = app.getSystemService(AlarmManager::class.java)
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
    }

    @Test
    fun launchDoesNotAskForNotifications() {
        val home = launchHome()
        assertNull(shadowOf(home).lastRequestedPermission)
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            home.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS),
        )
    }

    @Test
    fun aPickedTimeStaysAndALaterDefaultDoesNotMoveIt() {
        val home = savedNote("Gate 4B boarding")
        click(home, "Gate 4B boarding")
        click(home, "Edit")
        field(home, "Reminder date").setText(futureReminderDate(3))
        field(home, "Reminder time").setText("14:30")
        click(home, "Save")
        grantNotifications()

        val settings = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        field(settings, "Reminder default time").setText("10:15")
        click(settings, "Save reminder default")

        val item = app().vault.home().single()
        assertEquals(14, item.reminder?.hour)
        assertEquals(30, item.reminder?.minute)
        assertEquals(10, app().vault.reminderDefault().hour)
        assertEquals(15, app().vault.reminderDefault().minute)
    }

    @Test
    fun denyingNotificationsKeepsTheDateAndSettingsShowsOff() {
        val date = futureReminderDate(4)
        val home = savedNote("Locker note")
        click(home, "Locker note")
        click(home, "Edit")
        field(home, "Reminder date").setText(date)
        click(home, "Save")
        shadowOf(app()).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(app().getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)

        val item = app().vault.home().single()
        assertEquals(date, item.reminder?.date)
        val settings = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        assertTrue(texts(settings).contains("Notifications"))
        assertTrue(texts(settings).contains("Off"))
    }

    @Test
    fun clearingTheDateCancelsTheAlarmAndNoDatePostsNothing() {
        val home = savedNote("Plain note")
        val manager = app().getSystemService(NotificationManager::class.java)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
        app().vault.deliverReminder(
            app()
                .vault
                .home()
                .single()
                .id.value,
        )
        assertTrue(shadowOf(manager).allNotifications.isEmpty())

        click(home, "Plain note")
        click(home, "Edit")
        field(home, "Reminder date").setText(futureReminderDate(5))
        click(home, "Save")
        grantNotifications()
        val alarms = app().getSystemService(AlarmManager::class.java)
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)

        val detail = launchHome()
        click(detail, "Plain note")
        click(detail, "Edit")
        click(detail, "Clear reminder")
        assertNull(
            app()
                .vault
                .home()
                .single()
                .reminder,
        )
        assertTrue(shadowOf(alarms).scheduledAlarms.isEmpty())
    }

    @Test
    fun anOrdinaryAlarmPostsTheTitleAndATapOpensTheItem() {
        val date = futureReminderDate()
        val home = savedNote("Ferry times to the island")
        click(home, "Ferry times to the island")
        click(home, "Edit")
        field(home, "Reminder date").setText(date)
        click(home, "Save")
        grantNotifications()

        val item = app().vault.home().single()
        app().vault.deliverReminder(item.id.value)
        val posted = shadowOf(app().getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals("Ferry times to the island", posted.extras.getString(Notification.EXTRA_TITLE))

        val tap =
            Intent(app(), LauncherActivity::class.java).apply {
                putExtra("itemId", item.id.value)
            }
        val opened = Robolectric.buildActivity(LauncherActivity::class.java, tap).setup().get()
        assertTrue(texts(opened).any { it.contains("Ferry times to the island") })
        assertTrue(texts(opened).any { it.startsWith("Reminder $date") })
    }

    @Test
    fun aSensitiveDeliveryPostsOnlyLagoonReminder() {
        val context = app()
        val store = ItemStore(openInMemoryVault(context))
        val item =
            createItem(
                ItemIds(emptySet()),
                ItemType.NOTE,
                "Locker 19",
                "body",
                now = 1_000L,
                draw = { "lock" },
                sensitive = true,
            )
        store.save(item)
        val session =
            RoomVaultSession(
                store,
                readyTestKeys(),
                alarms = AndroidReminderAlarms(context),
                reminderSettings = MemoryReminderSettings(),
                notifier = ReminderNotifier(context) { item -> reminderTapIntent(context, item) },
            )
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancelAll()
        session.setReminder("lock", futureReminderDate(), null, 2_000L)
        session.deliverReminder("lock")
        val posted = shadowOf(manager).allNotifications.single()
        assertEquals(LAGOON_REMINDER, posted.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(LAGOON_REMINDER, posted.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(Notification.VISIBILITY_PRIVATE, posted.visibility)
        assertEquals(LAGOON_REMINDER, posted.publicVersion.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(LAGOON_REMINDER, posted.publicVersion.extras.getString(Notification.EXTRA_TEXT))
        assertFalse(
            posted.extras
                .getString(Notification.EXTRA_TITLE)
                .orEmpty()
                .contains("Locker"),
        )
        assertFalse(
            posted.extras
                .getString(Notification.EXTRA_TEXT)
                .orEmpty()
                .contains("19"),
        )
        assertFalse(
            posted.publicVersion.extras
                .getString(Notification.EXTRA_TITLE)
                .orEmpty()
                .contains("Locker"),
        )
        assertFalse(
            posted.publicVersion.extras
                .getString(Notification.EXTRA_TEXT)
                .orEmpty()
                .contains("19"),
        )
    }

    private fun futureReminderDate(daysAhead: Long = 2): String =
        LocalDate
            .now(ZoneId.systemDefault())
            .plusDays(daysAhead)
            .toString()

    private fun savedNote(title: String): LauncherActivity {
        app().vault.acceptShare(
            ShareInput(
                mimeType = "text/plain",
                text = title,
                subject = null,
                streamScheme = null,
                streamAuthority = null,
                streamSizeBytes = null,
                sendingApp = null,
                ownFileProviderAuthorities = emptySet(),
            ),
            1_000L,
            "2026-12-19",
        )
        return launchHome()
    }

    private fun grantNotifications() {
        shadowOf(app()).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(app().getSystemService(NotificationManager::class.java)).setNotificationsEnabled(true)
    }

    private fun app(): ReadyVaultApplication = ApplicationProvider.getApplicationContext()

    private fun launchHome(): LauncherActivity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()

    private fun click(
        activity: Activity,
        label: String,
    ) {
        activity.window.decorView
            .findAll<Button>()
            .first { view ->
                view.text.contains(label) || view.contentDescription == label
            }.performClick()
    }

    private fun field(
        activity: Activity,
        name: String,
    ): EditText =
        activity.window.decorView
            .findAll<EditText>()
            .first { it.contentDescription == name }

    private fun texts(activity: Activity): List<String> =
        activity.window.decorView
            .findAll<TextView>()
            .map { it.text.toString() }

    private inline fun <reified T : View> View.findAll(): List<T> {
        val found = ArrayList<T>()
        val pending = ArrayDeque<View>()
        pending.add(this)
        while (pending.isNotEmpty()) {
            val view = pending.removeFirst()
            if (view is T) {
                found.add(view)
            }
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) {
                    pending.add(view.getChildAt(index))
                }
            }
        }
        return found
    }
}
