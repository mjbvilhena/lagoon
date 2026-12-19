package com.mjbvilhena.lagoon

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import com.mjbvilhena.lagoon.ui.LauncherActivity
import com.mjbvilhena.lagoon.ui.SettingsActivity
import com.mjbvilhena.lagoon.ui.ShareTargetActivity
import com.mjbvilhena.lagoon.ui.TrashActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = ReadyVaultApplication::class)
class TrashScreenTest {
    @Test
    fun trashListsTheItemOffersRestoreAndHidesPermanentDelete() {
        saveAndTrash("Spring tide is on Sunday.")
        val settings = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
        assertTrue(texts(settings).contains("Trash"))
        val trash = Robolectric.buildActivity(TrashActivity::class.java).setup().get()
        val shown = texts(trash)
        assertTrue(shown.any { it.contains("Spring tide is on Sunday.") })
        assertTrue(shown.any { it.contains("Note") })
        assertTrue(shown.any { it.contains("days left") })
        assertTrue(shown.contains("Restore"))
        assertFalse(shown.any { it.contains("Delete forever") })
        assertFalse(shown.any { it.contains("Delete now") })
        assertFalse(shown.any { it.contains("Empty trash") })
        assertTrue(flags(trash))

        click(trash, "Spring tide is on Sunday.")
        val readOnly = texts(trash)
        assertTrue(readOnly.any { it.contains("Spring tide is on Sunday.") })
        assertFalse(readOnly.contains("Edit"))
        assertFalse(readOnly.contains("Delete"))
        assertFalse(readOnly.contains("Get topics"))

        val again = Robolectric.buildActivity(TrashActivity::class.java).setup().get()
        click(again, "Restore")
        val home = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        assertTrue(texts(home).any { it.contains("Spring tide is on Sunday.") })
    }

    private fun saveAndTrash(text: String) {
        val intent =
            android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_TEXT, text)
            }
        Robolectric.buildActivity(ShareTargetActivity::class.java, intent).setup().get()
        val home = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        click(home, text)
        click(home, "Delete")
        ShadowLooper.shadowMainLooper().idleFor(java.time.Duration.ofSeconds(8))
    }

    private fun flags(activity: Activity): Boolean = activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

    private fun click(
        activity: Activity,
        label: String,
    ) {
        val button =
            activity.window.decorView.findAll<Button>().first { view ->
                view.text.contains(label) || view.contentDescription == label
            }
        button.performClick()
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
@Config(sdk = [28], application = SensitiveTrashApplication::class)
class SensitiveTrashScreenTest {
    @Test
    fun aSensitiveTrashRowHidesTheTitleAndRestoreChangesNothingWhileLocked() {
        val trash = Robolectric.buildActivity(TrashActivity::class.java).setup().get()
        val shown = texts(trash)
        assertTrue(shown.any { it.contains("Sensitive") })
        assertFalse(shown.any { it.contains("Gate code for the harbour") })
        assertTrue(flags(trash))
        click(trash, "Sensitive")
        assertFalse(texts(trash).any { it.contains("Gate code for the harbour") })
        click(trash, "Restore")
        val again = Robolectric.buildActivity(TrashActivity::class.java).setup().get()
        assertTrue(texts(again).any { it.contains("Sensitive") })
        assertFalse(texts(again).any { it.contains("Gate code for the harbour") })
    }

    private fun flags(activity: Activity): Boolean = activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

    private fun click(
        activity: Activity,
        label: String,
    ) {
        val button =
            activity.window.decorView.findAll<Button>().first { view ->
                view.text.contains(label) || view.contentDescription == label
            }
        button.performClick()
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
