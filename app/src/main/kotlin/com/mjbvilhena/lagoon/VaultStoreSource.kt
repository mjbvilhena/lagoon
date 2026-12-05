package com.mjbvilhena.lagoon

import android.content.Context
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.VaultDatabase
import com.mjbvilhena.lagoon.data.item.closeVault
import com.mjbvilhena.lagoon.data.item.openEncryptedVault
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.domain.vault.VaultKeySetup
import com.mjbvilhena.lagoon.domain.vault.VaultPhase

internal interface VaultStoreSource {
    fun open(keys: VaultKeySetup): ItemStore

    fun replaceWithEncrypted(keys: VaultKeySetup): ItemStore
}

internal class FixedVaultStore(
    private val store: ItemStore,
) : VaultStoreSource {
    override fun open(keys: VaultKeySetup): ItemStore = store

    override fun replaceWithEncrypted(keys: VaultKeySetup): ItemStore = store
}

/**
 * While the key is not ready, the opener stays in memory and writes no vault file.
 * When the key is ready, the opener is the SQLCipher file. Replacing the store
 * closes the previous database and does not read its rows.
 */
internal class SwitchingVaultStore(
    private val memory: () -> VaultDatabase,
    private val encrypted: (VaultKeySetup) -> VaultDatabase,
) : VaultStoreSource {
    constructor(context: Context) : this(
        memory = { openInMemoryVault(context) },
        encrypted = { keys ->
            keys.withRoot { root -> openEncryptedVault(context, root) }
                ?: error("the vault key did not open the database")
        },
    )

    private var database: VaultDatabase? = null

    override fun open(keys: VaultKeySetup): ItemStore {
        val existing = database
        if (existing != null) {
            return ItemStore(existing)
        }
        val opened =
            if (keys.phase() == VaultPhase.READY) {
                encrypted(keys)
            } else {
                memory()
            }
        database = opened
        return ItemStore(opened)
    }

    override fun replaceWithEncrypted(keys: VaultKeySetup): ItemStore {
        val next = encrypted(keys)
        val previous = database
        database = next
        if (previous != null && previous !== next) {
            closeVault(previous)
        }
        return ItemStore(next)
    }
}
