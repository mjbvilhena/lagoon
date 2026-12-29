package com.mjbvilhena.lagoon

import android.app.Activity
import android.content.ClipboardManager
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.data.ocr.MemoryAttachmentBytes
import com.mjbvilhena.lagoon.data.ocr.MemoryOcrAcceptance
import com.mjbvilhena.lagoon.data.ocr.MemoryOcrStatusStore
import com.mjbvilhena.lagoon.data.ocr.RecordingOcrScheduler
import com.mjbvilhena.lagoon.domain.item.AttachmentRef
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.ocr.OcrStatus
import com.mjbvilhena.lagoon.domain.ocr.TextRecognizer
import com.mjbvilhena.lagoon.ui.LauncherActivity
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
@Config(sdk = [28], application = OcrReadyApplication::class)
class OcrScreenTest {
    @Test
    fun saveConfirmationShowsBeforeOcrAndTheItemIsAlreadyListed() {
        val app = ApplicationProvider.getApplicationContext<OcrReadyApplication>()
        app.session.setOcrAccepted(true)
        val share = launchImageShare()
        assertTrue(texts(share).contains("Saved to Lagoon"))
        assertEquals(1, app.vault.home().size)
        assertEquals(
            OcrStatus.PENDING,
            app.session
                .detail(
                    app.vault
                        .home()
                        .single()
                        .id.value,
                )!!
                .ocrStatus,
        )
        assertTrue(app.scheduler.queued.isNotEmpty())
    }

    @Test
    fun recognizedTextCanBeViewedAndCopied() {
        val app = ApplicationProvider.getApplicationContext<OcrReadyApplication>()
        app.session.setOcrAccepted(true)
        launchImageShare()
        val id =
            app.vault
                .home()
                .single()
                .id.value
        app.recognizer.text = "Harbour office"
        app.session.runOcr(id)
        val home = launchHome()
        click(
            home,
            app.vault
                .home()
                .single()
                .title,
        )
        val shown = texts(home)
        assertTrue(shown.contains("Harbour office"))
        click(home, "Copy")
        val clipboard =
            ApplicationProvider
                .getApplicationContext<android.app.Application>()
                .getSystemService(ClipboardManager::class.java)
        assertEquals(
            "Harbour office",
            clipboard.primaryClip
                ?.getItemAt(0)
                ?.text
                .toString(),
        )
    }

    @Test
    fun pendingFailedAndRetryStayOnTheItem() {
        val app = ApplicationProvider.getApplicationContext<OcrReadyApplication>()
        app.session.setOcrAccepted(true)
        launchImageShare()
        val item = app.vault.home().single()
        val home = launchHome()
        click(home, item.title)
        assertTrue(texts(home).contains("pending"))

        app.recognizer.fail = true
        app.session.runOcr(item.id.value)
        val failed = launchHome()
        click(failed, item.title)
        assertTrue(texts(failed).contains("failed"))
        assertTrue(texts(failed).contains("Retry"))
        assertEquals(
            item.id,
            app.vault
                .home()
                .single()
                .id,
        )

        app.recognizer.fail = false
        app.recognizer.text = "after retry"
        click(failed, "Retry")
        app.session.runOcr(item.id.value)
        val again = launchHome()
        click(again, item.title)
        assertTrue(texts(again).contains("after retry"))
    }

    @Test
    fun anImageWithNoTextKeepsTheItemAndInventsNothing() {
        val app = ApplicationProvider.getApplicationContext<OcrReadyApplication>()
        app.session.setOcrAccepted(true)
        launchImageShare()
        val item = app.vault.home().single()
        app.recognizer.text = ""
        app.session.runOcr(item.id.value)
        val stored = app.vault.item(item.id.value)!!
        assertEquals(item.id, stored.id)
        assertTrue(stored.ocrText.isNullOrEmpty())
        val home = launchHome()
        click(home, item.title)
        assertFalse(texts(home).contains("Copy"))
    }

    @Test
    fun productionOcrStaysOffUntilAcceptance() {
        val app = ApplicationProvider.getApplicationContext<OcrReadyApplication>()
        app.session.setOcrAccepted(false)
        launchImageShare()
        val item = app.vault.home().single()
        app.recognizer.text = "should stay off"
        app.session.runOcr(item.id.value)
        assertTrue(
            app.vault
                .item(item.id.value)!!
                .ocrText
                .isNullOrEmpty(),
        )
        assertTrue(app.scheduler.queued.isEmpty())
    }

    @Test
    @Config(sdk = [28], application = OcrSensitiveApplication::class)
    fun lockedSensitiveOcrTextAndStatusStayHidden() {
        val home = launchHome()
        click(home, "Sensitive")
        val shown = texts(home)
        assertFalse(shown.any { it.contains("SecretOcr") })
        assertFalse(shown.contains("pending"))
        assertFalse(shown.contains("failed"))
        assertFalse(shown.contains("Copy"))
    }

    private fun launchImageShare(): ShareTargetActivity {
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, android.net.Uri.parse("content://example/photo.png"))
                putExtra(Intent.EXTRA_SUBJECT, "Harbour photo")
            }
        return Robolectric.buildActivity(ShareTargetActivity::class.java, intent).setup().get()
    }

    private fun launchHome(): LauncherActivity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()

    private fun click(
        activity: Activity,
        label: String,
    ) {
        activity.window.decorView
            .findAll<TextView>()
            .first { it.text.toString() == label || it.contentDescription?.toString() == label }
            .performClick()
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

class OcrReadyApplication : LagoonApplication() {
    internal lateinit var session: RoomVaultSession
    internal lateinit var scheduler: RecordingOcrScheduler
    internal lateinit var recognizer: ToggleRecognizer
    private val bytes = MemoryAttachmentBytes()
    private val acceptance = MemoryOcrAcceptance()
    private val statuses = MemoryOcrStatusStore()

    override fun newVault(): com.mjbvilhena.lagoon.ui.VaultSession {
        scheduler = RecordingOcrScheduler()
        recognizer = ToggleRecognizer()
        session =
            RoomVaultSession(
                store = ItemStore(openInMemoryVault(this)),
                keys = readyTestKeys(),
                inspectShare = { input ->
                    input.copy(
                        streamSizeBytes = input.streamSizeBytes ?: 4L,
                        fileDisplayName = input.fileDisplayName ?: "photo.png",
                    )
                },
                attachments = bytes,
                ocrAcceptance = acceptance,
                ocrStatuses = statuses,
                ocrScheduler = scheduler,
                recognizer = recognizer,
                readShareBytes = { byteArrayOf(1, 2, 3, 4) },
            )
        return session
    }
}

class OcrSensitiveApplication : LagoonApplication() {
    override fun newVault(): com.mjbvilhena.lagoon.ui.VaultSession {
        val store = ItemStore(openInMemoryVault(this))
        store.save(
            createItem(
                ids = ItemIds(store.usedIds()),
                type = ItemType.IMAGE,
                title = "Hidden",
                body = "",
                now = 1L,
                draw = { "hidden" },
                sensitive = true,
                ocrText = "SecretOcr",
                attachments = listOf(AttachmentRef("a1", "secret.jpg")),
            ),
        )
        val statuses = MemoryOcrStatusStore()
        statuses.setStatus("hidden", OcrStatus.PENDING)
        return RoomVaultSession(
            store = store,
            keys = readyTestKeys(),
            ocrStatuses = statuses,
        )
    }
}

internal class ToggleRecognizer : TextRecognizer {
    var text: String = ""
    var fail: Boolean = false

    override fun recognize(image: ByteArray): String {
        if (fail) {
            throw IllegalStateException("recognizer failed")
        }
        return text
    }
}
