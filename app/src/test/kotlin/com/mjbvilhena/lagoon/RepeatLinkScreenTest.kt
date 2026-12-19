package com.mjbvilhena.lagoon

import android.app.Activity
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.item.moveToTrash
import com.mjbvilhena.lagoon.domain.share.RepeatPreview
import com.mjbvilhena.lagoon.domain.share.SAVED_BEFORE
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.share.ShareOutcome
import com.mjbvilhena.lagoon.ui.LauncherActivity
import com.mjbvilhena.lagoon.ui.ShareTargetActivity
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
@Config(sdk = [28], application = ReadyVaultApplication::class)
class RepeatLinkScreenTest {
    @Test
    fun aNormalisedRepeatUpdatesTheExistingItemAndShowsTheSnackbar() {
        share("https://example.com/tide")
        val first = vault().home().single()
        vault().edit(first.id.value, first.title, "kept body", first.notes, listOf("travel"), 2_000L)
        val outcome = vault().receiveShare(shareInput("http://www.Example.com/tide/?utm_source=news"), 5_000L, "2026-12-19")
        assertTrue(outcome is ShareOutcome.Updated)
        val updated = vault().home().single()
        assertEquals(first.id, updated.id)
        assertEquals("https://example.com/tide", updated.sourceUrl)
        assertEquals("kept body", updated.body)
        assertEquals(listOf("travel"), updated.tags)
        assertEquals(first.createdAt, updated.createdAt)
        assertEquals(maxOf(first.lastSavedAt, 5_000L), updated.lastSavedAt)
        val home = launchRepeat(updated.id.value)
        val shown = texts(home)
        assertTrue(shown.contains(SAVED_BEFORE))
        assertTrue(shown.contains("Undo"))
        assertTrue(shown.contains("Keep separate"))
        val undo =
            home.window.decorView
                .findAll<Button>()
                .first { it.text.toString() == "Undo" }
        val keep =
            home.window.decorView
                .findAll<Button>()
                .first { it.text.toString() == "Keep separate" }
        assertEquals("Undo", undo.contentDescription)
        assertEquals("Keep separate", keep.contentDescription)
    }

    @Test
    fun undoRestoresThePreviousItemAndKeepSeparateStoresASecond() {
        share("https://example.com/tide")
        val first = vault().home().single()
        vault().receiveShare(shareInput("https://example.com/tide?fbclid=1", leftoverNote = "again"), 5_000L, "2026-12-19")
        assertTrue(vault().undoRepeatUpdate())
        val restored = vault().home().single()
        assertEquals(first.id, restored.id)
        assertEquals(first.notes, restored.notes)
        assertEquals(first.lastSavedAt, restored.lastSavedAt)
        vault().receiveShare(shareInput("https://example.com/tide"), 6_000L, "2026-12-19")
        assertTrue(vault().keepRepeatSeparate(6_000L, "2026-12-19"))
        assertEquals(2, vault().home().size)
        assertEquals(first.lastSavedAt, vault().item(first.id.value)!!.lastSavedAt)
    }

    @Test
    fun snackbarCloseKeepsTheUpdateAndAFetchedPreview() {
        share("https://example.com/tide")
        val first = vault().home().single().copy(snapshotText = "old preview")
        // The first save has no snapshot. Seed one through a closed snackbar path after update.
        vault().receiveShare(shareInput("https://example.com/tide"), 5_000L, "2026-12-19")
        vault().supplyRepeatPreview(RepeatPreview(snapshotText = "fetched preview"), 5_500L)
        assertEquals(null, vault().item(first.id.value)!!.snapshotText)
        vault().closeRepeatSnackbar(6_000L)
        assertEquals("fetched preview", vault().item(first.id.value)!!.snapshotText)
        assertFalse(vault().repeatSnackbarOpen())
        assertEquals(1, vault().home().size)
    }

    @Test
    fun twoLiveMatchesOpenThePickerAndDismissSavesANewItem() {
        twoLiveMatches()
        val outcome = vault().receiveShare(shareInput("https://example.com/tide"), 8_000L, "2026-12-19")
        assertTrue(outcome is ShareOutcome.ChooseItem)
        val picker = outcome as ShareOutcome.ChooseItem
        assertEquals(2, picker.rows.size)
        assertFalse(picker.trashed)
        val chosen = picker.rows.first().itemId
        val updated = vault().chooseRepeatItem(chosen, 8_000L, "2026-12-19")
        assertTrue(updated is ShareOutcome.Updated)
        vault().undoRepeatUpdate()
        vault().receiveShare(shareInput("https://example.com/tide"), 9_000L, "2026-12-19")
        vault().dismissRepeatPicker(9_000L, "2026-12-19")
        assertEquals(3, vault().home().size)
    }

    @Test
    fun oneTrashedMatchOffersRestoreAndAcceptKeepsNoteAndTags() {
        share("https://example.com/old-article", leftover = "first note")
        val id =
            vault()
                .home()
                .single()
                .id.value
        trash(id)
        val offer = vault().receiveShare(shareInput("https://example.com/old-article", leftoverNote = "second note"), 7_000L, "2026-12-19")
        assertTrue(offer is ShareOutcome.OfferRestore)
        val before = vault().item(id)!!
        vault().acceptRestoreOffer(7_000L, "2026-12-19")
        val restored = vault().item(id)!!
        assertFalse(restored.inTrash)
        assertEquals(1, vault().home().size)
        assertEquals(before.userEditedAt, restored.userEditedAt)
        assertEquals(before.lastSavedAt, restored.lastSavedAt)
        assertEquals("second note", restored.notes.last().text)
        assertEquals("2026-12-19", restored.notes.last().writtenOn)
        assertEquals("second note", restored.notes.last().text)
    }

    @Test
    fun decliningRestoreSavesANewItemAndLeavesTrash() {
        share("https://example.com/old-article")
        val id =
            vault()
                .home()
                .single()
                .id.value
        trash(id)
        vault().receiveShare(shareInput("https://example.com/old-article"), 7_000L, "2026-12-19")
        vault().declineRestoreOffer(7_000L, "2026-12-19")
        assertEquals(1, vault().home().size)
        assertTrue(vault().item(id)!!.inTrash)
        assertEquals(1, vault().trash(7_000L).size)
    }

    @Test
    fun twoTrashedMatchesOpenThePickerAndDismissLeavesTrash() {
        share("https://example.com/old-article")
        val first =
            vault()
                .home()
                .single()
                .id.value
        trash(first)
        vault().receiveShare(shareInput("https://example.com/old-article"), 7_000L, "2026-12-19")
        vault().declineRestoreOffer(7_000L, "2026-12-19")
        val second =
            vault()
                .home()
                .single()
                .id.value
        trash(second)
        val picker = vault().receiveShare(shareInput("https://example.com/old-article"), 8_000L, "2026-12-19")
        assertTrue(picker is ShareOutcome.ChooseItem)
        assertTrue((picker as ShareOutcome.ChooseItem).trashed)
        assertEquals(2, picker.rows.size)
        val offer = vault().chooseRepeatItem(picker.rows.first().itemId, 8_000L, "2026-12-19")
        assertTrue(offer is ShareOutcome.OfferRestore)
        vault().declineRestoreOffer(8_000L, "2026-12-19")
        assertEquals(1, vault().home().size)
        vault().beginDelete(
            vault()
                .home()
                .single()
                .id.value,
        )
        vault().confirmDelete(8_500L)
        val again = vault().receiveShare(shareInput("https://example.com/old-article"), 9_000L, "2026-12-19")
        assertTrue(again is ShareOutcome.ChooseItem)
        vault().dismissRepeatPicker(9_000L, "2026-12-19")
        assertEquals(1, vault().home().size)
        assertEquals(3, vault().trash(9_000L).size)
    }

    @Test
    fun aLiveMatchIgnoresATrashedTwin() {
        share("https://example.com/tide")
        val live =
            vault()
                .home()
                .single()
                .id.value
        trash(live)
        vault().receiveShare(shareInput("https://example.com/tide"), 7_000L, "2026-12-19")
        vault().declineRestoreOffer(7_000L, "2026-12-19")
        vault().restore(live, 7_500L)
        val outcome = vault().receiveShare(shareInput("https://example.com/tide"), 8_000L, "2026-12-19")
        assertTrue(outcome is ShareOutcome.ChooseItem)
        assertFalse((outcome as ShareOutcome.ChooseItem).trashed)
    }

    @Test
    fun aDifferentOrderIdStoresANewItem() {
        share("https://example.com/order?id=1")
        val outcome = vault().receiveShare(shareInput("https://example.com/order?id=2"), 5_000L, "2026-12-19")
        assertTrue(outcome is ShareOutcome.Told)
        assertEquals(2, vault().home().size)
    }

    @Test
    fun pageTitleFillsWhenEnrichmentReturnsItAndATypedTitleStays() {
        share("https://example.com/notes/1")
        val id =
            vault()
                .home()
                .single()
                .id.value
        vault().applyArrivedTitle(id, 2_000L, pageTitle = "Harbour notes")
        assertEquals("Harbour notes", vault().item(id)!!.title)
        share("https://example.com/notes/2", subject = "Tide")
        val typed = vault().home().first { it.sourceUrl == "https://example.com/notes/2" }
        vault().applyArrivedTitle(typed.id.value, 3_000L, pageTitle = "Should stay")
        assertEquals("Tide", vault().item(typed.id.value)!!.title)
    }

    @Test
    fun leftoverTextYieldsToAPageTitleAndStaysInTheNote() {
        share("See https://example.com/harbour tomorrow")
        val item = vault().home().single()
        assertEquals("See tomorrow", item.title)
        vault().applyArrivedTitle(item.id.value, 2_000L, pageTitle = "Harbour chart")
        val filled = vault().item(item.id.value)!!
        assertEquals("Harbour chart", filled.title)
        assertEquals("See tomorrow", filled.notes.single().text)
    }

    private fun twoLiveMatches() {
        share("https://example.com/tide")
        val first =
            vault()
                .home()
                .single()
                .id.value
        trash(first)
        vault().receiveShare(shareInput("https://example.com/tide"), 7_000L, "2026-12-19")
        vault().declineRestoreOffer(7_000L, "2026-12-19")
        vault().restore(first, 7_500L)
    }

    private fun trash(id: String) {
        vault().beginDelete(id)
        vault().confirmDelete(System.currentTimeMillis())
    }

    private fun share(
        text: String,
        subject: String? = null,
        leftover: String? = null,
    ) {
        val body = if (leftover == null) text else "$leftover $text"
        vault().receiveShare(shareInput(body, subject = subject), System.currentTimeMillis(), "2026-12-19")
    }

    private fun shareInput(
        text: String,
        subject: String? = null,
        leftoverNote: String? = null,
    ): ShareInput {
        val body = if (leftoverNote == null) text else "$leftoverNote $text"
        return ShareInput(
            mimeType = "text/plain",
            text = body,
            subject = subject,
            streamScheme = null,
            streamAuthority = null,
            streamSizeBytes = null,
            sendingApp = null,
            ownFileProviderAuthorities = emptySet(),
        )
    }

    private fun vault(): VaultSession = ApplicationProvider.getApplicationContext<ReadyVaultApplication>().vault

    private fun launchRepeat(itemId: String): LauncherActivity {
        val intent = Intent(ApplicationProvider.getApplicationContext(), LauncherActivity::class.java)
        intent.putExtra("repeatItemId", itemId)
        return Robolectric.buildActivity(LauncherActivity::class.java, intent).setup().get()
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = SensitiveRepeatApplication::class)
class SensitiveRepeatScreenTest {
    @Test
    fun lockedPickersAndTheRestoreOfferAreNeutralUntilUnlock() {
        val app = ApplicationProvider.getApplicationContext<SensitiveRepeatApplication>()
        val picker = app.vault.receiveShare(share("https://example.com/secret"), 5_000L, "2026-12-19")
        assertTrue(picker is ShareOutcome.ChooseItem)
        val rows = (picker as ShareOutcome.ChooseItem).rows
        assertTrue(rows.all { it.sensitiveNeutral })
        assertTrue(rows.all { it.title == "Sensitive" })
        assertTrue(rows.none { it.title.contains("Gate") })
        app.vault.dismissRepeatPicker(5_000L, "2026-12-19")
        val shareUi = launchShare("https://example.com/secret")
        val shown = texts(shareUi)
        assertTrue(shown.contains("Which item?"))
        assertTrue(shown.contains("Sensitive"))
        assertFalse(shown.any { it.contains("SecretTitle") })
    }

    private fun share(url: String): ShareInput =
        ShareInput(
            mimeType = "text/plain",
            text = url,
            subject = null,
            streamScheme = null,
            streamAuthority = null,
            streamSizeBytes = null,
            sendingApp = null,
            ownFileProviderAuthorities = emptySet(),
        )

    private fun launchShare(text: String): ShareTargetActivity {
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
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

class SensitiveRepeatApplication : LagoonApplication() {
    override fun newVault(): VaultSession = sensitiveLive(this, unlocked = false)
}

class SensitiveRepeatUnlockedApplication : LagoonApplication() {
    override fun newVault(): VaultSession = sensitiveLive(this, unlocked = true)
}

class SensitiveRestoreApplication : LagoonApplication() {
    override fun newVault(): VaultSession = sensitiveTrash(this, unlocked = false)
}

class SensitiveRestoreUnlockedApplication : LagoonApplication() {
    override fun newVault(): VaultSession = sensitiveTrash(this, unlocked = true)
}

private fun sensitiveLive(
    app: LagoonApplication,
    unlocked: Boolean,
): VaultSession {
    val store = ItemStore(openInMemoryVault(app))
    store.save(sensitiveLink(store, "secret-a", "SecretTitleQQ", "https://example.com/secret"))
    store.save(sensitiveLink(store, "secret-b", "SecretTitleRR", "https://www.example.com/secret/"))
    return RoomVaultSession(store, readyTestKeys(), sensitiveUnlocked = unlocked)
}

private fun sensitiveTrash(
    app: LagoonApplication,
    unlocked: Boolean,
): VaultSession {
    val store = ItemStore(openInMemoryVault(app))
    val item = sensitiveLink(store, "secret-trash", "SecretTrashTitle", "https://example.com/trashed-secret")
    store.save(item)
    store.save(moveToTrash(item, System.currentTimeMillis() - 1_000L))
    return RoomVaultSession(store, readyTestKeys(), sensitiveUnlocked = unlocked)
}

private fun sensitiveLink(
    store: ItemStore,
    id: String,
    title: String,
    url: String,
) = createItem(
    ids = ItemIds(store.usedIds()),
    type = ItemType.LINK,
    title = title,
    body = "",
    now = 1_000L,
    draw = { id },
    sourceUrl = url,
    sensitive = true,
)
