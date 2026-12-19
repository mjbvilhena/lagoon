package com.mjbvilhena.lagoon.domain.item

/** 30 × 24 hours. Each phone reads the deadline on its own clock. */
const val TRASH_RETENTION_MS: Long = 30L * 24L * 60L * 60L * 1000L

const val TRASH_DAY_MS: Long = 24L * 60L * 60L * 1000L

const val TRASH = "Trash"

const val RESTORE = "Restore"

const val SENSITIVE = "Sensitive"

fun trashDeadline(trashedAt: Long): Long = trashedAt + TRASH_RETENTION_MS

fun trashHasEnded(
    item: Item,
    now: Long,
): Boolean {
    val trashedAt = item.trashedAt ?: return false
    return item.inTrash && now >= trashDeadline(trashedAt)
}

/**
 * Whole days until 30 × 24 hours after [trashedAt], rounded up.
 * After the deadline the row shows no day count and does not show 0.
 */
fun trashDaysLeft(
    trashedAt: Long,
    now: Long,
): Int? {
    val remaining = trashDeadline(trashedAt) - now
    if (remaining <= 0L) {
        return null
    }
    return ((remaining + TRASH_DAY_MS - 1L) / TRASH_DAY_MS).toInt()
}

fun trashItems(items: List<Item>): List<Item> =
    items.filter { it.inTrash }.sortedWith(compareByDescending<Item> { it.trashedAt ?: 0L }.thenBy { it.id.value })

data class TrashRow(
    val itemId: String,
    val typeLabel: String,
    val title: String,
    val sensitiveNeutral: Boolean,
    val daysLeft: Int?,
    val daysLabel: String?,
)

fun trashRow(
    item: Item,
    now: Long,
    sensitiveUnlocked: Boolean,
    typeLabel: String,
): TrashRow {
    val locked = item.sensitive && !sensitiveUnlocked
    val days = item.trashedAt?.let { trashDaysLeft(it, now) }
    return TrashRow(
        itemId = item.id.value,
        typeLabel = typeLabel,
        title = if (locked) SENSITIVE else item.title,
        sensitiveNeutral = locked,
        daysLeft = days,
        daysLabel = days?.let { "$it days left" },
    )
}

/** Opening or restoring a sensitive item from Trash requires the US-37 unlock. */
fun trashActionAllowed(
    item: Item,
    sensitiveUnlocked: Boolean,
): Boolean = !item.sensitive || sensitiveUnlocked
