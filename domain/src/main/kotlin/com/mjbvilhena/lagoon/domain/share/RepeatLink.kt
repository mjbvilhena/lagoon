package com.mjbvilhena.lagoon.domain.share

import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.SENSITIVE
import com.mjbvilhena.lagoon.domain.item.applySystemWrite
import com.mjbvilhena.lagoon.domain.item.markRepeatShare
import com.mjbvilhena.lagoon.domain.item.restoreFromTrash

const val SAVED_BEFORE = "Saved before, added to existing"

const val KEEP_SEPARATE = "Keep separate"

const val WHICH_ITEM = "Which item?"

const val DECLINE_RESTORE = "Decline"

data class RepeatMatches(
    val live: List<Item>,
    val trashed: List<Item>,
)

sealed class RepeatRoute {
    data object StoreNew : RepeatRoute()

    data class UpdateOne(
        val item: Item,
    ) : RepeatRoute()

    data class PickLive(
        val items: List<Item>,
    ) : RepeatRoute()

    data class OfferRestore(
        val item: Item,
    ) : RepeatRoute()

    data class PickTrashed(
        val items: List<Item>,
    ) : RepeatRoute()
}

data class PickerRow(
    val itemId: String,
    val typeLabel: String,
    val title: String,
    val sensitiveNeutral: Boolean,
)

data class RestoreOffer(
    val itemId: String,
    val title: String,
    val sensitiveNeutral: Boolean,
)

data class RepeatPreview(
    val snapshotText: String? = null,
    val extractedText: String? = null,
    val foggyPreview: Boolean? = null,
)

fun matchRepeat(
    items: List<Item>,
    url: String,
): RepeatMatches {
    val live = ArrayList<Item>()
    val trashed = ArrayList<Item>()
    items.forEach { item ->
        if (!sameNormalisedUrl(item.sourceUrl, url)) {
            return@forEach
        }
        if (item.inTrash) {
            trashed.add(item)
        } else {
            live.add(item)
        }
    }
    return RepeatMatches(live = live, trashed = trashed)
}

/**
 * Live matches win. Trashed matches are ignored when any live item matches.
 * One live match updates. Two or more live matches ask. With no live match,
 * one trashed match offers restore and two or more trashed matches ask.
 */
fun routeRepeat(matches: RepeatMatches): RepeatRoute =
    when {
        matches.live.size == 1 -> RepeatRoute.UpdateOne(matches.live.single())
        matches.live.size > 1 -> RepeatRoute.PickLive(matches.live)
        matches.trashed.size == 1 -> RepeatRoute.OfferRestore(matches.trashed.single())
        matches.trashed.size > 1 -> RepeatRoute.PickTrashed(matches.trashed)
        else -> RepeatRoute.StoreNew
    }

fun pickerRow(
    item: Item,
    sensitiveUnlocked: Boolean,
    typeLabel: String,
): PickerRow {
    val locked = item.sensitive && !sensitiveUnlocked
    return PickerRow(
        itemId = item.id.value,
        typeLabel = typeLabel,
        title = if (locked) SENSITIVE else item.title,
        sensitiveNeutral = locked,
    )
}

fun restoreOffer(
    item: Item,
    sensitiveUnlocked: Boolean,
): RestoreOffer {
    val locked = item.sensitive && !sensitiveUnlocked
    return RestoreOffer(
        itemId = item.id.value,
        title = if (locked) SENSITIVE else item.title,
        sensitiveNeutral = locked,
    )
}

fun unionTags(
    existing: List<String>,
    incoming: List<String>,
): List<String> {
    val seen = existing.map { it.lowercase() }.toMutableSet()
    val union = existing.toMutableList()
    incoming.forEach { tag ->
        if (seen.add(tag.lowercase())) {
            union.add(tag)
        }
    }
    return union
}

/**
 * Ordinary repeat update. The stored source URL stays the first one.
 * Existing text is not overwritten. Tags are unioned. The new note is
 * appended. Last-saved moves. Created stays. Preview and snapshot stay
 * until a fetch supplies them and the snackbar has closed.
 */
fun updateExistingLink(
    existing: Item,
    incoming: Item,
    now: Long,
    today: String,
    ids: ItemIds,
    draw: () -> String,
): Item {
    val appended = appendShareNotes(existing.notes, incoming.notes, today, ids, draw)
    val updated =
        markRepeatShare(existing, now).copy(
            notes = appended,
            tags = unionTags(existing.tags, incoming.tags),
            sourceUrl = existing.sourceUrl,
            title = existing.title,
            body = existing.body,
            snapshotText = existing.snapshotText,
            extractedText = existing.extractedText,
            foggyPreview = existing.foggyPreview,
            createdAt = existing.createdAt,
        )
    return updated
}

/**
 * Accepted restore offer. This is a US-66 restore. The ordinary update does
 * not run: last-saved stays, preview stays, and `userEditedAt` is not set.
 * The new share's note and tags are the explicit exception.
 */
fun acceptRestoreOffer(
    trashed: Item,
    incoming: Item,
    now: Long,
    today: String,
    ids: ItemIds,
    draw: () -> String,
): Item {
    val restored = restoreFromTrash(trashed, now)
    return restored.copy(
        notes = appendShareNotes(restored.notes, incoming.notes, today, ids, draw),
        tags = unionTags(restored.tags, incoming.tags),
        userEditedAt = trashed.userEditedAt,
        lastSavedAt = trashed.lastSavedAt,
        title = trashed.title,
        body = trashed.body,
        sourceUrl = trashed.sourceUrl,
        snapshotText = trashed.snapshotText,
        extractedText = trashed.extractedText,
        foggyPreview = trashed.foggyPreview,
        createdAt = trashed.createdAt,
    )
}

fun applyFetchedPreview(
    item: Item,
    preview: RepeatPreview,
    now: Long,
): Item {
    if (preview.snapshotText == null && preview.extractedText == null && preview.foggyPreview == null) {
        return item
    }
    return applySystemWrite(item, now) { current ->
        current.copy(
            snapshotText = preview.snapshotText ?: current.snapshotText,
            extractedText = preview.extractedText ?: current.extractedText,
            foggyPreview = preview.foggyPreview ?: current.foggyPreview,
        )
    }
}

private fun appendShareNotes(
    existing: List<PersonalNote>,
    incoming: List<PersonalNote>,
    today: String,
    ids: ItemIds,
    draw: () -> String,
): List<PersonalNote> {
    if (incoming.isEmpty()) {
        return existing
    }
    val added =
        incoming.map { note ->
            PersonalNote(
                id = ids.allocate(draw).value,
                writtenOn = today,
                text = note.text,
            )
        }
    return existing + added
}
