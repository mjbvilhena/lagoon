package com.mjbvilhena.lagoon

import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.data.reminder.MemoryReminderSettings
import com.mjbvilhena.lagoon.data.reminder.ReminderNotifier
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.LocalSchedule
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.item.moveToTrash
import com.mjbvilhena.lagoon.domain.item.trashDeadline
import com.mjbvilhena.lagoon.domain.reminder.LAGOON_REMINDER
import com.mjbvilhena.lagoon.domain.reminder.occurrenceKey
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TrashLifecycleTest {
    @Test
    fun confirmDeleteMovesToTrashAndRestoreReturnsHomeAndSearch() {
        val store = store()
        val item = save(store, "note", "Ferry times")
        val session = session(store, clock = { 4_000L })
        session.beginDelete(item.id.value)
        session.confirmDelete(4_000L)
        val trashed = session.item(item.id.value)!!
        assertTrue(trashed.inTrash)
        assertEquals(4_000L, trashed.trashedAt)
        assertEquals(4_000L, trashed.trashChangedAt)
        assertNull(trashed.userEditedAt)
        assertNull(store.tombstone(item.id))
        assertTrue(session.home().isEmpty())
        assertTrue(session.search("Ferry") is SearchPresentation.Miss)
        assertEquals(1, session.trash(4_000L).size)

        assertTrue(session.restore(item.id.value, 5_000L))
        val restored = session.item(item.id.value)!!
        assertFalse(restored.inTrash)
        assertNull(restored.trashedAt)
        assertEquals(5_000L, restored.trashChangedAt)
        assertNull(restored.userEditedAt)
        assertEquals("Ferry times", restored.title)
        assertEquals(1, session.home().size)
        assertTrue(session.trash(5_000L).isEmpty())
        assertNull(store.tombstone(item.id))
    }

    @Test
    fun aSensitiveRestoreKeepsTheMarkAndStaysOutOfSearch() {
        val store = store()
        val item = save(store, "secret", "Gate code", sensitive = true)
        store.save(moveToTrash(item, endedAt = 4_000L))
        val session = session(store, clock = { 5_000L })
        assertFalse(session.sensitiveUnlocked())
        assertFalse(session.restore(item.id.value, 5_000L))
        assertTrue(session.item(item.id.value)!!.inTrash)
        assertTrue(session.item(item.id.value)!!.sensitive)

        val unlocked =
            RoomVaultSession(
                store,
                readyTestKeys(),
                clock = { 5_000L },
                zone = { ZoneOffset.UTC },
                sensitiveUnlocked = true,
            )
        assertTrue(unlocked.restore(item.id.value, 5_000L))
        val restored = unlocked.item(item.id.value)!!
        assertTrue(restored.sensitive)
        assertFalse(restored.inTrash)
        val locked = RoomVaultSession(store, readyTestKeys(), clock = { 5_000L }, zone = { ZoneOffset.UTC })
        assertTrue(locked.search("Gate") is SearchPresentation.Miss)
        assertTrue(unlocked.search("Gate") is SearchPresentation.Hits)
    }

    @Test
    fun expireTrashRemovesTheRowAfterThirtyDays() {
        val store = store()
        val item = save(store, "old", "Expired note")
        store.save(moveToTrash(item, endedAt = 4_000L))
        val session = session(store, clock = { trashDeadline(4_000L) })
        session.expireTrash(trashDeadline(4_000L))
        assertNull(session.item(item.id.value))
        assertEquals(4_000L, store.tombstone(item.id)!!.trashedAt)
        assertTrue(session.trash(trashDeadline(4_000L)).isEmpty())
    }

    @Test
    fun aMissedReminderFiresOnceOnRestoreAndASensitiveOneStaysNeutral() {
        val store = store()
        val reminder = LocalSchedule("2026-12-01", 9, 0)
        val ordinary = save(store, "due", "Ferry times").copy(reminder = reminder)
        store.save(ordinary)
        val dueAt =
            java.time.LocalDate
                .of(2026, 12, 1)
                .atTime(9, 0)
                .toInstant(ZoneOffset.UTC)
                .toEpochMilli()
        store.save(moveToTrash(ordinary, endedAt = dueAt - 1_000L))
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val notifier = ReminderNotifier(app) { android.content.Intent() }
        val session =
            RoomVaultSession(
                store,
                readyTestKeys(),
                clock = { dueAt + 1_000L },
                reminderSettings = MemoryReminderSettings(),
                notifier = notifier,
                zone = { ZoneOffset.UTC },
            )
        assertTrue(session.restore(ordinary.id.value, dueAt + 1_000L))
        val restored = session.item(ordinary.id.value)!!
        assertTrue(occurrenceKey(reminder) in restored.firedOccurrences)
        val manager = app.getSystemService(NotificationManager::class.java)
        assertEquals(1, shadowOf(manager).allNotifications.size)
        session.deliverReminder(ordinary.id.value)
        assertEquals(1, shadowOf(manager).allNotifications.size)

        val secret = save(store, "secret-due", "Gate code", sensitive = true).copy(reminder = reminder)
        store.save(secret)
        store.save(moveToTrash(secret, endedAt = dueAt - 1_000L))
        session.deliverReminder(secret.id.value)
        manager.cancelAll()
        val unlockedRestore = store.restore(secret.id, dueAt + 2_000L)!!
        session.deliverReminder(unlockedRestore.id.value)
        val posted = shadowOf(manager).allNotifications.single()
        assertEquals(LAGOON_REMINDER, posted.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(LAGOON_REMINDER, posted.extras.getString(Notification.EXTRA_TEXT))
        val sensitiveTitle = posted.extras.getString(Notification.EXTRA_TITLE).orEmpty()
        assertFalse(sensitiveTitle.contains("Gate"))
    }

    private fun store(): ItemStore {
        val database = openInMemoryVault(ApplicationProvider.getApplicationContext())
        return ItemStore(database)
    }

    private fun session(
        store: ItemStore,
        clock: () -> Long,
    ): RoomVaultSession = RoomVaultSession(store, readyTestKeys(), clock = clock, zone = { ZoneOffset.UTC })

    private fun save(
        store: ItemStore,
        id: String,
        title: String,
        sensitive: Boolean = false,
    ) = createItem(
        ids = ItemIds(store.usedIds()),
        type = ItemType.NOTE,
        title = title,
        body = title,
        now = 1_000L,
        draw = { id },
        sensitive = sensitive,
    ).also { store.save(it) }
}
