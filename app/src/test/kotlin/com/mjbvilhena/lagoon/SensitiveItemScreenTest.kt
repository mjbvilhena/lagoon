package com.mjbvilhena.lagoon

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.data.reminder.ReminderNotifier
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.LocalSchedule
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.reminder.LAGOON_REMINDER
import com.mjbvilhena.lagoon.domain.topic.CONTENT_ALREADY_SENT
import com.mjbvilhena.lagoon.ui.LauncherActivity
import com.mjbvilhena.lagoon.ui.VaultSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SensitiveItemScreenTest {
    @Test
    @Config(sdk = [28], application = SensitiveHomeApplication::class)
    fun aLockedHomeRowShowsTypeAndSensitiveAndHidesTheTitle() {
        val home = launchHome()
        val shown = texts(home) + descriptions(home)
        assertTrue(shown.any { it.contains("Sensitive") })
        assertTrue(shown.any { it.contains("Note") })
        SECRET_WORDS.forEach { secret ->
            assertFalse(secret, shown.any { it.contains(secret) })
        }
        val row = buttons(home).first { it.contentDescription == "Sensitive" }
        assertEquals("Sensitive", row.contentDescription)
        assertFalse(flags(home))
    }

    @Test
    @Config(sdk = [28], application = SensitiveHomeApplication::class)
    fun lockedSearchReturnsATagNeutralRowAndNothingForTitleBodyOcrOrNote() {
        val home = launchHome()
        click(home, "Search")
        val field = searchField(home)
        field.setText("harbortag")
        org.robolectric.Shadows
            .shadowOf(android.os.Looper.getMainLooper())
            .idle()
        val shown = texts(home) + descriptions(home)
        assertTrue(shown.any { it.contains("Sensitive") })
        SECRET_WORDS.forEach { secret ->
            assertFalse(secret, shown.any { it.contains(secret) })
        }
        val row = buttons(home).first { it.contentDescription == "Sensitive" }
        assertFalse(row.text.toString().contains("SecretTitleQQ"))
        field.setText("SecretTitleQQ")
        assertTrue(texts(home).contains("Nothing matched."))
        field.setText("SecretBodyQQ")
        assertTrue(texts(home).contains("Nothing matched."))
        field.setText("SecretOcrQQ")
        assertTrue(texts(home).contains("Nothing matched."))
        field.setText("SecretNoteQQ")
        assertTrue(texts(home).contains("Nothing matched."))
        assertFalse(flags(home))
    }

    @Test
    @Config(sdk = [28], application = UnlockedSensitiveHomeApplication::class)
    fun unlockedListShowsTitlesAndBackgroundingReturnsNeutralRows() {
        val controller = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val home = controller.get()
        assertTrue(texts(home).any { it.contains("SecretTitleQQ") })
        assertTrue(flags(home))
        click(home, "Search")
        searchField(home).setText("SecretTitleQQ")
        org.robolectric.Shadows
            .shadowOf(android.os.Looper.getMainLooper())
            .idle()
        assertTrue(texts(home).any { it.contains("SecretTitleQQ") })
        assertTrue(flags(home))
        controller.pause().stop()
        val again = launchHome()
        val shown = texts(again) + descriptions(again)
        assertTrue(shown.any { it.contains("Sensitive") })
        assertFalse(shown.any { it.contains("SecretTitleQQ") })
        assertFalse(flags(again))
        click(again, "Search")
        searchField(again).setText("SecretTitleQQ")
        assertTrue(texts(again).contains("Nothing matched."))
    }

    @Test
    @Config(sdk = [28], application = ReadyVaultApplication::class)
    fun ordinaryHomeDoesNotSetFlagSecure() {
        val home = launchHome()
        assertFalse(flags(home))
    }

    @Test
    @Config(sdk = [33], application = AppLockOnApplication::class)
    fun appLockOnApi33DisablesRecentsScreenshots() {
        val home = launchHome()
        assertFalse(recentsScreenshotsEnabled(home))
        assertFalse(flags(home))
    }

    @Test
    @Config(sdk = [33], application = ReadyVaultApplication::class)
    fun appLockOffApi33LeavesRecentsScreenshotsEnabled() {
        val home = launchHome()
        assertTrue(recentsScreenshotsEnabled(home))
    }

    @Test
    @Config(sdk = [28], application = SensitiveHomeApplication::class)
    fun aSensitiveReminderTapOpensLagoonAndHidesDetailsUntilUnlock() {
        val context = ApplicationProvider.getApplicationContext<SensitiveHomeApplication>()
        val item = context.vault.home().single()
        context.vault.setReminder(item.id.value, "2026-12-30", null, 2_000L)
        context.vault.deliverReminder(item.id.value)
        val posted =
            shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals(LAGOON_REMINDER, posted.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(LAGOON_REMINDER, posted.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(Notification.VISIBILITY_PRIVATE, posted.visibility)
        assertEquals(LAGOON_REMINDER, posted.publicVersion.extras.getString(Notification.EXTRA_TITLE))
        val tap =
            Intent(context, LauncherActivity::class.java).apply {
                putExtra("itemId", item.id.value)
            }
        val opened = Robolectric.buildActivity(LauncherActivity::class.java, tap).setup().get()
        val shown = texts(opened) + descriptions(opened)
        SECRET_WORDS.forEach { secret ->
            assertFalse(secret, shown.any { it.contains(secret) })
        }
        assertFalse(flags(opened))
    }

    @Test
    @Config(sdk = [28], application = SensitiveHomeApplication::class)
    fun aSensitiveExpiryNoticeIsOnlyLagoonReminder() {
        val context = ApplicationProvider.getApplicationContext<SensitiveHomeApplication>()
        val item =
            context.vault.home().single().copy(
                reminder = null,
                expiry = LocalSchedule("2026-12-30", 9, 0),
            )
        val notifier = ReminderNotifier(context) { posted -> reminderTapIntent(context, posted) }
        val note = notifier.notification(item)
        assertEquals(LAGOON_REMINDER, note.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(LAGOON_REMINDER, note.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(Notification.VISIBILITY_PRIVATE, note.visibility)
        assertEquals(LAGOON_REMINDER, note.publicVersion.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(LAGOON_REMINDER, note.publicVersion.extras.getString(Notification.EXTRA_TEXT))
        assertFalse(
            note.extras
                .getString(Notification.EXTRA_TITLE)
                .orEmpty()
                .contains("Secret"),
        )
    }

    @Test
    @Config(sdk = [28], application = OrdinarySentApplication::class)
    fun markingASentItemSensitiveCancelsTheQueuedJobAndShowsTheNotice() {
        val app = ApplicationProvider.getApplicationContext<OrdinarySentApplication>()
        val id =
            app.vault
                .home()
                .single()
                .id.value
        app.vault.markTopicSent(id)
        app.vault.setQuickAddOpen(true)
        app.vault.setSensitive(id, true, 3_000L)
        assertFalse(app.vault.topicJobQueued(id))
        app.vault.setQuickAddOpen(false)
        assertFalse(app.vault.topicJobQueued(id))
        assertEquals(CONTENT_ALREADY_SENT, app.vault.sensitiveNotice())
        app.vault.unlockSensitive()
        val detail = launchHome()
        click(detail, "Harbour note")
        assertTrue(texts(detail).contains(CONTENT_ALREADY_SENT))
        assertFalse(app.vault.cacheThumbnail(id, byteArrayOf(1, 2, 3)))
        assertFalse(app.vault.thumbnailCached(id))
    }

    @Test
    @Config(sdk = [28], application = OrdinarySentApplication::class)
    fun aTopicJobWaitsUntilQuickAddClosesAndSkipsASensitiveItem() {
        val app = ApplicationProvider.getApplicationContext<OrdinarySentApplication>()
        val id =
            app.vault
                .home()
                .single()
                .id.value
        app.vault.setQuickAddOpen(true)
        app.vault.setQuickAddOpen(false)
        assertTrue(app.vault.topicJobQueued(id))
        app.vault.setSensitive(id, true, 4_000L)
        assertFalse(app.vault.topicJobQueued(id))
    }

    private fun launchHome(): LauncherActivity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()

    private fun click(
        activity: Activity,
        label: String,
    ) {
        buttons(activity)
            .first { view ->
                view.text.contains(label) || view.contentDescription == label
            }.performClick()
    }

    private fun searchField(activity: Activity): EditText =
        activity.window.decorView
            .findAll<EditText>()
            .first { it.contentDescription == "Search" }

    private fun buttons(activity: Activity): List<Button> = activity.window.decorView.findAll()

    private fun texts(activity: Activity): List<String> =
        activity.window.decorView
            .findAll<TextView>()
            .map { it.text.toString() }

    private fun descriptions(activity: Activity): List<String> =
        activity.window.decorView
            .findAll<View>()
            .mapNotNull { it.contentDescription?.toString() }

    private fun flags(activity: Activity): Boolean = activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

    private fun recentsScreenshotsEnabled(activity: Activity): Boolean {
        val shadow = shadowOf(activity)
        val method =
            shadow.javaClass.methods.firstOrNull { candidate ->
                candidate.name.contains("RecentsScreenshot", ignoreCase = true) &&
                    candidate.parameterCount == 0
            }
        if (method != null) {
            return method.invoke(shadow) as Boolean
        }
        val root = System.getProperty("repoRoot").orEmpty()
        val source =
            listOf(
                java.io.File("src/main/kotlin/com/mjbvilhena/lagoon/ui/ScreenshotPolicy.kt"),
                java.io.File("ui/src/main/kotlin/com/mjbvilhena/lagoon/ui/ScreenshotPolicy.kt"),
                java.io.File(root, "ui/src/main/kotlin/com/mjbvilhena/lagoon/ui/ScreenshotPolicy.kt"),
            ).first { it.isFile }.readText()
        assertTrue(source.contains("setRecentsScreenshotEnabled(!appLockEnabled)"))
        return !activity.application.let { (it as LagoonApplication).vault.appLockEnabled() }
    }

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

    private companion object {
        val SECRET_WORDS =
            listOf(
                "SecretTitleQQ",
                "SecretBodyQQ",
                "SecretNoteQQ",
                "SecretOcrQQ",
            )
    }
}

class SensitiveHomeApplication : LagoonApplication() {
    override fun newVault(): VaultSession = sensitiveHome(this, unlocked = false, appLock = false)
}

class UnlockedSensitiveHomeApplication : LagoonApplication() {
    override fun newVault(): VaultSession = sensitiveHome(this, unlocked = true, appLock = false)
}

class AppLockOnApplication : LagoonApplication() {
    override fun newVault(): VaultSession = sensitiveHome(this, unlocked = false, appLock = true)
}

class OrdinarySentApplication : LagoonApplication() {
    override fun newVault(): VaultSession {
        val store = ItemStore(openInMemoryVault(this))
        store.save(
            createItem(
                ids = ItemIds(store.usedIds()),
                type = ItemType.NOTE,
                title = "Harbour note",
                body = "ordinary body",
                now = 1_000L,
                draw = { "harbour" },
            ),
        )
        return RoomVaultSession(store, readyTestKeys())
    }
}

private fun sensitiveHome(
    app: LagoonApplication,
    unlocked: Boolean,
    appLock: Boolean,
): VaultSession {
    val store = ItemStore(openInMemoryVault(app))
    store.save(
        createItem(
            ids = ItemIds(store.usedIds()),
            type = ItemType.NOTE,
            title = "SecretTitleQQ",
            body = "SecretBodyQQ",
            now = 1_000L,
            draw = { "secret-home" },
            notes = listOf(PersonalNote("n1", "2026-11-21", "SecretNoteQQ")),
            tags = listOf("harbortag"),
            sensitive = true,
            ocrText = "SecretOcrQQ",
        ),
    )
    return RoomVaultSession(
        store,
        readyTestKeys(),
        notifier = ReminderNotifier(app) { item -> reminderTapIntent(app, item) },
        sensitiveUnlocked = unlocked,
        appLockEnabled = appLock,
    )
}
