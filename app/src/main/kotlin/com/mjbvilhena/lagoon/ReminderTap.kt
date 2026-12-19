package com.mjbvilhena.lagoon

import android.content.Context
import android.content.Intent
import com.mjbvilhena.lagoon.data.reminder.REMINDER_ITEM_ID
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.ui.LauncherActivity

/** Explicit tap target. The data layer does not name the launcher class. */
fun reminderTapIntent(
    context: Context,
    item: Item,
): Intent =
    Intent(context, LauncherActivity::class.java).apply {
        putExtra(REMINDER_ITEM_ID, item.id.value)
        addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
    }
