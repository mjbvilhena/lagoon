package com.mjbvilhena.lagoon.domain.item

data class HomeRow(
    val itemId: String,
    val typeLabel: String,
    val title: String,
    val sensitiveNeutral: Boolean,
    val savedDate: String?,
    val source: String?,
    val marker: String?,
)

/**
 * A locked sensitive home row shows the type and the Sensitive mark only.
 * After the session unlock the title is shown. Unlock is US-37.
 */
fun homeRow(
    item: Item,
    sensitiveUnlocked: Boolean,
    typeLabel: String,
    savedDate: String,
    source: String?,
): HomeRow {
    val locked = item.sensitive && !sensitiveUnlocked
    val marker =
        when {
            locked -> null
            item.reminder != null -> "Reminder"
            item.expiry != null -> "Expiry"
            else -> null
        }
    return HomeRow(
        itemId = item.id.value,
        typeLabel = typeLabel,
        title = if (locked) SENSITIVE else item.title,
        sensitiveNeutral = locked,
        savedDate = if (locked) null else savedDate,
        source = if (locked) null else source,
        marker = marker,
    )
}
