package com.mjbvilhena.lagoon

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.preview.PreviewFetchResult
import com.mjbvilhena.lagoon.domain.preview.PreviewFetcher
import com.mjbvilhena.lagoon.ui.LauncherActivity
import com.mjbvilhena.lagoon.ui.VaultSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class PreviewSkipScreenTest {
    @Test
    @Config(sdk = [28], application = TokenPreviewApplication::class)
    fun aTokenLookingLinkShowsFogAndThePromptWithoutFetching() {
        val home = launchHome()
        click(home, "example.com")
        val shown = texts(home)
        assertTrue(descriptions(home).contains("Preview"))
        assertTrue(shown.contains("Enable the preview for this link?"))
        assertTrue(shown.contains("Yes"))
        assertTrue(shown.contains("No"))
        assertFalse(shown.any { it.contains("placeholder") })
        assertEquals(0, vault(home).previewFetchCount())
        val fog =
            home.window.decorView
                .findAll<View>()
                .first { it.contentDescription == "Preview" }
        assertTrue(fog !is TextView)
        assertEquals(0, vault(home).previewFetchCount())
    }

    @Test
    @Config(sdk = [28], application = TokenPreviewApplication::class)
    fun yesRunsOneFetch() {
        val home = launchHome()
        click(home, "example.com")
        click(home, "Yes")
        assertEquals(1, vault(home).previewFetchCount())
    }

    @Test
    @Config(sdk = [28], application = TokenPreviewApplication::class)
    fun noKeepsTheFogAndFetchPreviewRunsLater() {
        val home = launchHome()
        click(home, "example.com")
        click(home, "No")
        assertEquals(0, vault(home).previewFetchCount())
        assertTrue(descriptions(home).contains("Preview"))
        assertFalse(texts(home).contains("Enable the preview for this link?"))
        assertTrue(texts(home).contains("Fetch preview"))
        click(home, "Fetch preview")
        assertEquals(1, vault(home).previewFetchCount())
    }

    @Test
    @Config(sdk = [28], application = TokenPreviewApplication::class)
    fun leavingWithoutAnAnswerDoesNotFetch() {
        val home = launchHome()
        click(home, "example.com")
        home.onBackPressed()
        assertEquals(0, vault(home).previewFetchCount())
        click(home, "example.com")
        assertTrue(descriptions(home).contains("Preview"))
        assertEquals(0, vault(home).previewFetchCount())
    }

    @Test
    @Config(sdk = [28], application = SensitivePreviewApplication::class)
    fun aSensitiveItemNeverFetchesAPreview() {
        val home = launchHome()
        click(home, "SecretTitleQQ")
        assertEquals(0, vault(home).previewFetchCount())
        assertFalse(texts(home).contains("Enable the preview for this link?"))
        assertFalse(texts(home).contains("Fetch preview"))
    }

    private fun launchHome(): LauncherActivity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()

    private fun vault(activity: Activity): VaultSession = (activity.application as LagoonApplication).vault

    private fun click(
        activity: Activity,
        label: String,
    ) {
        buttons(activity)
            .first { view ->
                view.text.contains(label) || view.contentDescription == label
            }.performClick()
    }

    private fun buttons(activity: Activity): List<Button> = activity.window.decorView.findAll()

    private fun texts(activity: Activity): List<String> =
        activity.window.decorView
            .findAll<TextView>()
            .map { it.text.toString() }

    private fun descriptions(activity: Activity): List<String> =
        activity.window.decorView
            .findAll<View>()
            .mapNotNull { it.contentDescription?.toString() }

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

class TokenPreviewApplication : LagoonApplication() {
    override fun newVault(): VaultSession {
        val store = ItemStore(openInMemoryVault(this))
        store.save(
            createItem(
                ids = ItemIds(store.usedIds()),
                type = ItemType.LINK,
                title = "example.com",
                body = "",
                now = 5_000L,
                draw = { "token-link" },
                sourceUrl = "https://example.com/reset?access_token=abc",
                sourceDomain = "example.com",
                foggyPreview = true,
            ),
        )
        return RoomVaultSession(
            store,
            readyTestKeys(),
            previewFetcher = OkPreviewFetcher,
        )
    }
}

class SensitivePreviewApplication : LagoonApplication() {
    override fun newVault(): VaultSession {
        val store = ItemStore(openInMemoryVault(this))
        store.save(
            createItem(
                ids = ItemIds(store.usedIds()),
                type = ItemType.LINK,
                title = "SecretTitleQQ",
                body = "hidden",
                now = 5_000L,
                draw = { "secret-link" },
                sourceUrl = "https://example.com/reset?access_token=abc",
                sensitive = true,
                foggyPreview = true,
            ),
        )
        return RoomVaultSession(
            store,
            readyTestKeys(),
            sensitiveUnlocked = true,
            previewFetcher = OkPreviewFetcher,
        )
    }
}

private object OkPreviewFetcher : PreviewFetcher {
    override fun fetch(url: String): PreviewFetchResult = PreviewFetchResult(ok = true, finalUrl = url)
}
