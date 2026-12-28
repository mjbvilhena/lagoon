package com.mjbvilhena.lagoon.domain.item

/** Setting the sensitive mark is a user edit. */
fun setSensitive(
    item: Item,
    sensitive: Boolean,
    now: Long,
): Item {
    if (item.sensitive == sensitive) {
        return item
    }
    return applyUserEdit(
        item,
        UserFieldEdit(
            title = item.title,
            body = item.body,
            notes = item.notes,
            tags = item.tags,
            reminder = item.reminder,
            expiry = item.expiry,
            attachments = item.attachments,
            sensitive = sensitive,
        ),
        now,
    )
}
