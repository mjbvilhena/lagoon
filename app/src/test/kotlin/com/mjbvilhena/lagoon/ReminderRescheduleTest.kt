package com.mjbvilhena.lagoon

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.data.reminder.AndroidReminderAlarms
import com.mjbvilhena.lagoon.data.reminder.MemoryReminderSettings
import com.mjbvilhena.lagoon.data.reminder.ReminderNotifier
import com.mjbvilhena.lagoon.data.reminder.ReminderRescheduleReceiver
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.LocalSchedule
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.reminder.occurrenceKey
import com.mjbvilhena.lagoon.domain.vault.Clock
import com.mjbvilhena.lagoon.domain.vault.CommonPasswordList
import com.mjbvilhena.lagoon.domain.vault.DeriveOutcome
import com.mjbvilhena.lagoon.domain.vault.KeyCheck
import com.mjbvilhena.lagoon.domain.vault.KeyWrapper
import com.mjbvilhena.lagoon.domain.vault.PersistedVaultKey
import com.mjbvilhena.lagoon.domain.vault.RetryState
import com.mjbvilhena.lagoon.domain.vault.RootKeyDeriver
import com.mjbvilhena.lagoon.domain.vault.SaltSource
import com.mjbvilhena.lagoon.domain.vault.VaultHeader
import com.mjbvilhena.lagoon.domain.vault.VaultKeySetup
import com.mjbvilhena.lagoon.domain.vault.VaultKeyStore
import com.mjbvilhena.lagoon.domain.vault.VaultPhase
import com.mjbvilhena.lagoon.domain.vault.WrapInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = ReadyVaultApplication::class)
class ReminderRescheduleTest {
    @Test
    fun bootClockTimezoneAndUpdateReceiversRescheduleTheAlarm() {
        val session = futureReminderSession()
        val alarms = alarmManager()
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
        session.refreshReminders()
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)

        val app = app()
        listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        ).forEach { action ->
            ReminderRescheduleReceiver().onReceive(app, Intent(action))
        }
        assertEquals(1, shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.size)
    }

    @Test
    fun aMissedReminderFiresOnceAndIsNotFiredTwice() {
        val dueAt = utc(2026, 12, 1, 9, 0)
        val fixture = dueReminderSession(clock = { dueAt + 1_000L })
        fixture.session.refreshReminders()
        val manager = fixture.context.getSystemService(NotificationManager::class.java)
        assertEquals(1, shadowOf(manager).allNotifications.size)
        assertTrue(occurrenceKey(fixture.reminder) in fixture.session.item(fixture.id)!!.firedOccurrences)
        fixture.session.refreshReminders()
        fixture.session.deliverReminder(fixture.id)
        assertEquals(1, shadowOf(manager).allNotifications.size)
    }

    @Test
    fun aTimezoneChangeThatHasAlreadyPassedTodayFiresOnce() {
        val dueAt = utc(2026, 12, 20, 9, 0)
        val fixture = dueReminderSession(date = "2026-12-20", clock = { dueAt + 3_600_000L })
        fixture.session.refreshReminders()
        val manager = fixture.context.getSystemService(NotificationManager::class.java)
        assertEquals(1, shadowOf(manager).allNotifications.size)
        fixture.session.refreshReminders()
        assertEquals(1, shadowOf(manager).allNotifications.size)
    }

    @Test
    fun pendingDeleteCancelsTheAlarmAndUndoReschedulesIt() {
        val session = futureReminderSession()
        val alarms = alarmManager()
        val id =
            session
                .home()
                .single()
                .id.value
        session.beginDelete(id)
        assertTrue(shadowOf(alarms).scheduledAlarms.isEmpty())
        session.undoDelete(id)
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
        assertFalse(session.item(id)!!.inTrash)
    }

    @Test
    fun undoFiresAReminderThatFellDueInTheUndoWindowOnce() {
        var now = utc(2026, 12, 20, 8, 0)
        val fixture = dueReminderSession(date = "2026-12-20", clock = { now })
        val manager = fixture.context.getSystemService(NotificationManager::class.java)
        fixture.session.beginDelete(fixture.id)
        now = utc(2026, 12, 20, 10, 0)
        fixture.session.undoDelete(fixture.id)
        assertEquals(1, shadowOf(manager).allNotifications.size)
        fixture.session.deliverReminder(fixture.id)
        fixture.session.undoDelete(fixture.id)
        assertEquals(1, shadowOf(manager).allNotifications.size)
    }

    @Test
    fun aNewInstallWithoutTheKeyPostsNothing() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = ItemStore(openInMemoryVault(context))
        val item =
            createItem(
                ItemIds(emptySet()),
                ItemType.NOTE,
                "Ferry",
                "body",
                now = 1_000L,
                draw = { "prekey" },
            ).copy(reminder = LocalSchedule("2026-12-01", 9, 0))
        store.save(item)
        val session =
            RoomVaultSession(
                store,
                setupKeys(),
                clock = { utc(2026, 12, 2, 9, 0) },
                alarms = AndroidReminderAlarms(context),
                reminderSettings = MemoryReminderSettings(),
                notifier = ReminderNotifier(context) { android.content.Intent() },
                zone = { ZoneOffset.UTC },
                thisInstallPosts = { false },
            )
        assertEquals(VaultPhase.SETUP, session.passphrasePhase())
        session.refreshReminders()
        session.deliverReminder("prekey")
        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
        assertTrue(shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.isEmpty())
    }

    @Test
    fun deniedNotificationsSkipAlarmsAndALaterGrantRegistersThem() {
        var allowed = false
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = ItemStore(openInMemoryVault(context))
        val item =
            createItem(
                ItemIds(emptySet()),
                ItemType.NOTE,
                "Ferry",
                "body",
                now = 1_000L,
                draw = { "perm" },
            )
        store.save(item)
        val session =
            RoomVaultSession(
                store,
                readyTestKeys(),
                clock = { utc(2026, 12, 19, 8, 0) },
                alarms = AndroidReminderAlarms(context),
                reminderSettings = MemoryReminderSettings(),
                zone = { ZoneOffset.UTC },
                notificationsAllowed = { allowed },
            )
        session.setReminder("perm", "2026-12-21", null, 2_000L)
        val alarms = context.getSystemService(AlarmManager::class.java)
        assertTrue(shadowOf(alarms).scheduledAlarms.isEmpty())
        allowed = true
        session.refreshReminders()
        assertEquals(1, shadowOf(alarms).scheduledAlarms.size)
    }

    @Test
    fun anInstallThatWasNotPickedDoesNotFireOnBoot() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = ItemStore(openInMemoryVault(context))
        val reminder = LocalSchedule("2026-12-01", 9, 0)
        val item =
            createItem(
                ItemIds(emptySet()),
                ItemType.NOTE,
                "Ferry",
                "body",
                now = 1_000L,
                draw = { "other" },
            ).copy(reminder = reminder)
        store.save(item)
        val session =
            RoomVaultSession(
                store,
                readyTestKeys(),
                clock = { utc(2026, 12, 2, 9, 0) },
                alarms = AndroidReminderAlarms(context),
                reminderSettings = MemoryReminderSettings(),
                notifier = ReminderNotifier(context) { android.content.Intent() },
                zone = { ZoneOffset.UTC },
                thisInstallPosts = { false },
            )
        session.refreshReminders()
        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
        assertTrue(occurrenceKey(reminder) !in session.item("other")!!.firedOccurrences)
    }

    private fun futureReminderSession(): RoomVaultSession {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = ItemStore(openInMemoryVault(context))
        val item =
            createItem(
                ItemIds(emptySet()),
                ItemType.NOTE,
                "Ferry",
                "body",
                now = 1_000L,
                draw = { "future" },
            )
        store.save(item)
        val session =
            RoomVaultSession(
                store,
                readyTestKeys(),
                clock = { utc(2026, 12, 19, 8, 0) },
                alarms = AndroidReminderAlarms(context),
                reminderSettings = MemoryReminderSettings(),
                zone = { ZoneOffset.UTC },
            )
        session.setReminder("future", "2026-12-21", null, 2_000L)
        return session
    }

    private fun dueReminderSession(
        date: String = "2026-12-01",
        clock: () -> Long,
    ): DueFixture {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = ItemStore(openInMemoryVault(context))
        val reminder = LocalSchedule(date, 9, 0)
        val item =
            createItem(
                ItemIds(emptySet()),
                ItemType.NOTE,
                "Ferry times",
                "body",
                now = 1_000L,
                draw = { "due" },
            ).copy(reminder = reminder)
        store.save(item)
        val session =
            RoomVaultSession(
                store,
                readyTestKeys(),
                clock = clock,
                alarms = AndroidReminderAlarms(context),
                reminderSettings = MemoryReminderSettings(),
                notifier = ReminderNotifier(context) { android.content.Intent() },
                zone = { ZoneOffset.UTC },
            )
        return DueFixture(context, session, reminder, "due")
    }

    private fun setupKeys(): VaultKeySetup =
        VaultKeySetup(
            deriver = SetupDeriver(),
            wrapper = SetupWrap(),
            check = SetupCheck(),
            store = SetupStore(),
            passwords = CommonPasswordList { false },
            clock = Clock { 1L },
            salts = SaltSource { ByteArray(16) },
        )

    private fun alarmManager(): AlarmManager = app().getSystemService(AlarmManager::class.java)

    private fun app(): ReadyVaultApplication = ApplicationProvider.getApplicationContext()

    private fun utc(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long =
        java.time.LocalDate
            .of(year, month, day)
            .atTime(hour, minute)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()

    private data class DueFixture(
        val context: android.content.Context,
        val session: RoomVaultSession,
        val reminder: LocalSchedule,
        val id: String,
    )
}

private class SetupDeriver : RootKeyDeriver {
    override fun derive(
        passphrase: ByteArray,
        header: VaultHeader,
    ): DeriveOutcome = DeriveOutcome.AllocationFailed
}

private class SetupWrap : KeyWrapper {
    override fun ensureWrappingKey(): WrapInfo = WrapInfo(true, false, false, false)

    override fun current(): WrapInfo? = null

    override fun wrap(root: ByteArray): ByteArray = root

    override fun unwrap(blob: ByteArray): ByteArray? = null

    override fun deleteWrappingKey() = Unit

    override fun present(): Boolean = false
}

private class SetupCheck : KeyCheck {
    override fun seal(
        root: ByteArray,
        aad: ByteArray,
    ): ByteArray = root

    override fun opens(
        root: ByteArray,
        sealed: ByteArray,
        aad: ByteArray,
    ): Boolean = false
}

private class SetupStore : VaultKeyStore {
    override fun read(): PersistedVaultKey? = null

    override fun write(record: PersistedVaultKey) = Unit

    override fun readRetry(): RetryState = RetryState.CLEAR

    override fun writeRetry(state: RetryState) = Unit

    override fun storedBytes(): List<ByteArray> = emptyList()
}
