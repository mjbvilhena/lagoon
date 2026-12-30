package com.mjbvilhena.lagoon

import com.mjbvilhena.lagoon.data.cache.DerivedImageCache
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.ocr.MemoryAttachmentBytes
import com.mjbvilhena.lagoon.data.ocr.MemoryOcrAcceptance
import com.mjbvilhena.lagoon.data.ocr.MemoryOcrStatusStore
import com.mjbvilhena.lagoon.data.ocr.OcrJob
import com.mjbvilhena.lagoon.data.ocr.RecordingOcrScheduler
import com.mjbvilhena.lagoon.data.reminder.MemoryReminderSettings
import com.mjbvilhena.lagoon.data.reminder.NoOpReminderAlarms
import com.mjbvilhena.lagoon.data.reminder.ReminderNotifier
import com.mjbvilhena.lagoon.data.vault.MemoryAppLockSettings
import com.mjbvilhena.lagoon.domain.item.DetailContent
import com.mjbvilhena.lagoon.domain.item.EditResult
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.applySystemWrite
import com.mjbvilhena.lagoon.domain.item.detailContent
import com.mjbvilhena.lagoon.domain.item.editItem
import com.mjbvilhena.lagoon.domain.item.homeItems
import com.mjbvilhena.lagoon.domain.item.setSensitive
import com.mjbvilhena.lagoon.domain.item.trashActionAllowed
import com.mjbvilhena.lagoon.domain.item.trashHasEnded
import com.mjbvilhena.lagoon.domain.ocr.AttachmentBytes
import com.mjbvilhena.lagoon.domain.ocr.OcrAcceptance
import com.mjbvilhena.lagoon.domain.ocr.OcrScheduler
import com.mjbvilhena.lagoon.domain.ocr.OcrStatus
import com.mjbvilhena.lagoon.domain.ocr.OcrStatusStore
import com.mjbvilhena.lagoon.domain.ocr.PdfPages
import com.mjbvilhena.lagoon.domain.ocr.TextRecognizer
import com.mjbvilhena.lagoon.domain.ocr.detailOcrStatus
import com.mjbvilhena.lagoon.domain.ocr.needsOcr
import com.mjbvilhena.lagoon.domain.preview.MemoryPreviewChoices
import com.mjbvilhena.lagoon.domain.preview.PreviewChoice
import com.mjbvilhena.lagoon.domain.preview.PreviewChoices
import com.mjbvilhena.lagoon.domain.preview.PreviewFetcher
import com.mjbvilhena.lagoon.domain.preview.RefusingPreviewFetcher
import com.mjbvilhena.lagoon.domain.preview.applyPreviewFetch
import com.mjbvilhena.lagoon.domain.preview.mayFetchPreview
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
import com.mjbvilhena.lagoon.domain.share.RepeatPreview
import com.mjbvilhena.lagoon.domain.share.RepeatRoute
import com.mjbvilhena.lagoon.domain.share.SAVED_BEFORE
import com.mjbvilhena.lagoon.domain.share.SAVED_TO_LAGOON
import com.mjbvilhena.lagoon.domain.share.ShareDecision
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.share.ShareOutcome
import com.mjbvilhena.lagoon.domain.share.applyFetchedPreview
import com.mjbvilhena.lagoon.domain.share.decideShare
import com.mjbvilhena.lagoon.domain.share.matchRepeat
import com.mjbvilhena.lagoon.domain.share.pickerRow
import com.mjbvilhena.lagoon.domain.share.restoreOffer
import com.mjbvilhena.lagoon.domain.share.routeRepeat
import com.mjbvilhena.lagoon.domain.share.updateExistingLink
import com.mjbvilhena.lagoon.domain.topic.MemoryTopicJobs
import com.mjbvilhena.lagoon.domain.topic.considerTopicJob
import com.mjbvilhena.lagoon.domain.topic.markSensitiveLater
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
import com.mjbvilhena.lagoon.domain.share.acceptRestoreOffer as restoreAcceptedShare
import com.mjbvilhena.lagoon.domain.share.applyArrivedTitle as fillArrivedTitle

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
    unlockedSensitive: Boolean,
    private val notificationsAllowed: () -> Boolean,
    private val thisInstallPosts: () -> Boolean,
    private val writeCheckIn: (Long) -> Unit,
    appLockEnabled: Boolean,
    private val previewFetcher: PreviewFetcher,
    private val previewChoices: PreviewChoices,
    private val attachments: AttachmentBytes,
    private val ocrAcceptance: OcrAcceptance,
    private val ocrStatuses: OcrStatusStore,
    private val ocrScheduler: OcrScheduler,
    private val recognizer: TextRecognizer,
    private val pdfPages: PdfPages,
    private val readShareBytes: (ShareInput) -> ByteArray?,
) : VaultSession {
    private var store: ItemStore = initial
    private var sessionUnlocked: Boolean = unlockedSensitive
    private val appLock = MemoryAppLockSettings(appLockEnabled)
    private val topicJobs = MemoryTopicJobs()
    private val thumbnails = DerivedImageCache()
    private var quickAdd = false
    private var markedSensitiveNotice: String? = null
    private var previewFetches = 0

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
        appLockEnabled: Boolean = false,
        previewFetcher: PreviewFetcher = RefusingPreviewFetcher,
        previewChoices: PreviewChoices = MemoryPreviewChoices(),
        attachments: AttachmentBytes = MemoryAttachmentBytes(),
        ocrAcceptance: OcrAcceptance = MemoryOcrAcceptance(),
        ocrStatuses: OcrStatusStore = MemoryOcrStatusStore(),
        ocrScheduler: OcrScheduler = RecordingOcrScheduler(),
        recognizer: TextRecognizer = TextRecognizer { "" },
        pdfPages: PdfPages = PdfPages { _, _, _ -> emptyList() },
        readShareBytes: (ShareInput) -> ByteArray? = { null },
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
        appLockEnabled,
        previewFetcher,
        previewChoices,
        attachments,
        ocrAcceptance,
        ocrStatuses,
        ocrScheduler,
        recognizer,
        pdfPages,
        readShareBytes,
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
        appLockEnabled: Boolean = false,
        previewFetcher: PreviewFetcher = RefusingPreviewFetcher,
        previewChoices: PreviewChoices = MemoryPreviewChoices(),
        attachments: AttachmentBytes = MemoryAttachmentBytes(),
        ocrAcceptance: OcrAcceptance = MemoryOcrAcceptance(),
        ocrStatuses: OcrStatusStore = MemoryOcrStatusStore(),
        ocrScheduler: OcrScheduler = RecordingOcrScheduler(),
        recognizer: TextRecognizer = TextRecognizer { "" },
        pdfPages: PdfPages = PdfPages { _, _, _ -> emptyList() },
        readShareBytes: (ShareInput) -> ByteArray? = { null },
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
        appLockEnabled,
        previewFetcher,
        previewChoices,
        attachments,
        ocrAcceptance,
        ocrStatuses,
        ocrScheduler,
        recognizer,
        pdfPages,
        readShareBytes,
    )

    private var heldShare: ShareInput? = null
    private var prepared = false
    private var memoryBlocked = false
    private var pendingIncoming: Item? = null
    private var pendingToday: String = ""
    private var undoSnapshot: Item? = null
    private var updatedItemId: String? = null
    private var pendingPreview: RepeatPreview? = null
    private var restoreTargetId: String? = null
    private var pickerTrashed = false

    override fun acceptShare(
        input: ShareInput,
        now: Long,
        today: String,
    ): String =
        when (val outcome = receiveShare(input, now, today)) {
            is ShareOutcome.Told -> outcome.message
            is ShareOutcome.Updated -> SAVED_BEFORE
            is ShareOutcome.ChooseItem -> com.mjbvilhena.lagoon.domain.share.WHICH_ITEM
            is ShareOutcome.OfferRestore -> com.mjbvilhena.lagoon.domain.item.RESTORE
        }

    override fun receiveShare(
        input: ShareInput,
        now: Long,
        today: String,
    ): ShareOutcome {
        val inspected = inspectShare(input)
        when (val decision = decide(inspected, now, today)) {
            is ShareDecision.Refuse -> return ShareOutcome.Told(NOTHING_SAVED)
            is ShareDecision.Store -> {
                if (keys.phase() != VaultPhase.READY) {
                    heldShare = inspected
                    return ShareOutcome.Told(PASSPHRASE_REQUIRED)
                }
                rememberShareBytes(decision.item, inspected)
                return storeIncoming(decision.item, now, today)
            }
        }
    }

    override fun chooseRepeatItem(
        itemId: String,
        now: Long,
        today: String,
    ): ShareOutcome {
        val incoming = pendingIncoming ?: return ShareOutcome.Told(NOTHING_SAVED)
        val chosen = store.item(ItemId(itemId)) ?: return ShareOutcome.Told(NOTHING_SAVED)
        pendingIncoming = null
        return if (pickerTrashed || chosen.inTrash) {
            offerRestore(chosen, incoming, today)
        } else {
            applyUpdate(chosen, incoming, now, today)
        }
    }

    override fun dismissRepeatPicker(
        now: Long,
        today: String,
    ): ShareOutcome {
        val incoming = pendingIncoming ?: return ShareOutcome.Told(NOTHING_SAVED)
        pendingIncoming = null
        pickerTrashed = false
        store.save(incoming)
        afterSave(incoming)
        return ShareOutcome.Told(SAVED_TO_LAGOON)
    }

    override fun acceptRestoreOffer(
        now: Long,
        today: String,
    ): ShareOutcome {
        val incoming = pendingIncoming ?: return ShareOutcome.Told(NOTHING_SAVED)
        val id = restoreTargetId ?: return ShareOutcome.Told(NOTHING_SAVED)
        val trashed = store.item(ItemId(id)) ?: return ShareOutcome.Told(NOTHING_SAVED)
        if (!trashed.inTrash || !trashActionAllowed(trashed, sensitiveUnlocked())) {
            return ShareOutcome.Told(NOTHING_SAVED)
        }
        val ids = ItemIds(store.usedIds())
        val restored = restoreAcceptedShare(trashed, incoming, now, today, ids) { UUID.randomUUID().toString() }
        store.save(restored)
        afterSave(restored)
        leaveTrash(restored, now)
        pendingIncoming = null
        restoreTargetId = null
        return ShareOutcome.Told(SAVED_TO_LAGOON)
    }

    override fun declineRestoreOffer(
        now: Long,
        today: String,
    ): ShareOutcome {
        val incoming = pendingIncoming ?: return ShareOutcome.Told(NOTHING_SAVED)
        pendingIncoming = null
        restoreTargetId = null
        store.save(incoming)
        afterSave(incoming)
        return ShareOutcome.Told(SAVED_TO_LAGOON)
    }

    override fun undoRepeatUpdate(): Boolean {
        val snapshot = undoSnapshot ?: return false
        store.save(snapshot)
        clearRepeatHold()
        return true
    }

    override fun keepRepeatSeparate(
        now: Long,
        today: String,
    ): Boolean {
        val snapshot = undoSnapshot ?: return false
        val incoming = pendingIncoming ?: return false
        store.save(snapshot)
        store.save(incoming.copy(id = incoming.id))
        afterSave(incoming)
        clearRepeatHold()
        return true
    }

    override fun closeRepeatSnackbar(now: Long) {
        val id = updatedItemId
        val preview = pendingPreview
        clearRepeatHold()
        if (id == null || preview == null) {
            return
        }
        val current = store.item(ItemId(id)) ?: return
        store.save(applyFetchedPreview(current, preview, now))
    }

    override fun supplyRepeatPreview(
        preview: RepeatPreview,
        now: Long,
    ) {
        if (updatedItemId != null && undoSnapshot != null) {
            pendingPreview = preview
            return
        }
        val id = updatedItemId ?: return
        val current = store.item(ItemId(id)) ?: return
        store.save(applyFetchedPreview(current, preview, now))
    }

    override fun repeatSnackbarOpen(): Boolean = undoSnapshot != null

    override fun applyArrivedTitle(
        id: String,
        now: Long,
        pageTitle: String?,
        fileName: String?,
    ) {
        val item = store.item(ItemId(id)) ?: return
        store.save(fillArrivedTitle(item, now, pageTitle, fileName))
    }

    override fun home(): List<Item> {
        val pending = store.pendingDeletes().map { it.itemId.value }.toSet()
        return homeItems(store.all()).filter { it.id.value !in pending }
    }

    override fun search(query: String): SearchPresentation {
        val presentation = presentSearch(query, store, sensitiveUnlocked = sensitiveUnlocked())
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
        return detailContent(
            item,
            sensitiveUnlocked = sensitiveUnlocked(),
            previewChoice = previewChoices.choice(id),
            ocrStatus = detailOcrStatus(item, ocrStatuses.status(id)),
        )
    }

    override fun retryOcr(id: String) {
        val item = store.item(ItemId(id)) ?: return
        if (!needsOcr(item) || !ocrAcceptance.accepted()) {
            return
        }
        ocrStatuses.setStatus(id, OcrStatus.PENDING)
        ocrScheduler.enqueue(id)
    }

    fun runOcr(itemId: String): OcrStatus =
        OcrJob(
            store = store,
            attachments = attachments,
            recognizer = recognizer,
            pdfPages = pdfPages,
            acceptance = ocrAcceptance,
            statuses = ocrStatuses,
            clock = clock,
        ).run(itemId)

    fun ocrAcceptance(): OcrAcceptance = ocrAcceptance

    fun setOcrAccepted(accepted: Boolean) {
        (ocrAcceptance as? MemoryOcrAcceptance)?.setAccepted(accepted)
        (ocrAcceptance as? com.mjbvilhena.lagoon.data.ocr.SharedOcrAcceptance)?.setAccepted(accepted)
        if (!accepted) {
            ocrScheduler.cancelAll()
        }
    }

    internal fun items(): ItemStore = store

    override fun previewFetchCount(): Int = previewFetches

    override fun confirmPreview(
        id: String,
        now: Long,
    ) {
        previewChoices.setChoice(id, PreviewChoice.CONFIRMED)
        fetchPreview(id, now)
    }

    override fun declinePreview(id: String) {
        previewChoices.setChoice(id, PreviewChoice.DECLINED)
    }

    override fun fetchPreview(
        id: String,
        now: Long,
    ) {
        val item = store.item(ItemId(id)) ?: return
        val choice = previewChoices.choice(id)
        if (!mayFetchPreview(item, choice, userRequested = true)) {
            return
        }
        val url = item.sourceUrl ?: return
        previewFetches += 1
        val result = previewFetcher.fetch(url)
        store.save(applyPreviewFetch(item, fetched = result.ok, now = now))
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
            afterSave(result.item)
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
        val ending = store.all().filter { trashHasEnded(it, now) }
        ending.forEach { item ->
            item.attachments.forEach { attachments.delete(it.id) }
            ocrStatuses.clear(item.id.value)
        }
        store.expireTrash(now).forEach { id -> alarms.cancel(id.value) }
    }

    override fun sensitiveUnlocked(): Boolean = sessionUnlocked

    override fun lockSensitive() {
        sessionUnlocked = false
    }

    override fun unlockSensitive() {
        sessionUnlocked = true
    }

    override fun appLockEnabled(): Boolean = appLock.enabled()

    override fun setAppLockEnabled(enabled: Boolean) {
        appLock.setEnabled(enabled)
    }

    override fun setSensitive(
        id: String,
        sensitive: Boolean,
        now: Long,
    ): String? {
        val item = store.item(ItemId(id)) ?: return null
        val saved = setSensitive(item, sensitive, now)
        store.save(saved)
        afterSave(saved)
        if (sensitive && !item.sensitive) {
            val marked = markSensitiveLater(saved, topicJobs)
            thumbnails.evict(id)
            markedSensitiveNotice = marked.notice
            return marked.notice
        }
        if (!sensitive) {
            markedSensitiveNotice = null
        }
        return null
    }

    override fun sensitiveNotice(): String? = markedSensitiveNotice

    override fun clearSensitiveNotice() {
        markedSensitiveNotice = null
    }

    override fun quickAddOpen(): Boolean = quickAdd

    override fun setQuickAddOpen(open: Boolean) {
        quickAdd = open
        if (!open) {
            store.all().forEach { item -> considerTopicJob(item, topicJobs, quickAddOpen = false) }
        }
    }

    override fun topicJobQueued(id: String): Boolean = topicJobs.queued(id)

    override fun markTopicSent(id: String) {
        topicJobs.markSent(id)
    }

    override fun cacheThumbnail(
        id: String,
        bytes: ByteArray,
    ): Boolean {
        val item = store.item(ItemId(id)) ?: return false
        return thumbnails.put(item, bytes)
    }

    override fun thumbnailCached(id: String): Boolean = thumbnails.contains(id)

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
        val outcome = keys.newEmptyVault()
        if (outcome != VaultOutcome.Unchanged) {
            attachments.deleteAll()
            ocrStatuses.clearAll()
            ocrScheduler.cancelAll()
        }
        return FORGOTTEN_SENTENCE
    }

    private fun afterSave(item: Item) {
        if (!item.sensitive) {
            considerTopicJob(item, topicJobs, quickAdd)
        } else {
            topicJobs.cancel(item.id.value)
            thumbnails.evict(item.id.value)
        }
        queueOcr(item)
    }

    private fun rememberShareBytes(
        item: Item,
        input: ShareInput,
    ) {
        val attachment = item.attachments.firstOrNull() ?: return
        val bytes = readShareBytes(input) ?: return
        attachments.write(attachment.id, bytes)
    }

    private fun queueOcr(item: Item) {
        if (!needsOcr(item) || !ocrAcceptance.accepted()) {
            return
        }
        ocrStatuses.setStatus(item.id.value, OcrStatus.PENDING)
        ocrScheduler.enqueue(item.id.value)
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
        return when (val outcome = receiveShare(pending, now, today)) {
            is ShareOutcome.Told -> outcome.message
            is ShareOutcome.Updated -> SAVED_BEFORE
            is ShareOutcome.ChooseItem -> com.mjbvilhena.lagoon.domain.share.WHICH_ITEM
            is ShareOutcome.OfferRestore -> com.mjbvilhena.lagoon.domain.item.RESTORE
        }
    }

    private fun storeIncoming(
        incoming: Item,
        now: Long,
        today: String,
    ): ShareOutcome {
        val url = incoming.sourceUrl
        if (incoming.type != ItemType.LINK || url.isNullOrBlank()) {
            store.save(incoming)
            afterSave(incoming)
            return ShareOutcome.Told(SAVED_TO_LAGOON)
        }
        return when (val route = routeRepeat(matchRepeat(store.all(), url))) {
            RepeatRoute.StoreNew -> {
                store.save(incoming)
                afterSave(incoming)
                ShareOutcome.Told(SAVED_TO_LAGOON)
            }
            is RepeatRoute.UpdateOne -> applyUpdate(route.item, incoming, now, today)
            is RepeatRoute.PickLive -> {
                pendingIncoming = incoming
                pendingToday = today
                pickerTrashed = false
                ShareOutcome.ChooseItem(
                    rows = route.items.map { pickerRow(it, sensitiveUnlocked(), typeLabel(it.type)) },
                    trashed = false,
                )
            }
            is RepeatRoute.OfferRestore -> offerRestore(route.item, incoming, today)
            is RepeatRoute.PickTrashed -> {
                pendingIncoming = incoming
                pendingToday = today
                pickerTrashed = true
                ShareOutcome.ChooseItem(
                    rows = route.items.map { pickerRow(it, sensitiveUnlocked(), typeLabel(it.type)) },
                    trashed = true,
                )
            }
        }
    }

    private fun applyUpdate(
        existing: Item,
        incoming: Item,
        now: Long,
        today: String,
    ): ShareOutcome {
        val ids = ItemIds(store.usedIds())
        val updated = updateExistingLink(existing, incoming, now, today, ids) { UUID.randomUUID().toString() }
        undoSnapshot = existing
        pendingIncoming = incoming
        pendingToday = today
        updatedItemId = existing.id.value
        pendingPreview = null
        store.save(updated)
        afterSave(updated)
        return ShareOutcome.Updated(existing.id.value)
    }

    private fun offerRestore(
        trashed: Item,
        incoming: Item,
        today: String,
    ): ShareOutcome {
        pendingIncoming = incoming
        pendingToday = today
        restoreTargetId = trashed.id.value
        pickerTrashed = false
        return ShareOutcome.OfferRestore(restoreOffer(trashed, sensitiveUnlocked()))
    }

    private fun clearRepeatHold() {
        undoSnapshot = null
        pendingIncoming = null
        updatedItemId = null
        pendingPreview = null
        restoreTargetId = null
        pickerTrashed = false
    }

    private fun typeLabel(type: ItemType): String =
        when (type) {
            ItemType.LINK -> "Link"
            ItemType.NOTE -> "Note"
            ItemType.IMAGE -> "Image"
            ItemType.PDF -> "PDF"
        }
}
