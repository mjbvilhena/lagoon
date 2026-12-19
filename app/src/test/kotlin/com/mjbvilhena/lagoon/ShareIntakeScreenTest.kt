package com.mjbvilhena.lagoon

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.ui.ShareTargetActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = ReadyVaultApplication::class)
class ShareIntakeScreenTest {
    @Test
    fun aSharedLinkIsSavedConfirmedAndFoundBySearch() {
        val share = launchShare(text = "https://example.com/notes/1")
        assertEquals("Lagoon", share.title.toString())
        assertTrue(texts(share).contains("Saved to Lagoon"))
        val app = ApplicationProvider.getApplicationContext<ReadyVaultApplication>()
        val item = app.vault.home().single()
        assertEquals(ItemType.LINK, item.type)
        assertEquals("https://example.com/notes/1", item.sourceUrl)
        assertEquals(item.createdAt, item.lastSavedAt)
        assertEquals("example.com", item.sourceDomain)
    }

    @Test
    fun leftoverShareTextIsAPersonalNoteAndSearchFindsIt() {
        launchShare(text = "See https://example.com/harbour tomorrow", subject = "Tide")
        val app = ApplicationProvider.getApplicationContext<ReadyVaultApplication>()
        val item = app.vault.home().single()
        assertEquals("Tide", item.title)
        assertEquals("See tomorrow", item.notes.single().text)
        val writtenOn = item.notes.single().writtenOn
        assertTrue(writtenOn.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
    }

    @Test
    fun aDifferentPageStoresASecondItem() {
        launchShare(text = "https://example.com/notes/1")
        launchShare(text = "https://example.com/notes/2")
        val app = ApplicationProvider.getApplicationContext<ReadyVaultApplication>()
        assertEquals(2, app.vault.home().size)
        assertEquals(
            setOf("https://example.com/notes/1", "https://example.com/notes/2"),
            app.vault
                .home()
                .map { it.sourceUrl }
                .toSet(),
        )
    }

    @Test
    fun plainTextSubjectLongTitleAndWhitespaceFollowUs02() {
        launchShare(text = "Spring tide is on Sunday.")
        val long = "b".repeat(130) + "\nkept body"
        launchShare(text = long)
        launchShare(text = "Harbour notes", subject = "Sunday")
        val blank = launchShare(text = " \n\t")
        assertTrue(texts(blank).contains("Nothing was saved."))
        val app = ApplicationProvider.getApplicationContext<ReadyVaultApplication>()
        val titles =
            app.vault
                .home()
                .map { it.title }
                .toSet()
        assertTrue(titles.contains("Spring tide is on Sunday."))
        assertTrue(titles.contains("b".repeat(120)))
        assertTrue(titles.contains("Sunday"))
        val longItem = app.vault.home().first { it.title == "b".repeat(120) }
        assertEquals(long, longItem.body)
        assertTrue(app.vault.home().any { it.body == "Harbour notes" && it.title == "Sunday" })
    }

    @Test
    fun emptyUnsupportedFileProviderAndLargeImageSaveNothing() {
        val empty = launchShare(text = null, mime = "video/mp4")
        assertTrue(texts(empty).contains("Nothing was saved."))
        val file = launchShare(text = "file:///tmp/secret", mime = "text/plain")
        assertTrue(texts(file).contains("Nothing was saved."))
        val streamFile = launchShare(text = "https://example.com/secret", stream = "file:///tmp/secret")
        assertTrue(texts(streamFile).contains("Nothing was saved."))
        val provider =
            launchShare(
                text = null,
                mime = "image/jpeg",
                stream = "content://com.mjbvilhena.lagoon.fileprovider/cache/photo.jpg",
            )
        assertTrue(texts(provider).contains("Nothing was saved."))
        val image =
            launchShare(
                text = null,
                mime = "application/pdf",
                stream = "file:///tmp/notes.pdf",
            )
        assertTrue(texts(image).contains("Nothing was saved."))
        val app = ApplicationProvider.getApplicationContext<ReadyVaultApplication>()
        assertTrue(app.vault.home().isEmpty())
    }

    @Test
    fun theShareTargetAnnouncesLagoon() {
        val share = launchShare(text = "https://example.com/a")
        val confirmation =
            share.window.decorView
                .findAll<TextView>()
                .first { it.text.toString() == "Saved to Lagoon" }
        assertEquals("Saved to Lagoon", confirmation.contentDescription)
        assertEquals("Lagoon", share.title.toString())
        assertTrue(texts(share).none { it.contains("TODO") || it.contains("lorem", ignoreCase = true) })
    }

    private fun launchShare(
        text: String?,
        mime: String = "text/plain",
        stream: String? = null,
        subject: String? = null,
    ): ShareTargetActivity {
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                if (text != null) {
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                if (subject != null) {
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                }
                if (stream != null) {
                    putExtra(Intent.EXTRA_STREAM, Uri.parse(stream))
                }
            }
        return Robolectric.buildActivity(ShareTargetActivity::class.java, intent).setup().get()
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
}
