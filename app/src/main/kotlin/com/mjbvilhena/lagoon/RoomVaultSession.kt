package com.mjbvilhena.lagoon

import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.reminder.MemoryReminderSettings
import com.mjbvilhena.lagoon.data.reminder.NoOpReminderAlarms
import com.mjbvilhena.lagoon.data.reminder.ReminderNotifier
import com.mjbvilhena.lagoon.domain.item.DetailContent
import com.mjbvilhena.lagoon.domain.item.EditResult
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.applySystemWrite
import com.mjbvilhena.lagoon.domain.item.detailContent
import com.mjbvilhena.lagoon.domain.item.editItem
import com.mjbvilhena.lagoon.domain.item.homeItems
import com.mjbvilhena.lagoon.domain.item.trashActionAllowed
import com.mjbvilhena.lagoon.domain.reminder.ReminderAlarms
import com.mjbvilhena.lagoon.domain.reminder.ReminderSettings
import com.mjbvilhena.lagoon.domain.reminder.ReminderTime
import com.mjbvilhena.lagoon.domain.reminder.applyReminder
import com.mjbvilhena.lagoon.domain.reminder.clearReminder
import com.mjbvilhena.lagoon.domain.reminder.occurrenceKey
import com.mjbvilhena.lagoon.domain.reminder.reminderInstant
import com.mjbvilhena.lagoon.domain.reminder.reminderIsDue
import com.mjbvilhena.lagoon.domain.reminder.reminderSchedule
import com.mjbvilhena.lagoon.domain.reminder.resolveReminderTime
import com.mjbvilhena.lagoon.domain.reminder.shouldPostReminder
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import com.mjbvilhena.lagoon.domain.search.presentSearch
import com.mjbvilhena.lagoon.domain.share.NOTHING_SAVED
import com.mjbvilhena.lagoon.domain.share.SAVED_TO_LAGOON
import com.mjbvilhena.lagoon.domain.share.ShareDecision
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.share.decideShare
import com.mjbvilhena.lagoon.domain.vault.FORGOTTEN_SENTENCE
import com.mjbvilhena.lagoon.domain.vault.NO_VAULT_CREATED
import com.mjbvilhena.lagoon.domain.vault.VaultKeySetup
import com.mjbvilhena.lagoon.domain.vault.VaultOutcome
import com.mjbvilhena.lagoon.domain.vault.VaultPhase
import com.mjbvilhena.lagoon.domain.vault.outcomeMessage
import com.mjbvilhena.lagoon.ui.PASSPHRASE_REQUIRED
import com.mjbvilhena.lagoon.ui.PassphraseStep
import com.mjbvilhena.lagoon.ui.VaultSession
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

internal class RoomVaultSession private constructor(
    private val source: VaultStoreSource,
    private val keys: VaultKeySetup,
    initial: ItemStore,
    private val clock: () -> Long,
    private val inspectShare: (ShareInput) -> ShareInput,
    private val alarms: ReminderAlarms,
    private val reminderSettings: ReminderSettings,
    private val notifier: ReminderNotifier?,
    private val zone: () -> ZoneId,
    private val unlockedSensitive: Boolean,
    private val notificationsAllowed: () -> Boolean,
    private val thisInstallPosts: () -> Boolean,
    private val writeCheckIn: (Long) -> Unit,
) : VaultSession {
    private var store: ItemStore = initial

    init {
        if (keys.phase() == VaultPhase.READY) {
            store.finishPendingDeletes(clock())
            expireTrash(clock())
            cancelAlarmsForHiddenItems()
            refreshReminders()
        }
    }

    constructor(
        source: VaultStoreSource,
        keys: VaultKeySetup,
        clock: () -> Long = { System.currentTimeMillis() },
        inspectShare: (ShareInput) -> ShareInput = { it },
        alarms: ReminderAlarms = NoOpReminderAlarms,
        reminderSettings: ReminderSettings = MemoryReminderSettings(),
        notifier: ReminderNotifier? = null,
        zone: () -> ZoneId = { ZoneId.systemDefault() },
        sensitiveUnlocked: Boolean = false,
        notificationsAllowed: () -> Boolean = { true },
        thisInstallPosts: () -> Boolean = { true },
        writeCheckIn: (Long) -> Unit = {},
    ) : this(
        source,
        keys,
        source.open(keys),
        clock,
        inspectShare,
        alarms,
        reminderSettings,
        notifier,
        zone,
        sensitiveUnlocked,
        notificationsAllowed,
        thisInstallPosts,
        writeCheckIn,
    )

    constructor(
        store: ItemStore,
        keys: VaultKeySetup,
        clock: () -> Long = { System.currentTimeMillis() },
        inspectShare: (ShareInput) -> ShareInput = { it },
        alarms: ReminderAlarms = NoOpReminderAlarms,
        reminderSettings: ReminderSettings = MemoryReminderSettings(),
        notifier: ReminderNotifier? = null,
        zone: () -> ZoneId = { ZoneId.systemDefault() },
        sensitiveUnlocked: Boolean = false,
        notificationsAllowed: () -> Boolean = { true },
        thisInstallPosts: () -> Boolean = { true },
        writeCheckIn: (Long) -> Unit = {},
    ) : this(
        FixedVaultStore(store),
        keys,
        clock,
        inspectShare,
        alarms,
        reminderSettings,
        notifier,
        zone,
        sensitiveUnlocked,
        notificationsAllowed,
        thisInstallPosts,
        writeCheckIn,
    )

    private var heldShare: ShareInput? = null
    private var prepared = false
    private var memoryBlocked = false

    override fun acceptShare(
        input: ShareInput,
        now: Long,
        today: String,
    ): String {
        val inspected = inspectShare(input)
        when (val decision = decide(inspected, now, today)) {
            is ShareDecision.Refuse -> return NOTHING_SAVED
            is ShareDecision.Store -> {
                if (keys.phase() != VaultPhase.READY) {
                    heldShare = inspected
                    return PASSPHRASE_REQUIRED
                }
                store.save(decision.item)
                return SAVED_TO_LAGOON
            }
        }
    }

    override fun home(): List<Item> {
        val pending = store.pendingDeletes().map { it.itemId.value }.toSet()
        return homeItems(store.all()).filter { it.id.value !in pending }
    }

    override fun search(query: String): SearchPresentation {
        val presentation = presentSearch(query, store)
        if (presentation !is SearchPresentation.Hits) {
            return presentation
        }
        val pending = store.pendingDeletes().map { it.itemId.value }.toSet()
        val rows = presentation.rows.filter { it.itemId !in pending }
        return if (rows.isEmpty()) {
            SearchPresentation.Miss
        } else {
            SearchPresentation.Hits(rows)
        }
    }

    override fun detail(id: String): DetailContent? {
        val item = store.item(ItemId(id)) ?: return null
        return detailContent(item, sensitiveUnlocked = sensitiveUnlocked())
    }

    override fun edit(
        id: String,
        title: String,
        body: String,
        notes: List<PersonalNote>,
        tags: List<String>,
        now: Long,
    ): EditResult {
        val item = store.item(ItemId(id)) ?: return EditResult.TitleRequired
        val result = editItem(item, title, body, notes, tags, now)
        if (result is EditResult.Saved) {
            store.save(result.item)
            if (item.inTrash && !result.item.inTrash) {
                leaveTrash(result.item, now)
            }
        }
        return result
    }

    override fun item(id: String): Item? = store.item(ItemId(id))

    override fun beginDelete(id: String) {
        if (store.item(ItemId(id)) == null) {
            return
        }
        store.storePendingDelete(ItemId(id), confirmationEndedAt = null)
        alarms.cancel(id)
        notifier?.cancel(id)
    }

    override fun undoDelete(id: String) {
        store.clearPendingDelete(ItemId(id))
        store.item(ItemId(id))?.let { restoreReminder(it, clock()) }
    }

    override fun confirmDelete(now: Long) {
        store.pendingDeletes().forEach { pending ->
            if (pending.confirmationEndedAt == null) {
                store.storePendingDelete(pending.itemId, now)
            }
        }
        store.finishPendingDeletes(now)
        expireTrash(now)
        cancelAlarmsForHiddenItems()
    }

    override fun trash(now: Long): List<Item> {
        expireTrash(now)
        return store.trash()
    }

    override fun restore(
        id: String,
        now: Long,
    ): Boolean {
        expireTrash(now)
        val item = store.item(ItemId(id)) ?: return false
        if (!item.inTrash || !trashActionAllowed(item, sensitiveUnlocked())) {
            return false
        }
        val restored = store.restore(item.id, now) ?: return false
        leaveTrash(restored, now)
        return true
    }

    override fun expireTrash(now: Long) {
        store.expireTrash(now).forEach { id -> alarms.cancel(id.value) }
    }

    override fun sensitiveUnlocked(): Boolean = unlockedSensitive

    override fun setReminder(
        id: String,
        date: String,
        picked: ReminderTime?,
        now: Long,
    ): Boolean {
        val item = store.item(ItemId(id)) ?: return false
        val time = resolveReminderTime(picked, reminderSettings.defaultTime())
        val schedule =
            try {
                reminderSchedule(date, time)
            } catch (_: IllegalArgumentException) {
                return false
            }
        val saved = applyReminder(item, schedule, now)
        store.save(saved)
        restoreReminder(saved, now)
        return true
    }

    override fun clearReminder(
        id: String,
        now: Long,
    ) {
        val item = store.item(ItemId(id)) ?: return
        store.save(clearReminder(item, now))
        alarms.cancel(id)
    }

    override fun reminderDefault(): ReminderTime = reminderSettings.defaultTime()

    override fun setReminderDefault(time: ReminderTime) {
        reminderSettings.setDefaultTime(time)
    }

    override fun notificationPermissionAsked(): Boolean = reminderSettings.permissionAsked()

    override fun markNotificationPermissionAsked() {
        reminderSettings.markPermissionAsked()
    }

    override fun deliverReminder(itemId: String) {
        if (!thisInstallPosts() || !notificationsAllowed()) {
            return
        }
        val item = store.item(ItemId(itemId)) ?: return
        val pending = store.pendingDeletes().any { it.itemId.value == itemId }
        if (!shouldPostReminder(item, pending)) {
            return
        }
        val reminder = item.reminder ?: return
        notifier?.post(item)
        val marked =
            applySystemWrite(item, clock()) { current ->
                current.copy(firedOccurrences = current.firedOccurrences + occurrenceKey(reminder))
            }
        store.save(marked)
    }

    override fun refreshReminders() {
        if (keys.phase() != VaultPhase.READY) {
            return
        }
        writeCheckIn(clock())
        if (!thisInstallPosts() || !notificationsAllowed()) {
            store.all().forEach { item ->
                alarms.cancel(item.id.value)
            }
            return
        }
        val pending = store.pendingDeletes().map { it.itemId.value }.toSet()
        store.all().forEach { item ->
            if (item.id.value in pending) {
                alarms.cancel(item.id.value)
                notifier?.cancel(item.id.value)
            } else {
                restoreReminder(item, clock())
            }
        }
    }

    override fun passphrasePhase(): VaultPhase = keys.phase()

    override fun preparePassphrase() {
        if (prepared) {
            return
        }
        prepared = true
        if (keys.phase() == VaultPhase.SETUP) {
            memoryBlocked = !keys.allocationAvailable()
            if (!memoryBlocked) {
                keys.probeWrappingKey()
            }
        }
    }

    override fun setupHardwareWarning(): Boolean = keys.setupHardwareWarning()

    override fun settingsHardwareWarning(): Boolean = keys.showHardwareWarning()

    override fun memoryRefused(): Boolean = memoryBlocked

    override fun acceptPassphrase(passphrase: String): PassphraseStep {
        val outcome = keys.acceptNew(passphrase, hardwareAccepted = true)
        if (outcome !is VaultOutcome.Created) {
            return PassphraseStep(outcomeMessage(outcome), vaultReady = false)
        }
        store = source.replaceWithEncrypted(keys)
        store.finishPendingDeletes(clock())
        expireTrash(clock())
        cancelAlarmsForHiddenItems()
        refreshReminders()
        return PassphraseStep(commitHeldShare() ?: "", vaultReady = true)
    }

    override fun unlockPassphrase(passphrase: String): PassphraseStep {
        val wasReady = keys.phase() == VaultPhase.READY
        val outcome = keys.unlock(passphrase)
        val ready = outcome is VaultOutcome.Recreated
        if (ready && !wasReady) {
            store = source.replaceWithEncrypted(keys)
            store.finishPendingDeletes(clock())
            expireTrash(clock())
            cancelAlarmsForHiddenItems()
            refreshReminders()
            val saved = commitHeldShare()
            if (saved != null) {
                return PassphraseStep(saved, vaultReady = true)
            }
        }
        return PassphraseStep(outcomeMessage(outcome), vaultReady = ready)
    }

    override fun declinePassphrase(): String {
        keys.decline()
        val pending = heldShare
        heldShare = null
        prepared = false
        return if (pending != null) NOTHING_SAVED else NO_VAULT_CREATED
    }

    override fun newEmptyVault(): String {
        keys.newEmptyVault()
        return FORGOTTEN_SENTENCE
    }

    private fun leaveTrash(
        item: Item,
        now: Long,
    ) {
        restoreReminder(item, now)
    }

    private fun restoreReminder(
        item: Item,
        now: Long,
    ) {
        val reminder = item.reminder
        if (reminder == null || item.inTrash) {
            alarms.cancel(item.id.value)
            return
        }
        if (occurrenceKey(reminder) in item.firedOccurrences) {
            alarms.cancel(item.id.value)
            return
        }
        if (!thisInstallPosts() || !notificationsAllowed()) {
            alarms.cancel(item.id.value)
            return
        }
        if (reminderIsDue(reminder, zone(), now)) {
            deliverReminder(item.id.value)
            return
        }
        alarms.schedule(item.id.value, reminderInstant(reminder, zone()))
    }

    private fun cancelAlarmsForHiddenItems() {
        val pending = store.pendingDeletes().map { it.itemId.value }.toSet()
        store.all().forEach { item ->
            if (item.inTrash || item.id.value in pending || item.reminder == null) {
                alarms.cancel(item.id.value)
                notifier?.cancel(item.id.value)
            }
        }
    }

    private fun decide(
        input: ShareInput,
        now: Long,
        today: String,
    ): ShareDecision {
        val ids = ItemIds(store.usedIds())
        return decideShare(input, ids, now, today) { UUID.randomUUID().toString() }
    }

    /** Writes a share that waited in memory. The share is not written before the key exists. */
    private fun commitHeldShare(): String? {
        val pending = heldShare ?: return null
        heldShare = null
        val now = Instant.now().toEpochMilli()
        val today =
            Instant
                .now()
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toString()
        val decision = decide(inspectShare(pending), now, today)
        return if (decision is ShareDecision.Store) {
            store.save(decision.item)
            SAVED_TO_LAGOON
        } else {
            NOTHING_SAVED
        }
    }
}
