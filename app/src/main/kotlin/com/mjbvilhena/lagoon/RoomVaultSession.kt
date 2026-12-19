package com.mjbvilhena.lagoon

import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.domain.item.DetailContent
import com.mjbvilhena.lagoon.domain.item.EditResult
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.detailContent
import com.mjbvilhena.lagoon.domain.item.editItem
import com.mjbvilhena.lagoon.domain.item.homeItems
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
) : VaultSession {
    private var store: ItemStore = initial

    init {
        if (keys.phase() == VaultPhase.READY) {
            store.finishPendingDeletes(clock())
        }
    }

    constructor(
        source: VaultStoreSource,
        keys: VaultKeySetup,
        clock: () -> Long = { System.currentTimeMillis() },
        inspectShare: (ShareInput) -> ShareInput = { it },
    ) : this(source, keys, source.open(keys), clock, inspectShare)

    constructor(
        store: ItemStore,
        keys: VaultKeySetup,
        clock: () -> Long = { System.currentTimeMillis() },
        inspectShare: (ShareInput) -> ShareInput = { it },
    ) : this(FixedVaultStore(store), keys, clock, inspectShare)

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
        return detailContent(item, sensitiveUnlocked = false)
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
        }
        return result
    }

    override fun item(id: String): Item? = store.item(ItemId(id))

    override fun beginDelete(id: String) {
        if (store.item(ItemId(id)) == null) {
            return
        }
        store.storePendingDelete(ItemId(id), confirmationEndedAt = null)
    }

    override fun undoDelete(id: String) {
        store.clearPendingDelete(ItemId(id))
    }

    override fun confirmDelete(now: Long) {
        store.pendingDeletes().forEach { pending ->
            if (pending.confirmationEndedAt == null) {
                store.storePendingDelete(pending.itemId, now)
            }
        }
        store.finishPendingDeletes(now)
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
        return PassphraseStep(commitHeldShare() ?: "", vaultReady = true)
    }

    override fun unlockPassphrase(passphrase: String): PassphraseStep {
        val wasReady = keys.phase() == VaultPhase.READY
        val outcome = keys.unlock(passphrase)
        val ready = outcome is VaultOutcome.Recreated
        if (ready && !wasReady) {
            store = source.replaceWithEncrypted(keys)
            store.finishPendingDeletes(clock())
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
