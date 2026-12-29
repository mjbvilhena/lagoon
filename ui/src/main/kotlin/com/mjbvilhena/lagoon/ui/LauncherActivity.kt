package com.mjbvilhena.lagoon.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.Spannable
import android.text.SpannableString
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.mjbvilhena.lagoon.domain.item.COPY
import com.mjbvilhena.lagoon.domain.item.EditResult
import com.mjbvilhena.lagoon.domain.item.IN_TRASH
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.NOTHING_SAVED_YET
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.SENSITIVE
import com.mjbvilhena.lagoon.domain.item.TITLE_REQUIRED
import com.mjbvilhena.lagoon.domain.item.UNDO
import com.mjbvilhena.lagoon.domain.item.addNote
import com.mjbvilhena.lagoon.domain.item.homeRow
import com.mjbvilhena.lagoon.domain.preview.FETCH_PREVIEW
import com.mjbvilhena.lagoon.domain.preview.PREVIEW_ASK
import com.mjbvilhena.lagoon.domain.preview.PREVIEW_IMAGE
import com.mjbvilhena.lagoon.domain.preview.PREVIEW_NO
import com.mjbvilhena.lagoon.domain.preview.PREVIEW_YES
import com.mjbvilhena.lagoon.domain.reminder.parseReminderTime
import com.mjbvilhena.lagoon.domain.search.NOTHING_MATCHED
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import com.mjbvilhena.lagoon.domain.search.SearchRow
import com.mjbvilhena.lagoon.domain.search.TextSpan
import com.mjbvilhena.lagoon.domain.share.KEEP_SEPARATE
import com.mjbvilhena.lagoon.domain.share.SAVED_BEFORE
import com.mjbvilhena.lagoon.domain.vault.SETTINGS
import com.mjbvilhena.lagoon.domain.vault.VaultPhase
import java.time.Instant
import java.time.ZoneId

/** Home, detail, edit, and search. It does not request permissions. */
class LauncherActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var screen = Screen.Home
    private var itemId: String? = null
    private var pendingDelete: String? = null
    private var repeatSnackbar = false
    private var searchQuery: String = ""
    private var sensitiveChoice: Boolean = false
    private var editLoadedId: String? = null
    private val confirmDelete =
        Runnable {
            finishPendingDelete()
            if (screen == Screen.Home) {
                showHome()
            }
        }
    private val closeRepeat =
        Runnable {
            finishRepeatSnackbar()
            if (screen == Screen.Home) {
                showHome()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReleaseLogProbe.touch()
        if (vault().passphrasePhase() != VaultPhase.READY) {
            startActivity(Intent(this, PassphraseActivity::class.java))
            finish()
            return
        }
        vault().refreshReminders()
        openFromIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (vault().passphrasePhase() == VaultPhase.READY) {
            openFromIntent(intent)
        }
    }

    private fun openFromIntent(intent: Intent) {
        if (vault().repeatSnackbarOpen()) {
            repeatSnackbar = true
            handler.removeCallbacks(closeRepeat)
            handler.postDelayed(closeRepeat, 8_000L)
        }
        val openId = intent.getStringExtra(OPEN_ITEM_ID)
        if (openId.isNullOrEmpty()) {
            showHome()
        } else {
            showDetail(openId)
        }
    }

    override fun onStop() {
        if (pendingDelete != null) {
            handler.removeCallbacks(confirmDelete)
            finishPendingDelete()
        }
        if (repeatSnackbar) {
            handler.removeCallbacks(closeRepeat)
            finishRepeatSnackbar()
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        if (vault().passphrasePhase() != VaultPhase.READY) {
            return
        }
        when (screen) {
            Screen.Home -> showHome()
            Screen.Search -> showSearch()
            Screen.Detail -> itemId?.let { showDetail(it) }
            Screen.Edit -> Unit
        }
    }

    private fun finishRepeatSnackbar() {
        if (!repeatSnackbar) {
            return
        }
        vault().closeRepeatSnackbar(Instant.now().toEpochMilli())
        repeatSnackbar = false
    }

    private fun finishPendingDelete() {
        vault().confirmDelete(Instant.now().toEpochMilli())
        pendingDelete = null
    }

    private fun showHome() {
        screen = Screen.Home
        val items = vault().home()
        protectSensitiveWindow(sensitiveTitlesShown(items))
        val column = column()
        if (items.isEmpty()) {
            column.addView(label(NOTHING_SAVED_YET))
        }
        items.forEach { item -> column.addView(row(item)) }
        if (pendingDelete != null) {
            column.addView(snackbar())
        }
        if (repeatSnackbar && vault().repeatSnackbarOpen()) {
            column.addView(repeatBar())
        }
        column.addView(action(SEARCH) { showSearch() })
        column.addView(action(SETTINGS) { startActivity(Intent(this, SettingsActivity::class.java)) })
        setContentView(scroll(column))
    }

    private fun showSearch() {
        screen = Screen.Search
        protectSensitiveWindow(searchShowsSensitiveTitles())
        val column = column()
        column.addView(label(SEARCH))
        val results = column()
        val query =
            searchField(searchQuery) { text ->
                searchQuery = text
                fillSearch(results)
            }
        column.addView(query)
        column.addView(results)
        column.addView(action(HOME) { showHome() })
        fillSearch(results)
        setContentView(scroll(column))
        query.requestFocus()
    }

    private fun fillSearch(results: LinearLayout) {
        results.removeAllViews()
        when (val presentation = vault().search(searchQuery)) {
            SearchPresentation.Home -> {
                val items = vault().home()
                protectSensitiveWindow(sensitiveTitlesShown(items))
                if (items.isEmpty()) {
                    results.addView(label(NOTHING_SAVED_YET))
                }
                items.forEach { item -> results.addView(row(item)) }
            }
            SearchPresentation.Miss -> {
                protectSensitiveWindow(false)
                results.addView(label(NOTHING_MATCHED))
            }
            is SearchPresentation.Hits -> {
                protectSensitiveWindow(presentation.rows.any { hit -> sensitiveTitleVisible(hit.itemId) })
                presentation.rows.forEach { row -> results.addView(hit(row)) }
            }
        }
    }

    @Deprecated("Activity back returns to the home list from search, detail, and edit.")
    override fun onBackPressed() {
        if (screen == Screen.Home) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        } else {
            showHome()
        }
    }

    private fun showDetail(id: String) {
        if (pendingDelete != null) {
            handler.removeCallbacks(confirmDelete)
            finishPendingDelete()
        }
        screen = Screen.Detail
        itemId = id
        editLoadedId = null
        val item = vault().item(id)
        if (item == null || item.inTrash) {
            return showHome()
        }
        val content = vault().detail(id) ?: return showHome()
        protectSensitiveWindow(item.sensitive && content.shown)
        val column = column()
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
            content.sourceUrl?.let { url ->
                column.addView(label(url))
                column.addView(action("Open") { openUrl(url) })
            }
            listOfNotNull(content.sourceDomain, content.sendingApp).forEach { source ->
                column.addView(label(source))
            }
            content.ocrText?.let { text ->
                column.addView(selectable(text))
                column.addView(action(COPY) { copyText(text) })
            }
            when (content.ocrStatus) {
                com.mjbvilhena.lagoon.domain.ocr.OcrStatus.PENDING ->
                    column.addView(label(com.mjbvilhena.lagoon.domain.ocr.OCR_PENDING))
                com.mjbvilhena.lagoon.domain.ocr.OcrStatus.FAILED -> {
                    column.addView(label(com.mjbvilhena.lagoon.domain.ocr.OCR_FAILED))
                    column.addView(
                        action(com.mjbvilhena.lagoon.domain.ocr.OCR_RETRY) {
                            vault().retryOcr(id)
                            showDetail(id)
                        },
                    )
                }
                com.mjbvilhena.lagoon.domain.ocr.OcrStatus.NOT_RECOGNIZED ->
                    column.addView(label(com.mjbvilhena.lagoon.domain.ocr.OCR_NOT_RECOGNIZED))
                else -> Unit
            }
            content.snapshotText?.let { column.addView(label(it)) }
            content.reminder?.let { reminder ->
                column.addView(label("Reminder ${reminder.date} ${"%02d:%02d".format(reminder.hour, reminder.minute)}"))
            }
            content.expiry?.let { column.addView(label("Expiry")) }
            if (content.foggyPreview) {
                column.addView(foggyPreview())
            }
            if (content.askEnablePreview) {
                column.addView(label(PREVIEW_ASK, PREVIEW_ASK))
                column.addView(
                    action(PREVIEW_YES) {
                        vault().confirmPreview(id, Instant.now().toEpochMilli())
                        showDetail(id)
                    },
                )
                column.addView(
                    action(PREVIEW_NO) {
                        vault().declinePreview(id)
                        showDetail(id)
                    },
                )
            }
            if (content.showFetchPreview) {
                column.addView(
                    action(FETCH_PREVIEW) {
                        vault().fetchPreview(id, Instant.now().toEpochMilli())
                        showDetail(id)
                    },
                )
            }
            column.addView(action("Edit") { showEdit(id) })
            column.addView(action("Delete") { delete(id) })
        }
        vault().sensitiveNotice()?.let { notice ->
            column.addView(label(notice, notice))
        }
        setContentView(scroll(column))
    }

    private fun showEdit(id: String) {
        screen = Screen.Edit
        val item = vault().item(id) ?: return showHome()
        if (item.sensitive && !vault().sensitiveUnlocked()) {
            return showDetail(id)
        }
        protectSensitiveWindow(item.sensitive)
        val column = column()
        val title = namedField(item.title, "Title")
        val body = namedField(item.body, "Body")
        val noteFields = item.notes.map { note -> note to namedField(note.text, "Why it matters") }
        val added = namedField("", "Why it matters")
        val tags = namedField(item.tags.joinToString(", "), "Tags")
        if (editLoadedId != id) {
            sensitiveChoice = item.sensitive
            editLoadedId = id
        }
        itemId = id
        val reminderDate = namedField(item.reminder?.date.orEmpty(), "Reminder date")
        val reminderTime =
            namedField(
                item.reminder?.let { "%02d:%02d".format(it.hour, it.minute) }.orEmpty(),
                "Reminder time",
            )
        column.addView(title)
        column.addView(body)
        noteFields.forEach { (_, field) -> column.addView(field) }
        column.addView(added)
        column.addView(tags)
        column.addView(
            action(SENSITIVE) {
                sensitiveChoice = !sensitiveChoice
            }.apply {
                contentDescription = SENSITIVE
            },
        )
        column.addView(label("Reminder or expiry"))
        column.addView(reminderDate)
        column.addView(reminderTime)
        column.addView(
            action("Clear reminder") {
                vault().clearReminder(id, Instant.now().toEpochMilli())
                showDetail(id)
            },
        )
        val error = label("")
        column.addView(error)
        column.addView(
            action("Save") {
                val today =
                    Instant
                        .now()
                        .atZone(ZoneId.systemDefault())
                        .toLocalDate()
                        .toString()
                val notes = notesFrom(item.notes, noteFields, added.text.toString(), today)
                when (
                    vault().edit(
                        id,
                        title.text.toString(),
                        body.text.toString(),
                        notes,
                        tags.text
                            .toString()
                            .split(',')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() },
                        Instant.now().toEpochMilli(),
                    )
                ) {
                    is EditResult.Saved -> {
                        vault().setSensitive(id, sensitiveChoice, Instant.now().toEpochMilli())
                        val date = reminderDate.text.toString().trim()
                        val now = Instant.now().toEpochMilli()
                        if (date.isEmpty()) {
                            if (item.reminder != null) {
                                vault().clearReminder(id, now)
                            }
                        } else {
                            val picked = parseReminderTime(reminderTime.text.toString())
                            vault().setReminder(id, date, picked, now)
                            askNotificationPermissionOnFirstReminder()
                        }
                        showDetail(id)
                    }
                    EditResult.TitleRequired -> {
                        error.text = TITLE_REQUIRED
                        error.contentDescription = TITLE_REQUIRED
                    }
                }
            },
        )
        setContentView(scroll(column))
    }

    private fun askNotificationPermissionOnFirstReminder() {
        if (Build.VERSION.SDK_INT < 33) {
            return
        }
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            return
        }
        if (vault().notificationPermissionAsked()) {
            return
        }
        vault().markNotificationPermissionAsked()
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_REQUEST)
    }

    private fun delete(id: String) {
        vault().beginDelete(id)
        pendingDelete = id
        handler.removeCallbacks(confirmDelete)
        handler.postDelayed(confirmDelete, 8_000L)
        showHome()
    }

    private fun snackbar(): LinearLayout {
        val bar = rowLayout()
        bar.addView(label(IN_TRASH))
        bar.addView(
            action(UNDO) {
                pendingDelete?.let { vault().undoDelete(it) }
                pendingDelete = null
                handler.removeCallbacks(confirmDelete)
                showHome()
            },
        )
        return bar
    }

    private fun repeatBar(): LinearLayout {
        val bar = rowLayout()
        bar.addView(label(SAVED_BEFORE))
        bar.addView(
            action(UNDO) {
                vault().undoRepeatUpdate()
                repeatSnackbar = false
                handler.removeCallbacks(closeRepeat)
                showHome()
            },
        )
        bar.addView(
            action(KEEP_SEPARATE) {
                val today =
                    Instant
                        .now()
                        .atZone(ZoneId.systemDefault())
                        .toLocalDate()
                        .toString()
                vault().keepRepeatSeparate(Instant.now().toEpochMilli(), today)
                repeatSnackbar = false
                handler.removeCallbacks(closeRepeat)
                showHome()
            },
        )
        return bar
    }

    private fun hit(row: SearchRow): Button {
        if (row.sensitiveNeutral) {
            val item = vault().item(row.itemId)
            val type = item?.let { typeName(it.type) }.orEmpty()
            val visible = listOf(SENSITIVE, "$type · $SENSITIVE").joinToString("\n")
            return action(visible) { showDetail(row.itemId) }.apply {
                contentDescription = SENSITIVE
            }
        }
        val spoken = if (row.snippet.isEmpty()) row.title else row.title + "\n" + row.snippet
        return action(spoken) { showDetail(row.itemId) }.apply {
            text = highlighted(row)
            contentDescription = spoken
        }
    }

    private fun row(item: Item): Button {
        val presented =
            homeRow(
                item,
                vault().sensitiveUnlocked(),
                typeName(item.type),
                savedDate(item.lastSavedAt),
                sourceOf(item),
            )
        val meta =
            listOfNotNull(presented.typeLabel, presented.savedDate, presented.source)
                .joinToString(" · ")
        val mark = if (presented.sensitiveNeutral) SENSITIVE else presented.title
        val visible = listOfNotNull(mark, meta, presented.marker).joinToString("\n")
        return action(visible) { showDetail(item.id.value) }.apply {
            contentDescription = if (presented.sensitiveNeutral) SENSITIVE else item.title
        }
    }

    private fun sensitiveTitlesShown(items: List<Item>): Boolean = vault().sensitiveUnlocked() && items.any { it.sensitive }

    private fun sensitiveTitleVisible(id: String): Boolean {
        val item = vault().item(id) ?: return false
        return item.sensitive && vault().sensitiveUnlocked()
    }

    private fun searchShowsSensitiveTitles(): Boolean {
        if (!vault().sensitiveUnlocked()) {
            return false
        }
        return vault().home().any { it.sensitive }
    }

    private fun notesFrom(
        existing: List<PersonalNote>,
        fields: List<Pair<PersonalNote, EditText>>,
        added: String,
        today: String,
    ): List<PersonalNote> {
        val edited =
            fields.map { (note, field) ->
                note.copy(text = field.text.toString())
            }
        val extra = added.trim()
        return if (extra.isEmpty()) edited else addNote(edited, "note-$today-$extra", today, extra)
    }

    private fun openUrl(url: String) {
        val uri = Uri.parse(url)
        if (uri.scheme != "http" && uri.scheme != "https") {
            return
        }
        startActivity(Intent(Intent.ACTION_VIEW, uri))
    }

    private fun copyText(text: String) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText(COPY, text))
    }

    private fun protectSensitiveWindow(protect: Boolean) {
        applyScreenshotPolicy(protect, vault().appLockEnabled())
    }

    private fun foggyPreview(): View =
        View(this).apply {
            contentDescription = PREVIEW_IMAGE
            minimumHeight = (168 * resources.displayMetrics.density).toInt()
            setBackgroundColor(0xFFD5DDDB.toInt())
        }

    private fun vault(): VaultSession = (application as VaultHost).vault

    private fun scroll(child: View): ScrollView = ScrollView(this).apply { addView(child) }

    private fun column(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun rowLayout(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

    private fun label(
        text: String,
        name: String = text,
    ): TextView =
        TextView(this).apply {
            this.text = text
            contentDescription = name
        }

    private fun selectable(text: String): TextView = label(text).apply { setTextIsSelectable(true) }

    private fun namedField(
        value: String,
        name: String,
    ): EditText =
        EditText(this).apply {
            setText(value)
            hint = name
            contentDescription = name
        }

    private fun searchField(
        value: String,
        onChange: (String) -> Unit,
    ): EditText =
        EditText(this).apply {
            setText(value)
            contentDescription = SEARCH
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            setSelection(text.length)
            addTextChangedListener(
                object : TextWatcher {
                    override fun beforeTextChanged(
                        s: CharSequence?,
                        start: Int,
                        count: Int,
                        after: Int,
                    ) = Unit

                    override fun onTextChanged(
                        s: CharSequence?,
                        start: Int,
                        before: Int,
                        count: Int,
                    ) = Unit

                    override fun afterTextChanged(s: Editable?) {
                        onChange(s?.toString().orEmpty())
                    }
                },
            )
        }

    private fun highlighted(row: SearchRow): SpannableString {
        val text = if (row.snippet.isEmpty()) row.title else row.title + "\n" + row.snippet
        val span = SpannableString(text)
        row.titleSpans.forEach { mark -> applyMark(span, mark) }
        if (row.snippet.isNotEmpty()) {
            val offset = row.title.length + 1
            row.snippetSpans.forEach { mark ->
                applyMark(span, TextSpan(offset + mark.start, offset + mark.end))
            }
        }
        return span
    }

    private fun applyMark(
        span: SpannableString,
        mark: TextSpan,
    ) {
        if (mark.start < 0 || mark.end > span.length || mark.start >= mark.end) {
            return
        }
        span.setSpan(
            BackgroundColorSpan(0xFFFFF3C4.toInt()),
            mark.start,
            mark.end,
            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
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

    private fun sourceOf(item: Item): String? =
        listOfNotNull(item.sourceDomain, item.sendingApp)
            .takeIf {
                it.isNotEmpty()
            }?.joinToString(" · ")

    private fun typeName(type: ItemType): String =
        when (type) {
            ItemType.LINK -> "Link"
            ItemType.NOTE -> "Note"
            ItemType.IMAGE -> "Image"
            ItemType.PDF -> "PDF"
        }

    private enum class Screen { Home, Detail, Edit, Search }

    private companion object {
        const val SEARCH = "Search"
        const val HOME = "Home"
        const val OPEN_ITEM_ID = "itemId"
        const val NOTIFICATION_REQUEST = 34
    }
}
