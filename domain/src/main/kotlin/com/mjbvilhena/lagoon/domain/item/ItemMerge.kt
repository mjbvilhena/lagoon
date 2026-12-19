package com.mjbvilhena.lagoon.domain.item

/** One install's copy of an item. Equal clocks use the lower install id. */
data class InstalledItem(
    val item: Item,
    val installId: String,
) {
    init {
        require(installId.isNotEmpty()) { "an install id is not empty" }
    }
}

/**
 * Merge two records of one id by accepted ADR-0002.
 * User fields follow the later [Item.userEditedAt]. In-trash state follows the
 * later [Item.trashChangedAt]. [Item.updatedAt] does not decide trash.
 * A later user edit than [Item.trashChangedAt] then clears trash.
 */
fun mergeItems(
    left: InstalledItem,
    right: InstalledItem,
): Item {
    require(left.item.id == right.item.id) { "a merge keeps one id" }
    val userWinner = laterUserEdit(left, right)
    val trashWinner = laterTrashChange(left, right)
    val systemWinner = laterUpdatedAt(left, right)
    val merged =
        userWinner.item.copy(
            createdAt = minOf(left.item.createdAt, right.item.createdAt),
            updatedAt = maxOf(left.item.updatedAt, right.item.updatedAt),
            userEditedAt = laterNullable(left.item.userEditedAt, right.item.userEditedAt),
            lastSavedAt = mergeLastSaved(left.item.lastSavedAt, right.item.lastSavedAt),
            inTrash = trashWinner.item.inTrash,
            trashedAt = trashWinner.item.trashedAt,
            trashChangedAt = trashWinner.item.trashChangedAt,
            firedOccurrences = mergeFiredOccurrences(left.item.firedOccurrences, right.item.firedOccurrences),
            sourceDomain = systemWinner.item.sourceDomain,
            sendingApp = systemWinner.item.sendingApp,
            ocrText = systemWinner.item.ocrText,
            snapshotText = systemWinner.item.snapshotText,
            extractedText = systemWinner.item.extractedText,
            foggyPreview = systemWinner.item.foggyPreview,
        )
    return clearTrashAfterMerge(merged, userWinner.installId, trashWinner.installId)
}

/**
 * A system write on one side does not move trash or [Item.userEditedAt].
 * The other side's trash record still merges by [Item.trashChangedAt].
 */
fun mergeSystemWrite(
    current: InstalledItem,
    incoming: InstalledItem,
): Item = mergeItems(current, incoming)

private fun laterUserEdit(
    left: InstalledItem,
    right: InstalledItem,
): InstalledItem {
    val comparison = compareNullable(left.item.userEditedAt, right.item.userEditedAt)
    return when {
        comparison > 0 -> left
        comparison < 0 -> right
        left.installId <= right.installId -> left
        else -> right
    }
}

private fun laterTrashChange(
    left: InstalledItem,
    right: InstalledItem,
): InstalledItem {
    val comparison = compareNullable(left.item.trashChangedAt, right.item.trashChangedAt)
    return when {
        comparison > 0 -> left
        comparison < 0 -> right
        left.installId <= right.installId -> left
        else -> right
    }
}

private fun laterUpdatedAt(
    left: InstalledItem,
    right: InstalledItem,
): InstalledItem =
    when {
        left.item.updatedAt > right.item.updatedAt -> left
        left.item.updatedAt < right.item.updatedAt -> right
        left.installId <= right.installId -> left
        else -> right
    }

private fun clearTrashAfterMerge(
    item: Item,
    userInstallId: String,
    trashInstallId: String,
): Item {
    val edited = item.userEditedAt ?: return item
    val changed = item.trashChangedAt ?: return item
    if (!item.inTrash) {
        return item
    }
    val clears =
        when {
            edited > changed -> true
            edited < changed -> false
            else -> userInstallId < trashInstallId
        }
    return if (clears) item.copy(inTrash = false, trashedAt = null) else item
}

private fun laterNullable(
    left: Long?,
    right: Long?,
): Long? =
    when {
        left == null -> right
        right == null -> left
        else -> maxOf(left, right)
    }

private fun compareNullable(
    left: Long?,
    right: Long?,
): Int =
    when {
        left == null && right == null -> 0
        left == null -> -1
        right == null -> 1
        else -> left.compareTo(right)
    }
