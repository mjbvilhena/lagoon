package com.mjbvilhena.lagoon.domain.reminder

import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.LocalSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ReminderTest {
    @Test
    fun aMissingTimeUsesNineInTheGivenZone() {
        val time = resolveReminderTime(null, DEFAULT_REMINDER_TIME)
        assertEquals(ReminderTime(9, 0), time)
        val schedule = reminderSchedule("2026-12-20", time)
        val auckland = ZoneId.of("Pacific/Auckland")
        val utc = ZoneId.of("UTC")
        val aucklandInstant = reminderInstant(schedule, auckland)
        val utcInstant = reminderInstant(schedule, utc)
        val aucklandLocal =
            java.time.Instant
                .ofEpochMilli(aucklandInstant)
                .atZone(auckland)
        assertEquals(LocalDate.of(2026, 12, 20), aucklandLocal.toLocalDate())
        assertEquals(LocalTime.of(9, 0), aucklandLocal.toLocalTime())
        assertTrue(aucklandInstant != utcInstant)
    }

    @Test
    fun aPickedTimeStaysOnTheItem() {
        val picked = ReminderTime(14, 30)
        val time = resolveReminderTime(picked, DEFAULT_REMINDER_TIME)
        assertEquals(picked, time)
        val item = applyReminder(sample(), reminderSchedule("2026-12-20", time), now = 5_000L)
        assertEquals(LocalSchedule("2026-12-20", 14, 30), item.reminder)
        assertEquals(5_000L, item.userEditedAt)
    }

    @Test
    fun anOrdinaryNotificationShowsTheTitleAndASensitiveOneDoesNot() {
        val ordinary = sample().copy(title = "Gate 4B boarding")
        assertEquals("Gate 4B boarding", notificationTitle(ordinary))
        assertEquals("Gate 4B boarding", notificationBody(ordinary))
        val sensitive = ordinary.copy(sensitive = true)
        assertEquals(LAGOON_REMINDER, notificationTitle(sensitive))
        assertEquals(LAGOON_REMINDER, notificationBody(sensitive))
        assertFalse(notificationTitle(sensitive).contains("Gate"))
        assertFalse(notificationBody(sensitive).contains("4B"))
    }

    @Test
    fun noDateNeverPostsAndClearingRemovesTheReminder() {
        val bare = sample()
        assertNull(bare.reminder)
        assertFalse(shouldPostReminder(bare, pendingDelete = false))
        val dated = applyReminder(bare, reminderSchedule("2026-12-20", DEFAULT_REMINDER_TIME), now = 2_000L)
        assertTrue(shouldPostReminder(dated, pendingDelete = false))
        assertFalse(shouldPostReminder(dated, pendingDelete = true))
        val cleared = clearReminder(dated, now = 3_000L)
        assertNull(cleared.reminder)
        assertFalse(shouldPostReminder(cleared, pendingDelete = false))
    }

    @Test
    fun aReminderFollowsTheCurrentLocalZone() {
        val schedule = reminderSchedule("2026-12-20", DEFAULT_REMINDER_TIME)
        val auckland = ZoneId.of("Pacific/Auckland")
        val utc = ZoneId.of("UTC")
        val aucklandLocal =
            java.time.Instant
                .ofEpochMilli(reminderInstant(schedule, auckland))
                .atZone(auckland)
        val utcLocal =
            java.time.Instant
                .ofEpochMilli(reminderInstant(schedule, utc))
                .atZone(utc)
        assertEquals(LocalTime.of(9, 0), aucklandLocal.toLocalTime())
        assertEquals(LocalTime.of(9, 0), utcLocal.toLocalTime())
        assertTrue(reminderInstant(schedule, auckland) != reminderInstant(schedule, utc))
    }

    @Test
    fun aDaylightSavingGapFiresAtTheFirstValidTimeAfterTheGap() {
        val zone = ZoneId.of("America/New_York")
        val schedule = LocalSchedule("2026-03-08", 2, 30)
        val instant = reminderInstant(schedule, zone)
        val local =
            java.time.Instant
                .ofEpochMilli(instant)
                .atZone(zone)
        assertEquals(LocalDate.of(2026, 3, 8), local.toLocalDate())
        assertEquals(LocalTime.of(3, 0), local.toLocalTime())
    }

    @Test
    fun aRepeatedHourFiresOnceAtTheFirstOccurrence() {
        val zone = ZoneId.of("America/New_York")
        val schedule = LocalSchedule("2026-11-01", 1, 30)
        val instant = reminderInstant(schedule, zone)
        val local =
            java.time.Instant
                .ofEpochMilli(instant)
                .atZone(zone)
        assertEquals(LocalDate.of(2026, 11, 1), local.toLocalDate())
        assertEquals(LocalTime.of(1, 30), local.toLocalTime())
        assertEquals(java.time.ZoneOffset.ofHours(-4), local.offset)
        val second =
            java.time.LocalDateTime
                .of(2026, 11, 1, 1, 30)
                .atZone(zone)
                .withLaterOffsetAtOverlap()
                .toInstant()
                .toEpochMilli()
        assertTrue(instant < second)
    }

    @Test
    fun parseAcceptsHourAndMinute() {
        assertEquals(ReminderTime(9, 0), parseReminderTime("09:00"))
        assertEquals(ReminderTime(14, 30), parseReminderTime("14:30"))
        assertNull(parseReminderTime(""))
        assertNull(parseReminderTime("25:00"))
    }

    private fun sample(): Item =
        Item(
            id = ItemId("item"),
            type = ItemType.NOTE,
            title = "Note",
            body = "body",
            sourceUrl = null,
            notes = emptyList(),
            tags = emptyList(),
            sensitive = false,
            createdAt = 1_000L,
            updatedAt = 1_000L,
            userEditedAt = null,
            lastSavedAt = 1_000L,
            inTrash = false,
            trashedAt = null,
            trashChangedAt = null,
            reminder = null,
            expiry = null,
            firedOccurrences = emptySet(),
            sourceDomain = null,
            sendingApp = null,
            ocrText = null,
            snapshotText = null,
            extractedText = null,
            attachments = emptyList(),
            foggyPreview = false,
        )
}
