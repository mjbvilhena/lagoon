package com.mjbvilhena.lagoon

import android.app.Activity
import android.content.ClipboardManager
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.ui.LauncherActivity
import com.mjbvilhena.lagoon.ui.ShareTargetActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class BrowseReadEditScreenTest {
    @Test
    @Config(sdk = [28], application = ReadyVaultApplication::class)
    fun anEmptyVaultSaysNothingIsSavedYet() {
        val home = launchHome()
        assertTrue(texts(home).contains("Nothing is saved yet."))
    }

    @Test
    @Config(sdk = [28], application = AllTrashApplication::class)
    fun aVaultWhoseItemsAreAllInTrashSaysNothingIsSavedYet() {
        val home = launchHome()
        val shown = texts(home)
        assertTrue(shown.contains("Nothing is saved yet."))
        assertFalse(shown.any { it.contains("First trashed") })
        assertFalse(shown.any { it.contains("Second trashed") })
    }

    @Test
    @Config(sdk = [28], application = BrowseOrderApplication::class)
    fun homeRowsFollowLastSavedAndHideTrashPreviewAndShowTheMarker() {
        val home = launchHome()
        val titles = rowTitles(home)
        assertEquals(listOf("Saved later", "Created later, saved earlier"), titles)
        val shown = texts(home)
        assertFalse(shown.any { it.contains("Already in trash") })
        assertTrue(shown.any { it.contains("Link") })
        assertTrue(shown.any { it.contains("example.com") })
        assertTrue(shown.any { it.contains("Messages") })
        assertTrue(shown.any { it.contains("Reminder") })
        assertFalse(descriptions(home).contains("Preview"))
        val later = buttons(home).first { it.contentDescription == "Saved later" }
        assertTrue(later.contentDescription.contains("Saved later"))
        val earlier = buttons(home).first { it.contentDescription == "Created later, saved earlier" }
        assertTrue(earlier.contentDescription.contains("Created later, saved earlier"))
    }

    @Test
    @Config(sdk = [28], application = ReadyVaultApplication::class)
    fun aNewSaveBecomesTheFirstHomeRow() {
        launchShare("Older note stays below.")
        launchShare("Newer note is first.")
        val home = launchHome()
        assertEquals(listOf("Newer note is first.", "Older note stays below."), rowTitles(home))
    }

    @Test
    @Config(sdk = [28], application = ReadItemApplication::class)
    fun openingAnOrdinaryItemShowsStoredFieldsAndOmitsEmptyOnes() {
        val home = launchHome()
        click(home, "Harbour chart")
        val shown = texts(home)
        assertTrue(shown.contains("Harbour chart"))
        assertTrue(shown.contains("Sunday boat leaves at 09:00."))
        assertTrue(shown.any { it.contains("2026-11-21") && it.contains("Check the Sunday boat.") })
        assertTrue(shown.contains("travel"))
        assertTrue(shown.contains("chart.pdf"))
        assertTrue(shown.contains("photo.jpg"))
        assertTrue(shown.contains("https://example.com/harbour"))
        assertTrue(shown.contains("Open"))
        assertTrue(shown.contains("example.com"))
        assertTrue(shown.contains("Messages"))
        assertTrue(shown.contains("ocr harbour words"))
        assertTrue(shown.contains("Copy"))
        assertTrue(shown.contains("snapshot harbour words"))
        assertTrue(shown.any { it.startsWith("Reminder 2026-12-21") })
        assertTrue(descriptions(home).contains("Preview"))
        val ocr =
            home.window.decorView
                .findAll<TextView>()
                .first { it.text.toString() == "ocr harbour words" }
        assertTrue(ocr.isTextSelectable)

        click(home, "Copy")
        val clipboard =
            ApplicationProvider
                .getApplicationContext<android.app.Application>()
                .getSystemService(ClipboardManager::class.java)
        assertEquals(
            "ocr harbour words",
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.text
                .toString(),
        )

        click(home, "Open")
        val opened = shadowOf(home).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals("https://example.com/harbour", opened.data.toString())

        val again = launchHome()
        click(again, "Sparse note")
        val sparse = texts(again)
        assertTrue(sparse.contains("Sparse note"))
        assertTrue(sparse.contains("Only a body."))
        assertFalse(sparse.any { it.contains("2026-11-21") })
        assertFalse(sparse.contains("Copy"))
        assertFalse(descriptions(again).contains("Preview"))
        assertFalse(sparse.any { it.startsWith("Reminder") })
        assertFalse(sparse.contains("Open"))
    }

    @Test
    @Config(sdk = [28], application = SensitiveDetailApplication::class)
    fun aLockedSensitiveDetailShowsNoneOfTheStoredFields() {
        val home = launchHome()
        click(home, "Sensitive")
        val shown = texts(home) + descriptions(home)
        SECRET_FIELDS.forEach { secret ->
            assertFalse(secret, shown.any { it.contains(secret) })
        }
        assertFalse(shown.contains("Edit"))
        assertFalse(shown.contains("Copy"))
        assertFalse(shown.contains("Open"))
        assertFalse(flags(home))
    }

    @Test
    @Config(sdk = [28], application = UnlockedSensitiveDetailApplication::class)
    fun anUnlockedSensitiveDetailShowsTheStoredFieldsAndBlocksScreenshots() {
        val home = launchHome()
        click(home, "SecretTitleQQ")
        val shown = texts(home)
        assertTrue(shown.contains("SecretTitleQQ"))
        assertTrue(shown.contains("SecretBodyQQ"))
        assertTrue(shown.any { it.contains("SecretNoteQQ") })
        assertTrue(shown.contains("https://secret.example/hidden"))
        assertTrue(shown.contains("SecretOcrQQ"))
        assertTrue(flags(home))
    }

    @Test
    @Config(sdk = [28], application = DatedNoteApplication::class)
    fun anEditKeepsTheRowInPlaceAndTheDatedNoteSeparator() {
        val home = launchHome()
        assertEquals(listOf("Newer row", "Ferry times"), rowTitles(home))
        click(home, "Ferry times")
        click(home, "Edit")
        field(home, "Title").setText("Ferry times edited")
        field(home, "Body").setText("Sunday boat edited")
        field(home, "Why it matters").setText("Still the Sunday boat.")
        field(home, "Tags").setText("travel, harbour")
        click(home, "Save")

        val detail = texts(home)
        assertTrue(detail.contains("Ferry times edited"))
        assertTrue(detail.contains("Sunday boat edited"))
        assertTrue(detail.any { it.contains("2026-11-21") && it.contains("Still the Sunday boat.") })
        assertTrue(detail.any { it.contains("travel") && it.contains("harbour") })

        val back = launchHome()
        assertEquals(listOf("Newer row", "Ferry times edited"), rowTitles(back))
        val app = ApplicationProvider.getApplicationContext<LagoonApplication>()
        val edited = app.vault.home().first { it.id.value == "ferry" }
        assertEquals(1_000L, edited.createdAt)
        assertEquals(1_000L, edited.lastSavedAt)
        assertEquals(edited.updatedAt, edited.userEditedAt)
        assertEquals(setOf("travel", "harbour"), edited.tags.toSet())
    }

    @Test
    @Config(sdk = [28], application = DatedNoteApplication::class)
    fun addingANoteUsesTodaysDateAndAnEmptyTitleIsRefused() {
        val home = launchHome()
        click(home, "Ferry times")
        click(home, "Edit")
        val extras =
            home.window.decorView
                .findAll<EditText>()
                .filter { it.contentDescription == "Why it matters" }
        extras.last().setText("Added today.")
        click(home, "Save")
        val today =
            Instant
                .now()
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toString()
        val detail = texts(home)
        assertTrue(detail.any { it.contains("2026-11-21") && it.contains("Check the Sunday boat.") })
        assertTrue(detail.any { it.contains(today) && it.contains("Added today.") })

        click(home, "Edit")
        field(home, "Title").setText("")
        click(home, "Save")
        assertTrue(texts(home).contains("A title is required."))
        val stored = ApplicationProvider.getApplicationContext<LagoonApplication>().vault.item("ferry")
        assertEquals("Ferry times", stored?.title)
    }

    private fun launchShare(text: String) {
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
        Robolectric.buildActivity(ShareTargetActivity::class.java, intent).setup().get()
    }

    private fun launchHome(): LauncherActivity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()

    private fun click(
        activity: Activity,
        label: String,
    ) {
        buttons(activity)
            .first { view ->
                view.text.contains(label) || view.contentDescription == label
            }.performClick()
    }

    private fun field(
        activity: Activity,
        name: String,
    ): EditText =
        activity.window.decorView
            .findAll<EditText>()
            .first { it.contentDescription == name }

    private fun rowTitles(activity: Activity): List<String> =
        buttons(activity)
            .mapNotNull { it.contentDescription?.toString() }
            .filter { it != "Search" && it != "Settings" && it != "Copy" && it != "Open" && it != "Edit" && it != "Delete" }

    private fun buttons(activity: Activity): List<Button> = activity.window.decorView.findAll()

    private fun texts(activity: Activity): List<String> =
        activity.window.decorView
            .findAll<TextView>()
            .map { it.text.toString() }

    private fun descriptions(activity: Activity): List<String> =
        activity.window.decorView
            .findAll<View>()
            .mapNotNull { it.contentDescription?.toString() }

    private fun flags(activity: Activity): Boolean = activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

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

    private companion object {
        val SECRET_FIELDS =
            listOf(
                "SecretTitleQQ",
                "SecretBodyQQ",
                "SecretNoteQQ",
                "https://secret.example/hidden",
                "secret.example",
                "SecretAppQQ",
                "secrettag",
                "SecretOcrQQ",
                "SecretSnapshotQQ",
                "SecretFileQQ.pdf",
            )
    }
}
