package com.mjbvilhena.lagoon.ui

import com.mjbvilhena.lagoon.domain.item.DetailContent
import com.mjbvilhena.lagoon.domain.item.EditResult
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.reminder.ReminderTime
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import com.mjbvilhena.lagoon.domain.share.RepeatPreview
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.share.ShareOutcome
import com.mjbvilhena.lagoon.domain.vault.VaultPhase

interface VaultHost {
    val vault: VaultSession
}

interface VaultSession {
    fun acceptShare(
        input: ShareInput,
        now: Long,
        today: String,
    ): String

    fun receiveShare(
        input: ShareInput,
        now: Long,
        today: String,
    ): ShareOutcome = ShareOutcome.Told(acceptShare(input, now, today))

    fun chooseRepeatItem(
        itemId: String,
        now: Long,
        today: String,
    ): ShareOutcome = ShareOutcome.Told("")

    fun dismissRepeatPicker(
        now: Long,
        today: String,
    ): ShareOutcome = ShareOutcome.Told("")

    fun acceptRestoreOffer(
        now: Long,
        today: String,
    ): ShareOutcome = ShareOutcome.Told("")

    fun declineRestoreOffer(
        now: Long,
        today: String,
    ): ShareOutcome = ShareOutcome.Told("")

    fun undoRepeatUpdate(): Boolean = false

    fun keepRepeatSeparate(
        now: Long,
        today: String,
    ): Boolean = false

    fun closeRepeatSnackbar(now: Long) = Unit

    fun supplyRepeatPreview(
        preview: RepeatPreview,
        now: Long,
    ) = Unit

    fun repeatSnackbarOpen(): Boolean = false

    fun applyArrivedTitle(
        id: String,
        now: Long,
        pageTitle: String? = null,
        fileName: String? = null,
    ) = Unit

    fun home(): List<Item>

    fun search(query: String): SearchPresentation

    fun detail(id: String): DetailContent?

    fun retryOcr(id: String) = Unit

    fun previewFetchCount(): Int = 0

    fun confirmPreview(
        id: String,
        now: Long,
    ) = Unit

    fun declinePreview(id: String) = Unit

    fun fetchPreview(
        id: String,
        now: Long,
    ) = Unit

    fun edit(
        id: String,
        title: String,
        body: String,
        notes: List<PersonalNote>,
        tags: List<String>,
        now: Long,
    ): EditResult

    fun item(id: String): Item?

    fun beginDelete(id: String)

    fun undoDelete(id: String)

    fun confirmDelete(now: Long)

    fun trash(now: Long): List<Item>

    fun restore(
        id: String,
        now: Long,
    ): Boolean

    fun expireTrash(now: Long)

    fun sensitiveUnlocked(): Boolean

    fun lockSensitive() = Unit

    fun unlockSensitive() = Unit

    fun appLockEnabled(): Boolean = false

    fun setAppLockEnabled(enabled: Boolean) = Unit

    fun setSensitive(
        id: String,
        sensitive: Boolean,
        now: Long,
    ): String? = null

    fun sensitiveNotice(): String? = null

    fun clearSensitiveNotice() = Unit

    fun quickAddOpen(): Boolean = false

    fun setQuickAddOpen(open: Boolean) = Unit

    fun topicJobQueued(id: String): Boolean = false

    fun markTopicSent(id: String) = Unit

    fun cacheThumbnail(
        id: String,
        bytes: ByteArray,
    ): Boolean = false

    fun thumbnailCached(id: String): Boolean = false

    fun setReminder(
        id: String,
        date: String,
        picked: ReminderTime?,
        now: Long,
    ): Boolean

    fun clearReminder(
        id: String,
        now: Long,
    )

    fun reminderDefault(): ReminderTime

    fun setReminderDefault(time: ReminderTime)

    fun notificationPermissionAsked(): Boolean

    fun markNotificationPermissionAsked()

    fun deliverReminder(itemId: String)

    fun refreshReminders()

    fun passphrasePhase(): VaultPhase

    fun preparePassphrase()

    fun setupHardwareWarning(): Boolean

    fun settingsHardwareWarning(): Boolean

    fun memoryRefused(): Boolean

    fun acceptPassphrase(passphrase: String): PassphraseStep

    fun unlockPassphrase(passphrase: String): PassphraseStep

    fun declinePassphrase(): String

    fun newEmptyVault(): String
}

const val PASSPHRASE_REQUIRED = "PASSPHRASE_REQUIRED"

class PassphraseStep(
    val message: String,
    val vaultReady: Boolean,
)
