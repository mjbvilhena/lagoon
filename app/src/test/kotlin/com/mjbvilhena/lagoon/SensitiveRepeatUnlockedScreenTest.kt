package com.mjbvilhena.lagoon

import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.share.ShareOutcome
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = SensitiveRepeatUnlockedApplication::class)
class SensitiveRepeatUnlockedScreenTest {
    @Test
    fun afterUnlockThePickerShowsTheTitle() {
        val app = ApplicationProvider.getApplicationContext<SensitiveRepeatUnlockedApplication>()
        val picker = app.vault.receiveShare(share(), 5_000L, "2026-12-19")
        val rows = (picker as ShareOutcome.ChooseItem).rows
        assertTrue(rows.none { it.sensitiveNeutral })
        assertTrue(rows.any { it.title == "SecretTitleQQ" })
    }

    private fun share(): ShareInput =
        ShareInput(
            mimeType = "text/plain",
            text = "https://example.com/secret",
            subject = null,
            streamScheme = null,
            streamAuthority = null,
            streamSizeBytes = null,
            sendingApp = null,
            ownFileProviderAuthorities = emptySet(),
        )
}
