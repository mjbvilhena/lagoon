package com.mjbvilhena.lagoon.ui

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.RESTORE
import com.mjbvilhena.lagoon.domain.item.SENSITIVE
import com.mjbvilhena.lagoon.domain.item.TRASH
import com.mjbvilhena.lagoon.domain.item.trashActionAllowed
import com.mjbvilhena.lagoon.domain.item.trashRow
import java.time.Instant
import java.time.ZoneId

/**
 * Trash is opened from Settings. Restore is the only row action.
 * Screenshots of Trash are blocked while it is shown.
 */
class TrashActivity : Activity() {
    private var openId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyScreenshotPolicy(protectContent = true, appLockEnabled = vault().appLockEnabled())
        showList()
    }

    override fun onResume() {
        super.onResume()
        applyScreenshotPolicy(protectContent = true, appLockEnabled = vault().appLockEnabled())
        if (openId == null) {
            showList()
        }
    }

    @Deprecated("Back from a read-only trash row returns to the Trash list.")
    override fun onBackPressed() {
        if (openId != null) {
            openId = null
            showList()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    private fun showList() {
        openId = null
        val vault = vault()
        val now = Instant.now().toEpochMilli()
        val column = column()
        column.addView(label(TRASH))
        vault.trash(now).forEach { item -> column.addView(trashEntry(item, now)) }
        setContentView(scroll(column))
    }

    private fun trashEntry(
        item: Item,
        now: Long,
    ): LinearLayout {
        val row = trashRow(item, now, vault().sensitiveUnlocked(), typeName(item.type))
        val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val visible =
            if (row.sensitiveNeutral) {
                listOfNotNull(SENSITIVE, row.typeLabel + " · " + SENSITIVE, row.daysLabel).joinToString("\n")
            } else {
                listOfNotNull(row.typeLabel + " · " + row.title, row.daysLabel).joinToString("\n")
            }
        line.addView(
            action(visible) { openReadOnly(item.id.value) }.apply {
                contentDescription = if (row.sensitiveNeutral) SENSITIVE else row.title
            },
        )
        line.addView(action(RESTORE) { restore(item.id.value) })
        return line
    }

    private fun restore(id: String) {
        val item = vault().item(id) ?: return showList()
        if (!trashActionAllowed(item, vault().sensitiveUnlocked())) {
            return
        }
        vault().restore(id, Instant.now().toEpochMilli())
        showList()
    }

    private fun openReadOnly(id: String) {
        val item = vault().item(id) ?: return showList()
        if (!item.inTrash) {
            return showList()
        }
        if (!trashActionAllowed(item, vault().sensitiveUnlocked())) {
            return
        }
        openId = id
        val content = vault().detail(id) ?: return showList()
        val column = column()
        column.addView(label(TRASH))
        if (content.shown) {
            column.addView(label(content.title, content.title))
            if (content.body.isNotEmpty()) {
                column.addView(label(content.body))
            }
            content.notes.forEach { note ->
                column.addView(label(note.writtenOn + "\n" + note.text))
            }
            if (content.tags.isNotEmpty()) {
                column.addView(label(content.tags.joinToString(", ")))
            }
            content.attachments.forEach { attachment ->
                column.addView(label(attachment.displayName))
            }
            content.lastSavedAt?.let { column.addView(label(savedDate(it))) }
            content.sourceUrl?.let { column.addView(label(it)) }
            listOfNotNull(content.sourceDomain, content.sendingApp).forEach { source ->
                column.addView(label(source))
            }
            content.ocrText?.let { column.addView(label(it)) }
            when (content.ocrStatus) {
                com.mjbvilhena.lagoon.domain.ocr.OcrStatus.PENDING ->
                    column.addView(label(com.mjbvilhena.lagoon.domain.ocr.OCR_PENDING))
                com.mjbvilhena.lagoon.domain.ocr.OcrStatus.FAILED ->
                    column.addView(label(com.mjbvilhena.lagoon.domain.ocr.OCR_FAILED))
                com.mjbvilhena.lagoon.domain.ocr.OcrStatus.NOT_RECOGNIZED ->
                    column.addView(label(com.mjbvilhena.lagoon.domain.ocr.OCR_NOT_RECOGNIZED))
                else -> Unit
            }
            content.snapshotText?.let { column.addView(label(it)) }
            content.reminder?.let { reminder ->
                column.addView(label("Reminder ${reminder.date} ${"%02d:%02d".format(reminder.hour, reminder.minute)}"))
            }
            content.expiry?.let { column.addView(label("Expiry")) }
        }
        setContentView(scroll(column))
    }

    private fun vault(): VaultSession = (application as VaultHost).vault

    private fun scroll(child: android.view.View): ScrollView = ScrollView(this).apply { addView(child) }

    private fun column(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun label(
        text: String,
        name: String = text,
    ): TextView =
        TextView(this).apply {
            this.text = text
            contentDescription = name
        }

    private fun action(
        name: String,
        onClick: () -> Unit,
    ): Button =
        Button(this).apply {
            text = name
            contentDescription = name
            setOnClickListener { onClick() }
        }

    private fun savedDate(epochMillis: Long): String =
        Instant
            .ofEpochMilli(epochMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .toString()

    private fun typeName(type: ItemType): String =
        when (type) {
            ItemType.LINK -> "Link"
            ItemType.NOTE -> "Note"
            ItemType.IMAGE -> "Image"
            ItemType.PDF -> "PDF"
        }
}
