package com.mjbvilhena.lagoon.domain.preview

import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewPolicyTest {
    @Test
    fun aTokenLookingLinkWaitsForConfirmAndBlocksEnrichmentAndSnapshot() {
        val item = link("https://example.com/reset?access_token=abc")
        assertTrue(item.foggyPreview)
        assertFalse(mayAutoFetchPreview(item, PreviewChoice.UNANSWERED, quickAddOpen = false))
        assertFalse(enrichmentMayStart(item, PreviewChoice.UNANSWERED, quickAddOpen = false))
        assertFalse(snapshotMayStart(item, PreviewChoice.UNANSWERED, quickAddOpen = false))
        assertTrue(mayFetchPreview(item, PreviewChoice.CONFIRMED, userRequested = false))
        assertTrue(enrichmentMayStart(item, PreviewChoice.CONFIRMED, quickAddOpen = false))
    }

    @Test
    fun enrichmentWaitsUntilTheQuickAddRowHasClosed() {
        val item = link("https://example.com/notes/1")
        assertFalse(enrichmentMayStart(item, PreviewChoice.UNANSWERED, quickAddOpen = true))
        assertTrue(enrichmentMayStart(item, PreviewChoice.UNANSWERED, quickAddOpen = false))
    }

    @Test
    fun aSensitiveItemIsNeverFetched() {
        val item = link("https://example.com/notes/1").copy(sensitive = true, foggyPreview = true)
        assertFalse(mayAutoFetchPreview(item, PreviewChoice.CONFIRMED, quickAddOpen = false))
        assertFalse(mayFetchPreview(item, PreviewChoice.CONFIRMED, userRequested = true))
        assertFalse(askEnablePreview(item, PreviewChoice.UNANSWERED))
        assertFalse(showFetchPreview(item, PreviewChoice.DECLINED))
    }

    @Test
    fun skippedHostsAndSchemesStartFoggy() {
        assertTrue(previewStartsFoggy("https://127.0.0.1/notes", sensitive = false))
        assertTrue(previewStartsFoggy("https://printer.local/status", sensitive = false))
        assertTrue(previewStartsFoggy("ftp://example.com/a", sensitive = false))
        assertFalse(previewStartsFoggy("https://example.com/notes/1", sensitive = false))
    }

    private fun link(url: String) =
        createItem(
            ids = ItemIds(emptySet()),
            type = ItemType.LINK,
            title = "example.com",
            body = "",
            now = 1_000L,
            draw = { "link-1" },
            sourceUrl = url,
            foggyPreview = previewStartsFoggy(url, sensitive = false),
        )
}
