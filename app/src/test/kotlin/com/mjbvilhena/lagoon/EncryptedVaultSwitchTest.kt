package com.mjbvilhena.lagoon

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.share.SAVED_TO_LAGOON
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.vault.Clock
import com.mjbvilhena.lagoon.domain.vault.CommonPasswordList
import com.mjbvilhena.lagoon.domain.vault.DeriveOutcome
import com.mjbvilhena.lagoon.domain.vault.KeyCheck
import com.mjbvilhena.lagoon.domain.vault.KeyWrapper
import com.mjbvilhena.lagoon.domain.vault.PersistedVaultKey
import com.mjbvilhena.lagoon.domain.vault.RetryState
import com.mjbvilhena.lagoon.domain.vault.RootKeyDeriver
import com.mjbvilhena.lagoon.domain.vault.SALT_BYTES
import com.mjbvilhena.lagoon.domain.vault.SaltSource
import com.mjbvilhena.lagoon.domain.vault.VaultHeader
import com.mjbvilhena.lagoon.domain.vault.VaultKeySetup
import com.mjbvilhena.lagoon.domain.vault.VaultKeyStore
import com.mjbvilhena.lagoon.domain.vault.VaultPhase
import com.mjbvilhena.lagoon.domain.vault.WrapInfo
import com.mjbvilhena.lagoon.ui.PASSPHRASE_REQUIRED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class EncryptedVaultSwitchTest {
    @Test
    fun aPendingShareLandsInTheNewStoreAndTheInMemoryRowDoesNot() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val memory = openInMemoryVault(context)
        val debug =
            createItem(
                ids = ItemIds(emptySet()),
                type = ItemType.NOTE,
                title = "Debug row",
                body = "only in memory",
                now = 1L,
                draw = { "debug" },
            )
        ItemStore(memory).save(debug)
        val fresh = openInMemoryVault(context)
        val keys = keys()
        val session =
            RoomVaultSession(
                SwitchingVaultStore(
                    memory = { memory },
                    encrypted = { fresh },
                ),
                keys,
            )
        val share =
            ShareInput(
                mimeType = "text/plain",
                text = "A kept note",
                subject = null,
                streamScheme = null,
                streamAuthority = null,
                streamSizeBytes = null,
                sendingApp = null,
                ownFileProviderAuthorities = emptySet(),
            )
        assertEquals(PASSPHRASE_REQUIRED, session.acceptShare(share, 30L, "2026-12-05"))
        val step = session.acceptPassphrase("fixture-passphrase")
        assertTrue(step.vaultReady)
        assertEquals(SAVED_TO_LAGOON, step.message)
        assertEquals(VaultPhase.READY, session.passphrasePhase())
        assertNull(session.item("debug"))
        assertTrue(session.home().any { it.title == "A kept note" })
        assertNull(ItemStore(fresh).item(ItemId("debug")))
        assertEquals(SAVED_TO_LAGOON, session.acceptShare(share, 40L, "2026-12-05"))
    }

    private fun keys(): VaultKeySetup {
        val wrapper = MemoryWrap()
        return VaultKeySetup(
            deriver = HmacDeriver(),
            wrapper = wrapper,
            check = HmacCheck(),
            store = SwitchMemoryStore(),
            passwords = CommonPasswordList { false },
            clock = Clock { 1_000L },
            salts = SaltSource { ByteArray(SALT_BYTES) { 3 } },
        )
    }
}

private class HmacDeriver : RootKeyDeriver {
    override fun derive(
        passphrase: ByteArray,
        header: VaultHeader,
    ): DeriveOutcome {
        if (!header.withinBounds()) {
            return DeriveOutcome.OutOfBounds
        }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(header.salt, "HmacSHA256"))
        return DeriveOutcome.Key(mac.doFinal(passphrase))
    }
}

private class HmacCheck : KeyCheck {
    override fun seal(
        root: ByteArray,
        aad: ByteArray,
    ): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(root, "HmacSHA256"))
        return mac.doFinal(aad)
    }

    override fun opens(
        root: ByteArray,
        sealed: ByteArray,
        aad: ByteArray,
    ): Boolean = sealed.contentEquals(seal(root, aad))
}

private class MemoryWrap : KeyWrapper {
    private var alive = false
    private var lastRoot: ByteArray? = null

    override fun ensureWrappingKey(): WrapInfo {
        alive = true
        return info()
    }

    override fun current(): WrapInfo? = if (alive) info() else null

    override fun wrap(root: ByteArray): ByteArray {
        lastRoot = root.copyOf()
        return root.map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
    }

    override fun unwrap(blob: ByteArray): ByteArray? {
        val root = lastRoot ?: return null
        val expected = root.map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
        return if (blob.contentEquals(expected)) root.copyOf() else null
    }

    override fun deleteWrappingKey() {
        alive = false
        lastRoot = null
    }

    override fun present(): Boolean = alive

    private fun info(): WrapInfo = WrapInfo(true, false, false, false)
}

private class SwitchMemoryStore : VaultKeyStore {
    private var record: PersistedVaultKey? = null

    override fun read(): PersistedVaultKey? = record

    override fun write(record: PersistedVaultKey) {
        this.record = record
    }

    override fun readRetry(): RetryState = RetryState.CLEAR

    override fun writeRetry(state: RetryState) = Unit

    override fun storedBytes(): List<ByteArray> = emptyList()
}
