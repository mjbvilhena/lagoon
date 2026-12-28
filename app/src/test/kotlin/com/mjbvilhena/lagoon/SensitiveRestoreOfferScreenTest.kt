package com.mjbvilhena.lagoon

import android.app.Activity
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.share.ShareOutcome
import com.mjbvilhena.lagoon.ui.ShareTargetActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = SensitiveRestoreApplication::class)
class SensitiveRestoreOfferScreenTest {
    @Test
    fun aLockedRestoreOfferIsNeutralAndNamesRestoreAndDecline() {
        val shareUi = launchShare("https://example.com/trashed-secret")
        val shown = texts(shareUi)
        assertTrue(shown.contains("Sensitive"))
        assertFalse(shown.any { it.contains("SecretTrashTitle") })
        assertTrue(shown.contains("Restore"))
        assertTrue(shown.contains("Decline"))
        val app = ApplicationProvider.getApplicationContext<SensitiveRestoreApplication>()
        val offer = app.vault.receiveShare(shareInput(), 6_000L, "2026-12-19")
        val restore = (offer as ShareOutcome.OfferRestore).offer
        assertTrue(restore.sensitiveNeutral)
        assertEquals("Sensitive", restore.title)
    }

    private fun launchShare(text: String): ShareTargetActivity {
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
        return Robolectric.buildActivity(ShareTargetActivity::class.java, intent).setup().get()
    }

    private fun shareInput(): ShareInput =
        ShareInput(
            mimeType = "text/plain",
            text = "https://example.com/trashed-secret",
            subject = null,
            streamScheme = null,
            streamAuthority = null,
            streamSizeBytes = null,
            sendingApp = null,
            ownFileProviderAuthorities = emptySet(),
        )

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
@Config(sdk = [28], application = SensitiveRestoreUnlockedApplication::class)
class SensitiveRestoreOfferUnlockedScreenTest {
    @Test
    fun afterUnlockTheRestoreOfferShowsTheTitle() {
        val app = ApplicationProvider.getApplicationContext<SensitiveRestoreUnlockedApplication>()
        val offer = app.vault.receiveShare(shareInput(), 6_000L, "2026-12-19")
        assertEquals("SecretTrashTitle", (offer as ShareOutcome.OfferRestore).offer.title)
        assertFalse((offer as ShareOutcome.OfferRestore).offer.sensitiveNeutral)
    }

    private fun shareInput(): ShareInput =
        ShareInput(
            mimeType = "text/plain",
            text = "https://example.com/trashed-secret",
            subject = null,
            streamScheme = null,
            streamAuthority = null,
            streamSizeBytes = null,
            sendingApp = null,
            ownFileProviderAuthorities = emptySet(),
        )
}
