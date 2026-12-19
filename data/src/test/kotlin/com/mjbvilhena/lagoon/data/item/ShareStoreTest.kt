package com.mjbvilhena.lagoon.data.item

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.share.ShareDecision
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.share.decideShare
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ShareStoreTest {
    @Test
    fun aSharedLinkAndNoteRoundTripOnTheCurrentSchema() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = openInMemoryVault(context)
        val store = ItemStore(database)
        val ids = ItemIds(store.usedIds())
        val draws = ArrayDeque(listOf("note-1", "link-1", "note-2"))
        val link =
            decideShare(
                ShareInput(
                    mimeType = "text/plain",
                    text = "See https://example.com/harbour tomorrow",
                    subject = "Tide",
                    streamScheme = null,
                    streamAuthority = null,
                    streamSizeBytes = null,
                    sendingApp = "Messages",
                    ownFileProviderAuthorities = emptySet(),
                ),
                ids,
                now = 5_000L,
                today = "2026-12-19",
                draw = { draws.removeFirst() },
            ) as ShareDecision.Store
        store.save(link.item)
        val note =
            decideShare(
                ShareInput(
                    mimeType = "text/plain",
                    text = "Spring tide is on Sunday.",
                    subject = null,
                    streamScheme = null,
                    streamAuthority = null,
                    streamSizeBytes = null,
                    sendingApp = null,
                    ownFileProviderAuthorities = emptySet(),
                ),
                ids,
                now = 6_000L,
                today = "2026-12-19",
                draw = { draws.removeFirst() },
            ) as ShareDecision.Store
        store.save(note.item)

        val loadedLink = store.item(link.item.id)
        val loadedNote = store.item(note.item.id)
        database.close()

        assertEquals(ItemType.LINK, loadedLink?.type)
        assertEquals("https://example.com/harbour", loadedLink?.sourceUrl)
        assertEquals("example.com", loadedLink?.sourceDomain)
        assertEquals("Messages", loadedLink?.sendingApp)
        assertEquals("See tomorrow", loadedLink?.notes?.single()?.text)
        assertEquals("2026-12-19", loadedLink?.notes?.single()?.writtenOn)
        assertEquals(5_000L, loadedLink?.createdAt)
        assertEquals(5_000L, loadedLink?.lastSavedAt)
        assertEquals(ItemType.NOTE, loadedNote?.type)
        assertEquals("Spring tide is on Sunday.", loadedNote?.body)
        assertEquals("Spring tide is on Sunday.", loadedNote?.title)
    }
}
