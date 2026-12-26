package com.mjbvilhena.lagoon.domain.share

import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCaptureTest {
    @Test
    fun aLinkIsStoredWithTheSharedUrlAndTheSameInstant() {
        val saved = store(text = "https://example.com/notes/1") as ShareDecision.Store
        assertEquals(ItemType.LINK, saved.item.type)
        assertEquals("https://example.com/notes/1", saved.item.sourceUrl)
        assertEquals("example.com/notes/1", saved.item.title)
        assertEquals("example.com", saved.item.sourceDomain)
        assertEquals(1_000L, saved.item.createdAt)
        assertEquals(1_000L, saved.item.lastSavedAt)
        assertTrue(saved.item.notes.isEmpty())
        assertEquals(SAVED_TO_LAGOON, "Saved to Lagoon")
    }

    @Test
    fun textBesideAUrlBecomesOnePersonalNoteUnderToday() {
        val saved =
            store(
                text = "See https://example.com/notes/1 tomorrow",
                subject = "Tide",
            ) as ShareDecision.Store
        assertEquals("https://example.com/notes/1", saved.item.sourceUrl)
        assertEquals("Tide", saved.item.title)
        assertEquals(1, saved.item.notes.size)
        assertEquals(
            "2026-11-21",
            saved.item.notes
                .single()
                .writtenOn,
        )
        assertEquals(
            "See tomorrow",
            saved.item.notes
                .single()
                .text,
        )
    }

    @Test
    fun leftoverTextIsTheTitleWhenNoSubjectWasShared() {
        val saved =
            store(text = "See https://example.com/notes/1 tomorrow") as ShareDecision.Store
        assertEquals("See tomorrow", saved.item.title)
        assertEquals(
            "See tomorrow",
            saved.item.notes
                .single()
                .text,
        )
    }

    @Test
    fun aTokenLookingLinkUsesTheHostOnly() {
        val saved =
            store(text = "https://example.com/reset?access_token=abc") as ShareDecision.Store
        assertEquals("example.com", saved.item.title)
        assertTrue(isTokenLooking("https://example.com/reset?access_token=abc"))
        assertTrue(!isTokenLooking("https://example.com/notes/1"))
        assertTrue(!isTokenLooking("https://example.com/how-to-make-sourdough-bread-at-home"))
        assertTrue(!isTokenLooking("https://example.com/how-to-fix-a-leaking-tap-2026"))
    }

    @Test
    fun aDifferentPageStoresASecondLink() {
        val first = store(text = "https://example.com/notes/1") as ShareDecision.Store
        val second = store(text = "https://example.com/notes/2") as ShareDecision.Store
        assertEquals("https://example.com/notes/1", first.item.sourceUrl)
        assertEquals("https://example.com/notes/2", second.item.sourceUrl)
        assertEquals("example.com/notes/1", first.item.title)
        assertEquals("example.com/notes/2", second.item.title)
    }

    @Test
    fun plainTextBecomesANoteAndALongLineIsCutInTheTitleOnly() {
        val text = "a".repeat(130) + "\nrest"
        val saved = store(text = text, mimeType = "text/plain") as ShareDecision.Store
        assertEquals(ItemType.NOTE, saved.item.type)
        assertEquals(120, saved.item.title.length)
        assertEquals(text, saved.item.body)
    }

    @Test
    fun aSubjectIsTheTitle() {
        val saved = store(text = "Spring tide", subject = "Sunday") as ShareDecision.Store
        assertEquals("Sunday", saved.item.title)
        assertEquals("Spring tide", saved.item.body)
    }

    @Test
    fun textThatContainsAUrlFollowsTheLinkRule() {
        val saved =
            store(
                text = "Keep https://example.com/harbour later",
                mimeType = "text/plain",
            ) as ShareDecision.Store
        assertEquals(ItemType.LINK, saved.item.type)
        assertEquals("https://example.com/harbour", saved.item.sourceUrl)
        assertEquals(
            "Keep later",
            saved.item.notes
                .single()
                .text,
        )
    }

    @Test
    fun whitespaceEmptyAndUnsupportedSharesStoreNothing() {
        assertTrue(store(text = "  \n") is ShareDecision.Refuse)
        assertTrue(store(text = null, mimeType = "text/plain") is ShareDecision.Refuse)
        assertTrue(store(text = null, mimeType = "video/mp4") is ShareDecision.Refuse)
        assertEquals(NOTHING_SAVED, "Nothing was saved.")
    }

    @Test
    fun fileUrisAreRefusedForLinkTextImageAndPdf() {
        assertTrue(store(text = "https://example.com", scheme = "file") is ShareDecision.Refuse)
        assertTrue(store(text = "file:///tmp/secret", mimeType = "text/plain") is ShareDecision.Refuse)
        assertTrue(
            store(
                mimeType = "image/jpeg",
                scheme = "file",
                size = 12L,
            ) is ShareDecision.Refuse,
        )
        assertTrue(
            store(
                mimeType = "application/pdf",
                scheme = "FILE",
            ) is ShareDecision.Refuse,
        )
    }

    @Test
    fun lagoonsOwnFileProviderUriIsRefused() {
        assertTrue(
            store(
                text = "https://example.com",
                scheme = "content",
                authority = "com.mjbvilhena.lagoon.fileprovider",
            ) is ShareDecision.Refuse,
        )
        assertTrue(
            store(
                text = "content://com.mjbvilhena.lagoon.fileprovider/cache/share",
                mimeType = "text/plain",
            ) is ShareDecision.Refuse,
        )
        assertTrue(
            store(
                mimeType = "image/png",
                scheme = "content",
                authority = "com.mjbvilhena.lagoon.debug.fileprovider",
                size = 8L,
            ) is ShareDecision.Refuse,
        )
    }

    @Test
    fun anImageOverTwentyMebibytesIsRefusedAtIntake() {
        assertTrue(
            store(
                mimeType = "image/jpeg",
                size = IMAGE_BYTE_CAP + 1,
            ) is ShareDecision.Refuse,
        )
        assertTrue(
            store(
                text = "https://example.com/photo",
                mimeType = "image/jpeg",
                size = IMAGE_BYTE_CAP + 1,
            ) is ShareDecision.Refuse,
        )
        assertTrue(
            store(
                mimeType = "image/jpeg",
                size = null,
            ) is ShareDecision.Refuse,
        )
        assertTrue(
            store(
                mimeType = "image/jpeg",
                size = IMAGE_BYTE_CAP,
            ) is ShareDecision.Refuse,
        )
    }

    @Test
    fun aFileNameIsTheTitleIncludingItsExtension() {
        val saved =
            store(
                mimeType = "image/jpeg",
                size = 12L,
                fileDisplayName = "harbour-shot.jpg",
            ) as ShareDecision.Store
        assertEquals(ItemType.IMAGE, saved.item.type)
        assertEquals("harbour-shot.jpg", saved.item.title)
        val long = "b".repeat(130) + ".png"
        val capped =
            store(
                mimeType = "application/pdf",
                fileDisplayName = long,
            ) as ShareDecision.Store
        assertEquals(ItemType.PDF, capped.item.type)
        assertEquals(long.take(120), capped.item.title)
        val subject =
            store(
                mimeType = "image/png",
                size = 8L,
                subject = "Receipt",
                fileDisplayName = "img.png",
            ) as ShareDecision.Store
        assertEquals("Receipt", subject.item.title)
    }

    @Test
    fun theSendingAppIsKeptWhenThePlatformReportsIt() {
        val saved = store(text = "https://example.com/a", sendingApp = "Messages") as ShareDecision.Store
        assertEquals("Messages", saved.item.sendingApp)
        assertNull((store(text = "https://example.com/a") as ShareDecision.Store).item.sendingApp)
    }

    private fun store(
        text: String? = null,
        subject: String? = null,
        mimeType: String? = "text/plain",
        scheme: String? = null,
        authority: String? = null,
        size: Long? = null,
        sendingApp: String? = null,
        fileDisplayName: String? = null,
    ): ShareDecision {
        val draws = ArrayDeque(listOf("note", "item", "note-2", "item-2"))
        return decideShare(
            ShareInput(
                mimeType = mimeType,
                text = text,
                subject = subject,
                streamScheme = scheme,
                streamAuthority = authority,
                streamSizeBytes = size,
                sendingApp = sendingApp,
                ownFileProviderAuthorities =
                    setOf(
                        "com.mjbvilhena.lagoon.fileprovider",
                        "com.mjbvilhena.lagoon.debug.fileprovider",
                    ),
                fileDisplayName = fileDisplayName,
            ),
            ItemIds(),
            now = 1_000L,
            today = "2026-11-21",
            draw = { draws.removeFirst() },
        )
    }
}
