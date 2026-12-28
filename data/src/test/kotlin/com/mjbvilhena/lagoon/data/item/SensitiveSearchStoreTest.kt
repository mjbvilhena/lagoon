package com.mjbvilhena.lagoon.data.item

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import com.mjbvilhena.lagoon.domain.search.presentSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SensitiveSearchStoreTest {
    @Test
    fun lockedSearchKeepsATagHitNeutralAndDropsTitleBodyOcrAndNote() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = openInMemoryVault(context)
        val store = ItemStore(database)
        store.save(
            createItem(
                ids = ItemIds(store.usedIds()),
                type = ItemType.NOTE,
                title = "SecretTitleQQ",
                body = "SecretBodyQQ",
                now = 1_000L,
                draw = { "secret" },
                notes = listOf(PersonalNote("n1", "2026-11-21", "SecretNoteQQ")),
                tags = listOf("harbortag"),
                sensitive = true,
                ocrText = "SecretOcrQQ",
            ),
        )
        val tag = presentSearch("harbortag", store) as SearchPresentation.Hits
        assertEquals("secret", tag.rows.single().itemId)
        assertTrue(tag.rows.single().sensitiveNeutral)
        assertEquals("Sensitive", tag.rows.single().title)
        assertEquals("", tag.rows.single().snippet)
        assertTrue(presentSearch("SecretTitleQQ", store) is SearchPresentation.Miss)
        assertTrue(presentSearch("SecretBodyQQ", store) is SearchPresentation.Miss)
        assertTrue(presentSearch("SecretOcrQQ", store) is SearchPresentation.Miss)
        assertTrue(presentSearch("SecretNoteQQ", store) is SearchPresentation.Miss)
        val unlocked = presentSearch("SecretTitleQQ", store, sensitiveUnlocked = true) as SearchPresentation.Hits
        assertEquals("SecretTitleQQ", unlocked.rows.single().title)
        assertFalse(unlocked.rows.single().sensitiveNeutral)
        database.close()
    }
}
