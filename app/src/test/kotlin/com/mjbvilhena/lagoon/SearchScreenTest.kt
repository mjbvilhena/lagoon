package com.mjbvilhena.lagoon

import android.app.Activity
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import com.mjbvilhena.lagoon.domain.item.DetailContent
import com.mjbvilhena.lagoon.domain.item.EditResult
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.reminder.DEFAULT_REMINDER_TIME
import com.mjbvilhena.lagoon.domain.reminder.ReminderTime
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import com.mjbvilhena.lagoon.domain.search.SearchRow
import com.mjbvilhena.lagoon.domain.search.TextSpan
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.vault.VaultPhase
import com.mjbvilhena.lagoon.ui.LauncherActivity
import com.mjbvilhena.lagoon.ui.PassphraseStep
import com.mjbvilhena.lagoon.ui.VaultSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SearchScreenTest {
    @Test
    @Config(sdk = [28], application = ReadyVaultApplication::class)
    fun anEmptyQueryShowsTheHomeListAndAMissIsNotAnError() {
        val share =
            Robolectric
                .buildActivity(
                    com.mjbvilhena.lagoon.ui.ShareTargetActivity::class.java,
                    android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_TEXT, "Spring tide is on Sunday.")
                    },
                ).setup()
                .get()
        assertTrue(texts(share).contains("Saved to Lagoon"))
        val home = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        click(home, "Search")
        assertTrue(texts(home).any { it.contains("Spring tide is on Sunday.") })
        assertTrue(texts(home).none { it == "Nothing matched." })
        val field =
            home.window.decorView
                .findAll<EditText>()
                .first { it.contentDescription == "Search" }
        field.setText("zzzz")
        assertTrue(texts(home).contains("Nothing matched."))
        assertTrue(texts(home).none { it.contains("Spring tide is on Sunday.") })
        field.setText("* \" AND - NEAR")
        assertTrue(texts(home).contains("Nothing matched."))
        field.setText("   ")
        assertTrue(texts(home).any { it.contains("Spring tide is on Sunday.") })
        assertTrue(texts(home).none { it == "Nothing matched." })
    }

    @Test
    @Config(sdk = [28], application = HighlightVaultApplication::class)
    fun theSnippetIsHighlightedAndReadable() {
        val home = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        click(home, "Search")
        val field =
            home.window.decorView
                .findAll<EditText>()
                .first { it.contentDescription == "Search" }
        field.setText("boat")
        val button =
            home.window.decorView.findAll<Button>().first { view ->
                view.contentDescription?.contains("Sunday boat") == true
            }
        assertTrue(button.contentDescription.toString().contains("Sunday boat"))
        val text = button.text as Spanned
        assertTrue(text.getSpans(0, text.length, BackgroundColorSpan::class.java).isNotEmpty())
        assertTrue(text.toString().contains("boat"))
        assertEquals("Search", field.contentDescription)
    }
}

class HighlightVaultApplication : LagoonApplication() {
    override fun newVault(): VaultSession = HighlightSession()
}

private class HighlightSession : VaultSession {
    override fun acceptShare(
        input: ShareInput,
        now: Long,
        today: String,
    ): String = error("unused")

    override fun home(): List<Item> = listOf(sample())

    override fun search(query: String): SearchPresentation {
        if (query.trim().isEmpty()) {
            return SearchPresentation.Home
        }
        if (query.trim() == "boat") {
            return SearchPresentation.Hits(
                listOf(
                    SearchRow(
                        itemId = "ferry",
                        title = "Ferry times",
                        titleSpans = emptyList(),
                        snippet = "Sunday boat",
                        snippetSpans = listOf(TextSpan(7, 11)),
                    ),
                ),
            )
        }
        return SearchPresentation.Miss
    }

    override fun detail(id: String): DetailContent? = null

    override fun edit(
        id: String,
        title: String,
        body: String,
        notes: List<PersonalNote>,
        tags: List<String>,
        now: Long,
    ): EditResult = EditResult.TitleRequired

    override fun item(id: String): Item? = sample()

    override fun beginDelete(id: String) = Unit

    override fun undoDelete(id: String) = Unit

    override fun confirmDelete(now: Long) = Unit

    override fun trash(now: Long): List<Item> = emptyList()

    override fun restore(
        id: String,
        now: Long,
    ): Boolean = false

    override fun expireTrash(now: Long) = Unit

    override fun sensitiveUnlocked(): Boolean = false

    override fun setReminder(
        id: String,
        date: String,
        picked: ReminderTime?,
        now: Long,
    ): Boolean = false

    override fun clearReminder(
        id: String,
        now: Long,
    ) = Unit

    override fun reminderDefault(): ReminderTime = DEFAULT_REMINDER_TIME

    override fun setReminderDefault(time: ReminderTime) = Unit

    override fun notificationPermissionAsked(): Boolean = false

    override fun markNotificationPermissionAsked() = Unit

    override fun deliverReminder(itemId: String) = Unit

    override fun refreshReminders() = Unit

    override fun passphrasePhase(): VaultPhase = VaultPhase.READY

    override fun preparePassphrase() = Unit

    override fun setupHardwareWarning(): Boolean = false

    override fun settingsHardwareWarning(): Boolean = false

    override fun memoryRefused(): Boolean = false

    override fun acceptPassphrase(passphrase: String): PassphraseStep = PassphraseStep("", true)

    override fun unlockPassphrase(passphrase: String): PassphraseStep = PassphraseStep("", true)

    override fun declinePassphrase(): String = ""

    override fun newEmptyVault(): String = ""

    private fun sample(): Item =
        Item(
            id = ItemId("ferry"),
            type = ItemType.NOTE,
            title = "Ferry times",
            body = "Sunday boat",
            sourceUrl = null,
            notes = emptyList(),
            tags = emptyList(),
            sensitive = false,
            createdAt = 1L,
            updatedAt = 1L,
            userEditedAt = null,
            lastSavedAt = 1L,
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

private fun click(
    activity: Activity,
    label: String,
) {
    val button =
        activity.window.decorView.findAll<Button>().first { view ->
            view.text.contains(label) || view.contentDescription == label
        }
    button.performClick()
}

private fun texts(activity: Activity): List<String> =
    activity.window.decorView
        .findAll<TextView>()
        .map { it.text.toString() }

private inline fun <reified T : View> View.findAll(): List<T> {
    val found = ArrayList<T>()
    val pending = ArrayDeque<View>()
    pending.add(this)
    while (pending.isNotEmpty()) {
        val view = pending.removeFirst()
        if (view is T) {
            found.add(view)
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                pending.add(view.getChildAt(index))
            }
        }
    }
    return found
}
